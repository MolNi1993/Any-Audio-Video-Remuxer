package de.streamschnitt.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.streamschnitt.app.BuildConfig
import de.streamschnitt.app.R
import de.streamschnitt.app.core.AppLanguage
import de.streamschnitt.app.core.DebugLog
import de.streamschnitt.app.core.DebugPolicy

/** Language list: collapsed by default (1.3). */
@Composable
fun LanguageList(current: String, expandedInitially: Boolean, onSelect: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(expandedInitially) }
    Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp).testTag("languageHeader"),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.settings_language_current, AppLanguage.language(current).nativeName), Modifier.weight(1f))
        Text(if (expanded) "▲" else "▼")
    }
    if (expanded) AppLanguage.all.forEach { lang ->
        Row(Modifier.fillMaxWidth().selectable(selected = lang.tag == current, role = Role.RadioButton) { onSelect(lang.tag) }
            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = lang.tag == current, onClick = null)
            Spacer(Modifier.width(8.dp))
            Text(lang.nativeName)
        }
    }
}

@Composable
fun SettingsScreen(onLanguage: (String) -> Unit, onShowLogs: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val now = rememberNow(true)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(stringResource(R.string.settings_language)) {
            LanguageList(AppLanguage.current(context), expandedInitially = false, onSelect = onLanguage)
        }
        Section(stringResource(R.string.settings_debug)) {
            key(refresh) {
                Text(logStatusText(context, now))
                Text(stringResource(R.string.settings_debug_rules), style = MaterialTheme.typography.bodySmall)
                var manual by remember { mutableStateOf(DebugLog.manual(context)) }
                var permanent by remember { mutableStateOf(DebugLog.permanent(context)) }
                var minutes by remember { mutableStateOf(DebugLog.windowMinutes(context).toString()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_debug_manual), Modifier.weight(1f))
                    Switch(manual, { manual = it; DebugLog.setManual(context, it); refresh++ })
                }
                OutlinedTextField(minutes, { text ->
                    minutes = text.filter { it.isDigit() }.take(6)
                    minutes.toIntOrNull()?.let { DebugLog.setWindowMinutes(context, it) }
                }, label = { Text(stringResource(R.string.settings_debug_minutes)) },
                    supportingText = { Text(stringResource(R.string.settings_debug_minutes_hint, DebugPolicy.DEFAULT_WINDOW_MINUTES)) },
                    enabled = !permanent, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_debug_permanent), Modifier.weight(1f))
                    Switch(permanent, { permanent = it; DebugLog.setPermanent(context, it); refresh++ })
                }
                OutlinedButton(onClick = onShowLogs) { Text(stringResource(R.string.settings_show_logs)) }
            }
        }
        Section(stringResource(R.string.settings_about)) {
            Text(stringResource(R.string.app_name))
            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString()))
            Text(stringResource(R.string.about_offline), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** GitHub edition: shown once on the first start after installation (English preselected). */
@Composable
fun LanguagePickerScreen(current: String, onSelect: (String) -> Unit, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.picker_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.picker_subtitle), style = MaterialTheme.typography.bodyMedium)
        AppLanguage.all.forEach { lang ->
            Row(Modifier.fillMaxWidth().selectable(selected = lang.tag == current, role = Role.RadioButton) { onSelect(lang.tag) }
                .padding(vertical = 4.dp).testTag("lang_${lang.tag}"), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = lang.tag == current, onClick = null)
                Spacer(Modifier.width(10.dp))
                Text(lang.nativeName, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().testTag("continue")) { Text(stringResource(R.string.btn_continue)) }
    }
}
