package com.calculator.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.calculator.app.ui.components.ScreenScaffold

@Composable
fun AboutScreen(onBack: () -> Unit, onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "unknown"
    }
    ScreenScaffold("About", onBack, onMenu) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Calculator", style = MaterialTheme.typography.headlineSmall)
            Text("Version $version", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Updates: Settings → App updates.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Standard and scientific calculator with history, light/dark/system themes.")
            Text("Current build: calculator only (Phases 0–3). The encrypted vault, security and backup sections are planned and marked \"Soon\" in the menu.")
            Text(
                "Platform note: Android does not allow an ordinary app to hide other installed apps system-wide. This app will not claim to.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
