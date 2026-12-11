package de.streamschnitt.app.engine

import android.content.Context
import android.net.Uri
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.ReturnCode
import de.streamschnitt.app.R
import de.streamschnitt.app.core.*
import de.streamschnitt.app.io.Files
import java.io.File
import java.util.concurrent.CountDownLatch

/** Progress: overall fraction 0..1, processed and total media seconds of the current phase, phase name. */
typealias ProgressSink = (fraction: Double, processed: Double, total: Double, phase: String) -> Unit

class MediaEngine(private val context: Context) {
    private val analyzer = MediaAnalyzer(context)
    private val files = Files(context)
    @Volatile private var sessionId: Long? = null
    @Volatile var cancelled = false
        private set

    fun cancel() { cancelled = true; sessionId?.let { FFmpegKit.cancel(it) } }
    private fun muxer(target: String) = when (target) {
        "mkv" -> "matroska"; "m4a" -> "ipod"; "ts", "m2ts" -> "mpegts"; "aac" -> "adts"; "wmv" -> "asf"; else -> target
    }
    /**
     * Runs one FFmpeg command. [completed] / [total] are media seconds inside the current phase;
     * [phaseStart] and [phaseShare] map the phase into the overall fraction of the job.
     */
    private fun run(args: List<String>, segmentDuration: Double, completed: Double, total: Double,
                    phase: String, phaseStart: Double, phaseShare: Double,
                    progress: ProgressSink, log: (String) -> Unit) {
        if (cancelled) throw InterruptedException("cancelled")
        log("FFmpeg: " + args.joinToString(" "))
        val latch = CountDownLatch(1)
        var exit: Int? = null
        var tail = ""
        val session = FFmpegKit.executeWithArgumentsAsync(args.toTypedArray(), { s ->
            exit = s.returnCode?.value
            tail = s.allLogsAsString.takeLast(1200)
            latch.countDown()
        }, { event -> log(event.message.trimEnd()) }, { stat ->
            val processed = (stat.time.toDouble() / 1000.0).coerceIn(0.0, segmentDuration)
            val inPhase = ((completed + processed) / total).coerceIn(0.0, 1.0)
            progress((phaseStart + phaseShare * inPhase).coerceIn(0.0, 0.99), completed + processed, total, phase)
        })
        sessionId = session.sessionId
        latch.await()
        sessionId = null
        log("Exit code: $exit")
        if (cancelled) throw InterruptedException("FFmpeg session cancelled")
        if (exit != 0) throw LocalizedException(R.string.err_ffmpeg, exit ?: -1, tail.trim())
    }

    private fun maps(media: MediaInfo, indexes: List<Int>): List<String> = Compatibility.selected(media, indexes).flatMap { listOf("-map", "0:${it.index}") }
    private fun copyArgs(input: String, output: String, media: MediaInfo, job: Job, start: Double?, length: Double?): List<String> = buildList {
        addAll(listOf("-hide_banner", "-nostdin", "-v", "warning", "-y"))
        // The planner provides an actual key packet PTS. Input-side seek keeps that
        // access unit even when B-frame DTS precedes the requested presentation time.
        if (start != null) addAll(listOf("-seek_timestamp", "1", "-ss", TimeText.ff(start + media.startTime), "-noaccurate_seek"))
        addAll(listOf("-i", input))
        addAll(maps(media, job.selectedStreams))
        addAll(listOf("-map_metadata", "0", "-map_chapters", if (job.operation == Operation.REMUX) "0" else "-1", "-c", "copy", "-copy_unknown"))
        if (length != null) addAll(listOf("-t", TimeText.ff(length)))
        if (job.target == "m2ts") addAll(listOf("-mpegts_m2ts_mode", "1"))
        addAll(listOf("-f", muxer(job.target), output))
    }

    private fun name(job: Job, number: Int? = null): String {
        val base = job.sources.first().name.substringBeforeLast('.')
        val suffix = when (job.operation) {
            Operation.REMUX -> "remux"; Operation.TRIM -> "trim"; Operation.CUT -> "cut"; Operation.JOIN -> "join"
            else -> "%03d".format(number ?: 1)
        }
        val pattern = job.naming.ifBlank { "{name}_{suffix}" }
        return pattern.replace("{name}", base).replace("{suffix}", suffix).replace("{index}", "%03d".format(number ?: 1))
            .replace(Regex("[\\\\/:*?\"<>|]"), "_") + "." + job.target
    }

    private fun create(job: Job, number: Int? = null): Uri {
        val parent = job.outputTree ?: job.sources.first().parentTree
            ?: throw LocalizedException(R.string.err_output_missing)
        return files.create(parent, name(job, number))
    }

    fun execute(job: Job, plan: Plan, progress: ProgressSink, log: (String) -> Unit) {
        val main = plan.media.first()
        if (job.operation == Operation.REMUX) {
            val out = create(job)
            try { run(copyArgs(analyzer.saf(main.source), FFmpegKitConfig.getSafParameterForWrite(context, out), main, job, null, null),
                main.duration, 0.0, main.duration.coerceAtLeast(1.0), "copy", 0.0, 1.0, progress, log) } catch (e: Exception) { files.delete(out); throw e }
            return
        }
        if (job.operation == Operation.JOIN) {
            val script = File(context.cacheDir, "join_${job.id}.ffconcat")
            try {
                script.writeText("ffconcat version 1.0\n" + plan.media.joinToString("\n") {
                    "file '${analyzer.saf(it.source).replace("'", "'\\''")}'"
                } + "\n")
                val out = create(job)
                try {
                    val args = listOf("-hide_banner", "-nostdin", "-v", "warning", "-y", "-protocol_whitelist", "file,saf,crypto,data,pipe", "-safe", "0", "-f", "concat", "-i", script.absolutePath) +
                        maps(main, job.selectedStreams) + listOf("-map_metadata", "0", "-map_chapters", "0", "-c", "copy", "-copy_unknown") +
                        (if (job.target == "m2ts") listOf("-mpegts_m2ts_mode", "1") else emptyList()) + listOf("-f", muxer(job.target), FFmpegKitConfig.getSafParameterForWrite(context, out))
                    val total = plan.media.sumOf { it.duration }.coerceAtLeast(1.0)
                    run(args, total, 0.0, total, "copy", 0.0, 1.0, progress, log)
                } catch (e: Exception) { files.delete(out); throw e }
            } finally { script.delete() }
            return
        }
        val total = plan.segments.sumOf { it.end - it.start }.coerceAtLeast(1.0)
        if (job.operation == Operation.CUT && plan.segments.size == 1) {
            val segment = plan.segments.single()
            val out = create(job)
            try {
                run(copyArgs(analyzer.saf(main.source), FFmpegKitConfig.getSafParameterForWrite(context, out), main, job,
                    segment.start, segment.end - segment.start), segment.end - segment.start, 0.0, total, "copy", 0.0, 1.0, progress, log)
            } catch (e: Exception) { files.delete(out); throw e }
            return
        }
        if (job.operation == Operation.CUT) {
            val tempFiles = mutableListOf<File>()
            val concat = File(context.cacheDir, "cut_${job.id}.ffconcat")
            try {
                val sourceBytes = runCatching { context.contentResolver.openAssetFileDescriptor(Uri.parse(main.source.uri), "r")?.use { it.length } ?: -1L }.getOrDefault(-1L)
                if (sourceBytes > 0) {
                    val needed = (sourceBytes * (total / main.duration)).toLong().coerceAtLeast(0)
                    if (context.cacheDir.usableSpace < needed) throw LocalizedException(R.string.err_cut_space, needed / (1024 * 1024))
                }
                var done = 0.0
                for ((index, segment) in plan.segments.withIndex()) {
                    val temp = File(context.cacheDir, "cut_${job.id}_$index.${job.target}")
                    tempFiles += temp
                    val length = segment.end - segment.start
                    run(copyArgs(analyzer.saf(main.source), temp.absolutePath, main, job, segment.start, length), length, done, total, "copy", 0.0, 0.5, progress, log)
                    done += length
                }
                concat.writeText("ffconcat version 1.0\n" + tempFiles.joinToString("\n") { "file '${it.absolutePath.replace("'", "'\\''")}'" } + "\n")
                val out = create(job)
                try {
                    val args = listOf("-hide_banner", "-nostdin", "-v", "warning", "-y", "-protocol_whitelist", "file,saf,crypto,data,pipe", "-safe", "0", "-f", "concat", "-i", concat.absolutePath) +
                        maps(main, job.selectedStreams) + listOf("-map_metadata", "0", "-map_chapters", "-1", "-c", "copy", "-copy_unknown") +
                        (if (job.target == "m2ts") listOf("-mpegts_m2ts_mode", "1") else emptyList()) + listOf("-f", muxer(job.target), FFmpegKitConfig.getSafParameterForWrite(context, out))
                    run(args, total, 0.0, total, "concat", 0.5, 0.5, progress, log)
                } catch (e: Exception) { files.delete(out); throw e }
            } finally { tempFiles.forEach { it.delete() }; concat.delete() }
        } else {
            var done = 0.0
            for ((index, segment) in plan.segments.withIndex()) {
                val out = create(job, if (job.operation in setOf(Operation.SPLIT, Operation.INTERVAL)) index + 1 else null)
                try {
                    val length = segment.end - segment.start
                    run(copyArgs(analyzer.saf(main.source), FFmpegKitConfig.getSafParameterForWrite(context, out), main, job, segment.start, length),
                        length, done, total, "copy", 0.0, 1.0, progress, log)
                    done += length
                } catch (e: Exception) { files.delete(out); throw e }
            }
        }
    }
}
