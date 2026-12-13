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
