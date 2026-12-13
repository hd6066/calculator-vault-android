package com.calculator.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.calculator.app.AppViewModel
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.components.SetCodeDialog
import com.calculator.app.ui.nav.VaultItem

@Composable
fun VaultDashboardScreen(vm: AppViewModel, onOpen: (VaultItem) -> Unit, onExit: () -> Unit) {
    var changeCode by remember { mutableStateOf(false) }
    ScreenScaffold("Private dashboard", onBack = onExit, onMenu = null, backLabel = "Lock and exit") {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(VaultItem.entries) { item ->
                val kind = item.kind
                val tag = if (kind == null) "Soon" else "${vm.vaultItems.count { it.kind == kind }} items"
                Tile(item.icon, item.title, tag) { onOpen(item) }
            }
            item { Tile(Icons.Outlined.Edit, "Change secret code", "Available") { changeCode = true } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Block screenshots here")
                        Text(
                            "Also hides this screen in the recent-apps list.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = vm.secureScreen, onCheckedChange = vm::updateSecureScreen)
                }
            }
        }
    }
    if (changeCode) {
        SetCodeDialog("Change secret code", onDismiss = { changeCode = false }, onSave = { vm.saveVaultCode(it); changeCode = false })
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, tag: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(tag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
