package com.calculator.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.nav.Destination

/** Honest placeholder: nothing here stores, hides or encrypts anything yet. No private content is ever shown. */
@Composable
fun PlannedScreen(d: Destination, onBack: () -> Unit, onMenu: () -> Unit) {
    ScreenScaffold(d.title, onBack, onMenu) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(d.icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.secondary)
            Text("Not available yet", style = MaterialTheme.typography.titleMedium)
            Text("Planned: ${d.plannedPhase ?: ""}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(d.description, textAlign = TextAlign.Center)
            Text(
                "This build contains no vault storage or protection yet, so nothing here saves or hides your data.",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onBack) { Text("Back to calculator") }
        }
    }
}
