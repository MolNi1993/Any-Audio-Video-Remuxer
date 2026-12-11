package de.streamschnitt.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.streamschnitt.app.R
import de.streamschnitt.app.core.*
import de.streamschnitt.app.queue.JobRepository

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QueueScreen(repo: JobRepository, onService: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val jobs by repo.jobs.collectAsState()
    val runStartedAt by repo.runStartedAt.collectAsState()
    val active = jobs.any { it.status == JobStatus.RUNNING }
    val now = rememberNow(active)
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = { onService("PAUSE") }) { Text(stringResource(R.string.btn_pause_after)) }
            Button(onClick = { onService("RESUME") }, enabled = jobs.any { it.status == JobStatus.WAITING }) { Text(stringResource(R.string.btn_resume)) }
            TextButton(onClick = { repo.clearFinished() }, enabled = jobs.any { it.status != JobStatus.WAITING && it.status != JobStatus.RUNNING }) {
                Text(stringResource(R.string.btn_clear_finished))
            }
        }
        QueueProgress.compute(jobs, runStartedAt, now)?.let { q ->
            Section(stringResource(R.string.queue_overall, q.done, q.total)) {
                ProgressPanel(q.fraction.toFloat(), q.elapsedMs, q.remainingMs,
                    if (q.failed > 0) stringResource(R.string.queue_failed, q.failed) else null)
            }
        }
        if (jobs.isEmpty()) Text(stringResource(R.string.queue_empty))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(jobs, key = { it.id }) { job ->
                val position = jobs.indexOf(job) + 1
                Section(stringResource(R.string.job_header, position, jobs.size, job.sources.firstOrNull()?.name ?: "-", stringResource(operationLabel(job.operation)))) {
                    Text(stringResource(statusLabel(job.status)) + if (job.status == JobStatus.RUNNING) " · " + stringResource(phaseLabel(job.phase)) else "")
                    when (job.status) {
                        JobStatus.RUNNING -> {
                            val elapsed = if (job.startedAt > 0) now - job.startedAt else job.elapsedMs
                            val fraction = if (job.phase == "check") null else job.progress / 100f
                            val remaining = if (job.remainingMs >= 0) (job.remainingMs - (elapsed - job.elapsedMs)).coerceAtLeast(0) else -1L
                            ProgressPanel(fraction, elapsed, remaining,
                                if (job.total > 0) stringResource(R.string.media_position, TimeText.format(job.processed), TimeText.format(job.total)) else null)
                        }
                        JobStatus.SUCCESS -> ProgressPanel(1f, job.elapsedMs, 0L)
                        else -> {}
                    }
                    val detail = jobDetail(context, job)
                    if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall,
                        color = if (job.status == JobStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (job.status == JobStatus.RUNNING) TextButton(onClick = { onService("CANCEL") }) { Text(stringResource(R.string.action_cancel)) }
                        if (job.status == JobStatus.WAITING) TextButton(onClick = {
                            repo.update(job.id) { it.copy(status = JobStatus.CANCELLED, detail = "", detailKey = "detail_removed_before_start", detailArgs = emptyList()) }
                        }) { Text(stringResource(R.string.action_cancel)) }
                        if (job.status in setOf(JobStatus.FAILED, JobStatus.CANCELLED, JobStatus.SUCCESS)) TextButton(onClick = {
                            repo.update(job.id) { it.copy(status = JobStatus.WAITING, progress = 0, detail = "", detailKey = "detail_requeued", detailArgs = emptyList(),
                                remainingMs = -1, elapsedMs = 0, startedAt = 0, finishedAt = 0) }
                            onService("RESUME")
                        }) { Text(stringResource(R.string.action_retry)) }
                        if (job.status != JobStatus.RUNNING) TextButton(onClick = { repo.remove(job.id) }) { Text(stringResource(R.string.action_remove)) }
                    }
                }
            }
        }
    }
}
