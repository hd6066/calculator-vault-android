package com.calculator.app.vault

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Recovery code for the Safe Copy. Two kinds, the user chooses:
 *  - STRONG: 160 random bits shown as 32 characters (Crockford base32). Cannot be guessed.
 *  - NUMERIC: 6 to 10 digits, generated for the user or typed by the user. Easier to keep, but anyone who obtains a copy of the
 *    safe folder can try all numbers offline, so a much heavier key derivation (2,000,000 PBKDF2 rounds) is used for it.
 * A key derived from the code encrypts the per-item metadata kept in the safe folder. The code is never stored on the phone.
 * Pure JVM so it is unit tested.
 */
object RecoveryCode {
    enum class Kind { STRONG, NUMERIC }
    data class Parsed(val code: String, val kind: Kind)

    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val ITERATIONS_STRONG = 210_000
    const val ITERATIONS_NUMERIC = 2_000_000
    private const val MIN_ITERATIONS = 1_000
    private const val MAX_ITERATIONS = 5_000_000
    const val NUMERIC_MIN = 6
    const val NUMERIC_MAX = 10

    private val MAGIC1 = "CVK1".toByteArray(Charsets.US_ASCII) // old files: strong code, 210,000 rounds, 71 bytes
    private val MAGIC2 = "CVK2".toByteArray(Charsets.US_ASCII) // new files: kind + rounds stored in the header, 76 bytes
    private val PROOF = "CALCULATOR-SAFE-COPY-OK".toByteArray(Charsets.US_ASCII)
    private val AAD_VERIFIER = "verifier".toByteArray(Charsets.US_ASCII)
    private val COMMON = setOf(
        "123456", "1234567", "12345678", "123456789", "1234567890", "0123456789", "654321", "987654", "147258", "258369",
        "147258369", "112233", "123123", "123321", "520520", "159753", "789456", "696969",
    )

    fun iterationsFor(kind: Kind) = if (kind == Kind.STRONG) ITERATIONS_STRONG else ITERATIONS_NUMERIC

    // ---------- strong code ----------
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

    /** Accepts lower case, spaces and hyphens; maps O->0 and I/L->1. Returns the 32-character strong code or null. */
    fun normalize(input: String): String? {
        val s = input.uppercase().filter { it.isLetterOrDigit() }.map {
            when (it) { 'O' -> '0'; 'I', 'L' -> '1'; else -> it }
        }.joinToString("")
        return if (s.length == 32 && s.all { it in ALPHABET }) s else null
    }

    // ---------- numeric code ----------
    fun generateNumeric(length: Int): String {
        require(length in NUMERIC_MIN..NUMERIC_MAX) { "length must be 6..10" }
        val rnd = SecureRandom()
        while (true) {
            val c = buildString { repeat(length) { append(('0' + rnd.nextInt(10))) } }
            if (!isWeakNumeric(c)) return c
        }
    }

    /** True for numbers that are trivially guessable: one repeated digit, simple sequences, repeated blocks, very common PINs. */
    fun isWeakNumeric(code: String): Boolean {
        if (code.isEmpty()) return true
        if (code.all { it == code[0] }) return true
        val diffs = code.zipWithNext { a, b -> b - a }
        if (diffs.all { it == 1 } || diffs.all { it == -1 }) return true
        if (code in COMMON) return true
        for (p in 1..code.length / 2) {
            if (code.length % p == 0 && code == code.take(p).repeat(code.length / p)) return true
        }
        return false
    }

    // ---------- reading what the user typed ----------
    /** Strong code (32 letters/digits) or numeric code (6-10 digits). Spaces and hyphens are ignored. */
    fun parseInput(input: String): Parsed? {
        normalize(input)?.let { return Parsed(it, Kind.STRONG) }
        val digits = input.filter { !it.isWhitespace() && it != '-' }
        if (digits.length in NUMERIC_MIN..NUMERIC_MAX && digits.all { it in '0'..'9' }) return Parsed(digits, Kind.NUMERIC)
        return null
    }

    /** How the code is shown on screen. */
    fun display(code: String, kind: Kind): String = if (kind == Kind.STRONG) format(code) else code.chunked(3).joinToString(" ")

    // ---------- keys and sealing ----------
    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun deriveKey(code: String, salt: ByteArray, iterations: Int): ByteArray =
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

    fun itemAad(id: String): ByteArray = id.toByteArray(Charsets.US_ASCII)

    // ---------- verifier file (recovery.cvk) ----------
    private val LEGACY_SIZE: Int get() = 4 + 16 + 12 + PROOF.size + 16
    private val V2_SIZE: Int get() = 9 + 16 + 12 + PROOF.size + 16

    private class VerifierInfo(val kind: Kind, val iterations: Int, val salt: ByteArray, val sealed: ByteArray)

    private fun parseVerifier(file: ByteArray): VerifierInfo? {
        if (file.size == LEGACY_SIZE && file.copyOfRange(0, 4).contentEquals(MAGIC1)) {
            return VerifierInfo(Kind.STRONG, ITERATIONS_STRONG, file.copyOfRange(4, 20), file.copyOfRange(20, file.size))
        }
        if (file.size == V2_SIZE && file.copyOfRange(0, 4).contentEquals(MAGIC2)) {
            val kindIndex = file[4].toInt()
            if (kindIndex !in Kind.entries.indices) return null
            val rounds = ByteBuffer.wrap(file, 5, 4).int
            if (rounds !in MIN_ITERATIONS..MAX_ITERATIONS) return null
            return VerifierInfo(Kind.entries[kindIndex], rounds, file.copyOfRange(9, 25), file.copyOfRange(25, file.size))
        }
        return null
    }

    /** Which kind of code this safe folder was created with, or null if the file is damaged. */
    fun verifierKind(file: ByteArray): Kind? = parseVerifier(file)?.kind

    /** Expected size text for messages. */
    val EXPECTED_SIZES: String get() = "$LEGACY_SIZE or $V2_SIZE"

    /** File kept in the safe folder: lets a restore check the code before touching anything. Returns (file bytes, key). */
    fun makeVerifierFile(code: String, kind: Kind, iterations: Int = iterationsFor(kind)): Pair<ByteArray, ByteArray> {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS)
        val salt = newSalt()
        val key = deriveKey(code, salt, iterations)
        val head = ByteBuffer.allocate(9).put(MAGIC2).put(kind.ordinal.toByte()).putInt(iterations).array()
        return (head + salt + seal(key, PROOF, AAD_VERIFIER)) to key
    }

    /** Only for tests: the format written by version 0.6.x. */
    internal fun makeLegacyVerifierFile(code: String): Pair<ByteArray, ByteArray> {
        val salt = newSalt()
        val key = deriveKey(code, salt, ITERATIONS_STRONG)
        return (MAGIC1 + salt + seal(key, PROOF, AAD_VERIFIER)) to key
    }

    sealed class VerifierCheck {
        class Ok(val key: ByteArray) : VerifierCheck()
        object WrongCode : VerifierCheck()
        object Damaged : VerifierCheck()
    }

    /** Tells "wrong code" apart from "the recovery file itself is damaged / not ours". The key derivation settings come from the file. */
    fun checkVerifierFile(code: String, file: ByteArray): VerifierCheck {
        val v = parseVerifier(file) ?: return VerifierCheck.Damaged
        val key = deriveKey(code, v.salt, v.iterations)
        return try {
            if (open(key, v.sealed, AAD_VERIFIER).contentEquals(PROOF)) VerifierCheck.Ok(key) else VerifierCheck.WrongCode
        } catch (e: CryptoException) {
            VerifierCheck.WrongCode
        }
    }

    fun openVerifierFile(code: String, file: ByteArray): ByteArray? =
        (checkVerifierFile(code, file) as? VerifierCheck.Ok)?.key

    private val LOOKALIKES = mapOf(
        '5' to 'S', 'S' to '5', '2' to 'Z', 'Z' to '2', '8' to 'B', 'B' to '8', '6' to 'G', 'G' to '6', '0' to 'D', 'D' to '0',
    )

    /** Strong codes only: codes that differ by ONE easily misread character (5/S, 2/Z, 8/B, 6/G, 0/D). */
    fun candidateFixes(code: String): List<String> =
        code.indices.mapNotNull { i -> LOOKALIKES[code[i]]?.let { code.substring(0, i) + it + code.substring(i + 1) } }
}
