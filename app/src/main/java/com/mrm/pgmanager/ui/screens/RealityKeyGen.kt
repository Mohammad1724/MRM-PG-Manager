package com.mrm.pgmanager.ui.screens

import java.math.BigInteger
import java.security.SecureRandom

/**
 * تولیدِ کلیدِ REALITY عینِ پنل (lib/xray-generation): جفت‌کلیدِ X25519 از
 * ۳۲ بایتِ تصادفیِ امن، با کدگذاریِ Base64URL بدونِ padding (RawURLEncoding
 * در کیتِ پنل) و شناسهٔ کوتاهِ ۸ بایتی (۱۶ نویسهٔ هگز). ضربِ اسکالرِ X25519
 * (RFC 7748) با BigInteger پیاده شده چون KeyPairGenerator اندروید برای
 * X25519 قابلِ اتکا نیست؛ بایت‌های کلیدِ خصوصی خام ذخیره می‌شوند و کلمپ
 * فقط داخلِ خودِ ضرب انجام می‌شود — عینِ رفتارِ StableLib در پنل.
 */
internal object RealityKeyGen {

    private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24: BigInteger = BigInteger.valueOf(121665)
    private val BASE_POINT: ByteArray = ByteArray(32).also { it[0] = 9 }

    private const val BASE64_URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val BASE64_STD_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    /** جفت‌کلیدِ تازه: (خصوصی، عمومی)، هر دو Base64URL بدونِ padding (۴۳ نویسه). */
    fun generateKeyPair(): Pair<String, String> {
        val privateBytes = ByteArray(32)
        SecureRandom().nextBytes(privateBytes)
        val publicBytes = x25519(privateBytes, BASE_POINT)
        return encodeBase64Url(privateBytes) to encodeBase64Url(publicBytes)
    }

    /**
     * جفت‌کلیدِ WireGuard عینِ generateWireGuardKeyPair پنل: ۳۲ بایتِ تصادفیِ
     * امن به‌عنوانِ کلیدِ خصوصی و عمومی = X25519(خصوصی، نقطهٔ پایه)، هر دو با
     * Base64ِ استانداردِ دارای padding (۴۴ نویسه) — نه Base64URL کلیدِ REALITY.
     */
    fun generateWireGuardKeys(): Pair<String, String> {
        val privateBytes = ByteArray(32)
        SecureRandom().nextBytes(privateBytes)
        val publicBytes = x25519(privateBytes, BASE_POINT)
        return encodeBase64Std(privateBytes) to encodeBase64Std(publicBytes)
    }

    /**
     * کلیدِ عمومیِ WireGuard از روی کلیدِ محرمانه، عینِ deriveWireguardPublicKey
     * پنل: ورودیِ نامعتبر (نه هگزِ ۶۴تایی و نه Base64ِ ۳۲ بایتی) null می‌دهد.
     */
    fun wireGuardPublicKey(secretKey: String): String? {
        val privateBytes = decodeWireGuardKey(secretKey) ?: return null
        return encodeBase64Std(x25519(privateBytes, BASE_POINT))
    }

    /**
     * خواندنِ کلیدِ WireGuard عینِ parseWireguardKey پنل: ۶۴ نویسهٔ هگز، یا
     * ۴۳ نویسهٔ Base64 از یک الفبا (استاندارد یا URL-safe) با حداکثر یک = در
     * انتها؛ خروجی دقیقاً ۳۲ بایت است وگرنه null.
     */
    fun decodeWireGuardKey(value: String): ByteArray? {
        val text = value.trim()
        if (text.length == 64 && text.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return ByteArray(32) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        }
        val body = if (text.endsWith("=")) text.dropLast(1) else text
        if (body.length != 43) return null
        val stdAlphabet = body.all { it in BASE64_STD_ALPHABET }
        val urlAlphabet = body.all { it in BASE64_URL_ALPHABET }
        if (!stdAlphabet && !urlAlphabet) return null
        val translated = body.replace('-', '+').replace('_', '/')
        val decoded = decodeBase64Std(translated + "=") ?: return null
        return if (decoded.size == 32) decoded else null
    }

    /** شناسهٔ کوتاه عینِ پنل: ۸ بایتِ تصادفی به‌صورتِ هگزِ کوچک (۱۶ نویسه). */
    fun shortId(): String {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    /** ضربِ اسکالرِ X25519 روی منحنیِ 25519 (نردبانِ مونتگومریِ RFC 7748 §5). */
    fun x25519(scalar: ByteArray, uCoordinate: ByteArray): ByteArray {
        require(scalar.size == 32 && uCoordinate.size == 32) { "X25519 inputs must be 32 bytes" }
        val k = decodeScalar(scalar)
        val x1 = decodeU(uCoordinate)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = 0
        for (t in 254 downTo 0) {
            val bit = if (k.testBit(t)) 1 else 0
            swap = swap xor bit
            if (swap == 1) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            swap = bit
            val a = mod(x2.add(z2))
            val aa = mod(a.multiply(a))
            val b = mod(x2.subtract(z2))
            val bb = mod(b.multiply(b))
            val e = mod(aa.subtract(bb))
            val c = mod(x3.add(z3))
            val d = mod(x3.subtract(z3))
            val da = mod(d.multiply(a))
            val cb = mod(c.multiply(b))
            val daPlusCb = mod(da.add(cb))
            val daMinusCb = mod(da.subtract(cb))
            x3 = mod(daPlusCb.multiply(daPlusCb))
            z3 = mod(x1.multiply(mod(daMinusCb.multiply(daMinusCb))))
            x2 = mod(aa.multiply(bb))
            z2 = mod(e.multiply(mod(aa.add(mod(A24.multiply(e))))))
        }
        if (swap == 1) {
            val tx = x2; x2 = x3; x3 = tx
            val tz = z2; z2 = z3; z3 = tz
        }
        val result = mod(x2.multiply(z2.modPow(P.subtract(BigInteger.TWO), P)))
        return encodeU(result)
    }

    private fun mod(value: BigInteger): BigInteger = value.mod(P)

    /** رمزگشاییِ اسکالر با کلمپِ RFC 7748 (فقط برای ضرب؛ بایتِ ذخیره‌شده دست‌نخورده می‌ماند). */
    private fun decodeScalar(bytes: ByteArray): BigInteger {
        val copy = bytes.copyOf()
        copy[0] = (copy[0].toInt() and 248).toByte()
        copy[31] = (copy[31].toInt() and 127).toByte()
        copy[31] = (copy[31].toInt() or 64).toByte()
        return littleEndianToBigInteger(copy)
    }

    private fun decodeU(bytes: ByteArray): BigInteger {
        val copy = bytes.copyOf()
        copy[31] = (copy[31].toInt() and 127).toByte()
        return littleEndianToBigInteger(copy)
    }

    private fun littleEndianToBigInteger(bytes: ByteArray): BigInteger {
        val bigEndian = ByteArray(bytes.size) { bytes[bytes.size - 1 - it] }
        return BigInteger(1, bigEndian)
    }

    private fun encodeU(value: BigInteger): ByteArray {
        val bigEndian = value.toByteArray()
        val out = ByteArray(32)
        for (i in 0 until 32) {
            val sourceIndex = bigEndian.size - 1 - i
            out[i] = if (sourceIndex >= 0) bigEndian[sourceIndex] else 0
        }
        return out
    }

    /** Base64ِ استانداردِ دارای padding (۳۲ بایت → ۴۴ نویسه با یک = در انتها) — کدگذاریِ کلیدهای WireGuard. */
    private fun encodeBase64Std(bytes: ByteArray): String {
        val out = StringBuilder()
        var i = 0
        while (i + 3 <= bytes.size) {
            val n = ((bytes[i].toInt() and 0xFF) shl 16) or ((bytes[i + 1].toInt() and 0xFF) shl 8) or (bytes[i + 2].toInt() and 0xFF)
            out.append(BASE64_STD_ALPHABET[(n shr 18) and 63])
            out.append(BASE64_STD_ALPHABET[(n shr 12) and 63])
            out.append(BASE64_STD_ALPHABET[(n shr 6) and 63])
            out.append(BASE64_STD_ALPHABET[n and 63])
            i += 3
        }
        val remaining = bytes.size - i
        if (remaining == 1) {
            val n = (bytes[i].toInt() and 0xFF) shl 16
            out.append(BASE64_STD_ALPHABET[(n shr 18) and 63])
            out.append(BASE64_STD_ALPHABET[(n shr 12) and 63])
            out.append("==")
        } else if (remaining == 2) {
            val n = ((bytes[i].toInt() and 0xFF) shl 16) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
            out.append(BASE64_STD_ALPHABET[(n shr 18) and 63])
            out.append(BASE64_STD_ALPHABET[(n shr 12) and 63])
            out.append(BASE64_STD_ALPHABET[(n shr 6) and 63])
            out.append('=')
        }
        return out.toString()
    }

    /** رمزگشاییِ Base64ِ استاندارد با padding؛ نویسهٔ نامعتبر یا طولِ ناسازگار null می‌دهد. */
    private fun decodeBase64Std(text: String): ByteArray? {
        if (text.isEmpty() || text.length % 4 != 0) return null
        val padding = when {
            text.endsWith("==") -> 2
            text.endsWith("=") -> 1
            else -> 0
        }
        val bodyLength = text.length - padding
        if (text.drop(bodyLength).any { it != '=' }) return null
        val out = ByteArray(text.length / 4 * 3 - padding)
        var outIndex = 0
        var i = 0
        while (i < text.length) {
            var n = 0
            for (j in 0 until 4) {
                val ch = text[i + j]
                val value = if (ch == '=') 0 else BASE64_STD_ALPHABET.indexOf(ch)
                if (value < 0) return null
                n = (n shl 6) or value
            }
            if (outIndex < out.size) out[outIndex++] = ((n shr 16) and 0xFF).toByte()
            if (outIndex < out.size) out[outIndex++] = ((n shr 8) and 0xFF).toByte()
            if (outIndex < out.size) out[outIndex++] = (n and 0xFF).toByte()
            i += 4
        }
        return out
    }

    /** Base64URL بدونِ padding (معادلِ RawURLEncoding کیتِ پنل؛ ۳۲ بایت → ۴۳ نویسه). */
    private fun encodeBase64Url(bytes: ByteArray): String {
        val out = StringBuilder()
        var i = 0
        while (i + 3 <= bytes.size) {
            val n = ((bytes[i].toInt() and 0xFF) shl 16) or ((bytes[i + 1].toInt() and 0xFF) shl 8) or (bytes[i + 2].toInt() and 0xFF)
            out.append(BASE64_URL_ALPHABET[(n shr 18) and 63])
            out.append(BASE64_URL_ALPHABET[(n shr 12) and 63])
            out.append(BASE64_URL_ALPHABET[(n shr 6) and 63])
            out.append(BASE64_URL_ALPHABET[n and 63])
            i += 3
        }
        val remaining = bytes.size - i
        if (remaining == 1) {
            val n = (bytes[i].toInt() and 0xFF) shl 16
            out.append(BASE64_URL_ALPHABET[(n shr 18) and 63])
            out.append(BASE64_URL_ALPHABET[(n shr 12) and 63])
        } else if (remaining == 2) {
            val n = ((bytes[i].toInt() and 0xFF) shl 16) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
            out.append(BASE64_URL_ALPHABET[(n shr 18) and 63])
            out.append(BASE64_URL_ALPHABET[(n shr 12) and 63])
            out.append(BASE64_URL_ALPHABET[(n shr 6) and 63])
        }
        return out.toString()
    }
}
