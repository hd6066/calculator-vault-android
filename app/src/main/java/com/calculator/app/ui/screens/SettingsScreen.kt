@file:OptIn(ExperimentalMaterial3Api::class)

package com.calculator.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.calculator.app.AppViewModel
import com.calculator.app.calc.AngleUnit
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.theme.ThemeMode
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onMenu: () -> Unit) {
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
            Group("Menu subtitle") {
                OutlinedTextField(
                    value = vm.identityName, onValueChange = vm::updateIdentityName, singleLine = true,
                    supportingText = { Text("Shown under the app name in the side menu.") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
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
