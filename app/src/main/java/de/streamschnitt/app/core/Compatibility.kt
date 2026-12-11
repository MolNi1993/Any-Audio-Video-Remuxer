package de.streamschnitt.app.core

import de.streamschnitt.app.R

object Compatibility {
    val targets = listOf("mkv", "mp4", "m4a", "mov", "3gp", "webm", "avi", "ts", "m2ts", "ogg", "wav", "flac", "mp3", "aac", "asf", "wmv")
    private val video = setOf("h264", "hevc", "av1", "vp9", "vp8", "mpeg4", "mpeg2video", "vc1", "wmv1", "wmv2", "wmv3", "apv")
    private val audio = setOf("aac", "opus", "mp3", "flac", "vorbis", "ac3", "eac3", "alac", "wmav1", "wmav2", "wmapro", "wmalossless")
    private fun isPcm(c: String) = c.startsWith("pcm_")
    fun selected(media: MediaInfo, indexes: List<Int>): List<StreamInfo> = if (indexes.isEmpty()) media.streams else media.streams.filter { it.index in indexes }

    fun reason(stream: StreamInfo, target: String): UserMessage? {
        val c = stream.codec.lowercase()
        val allowed = when (stream.type) {
            "video" -> when (target) {
                "mkv" -> c in video - "apv"
                "mp4" -> c in setOf("h264", "hevc", "av1", "mpeg4")
                "mov" -> c in setOf("h264", "hevc", "av1", "mpeg4", "apv")
                "3gp" -> c in setOf("h264", "mpeg4")
                "webm" -> c in setOf("vp8", "vp9", "av1")
                "avi" -> c in setOf("mpeg4", "mpeg2video", "h264", "wmv1", "wmv2", "wmv3")
                "ts", "m2ts" -> c in setOf("h264", "hevc", "mpeg2video")
                "asf", "wmv" -> c in setOf("wmv1", "wmv2", "wmv3", "vc1")
                else -> false
            }
            "audio" -> when (target) {
                "mkv" -> c in audio || isPcm(c)
                "mp4" -> c in setOf("aac", "alac", "mp3", "ac3", "eac3")
                "mov" -> c in setOf("aac", "alac", "mp3", "ac3", "eac3") || isPcm(c)
                "m4a" -> c in setOf("aac", "alac", "mp3", "ac3", "eac3")
                "3gp" -> c == "aac"
                "webm" -> c in setOf("opus", "vorbis")
                "avi" -> c in setOf("mp3", "ac3", "wmav1", "wmav2") || isPcm(c)
                "ts", "m2ts" -> c in setOf("aac", "mp3", "ac3", "eac3")
                "ogg" -> c in setOf("opus", "vorbis", "flac")
                "wav" -> isPcm(c)
                "flac" -> c == "flac"
                "mp3" -> c == "mp3"
                "aac" -> c == "aac"
                "asf", "wmv" -> c in setOf("wmav1", "wmav2", "wmapro", "wmalossless", "mp3", "ac3")
                else -> false
            }
            "subtitle" -> when (target) {
                "mkv" -> c in setOf("subrip", "ass", "ssa", "webvtt", "hdmv_pgs_subtitle", "dvd_subtitle")
                "mp4", "m4a", "mov", "3gp" -> c == "mov_text"
                "webm" -> c == "webvtt"
                else -> false
            }
            "attachment" -> target == "mkv"
            "data" -> false
            else -> false
        }
        return when {
            allowed -> null
            c == "apv" -> UserMessage(R.string.err_apv_target, target.uppercase())
            else -> UserMessage(R.string.err_stream_target, target.uppercase(), stream.index, "${stream.type}/$c")
        }
    }

    fun check(media: MediaInfo, target: String, indexes: List<Int>): List<UserMessage> {
        if (target !in targets) return listOf(UserMessage(R.string.err_unknown_target, target))
        val selected = selected(media, indexes)
        if (selected.isEmpty()) return listOf(UserMessage(R.string.err_no_streams))
        val errors = selected.mapNotNull { reason(it, target) }.toMutableList()
        if (target in setOf("wav", "flac", "mp3", "aac") && selected.size != 1)
            errors += UserMessage(R.string.err_single_audio, target.uppercase())
        if (media.chapters > 0 && target !in setOf("mkv", "mp4", "mov", "m4a"))
            errors += UserMessage(R.string.err_chapters_target, target.uppercase())
        if (target in setOf("m4a", "wav", "flac", "mp3", "aac", "ogg") && selected.any { it.type == "video" })
            errors += UserMessage(R.string.err_audio_container, target.uppercase())
        return errors.distinctBy { it.toString() }
    }

    fun compatibleTargets(media: MediaInfo, indexes: List<Int>) = targets.filter { check(media, it, indexes).isEmpty() }

    fun joinErrors(media: List<MediaInfo>): List<UserMessage> {
        if (media.size < 2) return listOf(UserMessage(R.string.err_join_two))
        val first = media.first()
        val errors = mutableListOf<UserMessage>()
        for ((i, next) in media.withIndex()) {
            if (i == 0) continue
            if (first.streams.size != next.streams.size) { errors += UserMessage(R.string.err_join_stream_count, i + 1); continue }
            for (index in first.streams.indices) {
                val a = first.streams[index]; val b = next.streams[index]
                if (a.joinSignature() != b.joinSignature()) errors += UserMessage(R.string.err_join_stream_differs, i + 1, index, a.label(), b.label())
            }
            if (first.chapters > 0 || next.chapters > 0) errors += UserMessage(R.string.err_join_chapters)
            if (first.metadata != next.metadata) errors += UserMessage(R.string.err_join_metadata, i + 1)
        }
        return errors.distinctBy { it.toString() }
    }
}
