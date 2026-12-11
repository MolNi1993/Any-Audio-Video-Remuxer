package de.streamschnitt.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import de.streamschnitt.app.R
import de.streamschnitt.app.core.AppLanguage
import de.streamschnitt.app.core.DebugLog
import de.streamschnitt.app.core.LogReason
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun logStatusText(context: Context, now: Long): String {
    val reason = DebugLog.reason(context, now)
    if (reason == LogReason.NONE) return stringResource(R.string.log_status_inactive)
    val reasonText = stringResource(when (reason) {
        LogReason.FIRST_DAY -> R.string.reason_first_day
        LogReason.MANUAL -> R.string.reason_manual
        LogReason.PERMANENT -> R.string.reason_permanent
        else -> R.string.reason_start_window
    })
    val until = DebugLog.activeUntil(context, now)
    return if (until == null) stringResource(R.string.log_status_active_open, reasonText)
    else stringResource(R.string.log_status_active, reasonText, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.forLanguageTag(AppLanguage.current(context))).format(Date(until)))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var opened by remember { mutableStateOf<File?>(null) }
    var openedText by remember { mutableStateOf("") }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var exportFile by remember { mutableStateOf<File?>(null) }
    val now = rememberNow(true)
    val logs = remember(refresh, now / 5000) { DebugLog.files(context) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val file = exportFile ?: return@rememberLauncherForActivityResult
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            Toast.makeText(context, context.getString(R.string.toast_log_exported), Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, context.getString(R.string.err_export, it.message ?: ""), Toast.LENGTH_LONG).show() }
    }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.logs_title), style = MaterialTheme.typography.titleLarge)
        Text(logStatusText(context, now))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val manual = remember(refresh) { DebugLog.manual(context) }
            if (manual) OutlinedButton(onClick = { DebugLog.setManual(context, false); refresh++ }) { Text(stringResource(R.string.btn_log_deactivate)) }
            else Button(onClick = { DebugLog.setManual(context, true); refresh++ }) { Text(stringResource(R.string.btn_log_activate)) }
            if (logs.isNotEmpty()) TextButton(onClick = { confirmDeleteAll = true }) { Text(stringResource(R.string.btn_delete_all)) }
        }
        if (logs.isEmpty()) Text(stringResource(R.string.logs_empty))
        LazyColumn {
            items(logs, key = { it.name }) { file ->
                ListItem(headlineContent = { Text(file.name) },
                    supportingContent = { Text(Formatter.formatShortFileSize(context, file.length())) },
                    modifier = Modifier.clickable { opened = file; openedText = runCatching { file.readText() }.getOrDefault("") })
                HorizontalDivider()
            }
        }
    }

    opened?.let { file ->
        AlertDialog(onDismissRequest = { opened = null }, title = { Text(file.name, style = MaterialTheme.typography.titleSmall) }, text = {
            Box(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                SelectionContainer { Text(openedText.takeLast(200_000), fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
            }
        }, confirmButton = { TextButton(onClick = { opened = null }) { Text(stringResource(R.string.action_close)) } }, dismissButton = {
            FlowRow {
                TextButton(onClick = {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(file.name, openedText))
                    Toast.makeText(context, context.getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.action_copy)) }
                TextButton(onClick = { exportFile = file; exporter.launch(file.name) }) { Text(stringResource(R.string.action_export)) }
                TextButton(onClick = {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), context.getString(R.string.share_log)))
                }) { Text(stringResource(R.string.action_share)) }
                TextButton(onClick = { file.delete(); opened = null; refresh++ }) { Text(stringResource(R.string.action_delete)) }
            }
        })
    }

    if (confirmDeleteAll) AlertDialog(onDismissRequest = { confirmDeleteAll = false },
        title = { Text(stringResource(R.string.confirm_delete_all)) },
        confirmButton = { TextButton(onClick = { DebugLog.deleteAll(context); confirmDeleteAll = false; refresh++ }) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.action_back)) } })
}
