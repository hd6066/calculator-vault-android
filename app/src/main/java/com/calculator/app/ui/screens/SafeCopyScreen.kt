@file:OptIn(ExperimentalMaterial3Api::class)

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

private fun cleanCodeInput(v: String) = v.filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(48)

@Composable
fun SafeCopyScreen(vm: AppViewModel, onBack: () -> Unit, onExit: () -> Unit) {
    val p = LocalCalcPalette.current
    var restoreTree by remember { mutableStateOf<Uri?>(null) }
    var confirmOff by remember { mutableStateOf(false) }
    var checkDialog by remember { mutableStateOf(false) }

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
    var typed by remember(code) { mutableStateOf("") }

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
                    Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = vm::dismissSafeMessage) { Text("OK") }
                }
            }

            when {
                code != null -> {
                    val strong = code.contains("-")
                    Column(
                        Modifier.fillMaxWidth().background(p.keyNumber, RoundedCornerShape(20.dp)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Your recovery code", fontWeight = FontWeight.SemiBold)
                        Text(
                            code.split("-").chunked(4).joinToString("\n") { it.joinToString("-") },
                            fontFamily = FontFamily.Monospace, fontSize = if (strong) 20.sp else 30.sp, color = p.accent, lineHeight = 34.sp,
                        )
                        Text(
                            "Write it on paper now and keep it somewhere safe. It is shown only once and is not stored on this phone. " +
                                "Without it nobody can open your Safe Copy, not even us." +
                                if (strong) " Be careful with look-alikes: 5 and S, 2 and Z, 8 and B, 6 and G, 0 and D." else "",
                            style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
                        )
                    }
                    OutlinedTextField(
                        value = typed, onValueChange = { typed = cleanCodeInput(it) },
                        label = { Text("Type the code from your note") },
                        minLines = if (strong) 2 else 1,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Text, autoCorrect = false),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { vm.confirmSafeSetup(typed) },
                        enabled = RecoveryCode.parseInput(typed) != null && busy == null,
                    ) { Text("Turn on Safe Copy") }
                    TextButton(onClick = vm::cancelSafeSetup) { Text("Cancel") }
                }
                vm.safeSetupFolder != null -> ChooseCode(vm, busy)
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
                    OutlinedButton(onClick = { checkDialog = true }, enabled = busy == null) { Text("Check my recovery code") }
                    OutlinedButton(onClick = { confirmOff = true }, enabled = busy == null) { Text("Turn off") }
                    Text(
                        "Check your recovery code now, while you still have the app: it tells you whether your note is correct. " +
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
        CodeDialog("Enter recovery code", "Restore", onDismiss = { restoreTree = null }, onSubmit = { vm.restoreFromFolder(tree, it); restoreTree = null })
    }
    if (checkDialog) {
        CodeDialog("Check recovery code", "Check", onDismiss = { checkDialog = false }, onSubmit = { vm.checkRecoveryCode(it); checkDialog = false })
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

/** Step 2 of setup: pick the kind of recovery code. */
@Composable
private fun ChooseCode(vm: AppViewModel, busy: String?) {
    val p = LocalCalcPalette.current
    var length by remember { mutableIntStateOf(10) }
    var own by remember { mutableStateOf("") }
    val ownOk = own.length in RecoveryCode.NUMERIC_MIN..RecoveryCode.NUMERIC_MAX

    Text("Folder chosen. Now choose your recovery code:", fontWeight = FontWeight.SemiBold)

    Column(
        Modifier.fillMaxWidth().background(p.keyNumber, RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Strong code (recommended)", fontWeight = FontWeight.SemiBold, color = p.accent)
        Text(
            "32 letters and digits, generated for you. Nobody can guess it, even if they copy your safe folder. Longer to write down.",
            style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
        )
        Button(onClick = { vm.prepareSafeCode(RecoveryCode.Kind.STRONG, 0, null) }, enabled = busy == null) { Text("Create strong code") }
    }

    Column(
        Modifier.fillMaxWidth().background(p.keyNumber, RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Short number code (6 to 10 digits)", fontWeight = FontWeight.SemiBold, color = p.accent)
        Text(
            "Easy to write and remember. Keep in mind: anyone who gets a copy of your safe folder can try every number on a computer. " +
                "As a rough guess, with strong hardware: minutes for 6 digits, hours for 8, days to weeks for 10. " +
                "Use 10 digits and keep the folder private (not shared, not public).",
            style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in RecoveryCode.NUMERIC_MIN..RecoveryCode.NUMERIC_MAX) {
                FilterChip(selected = length == n, onClick = { length = n }, label = { Text("$n") })
            }
        }
        Text(
            when {
                length <= 7 -> "Strength: weak"
                length <= 9 -> "Strength: fair"
                else -> "Strength: better"
            },
            style = MaterialTheme.typography.bodySmall, color = p.secondaryText,
        )
        Button(onClick = { vm.prepareSafeCode(RecoveryCode.Kind.NUMERIC, length, null) }, enabled = busy == null) {
            Text("Generate $length digits for me")
        }
        OutlinedTextField(
            value = own, onValueChange = { v -> own = v.filter { it in '0'..'9' }.take(RecoveryCode.NUMERIC_MAX) },
            label = { Text("Or type your own 6 to 10 digits") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { vm.prepareSafeCode(RecoveryCode.Kind.NUMERIC, own.length, own) },
            enabled = ownOk && busy == null,
        ) { Text("Use my number") }
    }
    TextButton(onClick = vm::cancelSafeSetup) { Text("Cancel") }
}

@Composable
private fun CodeDialog(title: String, action: String, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val valid = RecoveryCode.parseInput(text) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = cleanCodeInput(it) },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Text, autoCorrect = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (valid) "Code format is correct." else "32 letters and digits, or 6 to 10 digits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (valid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(text) }, enabled = valid) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
