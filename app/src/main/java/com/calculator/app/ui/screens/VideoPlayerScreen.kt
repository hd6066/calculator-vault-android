package com.calculator.app.ui.screens

import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.calculator.app.AppViewModel
import com.calculator.app.vault.VaultEntry
import com.calculator.app.vault.VaultMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Plays a hidden video straight from its encrypted file (random-access decryption through MediaDataSource).
 * No plain copy is written to disk. Formats are whatever the phone's MediaPlayer supports; otherwise use Export.
 */
@Composable
fun VideoPlayer(vm: AppViewModel, e: VaultEntry, onClose: () -> Unit, onExport: () -> Unit, onDelete: () -> Unit) {
    val player = remember(e.id) { MediaPlayer() }
    val sourceBox = remember(e.id) { arrayOfNulls<VaultMediaSource>(1) }
    val started = remember(e.id) { BooleanArray(1) }
    var surface by remember(e.id) { mutableStateOf<SurfaceHolder?>(null) }
    var source by remember(e.id) { mutableStateOf<VaultMediaSource?>(null) }
    var error by remember(e.id) { mutableStateOf(false) }
    var ready by remember(e.id) { mutableStateOf(false) }
    var playing by remember(e.id) { mutableStateOf(false) }
    var duration by remember(e.id) { mutableIntStateOf(0) }
    var position by remember(e.id) { mutableIntStateOf(0) }
    var seeking by remember(e.id) { mutableStateOf(false) }
    var ratio by remember(e.id) { mutableFloatStateOf(16f / 9f) }

    DisposableEffect(e.id) {
        onDispose {
            runCatching { player.release() }
            runCatching { sourceBox[0]?.close() }
        }
    }

    LaunchedEffect(e.id) {
        try {
            val s = withContext(Dispatchers.IO) { vm.openVideo(e.id) }
            sourceBox[0] = s
            source = s
        } catch (ex: Exception) {
            error = true
        }
    }

    // Start preparing once both the decrypting source and the drawing surface exist (only once).
    LaunchedEffect(source, surface) {
        val s = source
        val h = surface
        if (s != null && h != null && !started[0]) {
            started[0] = true
            try {
                player.setDisplay(h)
                player.setDataSource(s)
                player.setOnVideoSizeChangedListener { _, w, hh -> if (w > 0 && hh > 0) ratio = w.toFloat() / hh }
                player.setOnPreparedListener { mp ->
                    duration = mp.duration
                    ready = true
                    mp.start()
                    playing = true
                }
                player.setOnCompletionListener { playing = false }
                player.setOnErrorListener { _, _, _ -> error = true; true }
                player.prepareAsync()
            } catch (ex: Exception) {
                error = true
            }
        }
    }

    LaunchedEffect(ready) {
        while (ready) {
            delay(300)
            if (!seeking) position = runCatching { player.currentPosition }.getOrDefault(position)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
                Text(e.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onExport) { Icon(Icons.Outlined.SaveAlt, "Export (decrypted copy)", tint = Color.White) }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete from vault", tint = Color.White) }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(h: SurfaceHolder) { surface = h }
                                override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {}
                                override fun surfaceDestroyed(h: SurfaceHolder) {
                                    surface = null
                                    runCatching { player.setDisplay(null) }
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
                )
                when {
                    error -> Text("This video cannot be played here. Use Export to watch it.", color = Color.White, modifier = Modifier.padding(24.dp))
                    !ready -> CircularProgressIndicator(color = Color.White)
                }
            }
            if (ready && !error) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (playing) { player.pause(); playing = false } else { player.start(); playing = true }
                    }) {
                        Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White)
                    }
                    Slider(
                        value = position.toFloat(),
                        onValueChange = { position = it.toInt(); seeking = true },
                        onValueChangeFinished = { runCatching { player.seekTo(position) }; seeking = false },
                        valueRange = 0f..maxOf(1f, duration.toFloat()),
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatTime(position) + " / " + formatTime(duration), color = Color.White, modifier = Modifier.padding(end = 8.dp))
                }
            }
        }
    }
}

private fun formatTime(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
