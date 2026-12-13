package com.calculator.app.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ChunkedAeadTest {
    private val key = ByteArray(32) { it.toByte() }
    private val cs = 1024

    private fun enc(data: ByteArray, k: ByteArray = key): ByteArray {
        val o = ByteArrayOutputStream()
        ChunkedAead.encrypt(k, ByteArrayInputStream(data), o, cs)
        return o.toByteArray()
    }

    private fun dec(blob: ByteArray, k: ByteArray = key): ByteArray {
        val o = ByteArrayOutputStream()
        ChunkedAead.decrypt(k, ByteArrayInputStream(blob), o)
        return o.toByteArray()
    }

    private fun data(n: Int) = ByteArray(n) { (it * 31 + 7).toByte() }

    private fun expectFail(block: () -> Unit) {
        try { block() } catch (e: CryptoException) { return }
        fail("expected CryptoException")
    }

    @Test fun roundTripVariousSizes() {
        for (n in listOf(0, 1, cs - 1, cs, cs + 1, 3 * cs, 3 * cs + 17)) {
            assertArrayEquals("size $n", data(n), dec(enc(data(n))))
        }
    }

    @Test fun ciphertextIsRandomizedAndHidesContent() {
        assertFalse(enc(data(100)).contentEquals(enc(data(100))))
        val e = enc("TOP-SECRET-PHOTO".toByteArray())
        assertFalse(String(e, Charsets.ISO_8859_1).contains("TOP-SECRET"))
    }

    @Test fun wrongKeyFails() = expectFail { dec(enc(data(500)), ByteArray(32) { 9 }) }

    @Test fun bitFlipFails() {
        val e = enc(data(3 * cs)); e[16 + 5] = (e[16 + 5].toInt() xor 1).toByte()
        expectFail { dec(e) }
    }

    @Test fun truncationAtChunkBoundaryFails() {
        val e = enc(data(3 * cs + 10))
        expectFail { dec(e.copyOf(16 + (cs + 16) * 2)) }
    }

    @Test fun appendedBytesFail() = expectFail { dec(enc(data(10)) + byteArrayOf(1, 2, 3, 4, 5)) }

    @Test fun headerTamperFails() {
        val a = enc(data(50)); a[0] = 'X'.code.toByte()
        expectFail { dec(a) }
        val b = enc(data(50)); b[9] = (b[9].toInt() xor 1).toByte()
        expectFail { dec(b) }
    }

    @Test fun emptyInputFails() = expectFail { dec(ByteArray(0)) }
}
