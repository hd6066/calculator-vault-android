package com.calculator.app.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RecoveryCodeTest {
    private val fast = 1_000

    @Test fun generatedCodeShape() {
        val c = RecoveryCode.generate()
        assertEquals(32, c.length)
        assertTrue(c.all { it in "0123456789ABCDEFGHJKMNPQRSTVWXYZ" })
        assertFalse(c == RecoveryCode.generate())
        assertEquals(c, RecoveryCode.normalize(RecoveryCode.format(c)))
        assertEquals(8, RecoveryCode.format(c).split("-").size)
    }

    @Test fun normalizeForgivesTypingMistakes() {
        val raw = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        assertEquals(raw, RecoveryCode.normalize(" o123-4567 89abcdefghjkmnpqrstvwxyz "))
        assertEquals("1".repeat(32), RecoveryCode.normalize("I".repeat(16) + "l".repeat(16)))
        assertNull(RecoveryCode.normalize("ABC"))
        assertNull(RecoveryCode.normalize("U".repeat(32)))
    }

    @Test fun sealOpenAndTamper() {
        val key = RecoveryCode.deriveKey("A".repeat(32), ByteArray(16), fast)
        val blob = RecoveryCode.seal(key, "meta".toByteArray(), "id1".toByteArray())
        assertArrayEquals("meta".toByteArray(), RecoveryCode.open(key, blob, "id1".toByteArray()))
        try { RecoveryCode.open(key, blob, "id2".toByteArray()); fail() } catch (e: CryptoException) {}
        try { RecoveryCode.open(ByteArray(32), blob, "id1".toByteArray()); fail() } catch (e: CryptoException) {}
        val bad = blob.copyOf(); bad[20] = (bad[20].toInt() xor 1).toByte()
        try { RecoveryCode.open(key, bad, "id1".toByteArray()); fail() } catch (e: CryptoException) {}
    }

    @Test fun verifierAcceptsOnlyTheRightCode() {
        val code = RecoveryCode.generate()
        val (file, key) = RecoveryCode.makeVerifierFile(code, fast)
        assertArrayEquals(key, RecoveryCode.openVerifierFile(code, file, fast))
        assertNull(RecoveryCode.openVerifierFile(RecoveryCode.generate(), file, fast))
        assertNull(RecoveryCode.openVerifierFile(code, ByteArray(10), fast))
        assertNotNull(RecoveryCode.openVerifierFile(code, file, fast))
    }
}
