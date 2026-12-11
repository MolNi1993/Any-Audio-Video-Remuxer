package de.streamschnitt.app.core

import de.streamschnitt.app.R

data class Segment(val start: Double, val end: Double)
data class Plan(val media: List<MediaInfo>, val segments: List<Segment>, val boundaries: List<Boundary>, val notes: List<String>)

class Planner(private val analyzer: MediaAnalyzer) {
    private fun need(ok: Boolean, res: Int, vararg args: Any) { if (!ok) throw LocalizedException(res, *args) }

    fun plan(job: Job): Plan {
        val media = job.sources.map { analyzer.analyze(it) }
        val errors = media.flatMap { Compatibility.check(it, job.target, job.selectedStreams) }.toMutableList()
        if (job.operation == Operation.JOIN) errors += Compatibility.joinErrors(media)
        if (errors.isNotEmpty()) throw LocalizedException(errors.distinctBy { it.toString() })
        if (job.operation == Operation.REMUX || job.operation == Operation.JOIN) return Plan(media, emptyList(), emptyList(), listOf("All selected streams: stream copy"))
        val main = media.first()
        need(main.duration > 0, R.string.err_duration_required)
        val raw = when (job.operation) {
            Operation.TRIM -> {
                val p = job.parameters.split("-")
                need(p.size == 2, R.string.err_trim_format)
                listOf(TimeText.parse(p[0]), TimeText.parse(p[1]))
            }
            Operation.CUT -> job.parameters.split(",").flatMap {
                val p = it.split("-"); need(p.size == 2, R.string.err_cut_format)
                listOf(TimeText.parse(p[0]), TimeText.parse(p[1]))
            }
            Operation.SPLIT -> job.parameters.split(",").map { TimeText.parse(it) }
            Operation.INTERVAL -> {
                val interval = TimeText.parse(job.parameters)
                need(interval > 0, R.string.err_interval_positive)
                generateSequence(interval) { it + interval }.takeWhile { it < main.duration }.take(10000).toList()
            }
            else -> emptyList()
        }
        need(raw.isNotEmpty(), R.string.err_no_points)
        need(raw.all { it in 0.0..main.duration }, R.string.err_point_outside)
        need(raw == raw.sorted() && raw.distinct().size == raw.size, R.string.err_points_ascending)
        val boundaries = raw.map { analyzer.nextBoundary(main, it) }
        need(boundaries.map { it.actual }.distinct().size == boundaries.size, R.string.err_points_same_packet)
        val actual = boundaries.map { it.actual }
        val segments = when (job.operation) {
            Operation.TRIM -> listOf(Segment(actual[0], actual[1]))
            Operation.CUT -> {
                need(actual.size % 2 == 0, R.string.err_cut_incomplete)
                val keep = mutableListOf<Segment>(); var cursor = 0.0
                for (i in actual.indices step 2) { if (cursor < actual[i]) keep += Segment(cursor, actual[i]); cursor = actual[i + 1] }
                if (cursor < main.duration) keep += Segment(cursor, main.duration)
                keep
            }
            else -> (listOf(0.0) + actual).zip(actual + main.duration).map { Segment(it.first, it.second) }
        }
        need(segments.isNotEmpty() && segments.all { it.end > it.start }, R.string.err_no_segments)
        val notes = mutableListOf("Video boundaries by keyframe flag, audio boundaries by packet PTS", "No decoding and no re-encoding")
        if (main.chapters > 0) notes += "Chapters are dropped when cutting because their original times would be wrong"
        return Plan(media, segments, boundaries, notes)
    }
}
