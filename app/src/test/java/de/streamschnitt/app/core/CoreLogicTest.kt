package de.streamschnitt.app.core

import de.streamschnitt.app.R
import org.junit.Assert.*
import org.junit.Test

class CoreLogicTest {
    private val h = 60 * 60 * 1000L
    private val install = 1_000_000_000_000L

    // 1.2 Debug log rules
    @Test fun firstDayAfterInstallationIsActive() {
        assertEquals(LogReason.FIRST_DAY, DebugPolicy.reason(install + 23 * h, install, install + 23 * h - 10 * 60_000, false, false, 1))
    }
    @Test fun afterFirstDayOnlyFirstMinuteAfterStart() {
        val start = install + 30 * h
        assertEquals(LogReason.START_WINDOW, DebugPolicy.reason(start + 30_000, install, start, false, false, 1))
        assertEquals(LogReason.NONE, DebugPolicy.reason(start + 61_000, install, start, false, false, 1))
    }
    @Test fun configurableMinutesAndZeroMeansOff() {
        val start = install + 30 * h
        assertEquals(LogReason.START_WINDOW, DebugPolicy.reason(start + 9 * 60_000, install, start, false, false, 10))
        assertEquals(LogReason.NONE, DebugPolicy.reason(start + 1_000, install, start, false, false, 0))
    }
    @Test fun permanentAndManualActivation() {
        val now = install + 100 * h
        assertEquals(LogReason.PERMANENT, DebugPolicy.reason(now, install, install + 50 * h, false, true, 1))
        assertEquals(LogReason.MANUAL, DebugPolicy.reason(now, install, install + 50 * h, true, false, 0))
        assertNull(DebugPolicy.activeUntil(now, install, install + 50 * h, true, false, 0))
    }
    @Test fun activeUntilReportsEndOfPeriod() {
        val start = install + 30 * h
        assertEquals(start + 60_000, DebugPolicy.activeUntil(start + 1_000, install, start, false, false, 1))
        assertEquals(install + DebugPolicy.FIRST_DAY_MS, DebugPolicy.activeUntil(install + h, install, install + h, false, false, 1))
        assertEquals(0L, DebugPolicy.activeUntil(start + 2 * 60_000, install, start, false, false, 1))
    }

    // 1.1 Progress
    @Test fun remainingTimeEstimate() {
        assertEquals(-1L, ProgressMath.remainingMs(1_000, 0.0))
        assertEquals(30_000L, ProgressMath.remainingMs(30_000, 0.5))
        assertEquals(10_000L, ProgressMath.remainingMs(30_000, 0.75))
        assertEquals(0L, ProgressMath.remainingMs(30_000, 1.0))
    }
    @Test fun clockFormatUsesLatinDigits() {
        assertEquals("01:02:03", TimeText.clock(3_723_000))
        assertEquals("00:00:00", TimeText.clock(-5))
        assertEquals("00:01:30.250", TimeText.format(90.25))
    }
    private fun job(id: String, status: JobStatus, progress: Int, total: Double, started: Long = 0, finished: Long = 0) =
        Job(id, listOf(Source("content://x/$id", "$id.mkv")), Operation.REMUX, "mkv", null, "", emptyList(), "{name}_{suffix}",
            status = status, progress = progress, total = total, startedAt = started, finishedAt = finished)
    @Test fun queueProgressIsWeightedByDuration() {
        val run = 1_000L
        val jobs = listOf(job("a", JobStatus.SUCCESS, 100, 300.0, 1_100, 2_000), job("b", JobStatus.RUNNING, 50, 100.0, 2_000), job("c", JobStatus.WAITING, 0, 0.0))
        val q = QueueProgress.compute(jobs, run, 11_000)!!
        assertEquals(3, q.total); assertEquals(1, q.done)
        // weights 300, 100, unknown -> average 200: (300 + 50) / 600
        assertEquals(350.0 / 600.0, q.fraction, 1e-9)
        assertEquals(10_000L, q.elapsedMs)
        assertTrue(q.active && q.remainingMs > 0)
    }
    @Test fun queueProgressIgnoresJobsOfEarlierRuns() {
        val jobs = listOf(job("old", JobStatus.SUCCESS, 100, 10.0, 10, 20), job("new", JobStatus.RUNNING, 10, 10.0, 1_500))
        assertEquals(1, QueueProgress.compute(jobs, 1_000, 2_000)!!.total)
        assertNull(QueueProgress.compute(jobs, 0, 2_000))
    }

    // Planner input errors are localizable
    @Test fun invalidTimeGivesLocalizedError() {
        val e = assertThrows(LocalizedException::class.java) { TimeText.parse("1:2:3:4") }
        assertEquals(R.string.err_time_format, e.messages.single().res)
        val e2 = assertThrows(LocalizedException::class.java) { TimeText.parse("abc") }
        assertEquals(R.string.err_time_invalid, e2.messages.single().res)
        assertEquals(3723.5, TimeText.parse("01:02:03.5"), 1e-9)
    }
}
