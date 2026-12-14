package com.calculator.app.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Random

class RandomAccessTest {
    private val key = ByteArray(32) { (it * 7).toByte() }
    private val cs = 1024

    private fun encryptedFile(data: ByteArray): File {
        val f = File.createTempFile("cve", ".enc")
        f.deleteOnExit()
        f.outputStream().use { ChunkedAead.encrypt(key, ByteArrayInputStream(data), it, cs) }
        return f
    }

    private fun readRange(r: RandomAccessReader, pos: Long, len: Int): ByteArray {
        val out = ByteArray(len)
        var done = 0
        while (done < len) {
            val n = r.read(pos + done, out, done, len - done)
            if (n <= 0) break
            done += n
        }
        return out.copyOf(done)
    }

    @Test fun matchesPlainDataForRandomRanges() {
        val rnd = Random(42)
        for (size in listOf(0, 1, cs - 1, cs, cs + 1, 3 * cs, 5 * cs + 123)) {
            val data = ByteArray(size).also { rnd.nextBytes(it) }
            RandomAccessReader(key, encryptedFile(data)).use { r ->
                assertEquals(size.toLong(), r.plainSize)
                repeat(40) {
                    if (size > 0) {
                        val pos = rnd.nextInt(size)
                        val len = 1 + rnd.nextInt(3000)
                        val expected = data.copyOfRange(pos, minOf(size, pos + len))
                        assertArrayEquals("size $size pos $pos len $len", expected, readRange(r, pos.toLong(), len))
                    }
                }
                assertEquals(-1, r.read(size.toLong(), ByteArray(4), 0, 4))
            }
        }
    }

    @Test fun tamperedChunkIsDetected() {
        val data = ByteArray(3 * cs) { it.toByte() }
        val f = encryptedFile(data)
        val bytes = f.readBytes(); bytes[16 + (cs + 16) + 5] = (bytes[16 + (cs + 16) + 5].toInt() xor 1).toByte(); f.writeBytes(bytes)
        RandomAccessReader(key, f).use { r ->
            assertEquals(cs, readRange(r, 0, cs).size) // first chunk is fine
            try { readRange(r, cs.toLong(), 10); fail() } catch (e: CryptoException) {}
        }
    }

    @Test fun truncatedFileIsRejectedOrDetected() {
        val f = encryptedFile(ByteArray(3 * cs + 10) { it.toByte() })
        val bytes = f.readBytes()
        f.writeBytes(bytes.copyOf(16 + (cs + 16) * 2)) // cut at a chunk boundary
        try {
            RandomAccessReader(key, f).use { r -> readRange(r, 2L * cs - 1, 1) } // last chunk was sealed as "not last"
            fail()
        } catch (e: CryptoException) {}
    }
}
