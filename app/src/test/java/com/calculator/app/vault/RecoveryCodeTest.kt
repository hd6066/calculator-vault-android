package com.calculator.app.vault

import com.calculator.app.vault.RecoveryCode.Kind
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

    @Test fun strongCodeShape() {
        val c = RecoveryCode.generate()
        assertEquals(32, c.length)
        assertTrue(c.all { it in "0123456789ABCDEFGHJKMNPQRSTVWXYZ" })
        assertFalse(c == RecoveryCode.generate())
        assertEquals(c, RecoveryCode.normalize(RecoveryCode.format(c)))
    }

    @Test fun strongNormalizeForgivesTypingMistakes() {
        assertEquals("0123456789ABCDEFGHJKMNPQRSTVWXYZ", RecoveryCode.normalize(" o123-4567 89abcdefghjkmnpqrstvwxyz "))
        assertNull(RecoveryCode.normalize("ABC"))
        assertNull(RecoveryCode.normalize("U".repeat(32)))
    }

    @Test fun numericGenerationAndRules() {
        for (n in 6..10) {
            val c = RecoveryCode.generateNumeric(n)
            assertEquals(n, c.length)
            assertTrue(c.all { it in '0'..'9' })
            assertFalse(RecoveryCode.isWeakNumeric(c))
        }
        try { RecoveryCode.generateNumeric(5); fail() } catch (e: IllegalArgumentException) {}
        try { RecoveryCode.generateNumeric(11); fail() } catch (e: IllegalArgumentException) {}
    }

    @Test fun weakNumbersAreRejected() {
        for (w in listOf("000000", "111111", "123456", "654321", "12345678", "1234567890", "121212", "123123", "5555555555", "987654")) {
            assertTrue(w, RecoveryCode.isWeakNumeric(w))
        }
        for (ok in listOf("482915", "73920461", "9035718264")) assertFalse(ok, RecoveryCode.isWeakNumeric(ok))
    }

    @Test fun parseInputRecognisesBothKinds() {
        assertEquals(RecoveryCode.Parsed("482915", Kind.NUMERIC), RecoveryCode.parseInput("482 915"))
        assertEquals(RecoveryCode.Parsed("4829150731", Kind.NUMERIC), RecoveryCode.parseInput("482-915-0731"))
        assertNull(RecoveryCode.parseInput("48291"))        // 5 digits
        assertNull(RecoveryCode.parseInput("48291507312"))  // 11 digits
        assertNull(RecoveryCode.parseInput("48A915"))       // letters in a short code
        val strong = RecoveryCode.generate()
        assertEquals(RecoveryCode.Parsed(strong, Kind.STRONG), RecoveryCode.parseInput(RecoveryCode.format(strong)))
    }

    @Test fun displayFormats() {
        assertEquals("482 915 073 1", RecoveryCode.display("4829150731", Kind.NUMERIC))
        assertEquals(8, RecoveryCode.display(RecoveryCode.generate(), Kind.STRONG).split("-").size)
    }

    @Test fun sealOpenAndTamper() {
        val key = RecoveryCode.deriveKey("A".repeat(32), ByteArray(16), fast)
        val blob = RecoveryCode.seal(key, "meta".toByteArray(), "id1".toByteArray())
        assertArrayEquals("meta".toByteArray(), RecoveryCode.open(key, blob, "id1".toByteArray()))
        try { RecoveryCode.open(key, blob, "id2".toByteArray()); fail() } catch (e: CryptoException) {}
        try { RecoveryCode.open(ByteArray(32), blob, "id1".toByteArray()); fail() } catch (e: CryptoException) {}
    }

    @Test fun verifierV2ForBothKinds() {
        for ((code, kind) in listOf("482915" to Kind.NUMERIC, RecoveryCode.generate() to Kind.STRONG)) {
            val (file, key) = RecoveryCode.makeVerifierFile(code, kind, fast)
            assertEquals(76, file.size)
            assertEquals(kind, RecoveryCode.verifierKind(file))
            val ok = RecoveryCode.checkVerifierFile(code, file)
            assertTrue(ok is RecoveryCode.VerifierCheck.Ok)
            assertArrayEquals(key, (ok as RecoveryCode.VerifierCheck.Ok).key)
            assertTrue(RecoveryCode.checkVerifierFile("000001", file) === RecoveryCode.VerifierCheck.WrongCode)
        }
    }

    @Test fun legacyFilesStillWork() {
        val code = RecoveryCode.generate()
        val (file, key) = RecoveryCode.makeLegacyVerifierFile(code)
        assertEquals(71, file.size)
        assertEquals(Kind.STRONG, RecoveryCode.verifierKind(file))
        assertArrayEquals(key, RecoveryCode.openVerifierFile(code, file))
        assertNull(RecoveryCode.openVerifierFile(RecoveryCode.generate(), file))
    }

    @Test fun damagedFilesAreDetected() {
        val (file, _) = RecoveryCode.makeVerifierFile("482915", Kind.NUMERIC, fast)
        assertTrue(RecoveryCode.checkVerifierFile("482915", file.copyOf(40)) === RecoveryCode.VerifierCheck.Damaged)
        assertTrue(RecoveryCode.checkVerifierFile("482915", ByteArray(0)) === RecoveryCode.VerifierCheck.Damaged)
        val badRounds = file.copyOf(); badRounds[5] = 0x7F // absurd iteration count must not be accepted
        assertTrue(RecoveryCode.checkVerifierFile("482915", badRounds) === RecoveryCode.VerifierCheck.Damaged)
        assertNotNull(RecoveryCode.verifierKind(file))
    }

    @Test fun oneLookAlikeMistakeCanBeFound() {
        val code = "5".repeat(10) + "2".repeat(11) + "A".repeat(11)
        val typed = "S" + code.substring(1)
        assertTrue(code in RecoveryCode.candidateFixes(typed))
    }
}
