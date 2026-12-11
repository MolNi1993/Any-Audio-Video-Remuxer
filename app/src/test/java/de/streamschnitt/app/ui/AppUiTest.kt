package de.streamschnitt.app.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import de.streamschnitt.app.BuildConfig
import de.streamschnitt.app.MainActivity
import de.streamschnitt.app.R
import de.streamschnitt.app.core.*
import de.streamschnitt.app.queue.JobRepository
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private val out = File("build/screens").apply { mkdirs() }

    @Before fun clean() {
        listOf("ui", "settings", "debuglog", "queue").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun launch(lang: String?, chosen: Boolean = true): ActivityScenario<MainActivity> {
        val p = app.getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
        if (lang != null) p.putString("language", lang)
        if (chosen) p.putBoolean("languageChosen", true)
        p.commit()
        return ActivityScenario.launch(MainActivity::class.java).also { compose.waitForIdle() }
    }

    private fun text(lang: String, id: Int, vararg args: Any): String {
        val c = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
        return app.createConfigurationContext(c).getString(id, *args)
    }

    private fun shot(scenario: ActivityScenario<MainActivity>, name: String) {
        compose.waitForIdle()
        scenario.onActivity { a ->
            val v = a.window.decorView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            File(out, "${BuildConfig.FLAVOR}-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun firstStartUsesEditionDefaults() {
        val s = launch(null, chosen = false)
        if (BuildConfig.FIRST_START_LANGUAGE_PICKER) {
            // GitHub edition: English + language picker on the first start
            compose.onNodeWithText(text("en", R.string.picker_title)).assertExists()
            shot(s, "first-start-picker")
            compose.onNodeWithTag("continue").performClick()
            compose.onNodeWithText(text("en", R.string.tab_edit)).assertExists()
            assertTrue(app.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("languageChosen", false))
            assertEquals("AV Remuxer", app.getString(R.string.app_name))
        } else {
            // Private edition: German, no picker
            compose.onNodeWithText(text("de", R.string.picker_title)).assertDoesNotExist()
            compose.onNodeWithText(text("de", R.string.tab_edit)).assertExists()
            assertTrue(app.getString(R.string.app_name).startsWith("AV Remuxer"))
        }
        assertEquals(BuildConfig.DEFAULT_LANGUAGE, AppLanguage.current(app))
        s.close()
    }

    @Test fun resetButtonRestoresAllInputs() {
        val s = launch("de")
        lateinit var vm: EditViewModel
        s.onActivity { vm = ViewModelProvider(it)[EditViewModel::class.java] }
        compose.runOnIdle {
            vm.operation = Operation.TRIM; vm.parameters = "00:01:00-00:02:00"; vm.naming = "x_{index}"; vm.target = "mp4"; vm.recursive = false
        }
        compose.onNodeWithTag("reset").performClick()
        compose.onNodeWithTag("confirmReset").performClick()
        compose.runOnIdle {
            assertEquals(Operation.REMUX, vm.operation); assertEquals("", vm.parameters)
            assertEquals(EditViewModel.DEFAULT_NAMING, vm.naming); assertEquals(EditViewModel.DEFAULT_TARGET, vm.target)
            assertTrue(vm.recursive); assertTrue(vm.sources.isEmpty()); assertNull(vm.outputTree)
        }
        s.close()
    }

    @Test fun exitButtonClosesTheApp() {
        val s = launch("de")
        var activity: MainActivity? = null
        s.onActivity { activity = it }
        compose.onNodeWithTag("exit").performClick()
        compose.waitForIdle()
        assertTrue(s.state == Lifecycle.State.DESTROYED || activity!!.isFinishing)
    }

    @Test fun languageListIsCollapsedByDefault() {
        val s = launch("de")
        compose.onNodeWithText(text("de", R.string.tab_settings)).performClick()
        compose.onNodeWithText("Español").assertDoesNotExist()
        compose.onNodeWithTag("languageHeader").performClick()
        compose.onNodeWithText("Español").assertExists()
        compose.onNodeWithText("اردو").assertExists()
        s.close()
    }

    @Test fun languageChangeKeepsInputs() {
        val s = launch("de")
        var vm: EditViewModel? = null
        s.onActivity { vm = ViewModelProvider(it)[EditViewModel::class.java]; vm!!.parameters = "00:00:10" }
        s.onActivity { it.changeLanguage("fr") }
        compose.waitForIdle()
        compose.onNodeWithText(text("fr", R.string.tab_edit)).assertExists()
        s.onActivity { assertEquals("00:00:10", ViewModelProvider(it)[EditViewModel::class.java].parameters) }
        s.close()
    }

    @Test fun screenshotsInAllLanguages() {
        for (lang in AppLanguage.all) {
            val s = launch(lang.tag)
            compose.onNodeWithText(text(lang.tag, R.string.tab_edit)).assertExists()
            s.onActivity { assertEquals(if (lang.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR, it.window.decorView.layoutDirection) }
            shot(s, "main-${lang.tag}")
            compose.onNodeWithText(text(lang.tag, R.string.tab_settings)).performClick()
            compose.onNodeWithTag("languageHeader").performClick()
            shot(s, "settings-${lang.tag}")
            s.close()
        }
    }

    @Test fun progressPanelShowsPercentElapsedAndRemaining() {
        val repo = JobRepository.get(app)
        val now = System.currentTimeMillis()
        repo.clearFinished()
        repo.startRun(now - 65_000)
        repo.add(Job("ui-test-running", listOf(Source("content://t/a", "sample_video.mkv")), Operation.TRIM, "mp4", null, "00:01:00-00:11:00", emptyList(), "{name}_{suffix}",
            status = JobStatus.RUNNING, progress = 45, processed = 270.0, total = 600.0, startedAt = now - 60_000, elapsedMs = 60_000, remainingMs = 73_000, phase = "copy"))
        repo.add(Job("ui-test-waiting", listOf(Source("content://t/b", "sample_talk.mp4")), Operation.REMUX, "mkv", null, "", emptyList(), "{name}_{suffix}"))
        for (lang in AppLanguage.all.map { it.tag }) {
            val s = launch(lang)
            compose.onNodeWithText(text(lang, R.string.tab_queue)).performClick()
            compose.onAllNodesWithText(text(lang, R.string.progress_percent, 45)).onFirst().assertExists()
            compose.onAllNodesWithText(text(lang, R.string.progress_elapsed, "").trim(), substring = true).onFirst().assertExists()
            compose.onAllNodesWithText(text(lang, R.string.progress_remaining, "").trim(), substring = true).onFirst().assertExists()
            shot(s, "queue-$lang")
            s.close()
        }
        repo.update("ui-test-running") { it.copy(status = JobStatus.CANCELLED) }
        repo.clearFinished(); repo.remove("ui-test-waiting")
    }

    @Test fun debugLogWritesTxtOnlyWhileActive() {
        DebugLog.deleteAll(app)
        DebugLog.setWindowMinutes(app, 1)
        DebugLog.markStart(app)
        DebugLog.i(app, "Test", "hello log")
        val file = DebugLog.files(app).single()
        assertTrue(file.name.endsWith(".txt"))
        val content = file.readText()
        assertTrue(content.contains("hello log"))
        assertTrue(content.contains("App version: ${BuildConfig.VERSION_NAME}"))
        DebugLog.deleteAll(app)
        DebugLog.setWindowMinutes(app, 0)
        DebugLog.markStart(app)
        DebugLog.i(app, "Test", "should not be written")
        if (DebugLog.reason(app) == LogReason.NONE) assertTrue(DebugLog.files(app).isEmpty())
        DebugLog.setManual(app, true)
        DebugLog.i(app, "Test", "manual")
        assertTrue(DebugLog.files(app).single().readText().contains("manual"))
        DebugLog.setManual(app, false)
    }
}
