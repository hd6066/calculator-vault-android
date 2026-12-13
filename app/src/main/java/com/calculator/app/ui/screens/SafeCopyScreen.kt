package com.calculator.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.app.AppViewModel
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.theme.LocalCalcPalette
import com.calculator.app.vault.RecoveryCode

@Composable
fun SafeCopyScreen(vm: AppViewModel, onBack: () -> Unit, onExit: () -> Unit) {
    val p = LocalCalcPalette.current
    var restoreTree by remember { mutableStateOf<Uri?>(null) }
    var confirmOff by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    val setupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.endExternal()
        if (uri != null) vm.startSafeSetup(uri)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.endExternal()
        if (uri != null) restoreTree = uri
    }
    LaunchedEffect(vm.safeEnabled) { if (vm.safeEnabled) vm.refreshSafeStatus() }

    val code = vm.recoveryCodeShown
    val busy = vm.safeBusy

    ScreenScaffold("Safe Copy", onBack, onMenu = null, onExit = onExit, backLabel = "Back to dashboard") {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Android erases an app's private storage when the app is uninstalled. Safe Copy keeps an encrypted copy of your vault " +
                    "in a folder you choose (on the phone or a cloud-synced folder). After reinstalling, you bring it back with your recovery code.",
                style = MaterialTheme.typography.bodyMedium,
            )

            busy?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(it)
                }
            }
            vm.safeMessage?.let { msg ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = vm::dismissSafeMessage) { Text("OK") }
                }
            }

            when {
                code != null -> {
                    Column(
                        Modifier.fillMaxWidth().background(p.keyNumber, RoundedCornerShape(20.dp)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Your recovery code", fontWeight = FontWeight.SemiBold)
                        Text(
                            code.split("-").chunked(4).joinToString("\n") { it.joinToString("-") },
                            fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = p.accent, lineHeight = 30.sp,
                        )
                        Text(
                            "Write it on paper now and keep it somewhere safe. It is shown only once and is not stored on this phone. " +
                                "Without it nobody can open your Safe Copy, not even us.",
                            style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = saved, onCheckedChange = { saved = it })
                        Text("I have written down the recovery code.", Modifier.weight(1f))
                    }
                    Button(onClick = { vm.confirmSafeSetup(); saved = false }, enabled = saved && busy == null) { Text("Turn on Safe Copy") }
                    TextButton(onClick = { vm.cancelSafeSetup(); saved = false }) { Text("Cancel") }
                }
                !vm.safeEnabled -> {
                    Button(onClick = { vm.beginExternal(); setupPicker.launch(null) }, enabled = busy == null) { Text("Choose a folder and turn on") }
                    OutlinedButton(onClick = { vm.beginExternal(); restorePicker.launch(null) }, enabled = busy == null) {
                        Text("Restore from an existing Safe Copy")
                    }
                    Text(
                        "Tip: create an empty folder such as Documents/CalculatorSafe first. Do not choose a folder you also use for other files.",
                        style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
                    )
                }
                else -> {
                    Column(
                        Modifier.fillMaxWidth().background(p.keyNumber, RoundedCornerShape(20.dp)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Safe Copy is on", fontWeight = FontWeight.SemiBold, color = p.accent)
                        Text("Folder: ${vm.safeFolderName ?: "…"}")
                        Text(
                            "${vm.safeProtectedCount} of ${vm.safeLocalCount} items copied",
                            style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
                        )
                    }
                    Button(onClick = { vm.syncSafe() }, enabled = busy == null) { Text("Copy now") }
                    OutlinedButton(onClick = { confirmOff = true }, enabled = busy == null) { Text("Turn off") }
                    Text(
                        "New items are copied automatically after you add them. Items you delete in the vault are deleted from the safe folder too.",
                        style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
                    )
                }
            }

            Text(
                "Restoring after reinstall: install the app, set your secret code in Settings, open this dashboard, then choose " +
                    "\"Restore from an existing Safe Copy\". Your secret code itself is not part of the copy; you set a new one.",
                style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
            )
        }
    }

    restoreTree?.let { tree ->
        RestoreCodeDialog(onDismiss = { restoreTree = null }, onRestore = { vm.restoreFromFolder(tree, it); restoreTree = null })
    }
    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text("Turn off Safe Copy?") },
            text = { Text("New items will no longer be copied, and your vault will be erased if you uninstall the app. Files already in the safe folder stay there.") },
            confirmButton = { TextButton(onClick = { vm.turnOffSafe(); confirmOff = false }) { Text("Turn off") } },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RestoreCodeDialog(onDismiss: () -> Unit, onRestore: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val valid = RecoveryCode.normalize(text) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter recovery code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(40) },
                    singleLine = false, minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Text, autoCorrect = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (valid) "Code format is correct." else "32 letters and digits, with or without hyphens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (valid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(text) }, enabled = valid) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
