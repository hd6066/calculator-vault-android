package com.calculator.app.vault

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Recovery code for the Safe Copy: 160 random bits shown as 32 characters (Crockford base32, no I/L/O/U).
 * A key is derived from the code with PBKDF2 and encrypts the per-item metadata kept in the safe folder.
 * The code itself is never stored on the phone. Pure JVM so it is unit tested.
 */
object RecoveryCode {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val ITERATIONS = 210_000
    private val MAGIC = "CVK1".toByteArray(Charsets.US_ASCII)
    private val PROOF = "CALCULATOR-SAFE-COPY-OK".toByteArray(Charsets.US_ASCII)
    private val AAD_VERIFIER = "verifier".toByteArray(Charsets.US_ASCII)

    fun generate(): String {
        val bytes = ByteArray(20).also { SecureRandom().nextBytes(it) }
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                sb.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        return sb.toString()
    }

    fun format(raw: String): String = raw.chunked(4).joinToString("-")

    /** Accepts lower case, spaces and hyphens; maps O->0 and I/L->1. Returns the 32-character code or null. */
    fun normalize(input: String): String? {
        val s = input.uppercase().filter { it.isLetterOrDigit() }.map {
            when (it) { 'O' -> '0'; 'I', 'L' -> '1'; else -> it }
        }.joinToString("")
        return if (s.length == 32 && s.all { it in ALPHABET }) s else null
    }

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun deriveKey(code: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(code.toCharArray(), salt, iterations, 256)).encoded

    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return nonce + c.doFinal(plain)
    }

    fun open(key: ByteArray, blob: ByteArray, aad: ByteArray): ByteArray {
        if (blob.size < 12 + 16) throw CryptoException("Damaged data.")
        try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, blob, 0, 12))
            c.updateAAD(aad)
            return c.doFinal(blob, 12, blob.size - 12)
        } catch (e: GeneralSecurityException) {
            throw CryptoException("Wrong key or damaged data.")
        }
    }

    /** File kept in the safe folder: lets a restore check the recovery code before touching anything. Returns (file bytes, key). */
    fun makeVerifierFile(code: String, iterations: Int = ITERATIONS): Pair<ByteArray, ByteArray> {
        val salt = newSalt()
        val key = deriveKey(code, salt, iterations)
        return (MAGIC + salt + seal(key, PROOF, AAD_VERIFIER)) to key
    }

    /** The key if [code] is right for this verifier file, otherwise null. */
    fun openVerifierFile(code: String, file: ByteArray, iterations: Int = ITERATIONS): ByteArray? {
        if (file.size < 4 + 16 + 12 + 16 || !file.copyOfRange(0, 4).contentEquals(MAGIC)) return null
        val key = deriveKey(code, file.copyOfRange(4, 20), iterations)
        return try {
            if (open(key, file.copyOfRange(20, file.size), AAD_VERIFIER).contentEquals(PROOF)) key else null
        } catch (e: CryptoException) {
            null
        }
    }

    fun itemAad(id: String): ByteArray = id.toByteArray(Charsets.US_ASCII)
}
