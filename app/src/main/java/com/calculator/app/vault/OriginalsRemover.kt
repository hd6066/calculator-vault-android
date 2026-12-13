package com.calculator.app.vault

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore

/**
 * Deletes the ORIGINAL files after they were stored in the vault (only called once the vault copy is verified).
 * - Gallery photos/videos: Android 11+ shows its own "Allow Calculator to delete N items?" dialog (cannot be skipped).
 * - Files from other document providers: deleted through the Storage Access Framework when the provider allows it.
 * - Android 10 and older: a direct delete is tried; if Android refuses, the original is simply kept.
 */
class OriginalsRemover(private val context: Context) {
    class Plan(val mediaUris: List<Uri>, val docUris: List<Uri>, val unsupported: Int)

    private val cr get() = context.contentResolver

    fun plan(uris: List<Uri>): Plan {
        val media = mutableListOf<Uri>()
        val docs = mutableListOf<Uri>()
        var unsupported = 0
        for (u in uris) {
            val m = toMediaStoreUri(u)
            when {
                m != null -> media += m
                DocumentsContract.isDocumentUri(context, u) -> docs += u
                else -> unsupported++
            }
        }
        return Plan(media, docs, unsupported)
    }

    /** Returns (deleted, failed). */
    fun deleteDocs(uris: List<Uri>): Pair<Int, Int> {
        var d = 0
        var f = 0
        for (u in uris) {
            try { if (DocumentsContract.deleteDocument(cr, u)) d++ else f++ } catch (e: Exception) { f++ }
        }
        return d to f
    }

    /** Android 10 and older only. Returns (deleted, failed). */
    fun deleteMediaDirect(uris: List<Uri>): Pair<Int, Int> {
        var d = 0
        var f = 0
        for (u in uris) {
            try { if (cr.delete(u, null, null) > 0) d++ else f++ } catch (e: Exception) { f++ }
        }
        return d to f
    }

    /** Android 11+: a system confirmation the user must approve. Null if it cannot be created. */
    fun createDeleteRequest(uris: List<Uri>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try { MediaStore.createDeleteRequest(cr, uris).intentSender } catch (e: Exception) { null }
    }

    companion object {
        private const val MEDIA_DOCS = "com.android.providers.media.documents"

        /** Maps a picked URI to the real MediaStore item (needed by the system delete dialog), or null. */
        fun toMediaStoreUri(uri: Uri): Uri? {
            if (uri.authority == MEDIA_DOCS) {
                val id = try { DocumentsContract.getDocumentId(uri) } catch (e: Exception) { return null }
                val parts = id.split(":", limit = 2)
                val n = parts.getOrNull(1)?.toLongOrNull() ?: return null
                val base = when (parts[0]) {
                    "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else -> return null
                }
                return ContentUris.withAppendedId(base, n)
            }
            if (uri.authority == MediaStore.AUTHORITY) {
                val seg = uri.pathSegments
                if (seg.contains("picker") || !seg.contains("media") || seg.lastOrNull()?.toLongOrNull() == null) return null
                return uri
            }
            return null
        }
    }
}
