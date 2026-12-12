package com.mrm.pgmanager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelAddressTest {
    private fun ok(input: String): PanelAddress =
        (parsePanelAddress(input) as PanelAddressResult.Ok).address

    @Test fun `uppercase scheme is accepted and normalized`() {
        assertEquals("https://panel.example.com:8443", ok("HTTPS://Panel.Example.COM:8443").baseUrl)
        assertEquals("http://panel.example.com", ok("Http://panel.example.com").baseUrl)
    }

    @Test fun `bare host assumes https and keeps port`() {
        assertEquals("https://panel.example.com:8443", ok("panel.example.com:8443").baseUrl)
        assertEquals("https://panel.example.com", ok("  panel.example.com/  ").baseUrl)
    }

    @Test fun `ipv6 without brackets is accepted`() {
        assertEquals("https://[2001:db8::1]", ok("2001:db8::1").baseUrl)
        assertEquals("https://[2001:db8::1]", ok("https://2001:db8::1").baseUrl)
        assertEquals("https://[2001:db8::1]:8443", ok("[2001:db8::1]:8443").baseUrl)
        assertTrue(ok("https://[::1]").isLoopback)
    }

    @Test fun `panel subpath is preserved not truncated`() {
        assertEquals("https://example.com/panel", ok("example.com/panel").baseUrl)
        assertEquals("https://example.com/panel", ok("https://example.com/panel/").baseUrl)
        assertEquals(
            "https://example.com/panel",
            ok("https://example.com/panel/api/admin/token").baseUrl
        )
        assertEquals("https://example.com/panel", ok("https://example.com/panel/dashboard").baseUrl)
        assertEquals("https://example.com", ok("https://example.com/dashboard").baseUrl)
        assertEquals("https://example.com", ok("https://example.com/api").baseUrl)
    }

    @Test fun `invalid addresses are rejected instead of silently mangled`() {
        for (input in listOf(
            "", "   ", "ftp://example.com", "https://", "https://example.com?x=1",
            "https://example.com#frag", "https://user@example.com",
            "https://example.com:99999", "exa mple.com"
        )) {
            assertTrue(input, parsePanelAddress(input) is PanelAddressResult.Err)
        }
        assertEquals(
            PanelAddressError.EMPTY,
            (parsePanelAddress(" ") as PanelAddressResult.Err).error
        )
    }
}
