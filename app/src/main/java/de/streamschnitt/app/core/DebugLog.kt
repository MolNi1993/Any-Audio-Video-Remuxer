package de.streamschnitt.app.core

import android.content.Context
import android.os.Build
import de.streamschnitt.app.BuildConfig
import de.streamschnitt.app.R
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogReason { FIRST_DAY, MANUAL, PERMANENT, START_WINDOW, NONE }

/**
 * Rules of the debug log (pure, unit-tested):
 * - first 24 hours after the first installation: active;
 * - afterwards: active for [windowMinutes] after every app start (default 1 minute, 0 = never);
 * - "permanent" keeps it on; "manual" switches it on immediately until it is switched off.
 */
object DebugPolicy {
    const val FIRST_DAY_MS = 24L * 60 * 60 * 1000
    const val DEFAULT_WINDOW_MINUTES = 1
    const val MAX_WINDOW_MINUTES = 100_000

    fun reason(now: Long, installTime: Long, startMark: Long, manual: Boolean, permanent: Boolean, windowMinutes: Int): LogReason = when {
        manual -> LogReason.MANUAL
        permanent -> LogReason.PERMANENT
        installTime > 0 && now >= installTime && now < installTime + FIRST_DAY_MS -> LogReason.FIRST_DAY
        startMark > 0 && windowMinutes > 0 && now >= startMark && now < startMark + windowMinutes * 60_000L -> LogReason.START_WINDOW
        else -> LogReason.NONE
    }

    /** End of the current active period; null = until switched off; 0 = not active. */
    fun activeUntil(now: Long, installTime: Long, startMark: Long, manual: Boolean, permanent: Boolean, windowMinutes: Int): Long? {
        val window = if (startMark > 0 && windowMinutes > 0) startMark + windowMinutes * 60_000L else 0L
        return when (reason(now, installTime, startMark, manual, permanent, windowMinutes)) {
            LogReason.MANUAL, LogReason.PERMANENT -> null
            LogReason.FIRST_DAY -> maxOf(installTime + FIRST_DAY_MS, window)
            LogReason.START_WINDOW -> window
            LogReason.NONE -> 0L
        }
    }
}

/** Writes one .txt debug log per app start into the private app storage (files/logs). */
object DebugLog {
    private const val PREFS = "debuglog"
    private const val MAX_FILES = 40
    @Volatile private var startMark = 0L
    @Volatile private var sessionFile: File? = null
    private val lock = Any()

    fun dir(context: Context) = File(context.filesDir, "logs").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile private var cachedInstallTime = 0L
    fun installTime(context: Context): Long {
        if (cachedInstallTime == 0L) cachedInstallTime = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        }.getOrDefault(0L)
        return cachedInstallTime
    }

    fun manual(context: Context) = prefs(context).getBoolean("manual", false)
    fun permanent(context: Context) = prefs(context).getBoolean("permanent", false)
    fun windowMinutes(context: Context) = prefs(context).getInt("windowMinutes", DebugPolicy.DEFAULT_WINDOW_MINUTES)

    fun setManual(context: Context, on: Boolean) {
        if (!on) i(context, "Settings", "Debug log: manual activation switched off")
        prefs(context).edit().putBoolean("manual", on).apply()
        if (on) i(context, "Settings", "Debug log: manual activation switched on")
    }
    fun setPermanent(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("permanent", on).apply()
        i(context, "Settings", "Debug log: permanent = $on")
    }
    fun setWindowMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt("windowMinutes", minutes.coerceIn(0, DebugPolicy.MAX_WINDOW_MINUTES)).apply()
        i(context, "Settings", "Debug log: minutes after each start = $minutes")
    }

    fun reason(context: Context, now: Long = System.currentTimeMillis()) =
        DebugPolicy.reason(now, installTime(context), startMark, manual(context), permanent(context), windowMinutes(context))

    fun activeUntil(context: Context, now: Long = System.currentTimeMillis()) =
        DebugPolicy.activeUntil(now, installTime(context), startMark, manual(context), permanent(context), windowMinutes(context))

    fun isActive(context: Context) = reason(context) != LogReason.NONE

    /** Called for every new start of the app (cold start of the main screen). */
    fun markStart(context: Context) {
        synchronized(lock) { startMark = System.currentTimeMillis(); sessionFile = null }
        prune(context)
        i(context, "App", "Start of the app")
    }

    fun i(context: Context, tag: String, message: String) = write(context, "I", tag, message, null)
    fun w(context: Context, tag: String, message: String, error: Throwable? = null) = write(context, "W", tag, message, error)
    fun e(context: Context, tag: String, message: String, error: Throwable? = null) = write(context, "E", tag, message, error)

    /**
     * A writer for a whole processing job. If the log is active when the job starts, the complete
     * job (including all FFmpeg output) is written, even if the active period ends meanwhile.
     */
    fun openSink(context: Context): ((String) -> Unit)? {
        if (!isActive(context)) return null
        val file = synchronized(lock) { currentFile(context) }
        return { line -> synchronized(lock) { runCatching { file.appendText("${stamp()} I Job: $line\n") } } }
    }

    private fun stamp() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())

    private fun write(context: Context, level: String, tag: String, message: String, error: Throwable?) {
        if (!isActive(context)) return
        val trace = error?.let { e -> StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString() } ?: ""
        synchronized(lock) {
            runCatching { currentFile(context).appendText("${stamp()} $level $tag: $message\n" + if (trace.isNotEmpty()) trace else "") }
        }
    }

    private fun currentFile(context: Context): File {
        sessionFile?.let { if (it.exists()) return it }
        val name = "debug_" + SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date(if (startMark > 0) startMark else System.currentTimeMillis())) + ".txt"
        val file = File(dir(context), name)
        if (!file.exists()) file.writeText(header(context))
        sessionFile = file
        return file
    }

    private fun header(context: Context): String {
        val now = System.currentTimeMillis()
        val until = activeUntil(context, now)
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT)
        return buildString {
            appendLine("${context.getString(R.string.app_name)} – debug log")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), edition: ${BuildConfig.FLAVOR}, package: ${context.packageName}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), device: ${Build.MANUFACTURER} ${Build.MODEL}, ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("UI language: ${AppLanguage.current(context)}, system locale: ${Locale.getDefault().toLanguageTag()}")
            appendLine("Logging reason: ${reason(context, now)}, active until: ${when (until) { null -> "switched off manually"; 0L -> "-"; else -> format.format(Date(until)) }}")
            appendLine("First installation: ${format.format(Date(installTime(context)))}, app start: ${if (startMark > 0) format.format(Date(startMark)) else "-"}")
            appendLine("Settings: manual=${manual(context)}, permanent=${permanent(context)}, minutes after start=${windowMinutes(context)}")
            appendLine("----")
        }
    }

    fun files(context: Context): List<File> = dir(context).listFiles()?.filter { it.isFile && it.name.endsWith(".txt") }
        ?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun deleteAll(context: Context) {
        synchronized(lock) { files(context).forEach { it.delete() }; sessionFile = null }
    }

    private fun prune(context: Context) {
        runCatching { files(context).drop(MAX_FILES).forEach { it.delete() } }
    }
}
