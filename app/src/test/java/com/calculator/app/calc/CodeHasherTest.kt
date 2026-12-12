package com.calculator.app.calc

import com.calculator.app.data.CodeHasher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeHasherTest {
    private val iter = 1_000 // fast for tests; the app uses CodeHasher.ITERATIONS

    @Test fun formatValidation() {
        assertTrue(CodeHasher.isValidFormat("1234"))
        assertTrue(CodeHasher.isValidFormat("12345678"))
        assertFalse(CodeHasher.isValidFormat("123"))
        assertFalse(CodeHasher.isValidFormat("123456789"))
        assertFalse(CodeHasher.isValidFormat("12a4"))
        assertFalse(CodeHasher.isValidFormat(""))
    }

    @Test fun matchesOnlyTheRightCode() {
        val salt = CodeHasher.newSalt()
        val h = CodeHasher.hash("482915", salt, iter)
        assertTrue(CodeHasher.matches("482915", salt, h, iter))
        assertFalse(CodeHasher.matches("482916", salt, h, iter))
    }

    @Test fun saltChangesHash() {
        val a = CodeHasher.hash("482915", CodeHasher.newSalt(), iter)
        val b = CodeHasher.hash("482915", CodeHasher.newSalt(), iter)
        assertFalse(a.contentEquals(b))
    }

    @Test fun hashIsDeterministicForSameSalt() {
        val salt = CodeHasher.newSalt()
        assertArrayEquals(CodeHasher.hash("0000", salt, iter), CodeHasher.hash("0000", salt, iter))
    }
}
