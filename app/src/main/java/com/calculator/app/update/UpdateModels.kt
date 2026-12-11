package com.calculator.app.update

import java.io.File

object UpdateConfig {
    /** "owner/repo" whose GitHub Releases are checked. It must be public: the app never contains a token. */
    const val REPO = "hd6066/calculator-vault-android"
}

class UpdateException(message: String) : Exception(message)

data class ReleaseInfo(
    val versionName: String,
    val apkName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String?,
    val notes: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: ReleaseInfo) : UpdateState
    data class Downloading(val info: ReleaseInfo, val percent: Int) : UpdateState
    data class Ready(val info: ReleaseInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Pure helpers (no Android classes) so they can be unit tested. */
object UpdateChecker {
    fun parseVersion(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    fun isNewer(remote: String, local: String): Boolean {
        val a = parseVersion(remote)
        val b = parseVersion(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Only files published under this app's own GitHub releases are accepted. */
    fun isTrustedAssetUrl(url: String, repo: String = UpdateConfig.REPO): Boolean =
        url.startsWith("https://github.com/$repo/releases/download/")

    fun parseSha(text: String): String? =
        Regex("[0-9a-fA-F]{64}").find(text)?.value?.lowercase()
}
