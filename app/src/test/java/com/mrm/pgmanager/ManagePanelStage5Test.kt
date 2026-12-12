package com.mrm.pgmanager

import com.mrm.pgmanager.data.api.readBoundedLine
import com.mrm.pgmanager.data.model.ClientTemplateValidation
import com.mrm.pgmanager.data.model.PanelHwidSection
import com.mrm.pgmanager.data.model.PanelKeyValue
import com.mrm.pgmanager.data.model.PanelSettingsErrors
import com.mrm.pgmanager.data.model.PanelSubRule
import com.mrm.pgmanager.data.model.PanelSubscriptionSection
import com.mrm.pgmanager.data.model.SseDecoder
import com.mrm.pgmanager.ui.screens.CoreEditorDraft
import com.mrm.pgmanager.ui.screens.panelHubSectionIds
import com.mrm.pgmanager.ui.screens.panelHubSlideSign
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagePanelStage5Test {

    // ── HWID limits: Persian digits accepted, invalid never unlimited ──
    @Test fun `hwid limit parses persian and arabic digits`() {
        assertEquals(12, PanelHwidSection.parseLimit("۱۲"))
        assertEquals(3, PanelHwidSection.parseLimit("٣"))
        assertEquals(42, PanelHwidSection.parseLimit(" 42 "))
        assertNull(PanelHwidSection.parseLimit(""))
        assertNull(PanelHwidSection.parseLimit("   "))
    }

    @Test fun `hwid limit invalid is not unlimited`() {
        assertEquals(PanelHwidSection.INVALID, PanelHwidSection.parseLimit("12a"))
        assertEquals(PanelHwidSection.INVALID, PanelHwidSection.parseLimit("12345"))
        assertEquals(PanelHwidSection.INVALID, PanelHwidSection.parseLimit("-1"))
        assertEquals(PanelHwidSection.INVALID, PanelHwidSection.parseLimit("۱.۵"))
    }

    // ── Subscription headers: duplicate/empty rejected ──
    @Test fun `duplicate response headers rejected case-insensitively`() {
        val section = PanelSubscriptionSection(
            responseHeaders = listOf(PanelKeyValue("X-A", "1"), PanelKeyValue("x-a", "2"))
        )
        assertEquals(PanelSettingsErrors.HEADER_DUP, section.validate())
    }

    @Test fun `empty header rows rejected, valid headers pass`() {
        assertEquals(
            PanelSettingsErrors.HEADER_EMPTY,
            PanelSubscriptionSection(responseHeaders = listOf(PanelKeyValue("", "v"))).validate()
        )
        assertEquals(
            PanelSettingsErrors.HEADER_EMPTY,
            PanelSubscriptionSection(responseHeaders = listOf(PanelKeyValue())).validate()
        )
        assertEquals(
            PanelSettingsErrors.HEADER_DUP,
            PanelSubscriptionSection(
                rules = listOf(
                    PanelSubRule(
                        pattern = ".*",
                        headers = listOf(PanelKeyValue("X-A", "1"), PanelKeyValue("X-A", "2"))
                    )
                )
            ).validate()
        )
        assertNull(
            PanelSubscriptionSection(
                responseHeaders = listOf(PanelKeyValue("X-A", "1"), PanelKeyValue("X-B", ""))
            ).validate()
        )
    }

    // ── Client template content preserved byte-for-byte ──
    @Test fun `template content is not rewritten`() {
        val content = """{"z":1,"a":  2,"z":3,"n":1.50}"""
        assertEquals(content, ClientTemplateValidation.normalizeContent("xray_subscription", content))
        assertEquals(content, ClientTemplateValidation.normalizeContent("clash_subscription", content))
    }

    // ── Core duplicate tags + unsupported types ──
    @Test fun `duplicate core tags detected across sections`() {
        val draft = CoreEditorDraft(
            name = "c", type = "xray", exclude = emptySet(), fallbacks = emptySet(),
            config = """{"inbounds":[{"tag":"a"},{"tag":"b"}],
                "outbounds":[{"tag":"a"},{"tag":"direct"}],
                "routing":{"balancers":[{"tag":"b"}]}}"""
        )
        assertEquals(listOf("a", "b"), draft.duplicateTags())
    }

    @Test fun `unique core tags and wg unsupported handling`() {
        val ok = CoreEditorDraft(
            name = "c", type = "xray", exclude = emptySet(), fallbacks = emptySet(),
            config = """{"inbounds":[{"tag":"a"}],"outbounds":[{"tag":"direct"}]}"""
        )
        assertTrue(ok.duplicateTags().isEmpty())
        assertTrue(CoreEditorDraft("c", "mtproto", emptySet(), emptySet()).isUnsupportedType())
        assertTrue(CoreEditorDraft("c", "singbox", emptySet(), emptySet()).isUnsupportedType())
        assertTrue(!CoreEditorDraft("c", "wg", emptySet(), emptySet()).isUnsupportedType())
    }

    // ── SSE caps ──
    @Test fun `sse decoder caps event size and recovers`() {
        val decoder = SseDecoder()
        val big = "x".repeat(SseDecoder.MaxEventChars + 1000)
        assertNull(decoder.feed("data: $big"))
        assertNull(decoder.feed("data: more"))
        val event = decoder.feed("")
        assertTrue(event!!.endsWith(SseDecoder.TruncationMarker))
        assertTrue(event.length <= SseDecoder.MaxEventChars + SseDecoder.TruncationMarker.length + 1)
        assertNull(decoder.feed("data: next"))
        assertEquals("next", decoder.feed(""))
    }

    @Test fun `bounded line reader truncates huge line and keeps stream`() {
        val source = Buffer()
        source.writeUtf8("data: " + "y".repeat(300_000) + "\n\ndata: ok\n\n")
        val line = readBoundedLine(source)!!
        assertTrue(line.endsWith(SseDecoder.TruncationMarker))
        assertTrue(line.length <= 256 * 1024 + SseDecoder.TruncationMarker.length)
        assertEquals("", readBoundedLine(source))
        assertEquals("data: ok", readBoundedLine(source))
        assertEquals("", readBoundedLine(source))
        assertNull(readBoundedLine(source))
    }

    @Test fun `bounded line reader partial final line`() {
        val source = Buffer()
        source.writeUtf8("data: tail")
        assertEquals("data: tail", readBoundedLine(source))
        assertNull(readBoundedLine(source))
    }

    // ── Hub: create-only entry ──
    @Test fun `create-only admin enters sections from hub`() {
        val ids = panelHubSectionIds { resource, action ->
            action == "create" && resource in setOf("nodes", "cores", "hosts", "client_templates", "api_keys", "admins")
        }
        assertEquals(listOf("nodes", "cores", "hosts", "templates", "api_keys", "admins"), ids)
    }

    @Test fun `wireguard needs cores read and logs needs nodes logs`() {
        assertEquals(emptyList<String>(), panelHubSectionIds { _, _ -> false })
        assertEquals(
            listOf("logs"),
            panelHubSectionIds { resource, action -> resource == "nodes" && action == "logs" }
        )
        assertEquals(
            listOf("cores", "wireguard"),
            panelHubSectionIds { resource, action -> resource == "cores" && action == "read" }
        )
    }

    @Test fun `hub section slide mirrors in rtl`() {
        // ورود به بخش: LTR از راست، RTL از چپ؛ بازگشت برعکس.
        assertEquals(1, panelHubSlideSign(isRtl = false, enteringSection = true))
        assertEquals(-1, panelHubSlideSign(isRtl = true, enteringSection = true))
        assertEquals(-1, panelHubSlideSign(isRtl = false, enteringSection = false))
        assertEquals(1, panelHubSlideSign(isRtl = true, enteringSection = false))
    }
}
