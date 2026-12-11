package de.streamschnitt.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.streamschnitt.app.R
import de.streamschnitt.app.core.*
import de.streamschnitt.app.io.Files
import de.streamschnitt.app.queue.JobRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** State of the "Edit" screen. Lives in a ViewModel, so a language change keeps all inputs. */
class EditViewModel(app: Application) : AndroidViewModel(app) {
    companion object {
        const val DEFAULT_NAMING = "{name}_{suffix}"
        const val DEFAULT_TARGET = "mkv"
        private const val TAG = "Edit"
    }

    data class Busy(val label: Int, val done: Int, val total: Int, val startedAt: Long, val current: String)

    private val ctx: Context get() = getApplication()
    /** Context in the chosen UI language (the application context follows the system language). */
    private val ui: Context get() = AppLanguage.wrap(getApplication())
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var sources by mutableStateOf<List<Source>>(emptyList()); private set
    var media by mutableStateOf<List<MediaInfo>>(emptyList()); private set
    var operation by mutableStateOf(Operation.REMUX)
    var target by mutableStateOf(DEFAULT_TARGET)
    var parameters by mutableStateOf("")
    var naming by mutableStateOf(DEFAULT_NAMING)
    var outputTree by mutableStateOf(prefs.getString("outputTree", null)); private set
    var inputTree by mutableStateOf(prefs.getString("inputTree", null)); private set
    var recursive by mutableStateOf(true)
    var selectedIndexes by mutableStateOf<List<Int>>(emptyList()); private set
    var streamSelectionTouched by mutableStateOf(false); private set
    var result by mutableStateOf<CheckResult?>(null)
    var busy by mutableStateOf<Busy?>(null); private set
    var errorMessages by mutableStateOf<List<UserMessage>>(emptyList()); private set
    var errorRaw by mutableStateOf(""); private set
    private var work: kotlinx.coroutines.Job? = null

    fun invalidate() { result = null }

    private fun setError(e: Throwable?) {
        errorMessages = (e as? LocalizedException)?.messages ?: emptyList()
        errorRaw = if (e != null && e !is LocalizedException) e.userText(ui) else ""
    }

    fun selectedForJobs(): List<Int> = if (streamSelectionTouched) selectedIndexes.ifEmpty { listOf(-1) } else emptyList()

    fun availableTargets(): List<String> {
        val indexes = selectedForJobs()
        return if (media.isNotEmpty()) Compatibility.targets.filter { t -> media.all { Compatibility.check(it, t, indexes).isEmpty() } } else Compatibility.targets
    }

    fun toggleStream(index: Int, checked: Boolean) {
        selectedIndexes = if (checked) (selectedIndexes + index).distinct().sorted() else selectedIndexes - index
        streamSelectionTouched = true
        result = null
        DebugLog.i(ctx, TAG, "Stream #$index selected=$checked")
    }

    fun addFiles(uris: List<Uri>) {
        val files = Files(ctx)
        val next = (sources + uris.distinct().map { Source(it.toString(), files.displayName(it)) }).distinctBy { it.uri }
        DebugLog.i(ctx, TAG, "Files picked: ${uris.size}, total selection: ${next.size}")
        sources = next
        analyze(next)
    }

    fun setInputFolder(uri: Uri) {
        inputTree = uri.toString(); prefs.edit().putString("inputTree", inputTree).apply()
        DebugLog.i(ctx, TAG, "Input folder: $uri (recursive=$recursive)")
        work?.cancel()
        work = viewModelScope.launch {
            busy = Busy(R.string.busy_listing, 0, 0, System.currentTimeMillis(), "")
            try {
                val next = withContext(Dispatchers.IO) { Files(ctx).children(uri, recursive) }
                DebugLog.i(ctx, TAG, "Folder contains ${next.size} media file(s)")
                sources = next
                busy = null
                analyze(next)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                DebugLog.e(ctx, TAG, "Folder not readable", e); setError(e); busy = null
            }
        }
    }

    fun setOutputFolder(uri: Uri) {
        outputTree = uri.toString(); prefs.edit().putString("outputTree", outputTree).apply(); result = null
        DebugLog.i(ctx, TAG, "Output folder: $uri")
    }

    fun clearOutputFolder() {
        outputTree = null; prefs.edit().remove("outputTree").apply(); result = null
        DebugLog.i(ctx, TAG, "Output folder reset to default")
    }

    fun clearSelection() {
        work?.cancel(); busy = null
        sources = emptyList(); media = emptyList(); selectedIndexes = emptyList(); streamSelectionTouched = false
        result = null; setError(null)
        DebugLog.i(ctx, TAG, "Selection cleared")
    }

    private fun analyze(list: List<Source>) {
        result = null; media = emptyList(); setError(null)
        if (list.isEmpty()) return
        work?.cancel()
        work = viewModelScope.launch {
            val started = System.currentTimeMillis()
            try {
                val analyzer = MediaAnalyzer(ctx)
                val all = mutableListOf<MediaInfo>()
                for ((i, source) in list.withIndex()) {
                    busy = Busy(R.string.busy_analyzing, i, list.size, started, source.name)
                    val info = try { withContext(Dispatchers.IO) { analyzer.analyze(source) } }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { throw LocalizedException(listOf(UserMessage(R.string.err_analysis_of, source.name, e.userText(ui))), e) }
                    DebugLog.i(ctx, TAG, "Analyzed ${source.name}: ${info.format}, ${TimeText.format(info.duration)}, streams: ${info.streams.joinToString { it.label() }}, chapters: ${info.chapters}")
                    all += info
                }
                media = all
                selectedIndexes = all.first().streams.map { it.index }
                streamSelectionTouched = false
                val available = Compatibility.targets.filter { t -> all.all { Compatibility.check(it, t, emptyList()).isEmpty() } }
                if (target !in available && available.isNotEmpty()) target = available.first()
                if (available.isEmpty()) errorMessages = listOf(UserMessage(R.string.err_no_common_target))
                DebugLog.i(ctx, TAG, "Analysis finished in ${System.currentTimeMillis() - started} ms; compatible targets: $available")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                DebugLog.e(ctx, TAG, "Analysis failed", e); setError(e)
            } finally { busy = null }
        }
    }

    private fun makeJobs(): List<Job> {
        val groups = if (operation == Operation.JOIN) listOf(sources) else sources.map { listOf(it) }
        return groups.map { Job(UUID.randomUUID().toString(), it, operation, target, outputTree, parameters.trim(), selectedForJobs(), naming) }
    }

    fun runCheck() {
        result = null; setError(null)
        work?.cancel()
        work = viewModelScope.launch {
            val started = System.currentTimeMillis()
            val jobs = makeJobs()
            DebugLog.i(ctx, TAG, "Check: ${jobs.size} job(s), operation=$operation, target=$target, parameters='$parameters', streams=${selectedForJobs()}, naming='$naming'")
            try {
                val planner = Planner(MediaAnalyzer(ctx))
                val plans = mutableListOf<Plan>()
                for ((i, job) in jobs.withIndex()) {
                    busy = Busy(R.string.busy_checking, i, jobs.size, started, job.sources.first().name)
                    plans += withContext(Dispatchers.IO) { planner.plan(job) }
                }
                val lines = mutableListOf(CheckLine(true, UserMessage(R.string.check_stream_copy)),
                    CheckLine(true, UserMessage(R.string.check_container_ok)), CheckLine(true, UserMessage(R.string.check_no_reencode)))
                if (jobs.any { it.outputTree == null && it.sources.first().parentTree == null }) lines += CheckLine(false, UserMessage(R.string.check_output_missing))
                val destinations = jobs.mapNotNull { it.outputTree ?: it.sources.first().parentTree }.distinct()
                val files = Files(ctx)
                if (withContext(Dispatchers.IO) { destinations.any { !files.canWrite(it) } }) lines += CheckLine(false, UserMessage(R.string.check_no_write))
                val boundaries = plans.flatMap { it.boundaries }
                result = CheckResult(lines.all { it.ok }, lines, boundaries)
                DebugLog.i(ctx, TAG, "Check result ok=${result?.ok}; boundaries: ${boundaries.joinToString { "${TimeText.format(it.wanted)}->${TimeText.format(it.actual)}" }}")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                DebugLog.w(ctx, TAG, "Check failed: ${e.userText(ui)}", e)
                val messages = (e as? LocalizedException)?.messages ?: listOf(UserMessage(R.string.text_raw, e.userText(ui)))
                result = CheckResult(false, listOf(CheckLine(false, UserMessage(R.string.check_impossible))) + messages.map { CheckLine(false, it) })
            } finally { busy = null }
        }
    }

    /** Puts the checked jobs into the queue; returns their number. */
    fun enqueue(repo: JobRepository): Int {
        val jobs = makeJobs()
        jobs.forEach(repo::add)
        DebugLog.i(ctx, TAG, "Queued ${jobs.size} job(s)")
        result = null
        return jobs.size
    }

    /** 1.5: resets every input of the edit screen to its default. The queue is kept. */
    fun reset() {
        work?.cancel(); busy = null
        sources = emptyList(); media = emptyList(); operation = Operation.REMUX; target = DEFAULT_TARGET
        parameters = ""; naming = DEFAULT_NAMING; recursive = true
        selectedIndexes = emptyList(); streamSelectionTouched = false; result = null; setError(null)
        inputTree = null; outputTree = null; prefs.edit().remove("inputTree").remove("outputTree").apply()
        DebugLog.i(ctx, TAG, "All inputs reset")
    }
}
