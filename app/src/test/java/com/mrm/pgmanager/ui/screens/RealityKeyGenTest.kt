package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بردارهای آزمونِ RFC 7748 برای X25519 در RealityKeyGen: بردارِ §5.2 و
 * بردارِ توافقِ کلیدِ §6.1 (کلیدِ عمومیِ منتشرشدهٔ Alice و رازِ مشترکِ دوطرفه).
 * مقادیرِ موردِ انتظار با دو پیاده‌سازیِ مستقل (نردبانِ پایتون و libsodium)
 * هم راستی‌آزمایی شده‌اند.
 */
class RealityKeyGenTest {

    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    @Test fun `rfc 7748 section 5 dot 2 vector`() {
        val output = RealityKeyGen.x25519(
            hex("a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4"),
            hex("e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c")
        )
        assertEquals("c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552", output.toHex())
    }

    @Test fun `rfc 7748 section 6 dot 1 diffie hellman`() {
        val basePoint = ByteArray(32).also { it[0] = 9 }
        val alicePrivate = hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val bobPrivate = hex("5dab087ebb8a070a324a5ad32588b06de1be551bf7337b67d27d1e46a04e5020")
        val alicePublic = RealityKeyGen.x25519(alicePrivate, basePoint)
        val bobPublic = RealityKeyGen.x25519(bobPrivate, basePoint)
        assertEquals("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a", alicePublic.toHex())
        assertEquals("fd647c0ecd73b7385c70634b63cf959cb38afd97f5dc384cc70952eba1a3f823", bobPublic.toHex())
        val sharedAlice = RealityKeyGen.x25519(alicePrivate, bobPublic)
        val sharedBob = RealityKeyGen.x25519(bobPrivate, alicePublic)
        assertEquals(sharedAlice.toHex(), sharedBob.toHex())
        assertEquals("bf8125eec2d116c08156beff964162d680ba9c0a3e2f7baa0f775fafca0cf43b", sharedAlice.toHex())
    }

    @Test fun `wireguard public key from rfc 7748 scalar`() {
        // بردارِ Alice از RFC 7748 §6.1: کلیدِ خصوصی و عمومی با Base64ِ
        // استانداردِ دارای padding (کدگذاریِ WireGuard، نه Base64URL).
        val alicePrivateStd = "dwdtCnMYpX08FsFyUbJmRd9ML4frwJkqsXf7pR25LCo="
        val alicePublicStd = "hSDwCYkwp1R0i33ctD73Wg2/Og0mOBr066SpjqqbTmo="
        assertEquals(alicePublicStd, RealityKeyGen.wireGuardPublicKey(alicePrivateStd))
        // همان کلید به‌صورتِ هگز و Base64URL بدونِ padding هم خوانده می‌شود (عینِ parseWireguardKey پنل).
        assertEquals(
            alicePublicStd,
            RealityKeyGen.wireGuardPublicKey("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        )
        assertEquals(alicePublicStd, RealityKeyGen.wireGuardPublicKey("dwdtCnMYpX08FsFyUbJmRd9ML4frwJkqsXf7pR25LCo"))
        // ورودیِ نامعتبر کلیدِ عمومی نمی‌سازد.
        assertEquals(null, RealityKeyGen.wireGuardPublicKey(""))
        assertEquals(null, RealityKeyGen.wireGuardPublicKey("not-a-key"))
    }

    @Test fun `generated wireguard keys shape`() {
        val (privateKey, publicKey) = RealityKeyGen.generateWireGuardKeys()
        assertEquals(44, privateKey.length)
        assertEquals(44, publicKey.length)
        assertTrue(privateKey.endsWith("="))
        assertTrue(publicKey.endsWith("="))
        // کلیدِ عمومیِ تولیدشده باید از همان کلیدِ خصوصی مشتق شود.
        assertEquals(publicKey, RealityKeyGen.wireGuardPublicKey(privateKey))
    }

    @Test fun `generated key pair shape and short id shape`() {
        val (privateKey, publicKey) = RealityKeyGen.generateKeyPair()
        assertEquals(43, privateKey.length)
        assertEquals(43, publicKey.length)
        assertTrue(privateKey.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertTrue(publicKey.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        val shortId = RealityKeyGen.shortId()
        assertEquals(16, shortId.length)
        assertTrue(shortId.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
