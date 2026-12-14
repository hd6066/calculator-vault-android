package com.calculator.app.vault

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CryptoException(message: String) : Exception(message)

/**
 * Streaming authenticated encryption (AES-256-GCM in independent chunks) so large videos never sit in memory.
 *
 * Format: "CVE1" | chunkSize(int) | noncePrefix(8) | chunk* where each chunk = ciphertext + 16-byte tag.
 * Nonce = noncePrefix(8) + chunkIndex(4). AAD = header + 1 byte "this is the last chunk", which makes truncation,
 * reordering and appended data fail authentication. Use a fresh random 32-byte key per file.
 * Pure JVM (javax.crypto only) so it is unit tested.
 */
object ChunkedAead {
    const val DEFAULT_CHUNK = 64 * 1024
    private const val MAX_CHUNK = 4 * 1024 * 1024
    private const val TAG = 16
    private const val HEADER_SIZE = 16
    private val MAGIC = "CVE1".toByteArray(Charsets.US_ASCII)

    fun encrypt(key: ByteArray, input: InputStream, output: OutputStream, chunkSize: Int = DEFAULT_CHUNK) {
        require(key.size == 32) { "key must be 32 bytes" }
        require(chunkSize in 1024..MAX_CHUNK) { "bad chunk size" }
        val prefix = ByteArray(8).also { SecureRandom().nextBytes(it) }
        val header = ByteBuffer.allocate(HEADER_SIZE).put(MAGIC).putInt(chunkSize).put(prefix).array()
        output.write(header)
        var cur = readFully(input, chunkSize)
        var idx = 0
        while (true) {
            val next = if (cur.size == chunkSize) readFully(input, chunkSize) else ByteArray(0)
            val last = next.isEmpty()
            output.write(crypt(Cipher.ENCRYPT_MODE, key, header, prefix, idx, last, cur))
            if (last) break
            cur = next
            idx++
        }
    }

    fun decrypt(key: ByteArray, input: InputStream, output: OutputStream) {
        require(key.size == 32) { "key must be 32 bytes" }
        val header = readFully(input, HEADER_SIZE)
        if (header.size != HEADER_SIZE || !header.copyOfRange(0, 4).contentEquals(MAGIC)) {
            throw CryptoException("Not a vault file.")
        }
        val chunkSize = ByteBuffer.wrap(header, 4, 4).int
        if (chunkSize !in 1024..MAX_CHUNK) throw CryptoException("Damaged file header.")
        val prefix = header.copyOfRange(8, 16)
        val encSize = chunkSize + TAG
        var cur = readFully(input, encSize)
        var idx = 0
        while (true) {
            val next = if (cur.size == encSize) readFully(input, encSize) else ByteArray(0)
            val last = next.isEmpty()
            if (cur.size < TAG) throw CryptoException("File is truncated.")
            output.write(crypt(Cipher.DECRYPT_MODE, key, header, prefix, idx, last, cur))
            if (last) break
            cur = next
            idx++
        }
    }

    /** Decrypts one chunk; used by [RandomAccessReader]. */
    fun decryptChunk(key: ByteArray, header: ByteArray, prefix: ByteArray, index: Int, last: Boolean, data: ByteArray): ByteArray =
        crypt(Cipher.DECRYPT_MODE, key, header, prefix, index, last, data)

    private fun crypt(mode: Int, key: ByteArray, header: ByteArray, prefix: ByteArray, idx: Int, last: Boolean, data: ByteArray): ByteArray {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val nonce = ByteBuffer.allocate(12).put(prefix).putInt(idx).array()
            cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(header)
            cipher.updateAAD(byteArrayOf(if (last) 1 else 0))
            return cipher.doFinal(data)
        } catch (e: GeneralSecurityException) {
            throw CryptoException("Data is corrupted, was tampered with, or the key is wrong.")
        }
    }

    private fun readFully(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) break
            off += r
        }
        return if (off == n) buf else buf.copyOf(off)
    }
}

/**
 * Random-access reader over a file written by [ChunkedAead.encrypt]: lets a video player seek without decrypting the
 * whole file. Only the chunk that is needed (64 KB) is decrypted and the last one is cached. Thread-safe.
 */
class RandomAccessReader(private val key: ByteArray, file: java.io.File) : java.io.Closeable {
    private val raf = java.io.RandomAccessFile(file, "r")
    private val header = ByteArray(16)
    private val prefix: ByteArray
    private val chunkSize: Int
    private val encSize: Int
    private val totalChunks: Long
    val plainSize: Long
    private var cachedIndex = -1L
    private var cached = ByteArray(0)

    init {
        try {
            raf.seek(0)
            raf.readFully(header)
        } catch (e: java.io.IOException) {
            raf.close()
            throw CryptoException("File is truncated.")
        }
        if (!header.copyOfRange(0, 4).contentEquals("CVE1".toByteArray(Charsets.US_ASCII))) { raf.close(); throw CryptoException("Not a vault file.") }
        chunkSize = ByteBuffer.wrap(header, 4, 4).int
        if (chunkSize !in 1024..(4 * 1024 * 1024)) { raf.close(); throw CryptoException("Damaged file header.") }
        prefix = header.copyOfRange(8, 16)
        encSize = chunkSize + 16
        val body = raf.length() - 16
        val full = body / encSize
        val rem = body % encSize
        if (body < 16 || rem in 1..15) { raf.close(); throw CryptoException("File is damaged.") }
        totalChunks = full + (if (rem > 0) 1 else 0)
        plainSize = full * chunkSize + (if (rem > 0) rem - 16 else 0)
    }

    private fun chunk(i: Long): ByteArray {
        if (i == cachedIndex) return cached
        val offset = 16L + i * encSize
        val last = i == totalChunks - 1
        val n = if (last) (raf.length() - offset).toInt() else encSize
        val buf = ByteArray(n)
        raf.seek(offset)
        raf.readFully(buf)
        val plain = ChunkedAead.decryptChunk(key, header, prefix, i.toInt(), last, buf)
        cachedIndex = i
        cached = plain
        return plain
    }

    /** Returns the number of bytes read, 0 for an empty request, or -1 at the end of the file. */
    @Synchronized
    fun read(position: Long, dst: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (position < 0 || position >= plainSize) return -1
        val end = minOf(plainSize, position + len)
        var pos = position
        var written = 0
        while (pos < end) {
            val ci = pos / chunkSize
            val c = chunk(ci)
            val inChunk = (pos - ci * chunkSize).toInt()
            val n = minOf(c.size - inChunk, (end - pos).toInt())
            System.arraycopy(c, inChunk, dst, off + written, n)
            pos += n
            written += n
        }
        return written
    }

    @Synchronized
    override fun close() {
        raf.close()
    }
}
