package com.calculator.app.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calculator.app.AppViewModel
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.nav.VaultItem
import com.calculator.app.vault.OpenDocumentsForMove
import com.calculator.app.vault.VaultEntry
import com.calculator.app.vault.VaultKind
import java.text.DateFormat
import java.util.Date

@Composable
fun VaultSectionScreen(vm: AppViewModel, item: VaultItem, kind: VaultKind, onBack: () -> Unit, onExit: () -> Unit) {
    val items = vm.vaultItems.filter { it.kind == kind }
    var viewing by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<VaultEntry?>(null) }
    var exportId by remember { mutableStateOf<String?>(null) }
    var showNotice by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<String?>(null) }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        vm.importUris(uris, kind)
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importUris(uris, kind)
    }
    val pickMove = rememberLauncherForActivityResult(OpenDocumentsForMove()) { uris -> vm.importUris(uris, kind) }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        vm.onOriginalsDeleteResult(res.resultCode == Activity.RESULT_OK)
    }
    // Android's own "allow Calculator to delete these?" confirmation, launched once the originals are ready to be removed.
    val pd = vm.pendingDelete
    LaunchedEffect(pd) {
        if (pd != null) {
            vm.beginExternal()
            vm.consumePendingDelete()
            deleteLauncher.launch(IntentSenderRequest.Builder(pd.sender).build())
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val id = exportId
        exportId = null
        if (uri != null && id != null) vm.exportItem(id, uri) else vm.endExternal()
    }

    fun add() {
        vm.beginExternal()
        val move = vm.deleteOriginals // moving needs write access, so the document picker is used instead of the photo picker
        when (kind) {
            VaultKind.PHOTO ->
                if (move) pickMove.launch(arrayOf("image/*")) else pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            VaultKind.VIDEO ->
                if (move) pickMove.launch(arrayOf("video/*")) else pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            VaultKind.FILE ->
                if (move) pickMove.launch(arrayOf("*/*")) else pickFiles.launch(arrayOf("*/*"))
        }
    }

    fun export(e: VaultEntry) {
        exportId = e.id
        vm.beginExternal()
        exporter.launch(e.name)
    }

    val viewEntry = viewing?.let { id -> items.firstOrNull { it.id == id } }
    val playEntry = playing?.let { id -> items.firstOrNull { it.id == id } }
    BackHandler(enabled = viewEntry != null) { viewing = null }
    BackHandler(enabled = playEntry != null) { playing = null }

    if (viewEntry != null) {
        PhotoViewer(vm, viewEntry, onClose = { viewing = null }, onExport = { export(viewEntry) }, onDelete = { deleting = viewEntry })
    } else if (playEntry != null) {
        VideoPlayer(vm, playEntry, onClose = { playing = null }, onExport = { export(playEntry) }, onDelete = { deleting = playEntry })
    } else {
        ScreenScaffold(item.title, onBack, onMenu = null, onExit = onExit, backLabel = "Back to dashboard") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = { if (vm.deleteOriginals && !vm.moveNoticeSeen) showNotice = true else add() }, enabled = vm.vaultBusy == null) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add")
                }
                Text("${items.size} items", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Delete originals after hiding")
                    Text(
                        if (vm.deleteOriginals) "Once a verified copy is stored, the originals are removed from your gallery. Android asks you to confirm."
                        else "Originals stay where they are.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = vm.deleteOriginals, onCheckedChange = vm::updateDeleteOriginals)
            }
            if (vm.deleteOriginals && !vm.safeEnabled) {
                Text(
                    "Safe Copy is off: if you uninstall the app, hidden items are lost for good. Turn it on in Safe Copy.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
            }
            vm.vaultBusy?.let {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(it)
                }
            }
            vm.vaultMessage?.let { msg ->
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = vm::dismissVaultMessage) { Text("OK") }
                }
            }
            if (kind == VaultKind.VIDEO) {
                Text(
                    "Tap a video to play it here, straight from the encrypted file. If a format does not play on this phone, use Export.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                items.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Nothing here yet. Tap Add.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                kind == VaultKind.PHOTO -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3), modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(items, key = { it.id }) { e -> ThumbCell(vm, e) { viewing = e.id } }
                }
                else -> LazyColumn(Modifier.weight(1f)) {
                    items(items, key = { it.id }) { e ->
                        FileRow(
                            e, onOpen = if (kind == VaultKind.VIDEO) ({ playing = e.id }) else null,
                            onExport = { export(e) }, onDelete = { deleting = e },
                        )
                    }
                }
            }
        }
    }

    if (showNotice) {
        AlertDialog(
            onDismissRequest = { showNotice = false },
            title = { Text("Originals will be deleted") },
            text = {
                Text(
                    "After an item is safely stored (and copied to Safe Copy, if it is on), the original is deleted from your gallery or folder. " +
                        "Android will ask you to confirm. You can switch this off with the toggle on this screen.",
                )
            },
            confirmButton = { TextButton(onClick = { showNotice = false; vm.markMoveNoticeSeen(); add() }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { showNotice = false }) { Text("Cancel") } },
        )
    }

    deleting?.let { e ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete from vault?") },
            text = { Text("\"${e.name}\" will be removed from the encrypted vault. This cannot be undone. Your original copy elsewhere is not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteItem(e.id)
                    if (viewing == e.id) viewing = null
                    if (playing == e.id) playing = null
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ThumbCell(vm: AppViewModel, e: VaultEntry, onClick: () -> Unit) {
    val bmp by produceState<Bitmap?>(null, e.id) { value = vm.loadThumb(e.id) }
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val fade by animateFloatAsState(if (bmp != null) 1f else 0f, tween(300), label = "thumbAlpha")
        bmp?.let {
            Image(
                it.asImageBitmap(), contentDescription = e.name,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade }, contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun FileRow(e: VaultEntry, onOpen: (() -> Unit)?, onExport: () -> Unit, onDelete: () -> Unit) {
    val click = if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier
    Row(Modifier.fillMaxWidth().then(click).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (e.kind == VaultKind.VIDEO) Icons.Outlined.VideoFile else Icons.Outlined.Description,
            null, tint = MaterialTheme.colorScheme.secondary,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                formatSize(e.size) + " · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(e.addedAt)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onExport) { Icon(Icons.Outlined.SaveAlt, "Export (decrypted copy)") }
        IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete from vault") }
    }
}

@Composable
private fun PhotoViewer(vm: AppViewModel, e: VaultEntry, onClose: () -> Unit, onExport: () -> Unit, onDelete: () -> Unit) {
    var bmp by remember(e.id) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(e.id) { mutableStateOf(false) }
    var scale by remember(e.id) { mutableFloatStateOf(1f) }
    var offset by remember(e.id) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(e.id) {
        val b = vm.loadImage(e.id)
        if (b == null) failed = true else bmp = b
    }
    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
                Text(e.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onExport) { Icon(Icons.Outlined.SaveAlt, "Export (decrypted copy)", tint = Color.White) }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete from vault", tint = Color.White) }
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(e.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                val b = bmp
                when {
                    b != null -> Image(
                        b.asImageBitmap(), contentDescription = e.name,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                        },
                        contentScale = ContentScale.Fit,
                    )
                    failed -> Text("Cannot preview this image. Use Export.", color = Color.White)
                    else -> CircularProgressIndicator(color = Color.White)
                }
            }
        }
    }
}

private fun formatSize(b: Long): String = when {
    b >= 1_073_741_824L -> "%.1f GB".format(b / 1_073_741_824.0)
    b >= 1_048_576L -> "%.1f MB".format(b / 1_048_576.0)
    b >= 1024L -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}
