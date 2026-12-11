package de.streamschnitt.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import de.streamschnitt.app.core.AppLanguage
import de.streamschnitt.app.core.DebugLog
import de.streamschnitt.app.core.JobStatus
import de.streamschnitt.app.queue.JobRepository
import de.streamschnitt.app.queue.ProcessingService
import de.streamschnitt.app.ui.*

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) DebugLog.markStart(this)
        setContent { AppRoot(this) }
    }

    /** Applies a new UI language immediately; all inputs survive in the ViewModel. */
    fun changeLanguage(tag: String) {
        if (tag == AppLanguage.current(this)) return
        DebugLog.i(this, "Settings", "UI language: ${AppLanguage.current(this)} -> $tag")
        AppLanguage.set(this, tag)
        recreate()
    }
}

private fun persist(context: Context, uri: Uri, flags: Int) {
    if (flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    if (flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
}

fun sendToService(context: Context, action: String) {
    val intent = Intent(context, ProcessingService::class.java).setAction(action)
    if (action == ProcessingService.START || action == ProcessingService.RESUME) ContextCompat.startForegroundService(context, intent)
    else context.startService(intent)
}

@Composable
fun AppRoot(activity: MainActivity) {
    val context = LocalContext.current
    val language = AppLanguage.current(context)
    var picker by remember { mutableStateOf(AppLanguage.needsFirstStartPicker(context)) }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        CompositionLocalProvider(LocalLayoutDirection provides if (AppLanguage.isRtl(language)) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Surface(Modifier.fillMaxSize()) {
                if (picker) LanguagePickerScreen(language, onSelect = activity::changeLanguage, onContinue = {
                    AppLanguage.markChosen(context)
                    DebugLog.i(context, "Settings", "First start language confirmed: $language")
                    picker = false
                })
                else AppScreen(activity)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(activity: MainActivity) {
    val context = LocalContext.current
    val vm: EditViewModel = viewModel()
    val repo = remember { JobRepository.get(context) }
    val jobs by repo.jobs.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val running = jobs.any { it.status == JobStatus.RUNNING }
    val exit: (Boolean) -> Unit = { stop ->
        DebugLog.i(context, "App", "Exit (stop processing=$stop, running=$running)")
        if (stop && running) sendToService(context, ProcessingService.STOP)
        confirmExit = false
        activity.finishAndRemoveTask()
    }
    /** 1.6: ends the app at once; asks only while a file is being processed. */
    val requestExit = { if (running) confirmExit = true else exit(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val data = r.data
            val uris = mutableListOf<Uri>()
            data?.data?.let { uris += it }
            data?.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri }
            uris.distinct().forEach { persist(context, it, data?.flags ?: 0) }
            if (uris.isNotEmpty()) vm.addFiles(uris)
        }
    }
    val inputPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.data?.let { uri -> persist(context, uri, r.data?.flags ?: 0); vm.setInputFolder(uri) }
    }
    val outputPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.data?.let { uri -> persist(context, uri, r.data?.flags ?: 0); vm.setOutputFolder(uri) }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val tabs = listOf(R.string.tab_edit, R.string.tab_queue, R.string.tab_logs, R.string.tab_settings)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = {
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.testTag("menu")) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.menu_more))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.tab_settings)) }, onClick = { menu = false; tab = 3 })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_debug_log)) }, onClick = { menu = false; tab = 2 })
                            DropdownMenuItem(text = { Text(stringResource(R.string.btn_reset)) }, onClick = { menu = false; confirmReset = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.btn_exit)) }, onClick = { menu = false; requestExit() })
                        }
                    }
                })
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                    tabs.forEachIndexed { i, label -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(label)) }) }
                }
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.weight(1f).testTag("reset")) { Text(stringResource(R.string.btn_reset)) }
                    Button(onClick = { requestExit() }, modifier = Modifier.weight(1f).testTag("exit"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                        Text(stringResource(R.string.btn_exit))
                    }
                }
            }
        }
    ) { padding ->
        val m = Modifier.padding(padding)
        when (tab) {
            0 -> EditScreen(vm,
                onPickFiles = { filePicker.launch(openDocumentsIntent()) },
                onPickFolder = { inputPicker.launch(openTreeIntent()) },
                onPickOutput = { outputPicker.launch(openTreeIntent()) },
                onStart = {
                    val count = vm.enqueue(repo)
                    if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    if (count > 0) sendToService(context, ProcessingService.START)
                    tab = 1
                }, modifier = m)
            1 -> QueueScreen(repo, onService = { sendToService(context, it) }, modifier = m)
            2 -> LogsScreen(modifier = m)
            else -> SettingsScreen(onLanguage = activity::changeLanguage, onShowLogs = { tab = 2 }, modifier = m)
        }
    }

    if (confirmReset) AlertDialog(onDismissRequest = { confirmReset = false },
        title = { Text(stringResource(R.string.reset_title)) }, text = { Text(stringResource(R.string.reset_text)) },
        confirmButton = { TextButton(onClick = {
            vm.reset(); confirmReset = false; tab = 0
            Toast.makeText(context, context.getString(R.string.toast_reset), Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.testTag("confirmReset")) { Text(stringResource(R.string.btn_reset)) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_back)) } })

    if (confirmExit) AlertDialog(onDismissRequest = { confirmExit = false },
        title = { Text(stringResource(R.string.exit_title)) },
        text = { Text(stringResource(R.string.exit_running_text)) },
        confirmButton = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                TextButton(onClick = { exit(false) }) { Text(stringResource(R.string.exit_background)) }
                TextButton(onClick = { exit(true) }, modifier = Modifier.testTag("confirmExit")) { Text(stringResource(R.string.exit_stop)) }
                TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.action_back)) }
            }
        })
}
