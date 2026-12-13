package com.calculator.app.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * Keeps an encrypted copy of the vault in a folder the user picked (Storage Access Framework), so it survives
 * uninstalling the app. Per item the folder holds: <id>.cvd (content, already encrypted), <id>.cvt (thumbnail),
 * <id>.cvm (metadata + per-file key, sealed with the recovery-code key; written LAST so it marks a complete item)
 * and one recovery.cvk (salt + code check). Nothing in the folder is readable without the recovery code.
 * Sync only ever ADDS files; files are removed only when the user deletes that item in the vault.
 */
class SafeCopy(private val context: Context, private val repo: VaultRepository) {
    data class Status(val folderName: String?, val local: Int, val protectedCount: Int)

    private val cr get() = context.contentResolver

    fun persist(tree: Uri) {
        cr.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    private fun root(tree: Uri): DocumentFile {
        val r = DocumentFile.fromTreeUri(context, tree) ?: throw VaultException("The safe folder is not available.")
        if (!r.exists() || !r.canWrite()) throw VaultException("The safe folder is not available or cannot be written to.")
        return r
    }

    private fun listing(root: DocumentFile): MutableMap<String, DocumentFile> =
        root.listFiles().associateBy { (it.name ?: "").removeSuffix(".bin") }.toMutableMap()

    private fun write(root: DocumentFile, existing: Map<String, DocumentFile>, name: String, writer: (java.io.OutputStream) -> Unit) {
        existing[name]?.delete()
        val f = root.createFile(MIME, name) ?: throw VaultException("Cannot create a file in the safe folder.")
        val out = cr.openOutputStream(f.uri, "w") ?: throw VaultException("Cannot write to the safe folder.")
        out.buffered().use(writer)
    }

    private fun readAll(f: DocumentFile): ByteArray =
        (cr.openInputStream(f.uri) ?: throw VaultException("Cannot read from the safe folder.")).use { it.readBytes() }

    fun readVerifier(tree: Uri): ByteArray? = listing(root(tree))[VERIFIER]?.let { readAll(it) }

    fun writeVerifier(tree: Uri, bytes: ByteArray) {
        val r = root(tree)
        write(r, listing(r), VERIFIER) { it.write(bytes) }
    }

    fun status(tree: Uri): Status {
        val r = root(tree)
        val rem = listing(r)
        val items = repo.list()
        return Status(r.name, items.size, items.count { rem.containsKey("${it.id}.cvm") && rem.containsKey("${it.id}.cvd") })
    }

    /** Copies every item that is not yet complete in the folder. Returns how many were copied. */
    fun sync(tree: Uri, key: ByteArray, onProgress: (Int, Int) -> Unit): Int {
        val r = root(tree)
        val rem = listing(r)
        val todo = repo.list().filter { !(rem.containsKey("${it.id}.cvm") && rem.containsKey("${it.id}.cvd")) }
        todo.forEachIndexed { i, e ->
            onProgress(i + 1, todo.size)
            repo.dataFile(e.id).inputStream().use { input -> write(r, rem, "${e.id}.cvd") { out -> input.copyTo(out) } }
            repo.thumbFile(e.id)?.let { f -> f.inputStream().use { input -> write(r, rem, "${e.id}.cvt") { out -> input.copyTo(out) } } }
            val sealed = RecoveryCode.seal(key, repo.metaPlain(e.id), RecoveryCode.itemAad(e.id))
            write(r, rem, "${e.id}.cvm") { it.write(sealed) }
        }
        return todo.size
    }

    /** Removes one item's files from the folder (metadata first, so a half-deleted item is never restorable). */
    fun deleteRemote(tree: Uri, id: String) {
        if (!repo.isValidId(id)) return
        val rem = listing(root(tree))
        listOf("cvm", "cvt", "cvd").forEach { rem["$id.$it"]?.delete() }
    }

    /** Returns (restored, failed). Items that already exist on this phone are skipped. */
    fun restore(tree: Uri, key: ByteArray, onProgress: (Int, Int) -> Unit): Pair<Int, Int> {
        val rem = listing(root(tree))
        val ids = rem.keys.filter { it.endsWith(".cvm") }.map { it.removeSuffix(".cvm") }.filter { repo.isValidId(it) }
        var ok = 0
        var bad = 0
        ids.forEachIndexed { i, id ->
            onProgress(i + 1, ids.size)
            if (repo.exists(id)) return@forEachIndexed
            try {
                val data = rem["$id.cvd"] ?: throw VaultException("content missing")
                val meta = RecoveryCode.open(key, readAll(rem["$id.cvm"]!!), RecoveryCode.itemAad(id))
                val dataIn = cr.openInputStream(data.uri) ?: throw VaultException("unreadable")
                val thumbIn = rem["$id.cvt"]?.let { cr.openInputStream(it.uri) }
                repo.importRaw(id, meta, dataIn, thumbIn)
                ok++
            } catch (e: Exception) {
                bad++
            }
        }
        return ok to bad
    }

    companion object {
        const val VERIFIER = "recovery.cvk"
        private const val MIME = "application/octet-stream"
    }
}
