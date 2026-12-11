package de.streamschnitt.app.core

import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.arthenica.ffmpegkit.FFmpegKitConfig
import de.streamschnitt.app.R
import org.json.JSONObject

class MediaAnalyzer(private val context: Context) {
    fun saf(source: Source): String = FFmpegKitConfig.getSafParameterForRead(context, Uri.parse(source.uri))
    private fun probe(method: String, extras: Bundle): Bundle {
        val response = try {
            context.contentResolver.acquireUnstableContentProviderClient("${context.packageName}.probe")?.use { client ->
                client.call(method, null, extras)
            }
        } catch (e: Throwable) {
            throw LocalizedException(listOf(UserMessage(R.string.err_probe_unreachable, e.message ?: e.javaClass.simpleName)), e)
        } ?: throw LocalizedException(R.string.err_probe_no_answer)
        response.getString("error")?.let { detail ->
            val res = when (response.getString("code")) {
                "unreadable" -> R.string.err_file_unreadable
                "no_packets" -> R.string.err_no_packets
                "no_keyframe" -> R.string.err_no_keyframe
                else -> R.string.err_analysis_failed
            }
            throw LocalizedException(res, detail)
        }
        return response
    }
    private fun tagSignature(tags: JSONObject?, excluded: Set<String>): String {
        if (tags == null) return ""
        return tags.keys().asSequence().filter { it.uppercase() !in excluded }.sorted()
            .joinToString("|") { "$it=${tags.optString(it)}" }
    }

    fun analyze(source: Source): MediaInfo {
        val request = Bundle().apply { putString("uri", source.uri) }
        val root = JSONObject(probe("analyze", request).getString("json") ?: "{}")
        val format = root.optJSONObject("format") ?: throw LocalizedException(R.string.err_no_container_info)
        val streamArray = root.optJSONArray("streams") ?: throw LocalizedException(R.string.err_no_streams_found)
        val streams = (0 until streamArray.length()).map { i ->
            val j = streamArray.getJSONObject(i)
            val tags = j.optJSONObject("tags")
            StreamInfo(j.optInt("index", i), j.optString("codec_type"), j.optString("codec_name"),
                j.optString("profile"), j.optInt("level"), j.optInt("width"), j.optInt("height"),
                j.optString("pix_fmt"), j.optString("avg_frame_rate"), j.optString("time_base"),
                j.optString("sample_rate").toIntOrNull() ?: 0, j.optInt("channels"),
                j.optString("channel_layout"), j.optString("sample_fmt"), j.optString("extradata_hash"),
                tags?.optString("language") ?: "",
                listOf("codec_tag_string", "field_order", "color_range", "color_space", "color_transfer", "color_primaries", "chroma_location", "sample_aspect_ratio", "bits_per_raw_sample", "bits_per_sample", "initial_padding", "block_align")
                    .joinToString("|") { key -> "$key=${j.optString(key)}" } + "|disposition=${j.optJSONObject("disposition")}",
                tagSignature(tags, setOf("DURATION", "NUMBER_OF_FRAMES", "NUMBER_OF_BYTES", "ENCODER")))
        }
        val duration = format.optString("duration").toDoubleOrNull() ?: 0.0
        return MediaInfo(source, format.optString("format_name"), duration, streams, root.optJSONArray("chapters")?.length() ?: 0,
            tagSignature(format.optJSONObject("tags"), setOf("DURATION", "CREATION_TIME", "ENCODER")),
            format.optString("start_time").toDoubleOrNull() ?: 0.0)
    }

    fun nextBoundary(media: MediaInfo, wanted: Double): Boundary {
        if (wanted !in 0.0..media.duration) throw LocalizedException(R.string.err_point_outside)
        if (wanted == 0.0 || wanted == media.duration) return Boundary(wanted, wanted, "file boundary")
        val reference = media.streams.firstOrNull { it.type == "video" } ?: media.streams.firstOrNull { it.type == "audio" }
            ?: throw LocalizedException(R.string.err_no_cuttable_streams)
        if (media.streams.count { it.type == "video" } > 1) throw LocalizedException(R.string.err_multiple_video)
        if (reference.type == "audio" && reference.codec.startsWith("pcm_") && reference.sampleRate > 0 && media.streams.count { it.type == "audio" } == 1) {
            val sample = kotlin.math.ceil(wanted * reference.sampleRate).toLong()
            return Boundary(wanted, sample.toDouble() / reference.sampleRate, "PCM sample")
        }
        val absoluteWanted = wanted + media.startTime
        val start = (absoluteWanted - 2.0).coerceAtLeast(0.0)
        val request = Bundle().apply {
            putString("uri", media.source.uri)
            putInt("stream", reference.index)
            putDouble("start", start)
            putDouble("wanted", absoluteWanted)
            putBoolean("video", reference.type == "video")
        }
        val pts = probe("boundary", request).getDouble("pts", Double.NaN)
        if (!pts.isFinite()) throw LocalizedException(R.string.err_boundary_unknown)
        return Boundary(wanted, pts - media.startTime, if (reference.type == "video") "keyframe/packet" else "audio packet")
    }
}
