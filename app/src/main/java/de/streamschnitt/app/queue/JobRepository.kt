package de.streamschnitt.app.queue

import android.content.Context
import de.streamschnitt.app.core.Job
import de.streamschnitt.app.core.JobStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File

class JobRepository private constructor(context: Context) {
    private val file = File(context.applicationContext.filesDir, "jobs.json")
    private val prefs = context.applicationContext.getSharedPreferences("queue", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val jobs: StateFlow<List<Job>> = state
    private val run = MutableStateFlow(prefs.getLong("runStartedAt", 0L))
    /** Start time of the current queue run (for the overall progress bar). */
    val runStartedAt: StateFlow<Long> = run

    private fun read(): List<Job> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { Job.from(a.getJSONObject(it)) }.map {
            if (it.status == JobStatus.RUNNING) it.copy(status = JobStatus.WAITING, progress = 0, detail = "",
                detailKey = "detail_restart_waiting", detailArgs = emptyList(), remainingMs = -1L) else it
        }
    }.getOrDefault(emptyList())
    @Synchronized private fun save(list: List<Job>) {
        val temp = File(file.parentFile, "jobs.json.tmp")
        temp.writeText(JSONArray().apply { list.forEach { put(it.json()) } }.toString())
        if (!temp.renameTo(file)) { file.writeText(temp.readText()); temp.delete() }
        state.value = list
    }
    @Synchronized fun add(job: Job) = save(state.value + job)
    @Synchronized fun update(id: String, transform: (Job) -> Job) = save(state.value.map { if (it.id == id) transform(it) else it })
    @Synchronized fun remove(id: String) = save(state.value.filterNot { it.id == id && it.status != JobStatus.RUNNING })
    @Synchronized fun clearFinished() = save(state.value.filter { it.status == JobStatus.WAITING || it.status == JobStatus.RUNNING })
    @Synchronized fun next(): Job? = state.value.firstOrNull { it.status == JobStatus.WAITING }
    @Synchronized fun startRun(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong("runStartedAt", now).apply(); run.value = now
    }
    companion object {
        @Volatile private var singleton: JobRepository? = null
        fun get(context: Context): JobRepository = singleton ?: synchronized(this) {
            singleton ?: JobRepository(context.applicationContext).also { singleton = it }
        }
    }
}
