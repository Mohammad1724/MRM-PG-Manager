package com.mrm.pgmanager.utils

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFileCodecTest {
    @Test fun `new encrypted backups round trip unicode and long passwords`() {
        val password = "رمز-" + "a".repeat(80)
        val raw = "تنظیمات و حساب‌ها".toByteArray(Charsets.UTF_8)
        val encrypted = BackupFileCodec.encrypt(raw, password)
        assertTrue(BackupFileCodec.isModern(encrypted))
        assertFalse(encrypted.contentEquals(raw))
        assertArrayEquals(raw, BackupFileCodec.decrypt(encrypted, password))
    }

    @Test fun `identical backups have independent salt and nonce`() {
        val first = BackupFileCodec.encrypt(raw, "password")
        val second = BackupFileCodec.encrypt(raw, "password")
        assertFalse(first.copyOfRange(9, 25).contentEquals(second.copyOfRange(9, 25)))
        assertFalse(first.copyOfRange(25, 37).contentEquals(second.copyOfRange(25, 37)))
        assertFalse(first.contentEquals(second))
    }

    @Test fun `modern format agrees with an independent AES GCM test vector`() {
        assertArrayEquals(raw, BackupFileCodec.decrypt(Base64.getDecoder().decode(ModernFixture), "modern-password"))
    }

    @Test fun `legacy CBC fixture with a JSON like salt remains readable`() {
        val legacy = Base64.getDecoder().decode(LegacyFixture)
        assertEquals('{'.code.toByte(), legacy[0])
        assertFalse(BackupFileCodec.isModern(legacy))
        assertArrayEquals(raw, BackupFileCodec.decrypt(legacy, "legacy-password-قدیمی"))
    }

    @Test fun `wrong passwords fail authentication for modern and legacy files`() {
        assertError(BackupFileError.AUTHENTICATION) {
            BackupFileCodec.decrypt(Base64.getDecoder().decode(ModernFixture), "wrong")
        }
        assertError(BackupFileError.AUTHENTICATION) {
            BackupFileCodec.decrypt(Base64.getDecoder().decode(LegacyFixture), "wrong")
        }
    }

    @Test fun `salt nonce ciphertext and tag tampering is rejected`() {
        val fixture = Base64.getDecoder().decode(ModernFixture)
        listOf(9, 24, 25, 36, 37, fixture.lastIndex).forEach { index ->
            val altered = fixture.copyOf()
            altered[index] = (altered[index].toInt() xor 1).toByte()
            assertError(BackupFileError.AUTHENTICATION) { BackupFileCodec.decrypt(altered, "modern-password") }
        }
    }

    @Test fun `unknown envelope version is rejected without a legacy fallback`() {
        val altered = Base64.getDecoder().decode(ModernFixture)
        altered[8] = 2
        assertError(BackupFileError.UNSUPPORTED) { BackupFileCodec.decrypt(altered, "modern-password") }
        assertError(BackupFileError.UNSUPPORTED) { BackupFileCodec.decrypt(altered, "") }
    }

    @Test fun `truncated files cannot be decrypted`() {
        val fixture = Base64.getDecoder().decode(ModernFixture)
        listOf(0, 1, 7, 8, 9, 20, 37, 52).forEach { length ->
            assertError(BackupFileError.INVALID) { BackupFileCodec.decrypt(fixture.copyOf(length), "modern-password") }
        }
        assertError(BackupFileError.AUTHENTICATION) {
            BackupFileCodec.decrypt(fixture.copyOf(fixture.size - 1), "modern-password")
        }
    }

    @Test fun `structurally valid encrypted files request a password`() {
        listOf(ModernFixture, LegacyFixture).forEach { fixture ->
            assertError(BackupFileError.PASSWORD_REQUIRED) {
                BackupFileCodec.decrypt(Base64.getDecoder().decode(fixture), "")
            }
        }
    }

    @Test fun `bounded reads accept exact boundary and do not rely on available`() {
        val raw = ByteArray(32) { it.toByte() }
        val input = object : ByteArrayInputStream(raw) { override fun available() = Int.MAX_VALUE }
        assertArrayEquals(raw, BackupFileCodec.readBounded(input, maxBytes = 32))
        assertArrayEquals(byteArrayOf(), BackupFileCodec.readBounded(byteArrayOf().inputStream(), maxBytes = 32))
    }

    @Test fun `unending inputs are stopped after only one byte beyond the limit`() {
        var read = 0
        val input = object : InputStream() {
            override fun read(): Int { read++; return 1 }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                read += length
                buffer.fill(1, offset, offset + length)
                return length
            }
        }
        assertError(BackupFileError.TOO_LARGE) { BackupFileCodec.readBounded(input, maxBytes = 32) }
        assertEquals(33, read)
    }

    @Test fun `short and zero length bulk reads do not truncate or spin forever`() {
        var remaining = 5
        val input = object : InputStream() {
            override fun read(): Int = if (remaining-- > 0) 7 else -1
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = 0
        }
        assertArrayEquals(ByteArray(5) { 7 }, BackupFileCodec.readBounded(input, maxBytes = 5))
    }

    @Test fun `real file size limit applies to input and output`() {
        assertError(BackupFileError.TOO_LARGE) { BackupFileCodec.checkSize(BackupFileCodec.MaxFileBytes + 1) }
        BackupFileCodec.checkSize(BackupFileCodec.MaxFileBytes)
        assertError(BackupFileError.TOO_LARGE) {
            BackupFileCodec.encrypt(ByteArray(BackupFileCodec.MaxFileBytes), "password")
        }
        assertError(BackupFileError.TOO_LARGE) {
            BackupFileCodec.decrypt(ByteArray(BackupFileCodec.MaxFileBytes + 1), "password")
        }
    }

    @Test fun `plaintext and empty passwords cannot accidentally enter the modern writer`() {
        assertFalse(BackupFileCodec.isModern(raw))
        assertThrows(IllegalArgumentException::class.java) { BackupFileCodec.encrypt(raw, "") }
    }

    private fun assertError(reason: BackupFileError, block: () -> Unit) {
        val error = assertThrows(BackupFileException::class.java) { block() }
        assertEquals(reason, error.reason)
    }

    companion object {
        val raw = """{"_meta":{"v":1,"encrypted":true},"data":{"theme":{"font_scale_percent_v2":130}}}""".toByteArray(Charsets.UTF_8)
        // متجه‌های ثابت، ساخته‌شده با Python cryptography (نه نویسندهٔ تولید).
        const val LegacyFixture = "e2xlZ2FjeS1zYWx0LTAwMQABAgMEBQYHCAkKCwwNDg+Goodl32iMCrdv9o7yHfpktEZqET53IFcgJnhkOSWUhVA7LMANMJqwGiMdjNTUrIZV8dnUh/uP8vRpITspJ9dEcnWa6OHYIX5U9EZ3/ZEcpzVbdX2ZeWT3P0zBAbitBzs="
        const val ModernFixture = "TVJNUEdCQUsBAAECAwQFBgcICQoLDA0ODwABAgMEBQYHCAkKC6wQFYZviB47apNJoVBmIUc8wGAEFEmuqHxv8YPrTy9m9qGS5cxTvvPuKcQV41Lt4hvrYYMGq4FKYMJmdmH7Ao8Ox92KuC928MyQcXWeSH6XrqxG5343T+myIFHwQfVO7dQ="
    }
}
