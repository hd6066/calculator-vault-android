@file:OptIn(ExperimentalMaterial3Api::class)

package com.calculator.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.calculator.app.AppViewModel
import com.calculator.app.calc.AngleUnit
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.components.SetCodeDialog
import com.calculator.app.ui.theme.ThemeMode
import com.calculator.app.update.UpdateState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onMenu: () -> Unit) {
    var showCode by remember { mutableStateOf(false) }
    ScreenScaffold("Settings", onBack, onMenu) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Group("Theme") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        FilterChip(selected = vm.themeMode == m, onClick = { vm.updateThemeMode(m) }, label = { Text(m.label) })
                    }
                }
            }
            Group("Angle unit") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AngleUnit.entries.forEach { a ->
                        FilterChip(selected = vm.angle == a, onClick = { vm.updateAngle(a) },
                            label = { Text(if (a == AngleUnit.DEG) "Degrees" else "Radians") })
                    }
                }
            }
            Group("Result precision: ${vm.precision} significant digits") {
                Slider(
                    value = vm.precision.toFloat(),
                    onValueChange = { vm.updatePrecision(it.roundToInt()) },
                    valueRange = 6f..15f, steps = 8,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Haptic feedback", Modifier.weight(1f))
                Switch(checked = vm.hapticsEnabled, onCheckedChange = vm::updateHaptics)
            }
            if (!vm.vaultCodeSet) {
                Group("Private space") {
                    Text(
                        "Set a secret code. Typing it in the calculator and pressing = opens a private dashboard. " +
                            "After you save it, this section disappears from Settings.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = { showCode = true }) { Text("Set secret code") }
                    if (showCode) {
                        SetCodeDialog("Set secret code", onDismiss = { showCode = false },
                            onSave = { vm.saveVaultCode(it); showCode = false })
                    }
                }
            }
            Group("Result forms") {
                SwitchRow("Show fraction (mixed number)", vm.showFractionForm, vm::updateShowFraction)
                SwitchRow("Show scientific form (× 10ⁿ)", vm.showScientificForm, vm::updateShowScientific)
            }
            Group("App updates") { UpdateSection(vm) }
            Text(
                "Lock timeout, biometrics and screenshot protection arrive with the security phase.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        content()
    }
}

@Composable
private fun UpdateSection(vm: AppViewModel) {
    val up = vm.updater
    Text("Installed version: ${up.currentVersion}", color = MaterialTheme.colorScheme.onSurfaceVariant)
    when (val s = up.state) {
        UpdateState.Idle -> Button(onClick = up::check) { Text("Check for updates") }
        UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("Checking…")
        }
        UpdateState.UpToDate -> {
            Text("You are on the latest version.")
            OutlinedButton(onClick = up::check) { Text("Check again") }
        }
        is UpdateState.Available -> {
            val mb = if (s.info.sizeBytes > 0) " (%.1f MB)".format(s.info.sizeBytes / 1048576.0) else ""
            Text("Version ${s.info.versionName} is available$mb", style = MaterialTheme.typography.titleSmall)
            if (s.info.notes.isNotBlank()) Text(s.info.notes.trim().take(600), style = MaterialTheme.typography.bodySmall)
            Button(onClick = up::download) { Text("Download update") }
        }
        is UpdateState.Downloading -> {
            LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
            Text("Downloading… ${s.percent}%")
        }
        is UpdateState.Ready -> {
            Text("Version ${s.info.versionName} downloaded and verified.")
            Button(onClick = up::install) { Text("Install") }
        }
        is UpdateState.Failed -> {
            Text(s.message, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = up::check) { Text("Try again") }
        }
    }
    up.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
    Text(
        "The app contacts GitHub only when you tap a button here. Your data is never sent.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
