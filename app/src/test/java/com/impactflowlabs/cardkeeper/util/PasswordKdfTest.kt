package com.impactflowlabs.cardkeeper.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayInputStream
import java.io.InputStream

class PasswordKdfTest {

    @Test
    fun `default iterations is OWASP 600000`() {
        assertThat(PasswordKdf.DEFAULT_ITERATIONS).isEqualTo(600_000)
    }

    @Test
    fun `deriveAesKey is deterministic for same salt and distinct across salts`() {
        val salt1 = ByteArray(PasswordKdf.SALT_LENGTH_BYTES) { it.toByte() }
        val salt2 = ByteArray(PasswordKdf.SALT_LENGTH_BYTES) { (it + 1).toByte() }

        val k1a = PasswordKdf.deriveAesKey("Kards@2026", salt1, iterations = 1_000)
        val k1b = PasswordKdf.deriveAesKey("Kards@2026", salt1, iterations = 1_000)
        val k2 = PasswordKdf.deriveAesKey("Kards@2026", salt2, iterations = 1_000)

        assertThat(k1a.encoded).hasLength(32)
        assertThat(k1a.encoded).isEqualTo(k1b.encoded)
        assertThat(k1a.encoded).isNotEqualTo(k2.encoded)
    }

    @Test
    fun `deriveAesKey and validators reject invalid parameters`() {
        val validSalt = PasswordKdf.generateSalt()
        assertThrows<IllegalArgumentException> {
            PasswordKdf.deriveAesKey("", validSalt, iterations = 1_000)
        }
        assertThrows<IllegalArgumentException> {
            PasswordKdf.deriveAesKey("Kards@2026", ByteArray(8), iterations = 1_000)
        }
        assertThrows<IllegalArgumentException> {
            PasswordKdf.deriveAesKey("Kards@2026", validSalt, iterations = 999)
        }
        assertThrows<IllegalArgumentException> {
            PasswordKdf.deriveAesKey("Kards@2026", validSalt, iterations = 2_000_001)
        }
        assertThrows<IllegalArgumentException> {
            PasswordKdf.validateSaltAndIv(validSalt, ByteArray(8))
        }
    }

    @Test
    fun `readFully reads across short chunked reads and returns false on EOF`() {
        val source = ByteArray(16) { it.toByte() }
        val chunked = object : InputStream() {
            private var pos = 0
            override fun read(): Int = if (pos < source.size) source[pos++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= source.size) return -1
                val count = minOf(3, len, source.size - pos)
                System.arraycopy(source, pos, b, off, count)
                pos += count
                return count
            }
        }
        val dest = ByteArray(16)
        assertThat(PasswordKdf.readFully(chunked, dest)).isTrue()
        assertThat(dest).isEqualTo(source)

        val tooShort = ByteArray(16)
        assertThat(PasswordKdf.readFully(ByteArrayInputStream(ByteArray(5)), tooShort)).isFalse()
    }
}
