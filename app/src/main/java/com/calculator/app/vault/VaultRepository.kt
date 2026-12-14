package com.calculator.app.vault

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/**
 * Encrypted vault on app-private storage: filesDir/vault/<id>/{data.enc, thumb.enc, meta.enc}.
 * Content: ChunkedAead with a random per-file key. meta.enc (name, type, size, the per-file key) is encrypted with
 * the Android Keystore master key. All methods block: call from Dispatchers.IO.
 * Import is a COPY: the original is never touched or deleted.
 */
class VaultRepository(private val context: Context) {
    private val root = File(context.filesDir, "vault").apply { mkdirs() }
    private val cr get() = context.contentResolver

    private class Meta(val entry: VaultEntry, val key: ByteArray)

    private class CountingInputStream(inp: InputStream) : FilterInputStream(inp) {
        var count = 0L
        override fun read(): Int { val r = super.read(); if (r >= 0) count++; return r }
        override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b, off, len); if (n > 0) count += n; return n }
    }

    private fun dir(id: String): File {
        require(ID_REGEX.matches(id)) { "bad id" }
        return File(root, id)
    }

    private fun readMeta(id: String): Meta {
        val bytes = File(dir(id), "meta.enc").readBytes()
        val j = JSONObject(String(KeystoreCipher.decrypt(bytes), Charsets.UTF_8))
        val entry = VaultEntry(
            id = id, name = j.getString("name"), mime = j.getString("mime"), size = j.getLong("size"),
            kind = VaultKind.valueOf(j.getString("kind")), addedAt = j.getLong("added"), hasThumb = j.optBoolean("thumb"),
        )
        return Meta(entry, Base64.getDecoder().decode(j.getString("key")))
    }

    fun list(): List<VaultEntry> {
        val dirs = root.listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { d -> runCatching { readMeta(d.name).entry }.getOrNull() }.sortedByDescending { it.addedAt }
    }

    fun import(uri: Uri, kind: VaultKind, verify: Boolean = false): VaultEntry {
        val id = UUID.randomUUID().toString()
        val d = dir(id).apply { mkdirs() }
        try {
            val name = (displayName(uri) ?: "item").take(120)
            val mime = cr.getType(uri) ?: "application/octet-stream"
            val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
            var size = 0L
            val md = MessageDigest.getInstance("SHA-256")
            (cr.openInputStream(uri) ?: throw VaultException("Cannot open the selected file.")).use { raw ->
                val counting = CountingInputStream(raw)
                File(d, "data.enc").outputStream().buffered().use { out -> ChunkedAead.encrypt(key, DigestInputStream(counting, md), out) }
                size = counting.count
            }
            if (verify) {
                // Read the stored copy back, decrypt it and compare its hash with the original's, before anyone may delete the original.
                val check = MessageDigest.getInstance("SHA-256")
                val sink = object : OutputStream() {
                    override fun write(b: Int) { check.update(b.toByte()) }
                    override fun write(b: ByteArray, off: Int, len: Int) { check.update(b, off, len) }
                }
                File(d, "data.enc").inputStream().buffered().use { ChunkedAead.decrypt(key, it, sink) }
                if (!MessageDigest.isEqual(md.digest(), check.digest())) throw VaultException("The stored copy did not match the original.")
            }
            var hasThumb = false
            if (kind == VaultKind.PHOTO) {
                val thumb = runCatching { makeThumb(uri) }.getOrNull()
                if (thumb != null) {
                    File(d, "thumb.enc").outputStream().buffered().use { out -> ChunkedAead.encrypt(key, ByteArrayInputStream(thumb), out) }
                    hasThumb = true
                }
            }
            val added = System.currentTimeMillis()
            val json = JSONObject().put("name", name).put("mime", mime).put("size", size).put("kind", kind.name)
                .put("added", added).put("thumb", hasThumb).put("key", Base64.getEncoder().encodeToString(key))
            // meta.enc is written LAST: a folder without it is an unfinished import and is ignored.
            File(d, "meta.enc").writeBytes(KeystoreCipher.encrypt(json.toString().toByteArray(Charsets.UTF_8)))
            return VaultEntry(id, name, mime, size, kind, added, hasThumb)
        } catch (e: Exception) {
            d.deleteRecursively()
            throw e
        }
    }

    fun thumbnailBytes(id: String): ByteArray? {
        val m = readMeta(id)
        val f = File(dir(id), "thumb.enc")
        if (!m.entry.hasThumb || !f.exists()) return null
        val out = ByteArrayOutputStream()
        f.inputStream().buffered().use { ChunkedAead.decrypt(m.key, it, out) }
        return out.toByteArray()
    }

    /** Whole decrypted content in memory. Only for previews; refuses files above [limit]. */
    fun contentBytes(id: String, limit: Long = 48L * 1024 * 1024): ByteArray {
        val m = readMeta(id)
        if (m.entry.size > limit) throw VaultException("Too large to preview. Use Export.")
        val out = ByteArrayOutputStream()
        File(dir(id), "data.enc").inputStream().buffered().use { ChunkedAead.decrypt(m.key, it, out) }
        return out.toByteArray()
    }

    /** Writes the DECRYPTED content to [target] (chosen by the user). The exported copy is not protected. */
    fun exportTo(id: String, target: Uri) {
        val m = readMeta(id)
        val out = cr.openOutputStream(target, "w") ?: throw VaultException("Cannot write to the chosen location.")
        out.buffered().use { o -> File(dir(id), "data.enc").inputStream().buffered().use { ChunkedAead.decrypt(m.key, it, o) } }
    }

    fun isValidId(id: String) = ID_REGEX.matches(id)
    fun exists(id: String) = isValidId(id) && File(dir(id), "meta.enc").exists()
    fun dataFile(id: String): File = File(dir(id), "data.enc")
    fun thumbFile(id: String): File? = File(dir(id), "thumb.enc").takeIf { it.exists() }
    fun metaPlain(id: String): ByteArray = KeystoreCipher.decrypt(File(dir(id), "meta.enc").readBytes())

    /** Recreates an item from a Safe Copy: already-encrypted content is copied as is, metadata is re-wrapped with this phone's Keystore key. */
    fun importRaw(id: String, metaPlain: ByteArray, data: InputStream, thumb: InputStream?) {
        val d = dir(id).apply { mkdirs() }
        try {
            val j = JSONObject(String(metaPlain, Charsets.UTF_8))
            require(Base64.getDecoder().decode(j.getString("key")).size == 32) { "bad key" }
            VaultKind.valueOf(j.getString("kind"))
            j.getString("name"); j.getLong("size"); j.getLong("added")
            data.use { i -> File(d, "data.enc").outputStream().buffered().use { o -> i.copyTo(o) } }
            thumb?.use { i -> File(d, "thumb.enc").outputStream().buffered().use { o -> i.copyTo(o) } }
            File(d, "meta.enc").writeBytes(KeystoreCipher.encrypt(metaPlain))
        } catch (e: Exception) {
            d.deleteRecursively()
            throw e
        }
    }

    /** Random-access decrypting reader for in-app video playback. Close it when done. */
    fun openRandomAccess(id: String): RandomAccessReader {
        val m = readMeta(id)
        return RandomAccessReader(m.key, File(dir(id), "data.enc"))
    }

    fun delete(id: String) {
        dir(id).deleteRecursively()
    }

    private fun makeThumb(uri: Uri): ByteArray? {
        val bmp = ImageUtil.decode({ cr.openInputStream(uri) }, 320) ?: return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun displayName(uri: Uri): String? =
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private companion object {
        val ID_REGEX = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    }
}
