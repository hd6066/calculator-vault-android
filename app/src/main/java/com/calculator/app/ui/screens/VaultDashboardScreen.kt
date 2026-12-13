package com.calculator.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.app.AppViewModel
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.components.SetCodeDialog
import com.calculator.app.ui.components.rememberReduceMotion
import com.calculator.app.ui.nav.VaultItem
import com.calculator.app.ui.theme.LocalCalcPalette
import com.calculator.app.vault.VaultKind

@Composable
fun VaultDashboardScreen(vm: AppViewModel, onOpen: (VaultItem) -> Unit, onExit: () -> Unit) {
    val p = LocalCalcPalette.current
    val reduce = rememberReduceMotion()
    var changeCode by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val photos = vm.vaultItems.count { it.kind == VaultKind.PHOTO }
    val videos = vm.vaultItems.count { it.kind == VaultKind.VIDEO }
    val files = vm.vaultItems.count { it.kind == VaultKind.FILE }
    val totalBytes = vm.vaultItems.sumOf { it.size }
    val count = VaultItem.entries.size

    ScreenScaffold("Dashboard", onBack = onExit, onMenu = null, onExit = onExit, backLabel = "Lock and exit") {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Reveal(shown, 0, reduce) { Hero(photos, videos, files, totalBytes, vm.safeEnabled, reduce) }
            }
            itemsIndexed(VaultItem.entries) { i, item ->
                val kind = item.kind
                val tag = when {
                    kind != null -> "${vm.vaultItems.count { it.kind == kind }} items"
                    item == VaultItem.SafeCopy -> if (vm.safeEnabled) "On" else "Off"
                    else -> "Soon"
                }
                Reveal(shown, i + 1, reduce) {
                    PremiumTile(item.icon, item.title, tag, implemented = kind != null || item.ready) { onOpen(item) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Reveal(shown, count + 1, reduce) {
                    ActionCard(onClick = { changeCode = true }) {
                        Icon(Icons.Outlined.Edit, null, tint = p.accent)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text("Change secret code", color = p.keyNumberText, fontWeight = FontWeight.Medium)
                            Text("Only you know the number you type in the calculator.", fontSize = 12.sp, color = p.secondaryText)
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Reveal(shown, count + 2, reduce) {
                    ActionCard {
                        Column(Modifier.weight(1f)) {
                            Text("Block screenshots here", color = p.keyNumberText, fontWeight = FontWeight.Medium)
                            Text("Also hides this screen in the recent-apps list.", fontSize = 12.sp, color = p.secondaryText)
                        }
                        Switch(checked = vm.secureScreen, onCheckedChange = vm::updateSecureScreen)
                    }
                }
            }
        }
    }
    if (changeCode) {
        SetCodeDialog("Change secret code", onDismiss = { changeCode = false }, onSave = { vm.saveVaultCode(it); changeCode = false })
    }
}

/** Soft staggered entrance: each card fades and rises slightly, a few milliseconds after the previous one. */
@Composable
private fun Reveal(shown: Boolean, index: Int, reduce: Boolean, content: @Composable () -> Unit) {
    if (reduce) {
        content()
        return
    }
    val delay = (index * 55).coerceAtMost(600)
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(380, delayMillis = delay)) +
            slideInVertically(tween(380, delayMillis = delay)) { it / 8 },
    ) { content() }
}

@Composable
private fun Hero(photos: Int, videos: Int, files: Int, totalBytes: Long, safeEnabled: Boolean, reduce: Boolean) {
    val p = LocalCalcPalette.current
    val inf = rememberInfiniteTransition(label = "pulse")
    val anim by inf.animateFloat(
        initialValue = 0.88f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale",
    )
    val pulse = if (reduce) 1f else anim
    val total by animateFloatAsState(totalBytes.toFloat(), tween(700), label = "totalBytes")

    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(p.keyOp, lerp(p.keyOp, p.bg, 0.7f))))
            .padding(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your private space", color = p.keyOpText, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("Encrypted on this device · ${formatSize(total.toLong())}", color = p.keyOpText.copy(alpha = 0.8f), fontSize = 13.sp)
                }
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(68.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.background(p.keyOpText.copy(alpha = 0.14f), CircleShape))
                    Box(Modifier.size(46.dp).background(p.keyOpText.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Lock, null, tint = p.keyOpText)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Photos", photos)
                Stat("Videos", videos)
                Stat("Files", files)
            }
            Text(
                if (safeEnabled) "Safe Copy is on: your vault can be restored after uninstalling."
                else "Safe Copy is off: uninstalling the app erases your vault.",
                color = p.keyOpText.copy(alpha = 0.85f), fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun Stat(label: String, target: Int) {
    val p = LocalCalcPalette.current
    val value by animateIntAsState(target, tween(700), label = "stat$label")
    Column {
        Text(value.toString(), color = p.keyOpText, fontSize = 28.sp, fontWeight = FontWeight.Light)
        Text(label, color = p.keyOpText.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}

@Composable
private fun PremiumTile(icon: ImageVector, title: String, tag: String, implemented: Boolean, onClick: () -> Unit) {
    val p = LocalCalcPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tileScale",
    )
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 124.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.keyNumber, lerp(p.keyNumber, p.accent, if (implemented) 0.16f else 0.05f))))
            .border(1.dp, p.secondaryText.copy(alpha = 0.14f), shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.size(42.dp).background(p.accent.copy(alpha = if (implemented) 0.2f else 0.1f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (implemented) p.accent else p.secondaryText) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = p.keyNumberText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(
                tag, fontSize = 11.sp, color = if (implemented) p.accent else p.secondaryText,
                modifier = Modifier
                    .background(if (implemented) p.accent.copy(alpha = 0.15f) else p.secondaryText.copy(alpha = 0.12f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun ActionCard(onClick: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val p = LocalCalcPalette.current
    val shape = RoundedCornerShape(22.dp)
    val base = Modifier.fillMaxWidth().clip(shape).background(p.keyNumber).border(1.dp, p.secondaryText.copy(alpha = 0.14f), shape)
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private fun formatSize(b: Long): String = when {
    b >= 1_073_741_824L -> "%.1f GB".format(b / 1_073_741_824.0)
    b >= 1_048_576L -> "%.1f MB".format(b / 1_048_576.0)
    b >= 1024L -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}
