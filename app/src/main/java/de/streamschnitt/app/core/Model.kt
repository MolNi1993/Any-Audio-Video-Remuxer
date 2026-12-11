package de.streamschnitt.app.core

import de.streamschnitt.app.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class Operation { REMUX, TRIM, CUT, SPLIT, INTERVAL, JOIN }
enum class JobStatus { WAITING, RUNNING, SUCCESS, FAILED, CANCELLED }

data class Source(val uri: String, val name: String, val parentTree: String? = null) {
    fun json() = JSONObject().put("uri", uri).put("name", name).put("parentTree", parentTree)
    companion object { fun from(j: JSONObject) = Source(j.getString("uri"), j.getString("name"), j.optString("parentTree").ifBlank { null }) }
}

data class Job(
    val id: String,
    val sources: List<Source>,
    val operation: Operation,
    val target: String,
    val outputTree: String?,
    val parameters: String,
    val selectedStreams: List<Int>,
    val naming: String,
    val created: Long = System.currentTimeMillis(),
    val status: JobStatus = JobStatus.WAITING,
    val progress: Int = 0,
    /** Technical or already resolved text (e.g. FFmpeg output). */
    val detail: String = "",
    /** Resource entry name of a localized status text; shown instead of [detail] when set. */
    val detailKey: String = "",
    val detailArgs: List<String> = emptyList(),
    val processed: Double = 0.0,
    val total: Double = 0.0,
    val startedAt: Long = 0L,
    val elapsedMs: Long = 0L,
    val remainingMs: Long = -1L,
    val finishedAt: Long = 0L,
    /** "check", "copy" or "concat". */
    val phase: String = ""
) {
    fun json() = JSONObject().put("id", id).put("sources", JSONArray().apply { sources.forEach { put(it.json()) } })
        .put("operation", operation.name).put("target", target).put("outputTree", outputTree)
        .put("parameters", parameters).put("selectedStreams", JSONArray(selectedStreams))
        .put("naming", naming).put("created", created).put("status", status.name)
        .put("progress", progress).put("detail", detail).put("detailKey", detailKey)
        .put("detailArgs", JSONArray(detailArgs)).put("processed", processed).put("total", total)
        .put("startedAt", startedAt).put("elapsedMs", elapsedMs).put("remainingMs", remainingMs)
        .put("finishedAt", finishedAt).put("phase", phase)
    companion object {
        fun from(j: JSONObject): Job {
            val a = j.getJSONArray("sources")
            val s = j.optJSONArray("selectedStreams") ?: JSONArray()
            val d = j.optJSONArray("detailArgs") ?: JSONArray()
            return Job(j.getString("id"), (0 until a.length()).map { Source.from(a.getJSONObject(it)) },
                Operation.valueOf(j.getString("operation")), j.getString("target"), j.optString("outputTree").ifBlank { null },
                j.optString("parameters"), (0 until s.length()).map { s.getInt(it) }, j.optString("naming"),
                j.optLong("created"), runCatching { JobStatus.valueOf(j.optString("status", "WAITING")) }.getOrDefault(JobStatus.WAITING),
                j.optInt("progress"), j.optString("detail"), j.optString("detailKey"),
                (0 until d.length()).map { d.getString(it) }, j.optDouble("processed", 0.0).let { if (it.isNaN()) 0.0 else it },
                j.optDouble("total", 0.0).let { if (it.isNaN()) 0.0 else it }, j.optLong("startedAt"), j.optLong("elapsedMs"),
                j.optLong("remainingMs", -1L), j.optLong("finishedAt"), j.optString("phase"))
        }
    }
}

data class StreamInfo(
    val index: Int, val type: String, val codec: String, val profile: String,
    val level: Int, val width: Int, val height: Int, val pixelFormat: String,
    val frameRate: String, val timeBase: String, val sampleRate: Int,
    val channels: Int, val channelLayout: String, val sampleFormat: String,
    val extradataHash: String, val language: String, val otherParameters: String = "", val metadata: String = ""
) {
    fun joinSignature(): String = listOf(type, codec, profile, level, width, height, pixelFormat,
        frameRate, timeBase, sampleRate, channels, channelLayout, sampleFormat, extradataHash,
        otherParameters, metadata).joinToString("|")
    fun label(): String = "#$index $type: $codec ${profile.ifBlank { "" }} ${language.ifBlank { "" }}".replace(Regex(" +"), " ").trim()
}
data class MediaInfo(val source: Source, val format: String, val duration: Double, val streams: List<StreamInfo>, val chapters: Int, val metadata: String = "", val startTime: Double = 0.0)
data class Boundary(val wanted: Double, val actual: Double, val kind: String)
data class CheckLine(val ok: Boolean, val message: UserMessage)
data class CheckResult(val ok: Boolean, val lines: List<CheckLine>, val boundaries: List<Boundary> = emptyList())

object TimeText {
    fun ff(sec: Double): String = "%.9f".format(Locale.ROOT, sec)
    fun parse(text: String): Double {
        val p = text.trim().split(":")
        if (p.size !in 1..3) throw LocalizedException(R.string.err_time_format)
        var result = 0.0
        for (v in p) { val n = v.trim().toDoubleOrNull() ?: throw LocalizedException(R.string.err_time_invalid, text.trim()); result = result * 60 + n }
        if (!(result >= 0 && result.isFinite())) throw LocalizedException(R.string.err_time_invalid, text.trim())
        return result
    }
    /** Media position with milliseconds, always with Latin digits. */
    fun format(sec: Double): String {
        val ms = (sec * 1000).toLong().coerceAtLeast(0)
        return "%02d:%02d:%02d.%03d".format(Locale.ROOT, ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000)
    }
    /** Clock time for elapsed / remaining durations (HH:MM:SS). */
    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60)
    }
}

object ProgressMath {
    /** Remaining time from elapsed time and done fraction; -1 = not yet estimable. */
    fun remainingMs(elapsedMs: Long, fraction: Double): Long = when {
        fraction >= 1.0 -> 0L
        fraction < 0.01 || elapsedMs <= 0 -> -1L
        else -> (elapsedMs * (1 - fraction) / fraction).toLong()
    }
}

data class QueueSnapshot(val total: Int, val done: Int, val failed: Int, val fraction: Double, val elapsedMs: Long, val remainingMs: Long, val active: Boolean)

/** Overall progress of the current queue run, weighted by media duration where known. */
object QueueProgress {
    fun compute(jobs: List<Job>, runStartedAt: Long, now: Long): QueueSnapshot? {
        if (runStartedAt <= 0) return null
        val run = jobs.filter {
            it.status == JobStatus.WAITING || it.status == JobStatus.RUNNING ||
                (it.startedAt >= runStartedAt && it.finishedAt >= runStartedAt)
        }
        if (run.isEmpty()) return null
        val known = run.map { it.total }.filter { it > 0 }
        val fallback = if (known.isEmpty()) 1.0 else known.average()
        var weightSum = 0.0; var doneWeight = 0.0
        for (job in run) {
            val w = if (job.total > 0) job.total else fallback
            weightSum += w
            doneWeight += w * when (job.status) {
                JobStatus.WAITING -> 0.0
                JobStatus.RUNNING -> job.progress.coerceIn(0, 100) / 100.0
                else -> 1.0
            }
        }
        val fraction = if (weightSum > 0) (doneWeight / weightSum).coerceIn(0.0, 1.0) else 0.0
        val active = run.any { it.status == JobStatus.WAITING || it.status == JobStatus.RUNNING }
        val end = if (active) now else (run.maxOfOrNull { it.finishedAt } ?: now)
        val elapsed = (end - runStartedAt).coerceAtLeast(0)
        return QueueSnapshot(run.size, run.count { it.status != JobStatus.WAITING && it.status != JobStatus.RUNNING },
            run.count { it.status == JobStatus.FAILED }, fraction, elapsed,
            if (active) ProgressMath.remainingMs(elapsed, fraction) else 0L, active)
    }
}
