package de.streamschnitt.app.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.streamschnitt.app.R
import de.streamschnitt.app.core.Job
import de.streamschnitt.app.core.JobStatus
import de.streamschnitt.app.core.Operation
import de.streamschnitt.app.core.TimeText
import kotlinx.coroutines.delay

@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/** Current time, refreshed twice per second while [active]. */
@Composable
fun rememberNow(active: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        now = System.currentTimeMillis()
        while (active) { delay(500); now = System.currentTimeMillis() }
    }
    return now
}

/**
 * 1.1: progress bar with percentage, elapsed time and probable remaining time.
 * [fraction] null = not yet measurable (indeterminate bar).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressPanel(fraction: Float?, elapsedMs: Long, remainingMs: Long, line: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.progress_percent, ((fraction ?: 0f) * 100).toInt().coerceIn(0, 100)), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.progress_elapsed, TimeText.clock(elapsedMs)))
            Text(stringResource(R.string.progress_remaining, if (remainingMs >= 0) TimeText.clock(remainingMs) else stringResource(R.string.remaining_unknown)))
        }
        if (!line.isNullOrBlank()) Text(line, style = MaterialTheme.typography.bodySmall)
    }
}

fun operationLabel(op: Operation) = when (op) {
    Operation.REMUX -> R.string.op_remux
    Operation.TRIM -> R.string.op_trim
    Operation.CUT -> R.string.op_cut
    Operation.SPLIT -> R.string.op_split
    Operation.INTERVAL -> R.string.op_interval
    Operation.JOIN -> R.string.op_join
}

fun statusLabel(status: JobStatus) = when (status) {
    JobStatus.WAITING -> R.string.status_waiting
    JobStatus.RUNNING -> R.string.status_running
    JobStatus.SUCCESS -> R.string.status_success
    JobStatus.FAILED -> R.string.status_failed
    JobStatus.CANCELLED -> R.string.status_cancelled
}

fun phaseLabel(phase: String) = when (phase) {
    "check" -> R.string.phase_check
    "concat" -> R.string.phase_concat
    else -> R.string.phase_copy
}

/** Localized detail text of a job (stored as resource name + arguments). */
@SuppressLint("DiscouragedApi")
fun jobDetail(context: Context, job: Job): String {
    if (job.detailKey.isNotEmpty()) {
        val id = context.resources.getIdentifier(job.detailKey, "string", context.packageName)
        if (id != 0) return runCatching { context.getString(id, *job.detailArgs.toTypedArray()) }.getOrDefault(job.detail)
    }
    return job.detail
}
