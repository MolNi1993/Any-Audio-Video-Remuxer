package de.streamschnitt.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.streamschnitt.app.R
import de.streamschnitt.app.core.*
import java.util.Locale

@Composable
fun EditScreen(
    vm: EditViewModel,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onPickOutput: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Times and naming patterns are technical input: always left-to-right, also in Arabic and Urdu.
    val ltr = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(stringResource(R.string.sec_input)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPickFiles, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.btn_pick_files)) }
                OutlinedButton(onClick = onPickFolder, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.btn_pick_folder)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(vm.recursive, { vm.recursive = it })
                Text(stringResource(R.string.cb_recursive))
            }
            Text(stringResource(R.string.files_selected, vm.sources.size) + if (vm.inputTree != null) " · " + stringResource(R.string.input_folder_saved) else "")
            vm.sources.take(12).forEach { Text("• ${it.name}", style = MaterialTheme.typography.bodySmall) }
            if (vm.sources.size > 12) Text(stringResource(R.string.more_files, vm.sources.size - 12), style = MaterialTheme.typography.bodySmall)
            if (vm.sources.isNotEmpty()) TextButton(onClick = vm::clearSelection) { Text(stringResource(R.string.btn_clear_selection)) }
        }
        Section(stringResource(R.string.sec_operation)) {
            OperationChooser(vm.operation) { vm.operation = it; vm.invalidate() }
            val hint = when (vm.operation) {
                Operation.TRIM -> R.string.hint_trim
                Operation.CUT -> R.string.hint_cut
                Operation.SPLIT -> R.string.hint_split
                Operation.INTERVAL -> R.string.hint_interval
                else -> R.string.hint_none
            }
            OutlinedTextField(vm.parameters, { vm.parameters = it; vm.invalidate() }, label = { Text(stringResource(hint)) },
                enabled = vm.operation !in setOf(Operation.REMUX, Operation.JOIN), singleLine = true, textStyle = ltr, modifier = Modifier.fillMaxWidth())
        }
        Section(stringResource(R.string.sec_streams)) {
            val choices = vm.availableTargets()
            TargetChooser(vm.target, choices) { vm.target = it; vm.invalidate() }
            if (vm.media.isNotEmpty()) {
                val first = vm.media.first()
                Text(stringResource(R.string.detected, first.format, TimeText.format(first.duration)))
                first.streams.forEach { stream ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(stream.index in vm.selectedIndexes, { checked -> vm.toggleStream(stream.index, checked) })
                        Text(stream.label())
                    }
                }
                Text(stringResource(R.string.chapters_info, first.chapters), style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(vm.naming, { vm.naming = it; vm.invalidate() }, label = { Text(stringResource(R.string.naming_label)) },
                singleLine = true, textStyle = ltr, modifier = Modifier.fillMaxWidth())
        }
        Section(stringResource(R.string.sec_output)) {
            Text(stringResource(if (vm.outputTree != null) R.string.output_fixed else R.string.output_none))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPickOutput) { Text(stringResource(R.string.btn_output)) }
                if (vm.outputTree != null) TextButton(onClick = vm::clearOutputFolder) { Text(stringResource(R.string.btn_output_default)) }
            }
        }
        Section(stringResource(R.string.sec_check)) {
            val busy = vm.busy
            if (busy != null) {
                val now = rememberNow(true)
                val elapsed = now - busy.startedAt
                val fraction = if (busy.total > 0) busy.done.toFloat() / busy.total else null
                ProgressPanel(fraction, elapsed, if (fraction != null) ProgressMath.remainingMs(elapsed, fraction.toDouble()) else -1L,
                    stringResource(busy.label) + if (busy.total > 0) "\n" + stringResource(R.string.busy_file, busy.done + 1, busy.total, busy.current) else "")
            }
            vm.errorMessages.forEach { Text(it.text(context), color = MaterialTheme.colorScheme.error) }
            if (vm.errorRaw.isNotBlank()) Text(vm.errorRaw, color = MaterialTheme.colorScheme.error)
            Button(enabled = vm.sources.isNotEmpty() && busy == null, onClick = vm::runCheck, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.btn_check))
            }
            vm.result?.let { check ->
                check.lines.forEach { line ->
                    Text((if (line.ok) "✓ " else "✗ ") + line.message.text(context),
                        color = if (line.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                }
                check.boundaries.take(30).forEach { b ->
                    Text("${TimeText.format(b.wanted)} → ${TimeText.format(b.actual)}  (${"%+.3f".format(Locale.ROOT, b.actual - b.wanted)} s)",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (check.boundaries.size > 30) Text(stringResource(R.string.more_boundaries, check.boundaries.size - 30), style = MaterialTheme.typography.bodySmall)
            }
        }
        Section(stringResource(R.string.sec_start)) {
            Button(enabled = vm.result?.ok == true && vm.busy == null, onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.btn_start))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OperationChooser(value: Operation, onChange: (Operation) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(stringResource(operationLabel(value))) }
        DropdownMenu(expanded, { expanded = false }) {
            Operation.entries.forEach { op ->
                DropdownMenuItem(text = { Text(stringResource(operationLabel(op))) }, onClick = { onChange(op); expanded = false })
            }
        }
    }
}

@Composable
private fun TargetChooser(value: String, choices: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(stringResource(R.string.target_label, value.uppercase(Locale.ROOT))) }
        DropdownMenu(expanded, { expanded = false }) {
            choices.forEach { option -> DropdownMenuItem(text = { Text(option.uppercase(Locale.ROOT)) }, onClick = { onChange(option); expanded = false }) }
        }
    }
    if (choices.isEmpty()) Text(stringResource(R.string.no_target), color = MaterialTheme.colorScheme.error)
}

fun openDocumentsIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)

fun openTreeIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
