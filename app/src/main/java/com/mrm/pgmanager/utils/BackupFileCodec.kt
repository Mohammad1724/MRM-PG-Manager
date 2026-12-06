package com.mrm.pgmanager.utils

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal enum class BackupFileError { TOO_LARGE, PASSWORD_REQUIRED, AUTHENTICATION, INVALID, UNSUPPORTED }

internal class BackupFileException(val reason: BackupFileError, cause: Throwable? = null) :
    IllegalArgumentException("Backup file: ${reason.name}", cause)

/**
 * فرمتِ باینریِ جدید مستقل از نسخهٔ JSON است:
 * magic(8) + version(1) + salt(16) + nonce(12) + ciphertext + GCM tag(16).
 * تمامِ هدر به‌عنوانِ AAD احراز اصالت می‌شود. KDF ثابت است تا ورودیِ خراب
 * نتواند با درخواستِ تعدادِ دورهای نامحدود CPU را درگیر کند.
 * CBC فقط برای خواندنِ بک‌آپ‌های قدیمی نگه داشته شده است.
 */
internal object BackupFileCodec {
    const val MaxFileBytes = 8 * 1024 * 1024
    private val magic = "MRMPGBAK".toByteArray(Charsets.US_ASCII)
    private const val FormatVersion = 1
    private const val SaltLength = 16
    private const val NonceLength = 12
    private const val TagBits = 128
    private const val HeaderLength = 8 + 1 + SaltLength + NonceLength
    private const val Overhead = HeaderLength + TagBits / 8
    private const val Iterations = 600_000
    private const val LegacyIterations = 65_536
    private const val LegacyIvLength = 16

    /** حداکثر یک بایت بیش از سقف می‌خواند؛ به available یا طولِ اعلامیِ SAF اعتماد ندارد. */
    fun readBounded(input: InputStream, maxBytes: Int = MaxFileBytes): ByteArray {
        require(maxBytes in 1..MaxFileBytes)
        val output = ByteArrayOutputStream(minOf(8192, maxBytes))
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - output.size() + 1))
            if (count < 0) break
            if (count == 0) {
                val next = input.read()
                if (next < 0) break
                if (output.size() == maxBytes) throw BackupFileException(BackupFileError.TOO_LARGE)
                output.write(next)
            } else {
                if (count > maxBytes - output.size()) throw BackupFileException(BackupFileError.TOO_LARGE)
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    fun isModern(data: ByteArray): Boolean =
        data.size >= magic.size && magic.indices.all { data[it] == magic[it] }

    fun encrypt(raw: ByteArray, password: String): ByteArray {
        require(password.isNotBlank())
        checkSize(raw.size, Overhead)
        val random = SecureRandom()
        val salt = ByteArray(SaltLength).also(random::nextBytes)
        val nonce = ByteArray(NonceLength).also(random::nextBytes)
        val header = magic + byteArrayOf(FormatVersion.toByte()) + salt + nonce
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, Iterations), GCMParameterSpec(TagBits, nonce))
        cipher.updateAAD(header)
        return header + cipher.doFinal(raw)
    }

    fun decrypt(data: ByteArray, password: String): ByteArray {
        checkSize(data.size)
        val modern = isModern(data)
        if (modern) {
            if (data.size <= magic.size) throw BackupFileException(BackupFileError.INVALID)
            if (data[magic.size].toInt() != FormatVersion) {
                throw BackupFileException(BackupFileError.UNSUPPORTED)
            }
            if (data.size < Overhead) throw BackupFileException(BackupFileError.INVALID)
        } else if (data.size < SaltLength + LegacyIvLength + 16 ||
            (data.size - SaltLength - LegacyIvLength) % 16 != 0) {
            throw BackupFileException(BackupFileError.INVALID)
        }
        if (password.isBlank()) throw BackupFileException(BackupFileError.PASSWORD_REQUIRED)
        return try {
            if (modern) {
                val salt = data.copyOfRange(9, 9 + SaltLength)
                val nonce = data.copyOfRange(9 + SaltLength, HeaderLength)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, Iterations), GCMParameterSpec(TagBits, nonce))
                cipher.updateAAD(data, 0, HeaderLength)
                // هیچ بایتِ رمزگشایی‌شده‌ای پیش از تأییدِ تگ به parser/بازیابی داده نمی‌شود.
                cipher.doFinal(data, HeaderLength, data.size - HeaderLength)
            } else {
                val salt = data.copyOfRange(0, SaltLength)
                val iv = data.copyOfRange(SaltLength, SaltLength + LegacyIvLength)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, LegacyIterations), IvParameterSpec(iv))
                cipher.doFinal(data, SaltLength + LegacyIvLength, data.size - SaltLength - LegacyIvLength)
            }
        } catch (e: GeneralSecurityException) {
            // رمزِ نادرست و دست‌کاریِ فایل از هم قابل‌تشخیص نیستند.
            throw BackupFileException(BackupFileError.AUTHENTICATION, e)
        }
    }

    fun checkSize(size: Int, overhead: Int = 0) {
        if (size > MaxFileBytes - overhead) throw BackupFileException(BackupFileError.TOO_LARGE)
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, 256)
        chars.fill('\u0000')
        try {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return try { SecretKeySpec(key, "AES") } finally { key.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }
}
