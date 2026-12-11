package com.calculator.app.update

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * User-initiated updater. Contacts GitHub only when the user taps "Check for updates".
 * Safety: HTTPS only, URL must belong to this app's own releases, SHA-256 must match, the APK must have this
 * app's package name, and Android itself refuses any APK not signed with the same key as the installed app.
 */
class UpdateManager(private val app: Application, private val scope: CoroutineScope) {

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    val currentVersion: String
        get() = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "0"

    fun check() {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        notice = null
        state = UpdateState.Checking
        scope.launch {
            state = try {
                val info = withContext(Dispatchers.IO) { fetchLatest() }
                if (UpdateChecker.isNewer(info.versionName, currentVersion)) UpdateState.Available(info) else UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(friendly(e))
            }
        }
    }

    fun download() {
        val info = (state as? UpdateState.Available)?.info ?: return
        notice = null
        state = UpdateState.Downloading(info, 0)
        scope.launch {
            state = try {
                UpdateState.Ready(info, withContext(Dispatchers.IO) { downloadTo(info) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(friendly(e))
            }
        }
    }

    fun install() {
        val ready = state as? UpdateState.Ready ?: return
        if (!app.packageManager.canRequestPackageInstalls()) {
            notice = "On the next screen allow \"Install unknown apps\" for Calculator, then come back and tap Install again."
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        notice = null
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", ready.file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            state = UpdateState.Failed("No package installer found on this device.")
        }
    }

    // ---- network (runs on Dispatchers.IO) ----

    private fun fetchLatest(): ReleaseInfo {
        val j = JSONObject(httpGetText("https://api.github.com/repos/${UpdateConfig.REPO}/releases/latest", true))
        val tag = j.optString("tag_name").ifBlank { throw UpdateException("Release has no version tag.") }
        val assets = j.optJSONArray("assets") ?: throw UpdateException("Release has no files.")
        val list = (0 until assets.length()).map { assets.getJSONObject(it) }
        val apk = list.firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
            ?: throw UpdateException("Release has no APK file.")
        val name = apk.getString("name")
        val url = apk.getString("browser_download_url")
        if (!UpdateChecker.isTrustedAssetUrl(url)) throw UpdateException("Unexpected download address. Update blocked.")
        val shaAsset = list.firstOrNull { it.optString("name") == "$name.sha256" }
        val sha = shaAsset?.let {
            val u = it.getString("browser_download_url")
            if (UpdateChecker.isTrustedAssetUrl(u)) UpdateChecker.parseSha(httpGetText(u, false)) else null
        }
        return ReleaseInfo(tag.removePrefix("v").removePrefix("V"), name, url, apk.optLong("size", -1), sha, j.optString("body"))
    }

    private fun httpGetText(url: String, json: Boolean): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "CalculatorApp")
            if (json) c.setRequestProperty("Accept", "application/vnd.github+json")
            when (val code = c.responseCode) {
                in 200..299 -> {}
                404 -> throw UpdateException("No release found. In-app updates need the repository to be public.")
                403, 429 -> throw UpdateException("GitHub rate limit reached. Try again later.")
                else -> throw UpdateException("GitHub returned error $code.")
            }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun downloadTo(info: ReleaseInfo): File {
        val expected = info.sha256 ?: throw UpdateException("Release has no checksum file. Update blocked.")
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "update.apk")
        val md = MessageDigest.getInstance("SHA-256")
        val c = URL(info.apkUrl).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "CalculatorApp")
            if (c.responseCode !in 200..299) throw UpdateException("Download failed (HTTP ${c.responseCode}).")
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.sizeBytes
            var read = 0L
            var lastPct = -1
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        md.update(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val pct = ((read * 100) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) { lastPct = pct; state = UpdateState.Downloading(info, pct) }
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val actual = md.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(expected, ignoreCase = true)) {
            out.delete()
            throw UpdateException("Checksum mismatch. The download was discarded.")
        }
        val pi = app.packageManager.getPackageArchiveInfo(out.path, 0)
        if (pi == null || pi.packageName != app.packageName) {
            out.delete()
            throw UpdateException("Downloaded file is not an update for this app.")
        }
        return out
    }

    private fun friendly(e: Exception): String = when (e) {
        is UpdateException -> e.message ?: "Update failed."
        is IOException -> "Network problem. Check your connection and try again."
        else -> "Something went wrong. Please try again."
    }
}
