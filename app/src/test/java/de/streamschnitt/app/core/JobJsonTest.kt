package de.streamschnitt.app.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** org.json is part of Android, so this test runs with Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class JobJsonTest {
    // Queue file of version 1.0.1 must still load after the update
    @Test fun jobJsonOfOldVersionStillLoads() {
        val old = JSONObject("""{"id":"1","sources":[{"uri":"content://a","name":"a.mkv","parentTree":null}],"operation":"TRIM","target":"mp4","outputTree":null,
            "parameters":"0-10","selectedStreams":[],"naming":"{name}_{suffix}","created":5,"status":"FAILED","progress":0,"detail":"Fehler","logPath":"/x.txt"}""")
        val job = Job.from(old)
        assertEquals(JobStatus.FAILED, job.status); assertEquals("Fehler", job.detail); assertEquals(-1L, job.remainingMs)
        assertEquals(job, Job.from(job.json()))
    }
}
