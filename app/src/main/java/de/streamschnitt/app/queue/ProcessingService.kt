package de.streamschnitt.app.queue

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import de.streamschnitt.app.BuildConfig
import de.streamschnitt.app.MainActivity
import de.streamschnitt.app.R
import de.streamschnitt.app.core.AppLanguage
import de.streamschnitt.app.core.DebugLog
import de.streamschnitt.app.core.JobStatus
import de.streamschnitt.app.core.LocalizedException
import de.streamschnitt.app.core.MediaAnalyzer
import de.streamschnitt.app.core.Planner
import de.streamschnitt.app.core.ProgressMath
import de.streamschnitt.app.core.TimeText
import de.streamschnitt.app.core.userText
import de.streamschnitt.app.engine.MediaEngine
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Foreground service of type mediaProcessing. Keeps working while the app is in the background,
 * holds a partial wake lock while a queue runs and handles Android's time limit (onTimeout).
 */
class ProcessingService : Service() {
    companion object {
        const val START = "START"; const val RESUME = "RESUME"; const val PAUSE = "PAUSE"
        const val CANCEL = "CANCEL"; const val STOP = "STOP"
        private const val NOTIFICATION_ID = 19
        private const val TIMEOUT_NOTIFICATION_ID = 20
        /** Android 15+: mediaProcessing may run about 6 h per 24 h in the background. */
        private const val WAKE_LOCK_MS = 6L * 60 * 60 * 1000 + 10 * 60 * 1000
    }

    private lateinit var repo: JobRepository
    private lateinit var manager: NotificationManager
    @Volatile private var busy = false
    @Volatile private var pauseAfterJob = false
    @Volatile private var activeEngine: MediaEngine? = null
    @Volatile private var activeId: String? = null
    @Volatile private var timedOut = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate() {
        super.onCreate()
        repo = JobRepository.get(this)
        manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel("processing", getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DebugLog.i(this, "Service", "Command ${intent?.action}, busy=$busy")
        when (intent?.action) {
            CANCEL -> { activeEngine?.cancel(); activeId?.let { id -> repo.update(id) { it.copy(detailKey = "detail_cancel_requested", detailArgs = emptyList()) } }; if (!busy) stopSelf() }
            PAUSE -> { pauseAfterJob = true; if (!busy) stopSelf() }
            STOP -> { pauseAfterJob = true; activeEngine?.cancel(); if (!busy) stopSelf() }
            else -> { pauseAfterJob = false; startQueue() }
        }
        return START_NOT_STICKY
    }

    private fun notification(title: String, text: String, progress: Int, ongoing: Boolean = true): Notification {
        val intent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, "processing")
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(intent).setOngoing(ongoing).setOnlyAlertOnce(true)
        if (ongoing) {
            val cancel = PendingIntent.getService(this, 1, Intent(this, ProcessingService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), getString(R.string.action_cancel), cancel).build())
                .setProgress(100, progress.coerceAtLeast(0), progress < 0)
        } else builder.setAutoCancel(true)
        return builder.build()
    }

    private fun startForegroundSafe() {
        val n = notification(getString(R.string.app_name), getString(R.string.notif_queue_starting), -1)
        if (Build.VERSION.SDK_INT >= 35) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        else startForeground(NOTIFICATION_ID, n)
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${BuildConfig.APPLICATION_ID}:queue").apply {
                setReferenceCounted(false); acquire(WAKE_LOCK_MS)
            }
        }.onFailure { DebugLog.w(this, "Service", "Wake lock not available", it) }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    private fun startQueue() {
        if (busy) return
        busy = true
        timedOut = false
        try { startForegroundSafe() } catch (e: Exception) {
            busy = false
            DebugLog.e(this, "Service", "Foreground service could not start", e)
            repo.next()?.let { job -> repo.update(job.id) { it.copy(status = JobStatus.FAILED, detailKey = "detail_fgs_failed", detailArgs = listOf(e.message ?: e.javaClass.simpleName), finishedAt = System.currentTimeMillis()) } }
            stopSelf(); return
        }
        manager.cancel(TIMEOUT_NOTIFICATION_ID)
        repo.startRun()
        acquireWakeLock()
        thread(name = "av-remuxer-queue") {
            try {
                while (!pauseAfterJob) {
                    val job = repo.next() ?: break
                    runJob(job.id)
                }
            } finally {
                busy = false
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                DebugLog.i(this, "Service", "Queue stopped (pause=$pauseAfterJob, timeout=$timedOut)")
            }
        }
    }

    private fun runJob(id: String) {
        val job = repo.jobs.value.firstOrNull { it.id == id } ?: return
        activeId = id
        val engine = MediaEngine(this)
        activeEngine = engine
        val sink = DebugLog.openSink(this)
        fun log(line: String) { sink?.invoke("[${id.take(8)}] $line") }
        val started = System.currentTimeMillis()
        var lastUpdate = 0L
        val index = repo.jobs.value.indexOfFirst { it.id == id } + 1
        val count = repo.jobs.value.size
        val name = job.sources.firstOrNull()?.name ?: "-"
        try {
            log("Operation: ${job.operation}; target: ${job.target}; parameters: ${job.parameters}; streams: ${job.selectedStreams}; naming: ${job.naming}")
            log("Inputs: ${job.sources.joinToString { it.name + " [" + it.uri + "]" }}")
            log("Output folder: ${job.outputTree ?: job.sources.first().parentTree}")
            repo.update(id) { it.copy(status = JobStatus.RUNNING, progress = 0, detail = "", detailKey = "", detailArgs = emptyList(), phase = "check",
                startedAt = started, elapsedMs = 0, remainingMs = -1, finishedAt = 0, processed = 0.0, total = 0.0) }
            manager.notify(NOTIFICATION_ID, notification(getString(R.string.notif_title, index, count, name), getString(R.string.phase_check), -1))
            val plan = Planner(MediaAnalyzer(this)).plan(job)
            plan.media.forEach { media ->
                log("Source: ${media.source.name}; container: ${media.format}; duration: ${TimeText.format(media.duration)}; chapters: ${media.chapters}; start: ${media.startTime}")
                media.streams.forEach { log("Stream: ${it.label()}; ${it.joinSignature()}") }
            }
            plan.boundaries.forEach { log("Cut: wanted ${TimeText.format(it.wanted)}, actual ${TimeText.format(it.actual)}, deviation ${"%.3f".format(Locale.ROOT, it.actual - it.wanted)} s, type ${it.kind}") }
            plan.notes.forEach { log("Note: $it") }
            engine.execute(job, plan, { fraction, processed, total, phase ->
                val now = System.currentTimeMillis()
                if (now - lastUpdate >= 500) {
                    lastUpdate = now
                    val elapsed = now - started
                    val remaining = ProgressMath.remainingMs(elapsed, fraction)
                    val pct = (fraction * 100).toInt().coerceIn(0, 99)
                    repo.update(id) { it.copy(progress = pct, processed = processed, total = total, phase = phase, elapsedMs = elapsed, remainingMs = remaining) }
                    val text = getString(R.string.notif_progress, pct, TimeText.clock(elapsed),
                        if (remaining >= 0) TimeText.clock(remaining) else getString(R.string.remaining_unknown))
                    manager.notify(NOTIFICATION_ID, notification(getString(R.string.notif_title, index, count, name), text, pct))
                }
            }, { log(it) })
            val end = System.currentTimeMillis()
            repo.update(id) { it.copy(status = JobStatus.SUCCESS, progress = 100, detail = "", detailKey = "detail_success", detailArgs = emptyList(),
                elapsedMs = end - started, remainingMs = 0, finishedAt = end, processed = it.total) }
            log("Status: success")
        } catch (e: Throwable) {
            val end = System.currentTimeMillis()
            when {
                timedOut -> {
                    repo.update(id) { it.copy(status = JobStatus.WAITING, progress = 0, detail = "", detailKey = "detail_timeout", detailArgs = emptyList(), elapsedMs = end - started, remainingMs = -1) }
                    log("Status: Android time limit reached, job queued again")
                }
                engine.cancelled || e is InterruptedException -> {
                    repo.update(id) { it.copy(status = JobStatus.CANCELLED, detail = "", detailKey = "detail_cancelled", detailArgs = emptyList(), elapsedMs = end - started, remainingMs = -1, finishedAt = end) }
                    log("Status: cancelled")
                }
                else -> {
                    val single = (e as? LocalizedException)?.messages?.singleOrNull()
                    repo.update(id) {
                        if (single != null) it.copy(status = JobStatus.FAILED, detail = "", detailKey = resources.getResourceEntryName(single.res),
                            detailArgs = single.args.map { a -> a.toString() }, elapsedMs = end - started, remainingMs = -1, finishedAt = end)
                        else it.copy(status = JobStatus.FAILED, detail = e.userText(this).take(1500), detailKey = "", detailArgs = emptyList(),
                            elapsedMs = end - started, remainingMs = -1, finishedAt = end)
                    }
                    log("Status: failed – ${e.userText(this)}")
                    DebugLog.e(this, "Service", "Job ${id.take(8)} failed", e)
                }
            }
        } finally {
            log("Job duration: ${"%.3f".format(Locale.ROOT, (System.currentTimeMillis() - started) / 1000.0)} s")
            activeEngine = null; activeId = null
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        DebugLog.w(this, "Service", "onTimeout: Android time limit for mediaProcessing reached")
        timedOut = true
        pauseAfterJob = true
        activeEngine?.cancel()
        manager.notify(TIMEOUT_NOTIFICATION_ID, notification(getString(R.string.app_name), getString(R.string.notif_timeout), 0, ongoing = false))
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }
}
