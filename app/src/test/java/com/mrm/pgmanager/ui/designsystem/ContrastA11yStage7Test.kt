package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.components.navPillContentColor
import com.mrm.pgmanager.ui.theme.LampColor
import com.mrm.pgmanager.ui.theme.ThemeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage 7: contrast / a11y / nav / sheet geometry locks.
 *
 * Numbers are asserted as ranges/thresholds, never exact channels: the
 * guarded colours are computed, so a channel-exact assertion would break
 * on any legitimate palette nudge while proving nothing about legibility.
 */
class ContrastA11yStage7Test {

    private fun ratio(fg: Color, bg: Color): Double =
        WcagContrast.ratio(fg.toArgb(), bg.toArgb())

    // ── Small text on accent: one 4.5:1 rule everywhere ─────────────

    @Test fun `every lamp content clears AA for small text`() {
        for (lamp in LampColor.values()) {
            val theme = ThemeState(lamp = lamp)
            // Content sits on primaryFill (the accent, darkened only
            // where no content colour could reach AA on the raw accent).
            assertTrue(
                "$lamp onAccent ${ratio(theme.onAccent, theme.primaryFill)}",
                ratio(theme.onAccent, theme.primaryFill) >= WcagContrast.AA_TEXT
            )
            // Nav pill label uses the same rule as chips/buttons/segments.
            assertEquals(theme.onAccent, navPillContentColor(theme.primaryFill))
        }
    }

    @Test fun `white on emerald was the failing case and navy wins now`() {
        // Emerald white = 3.22 (below AA), navy ink = 5.65.
        assertTrue(ratio(Color.White, LampColor.EMERALD.primary) < WcagContrast.AA_TEXT)
        assertEquals(DsAccent.OnAccentInk, ThemeState(lamp = LampColor.EMERALD).onAccent)
        // Violet: neither navy (4.30) nor white (4.23) clears AA on the
        // raw accent, so the pill surface darkens slightly and the
        // content is white — black read as a hole in the pill.
        val violet = ThemeState(lamp = LampColor.VIOLET)
        assertEquals(Color.White, violet.onAccent)
        assertTrue(violet.primaryFill != LampColor.VIOLET.primary)
        assertTrue(ratio(Color.White, violet.primaryFill) >= WcagContrast.AA_TEXT)
        // Lamps with a legible content colour keep their exact accent.
        assertEquals(LampColor.EMERALD.primary, ThemeState(lamp = LampColor.EMERALD).primaryFill)
    }

    @Test fun `custom accent content clears AA across sampled hues`() {
        for (h in 0..330 step 30) for (l in listOf(0.3f, 0.5f, 0.7f)) {
            val accent = Color.hsv(h.toFloat(), 0.85f, l + 0.25f)
            val theme = ThemeState(customColor = accent)
            assertTrue(
                "h=$h l=$l ratio=${ratio(theme.onAccent, theme.primaryFill)}",
                ratio(theme.onAccent, theme.primaryFill) >= WcagContrast.AA_TEXT
            )
        }
    }

    // ── Guarded text/icon colours on cards ──────────────────────────

    @Test fun `accent text clears AA on every card surface in both themes`() {
        val lightSurfaces = listOf(
            DsNeutral.SurfaceLight, DsNeutral.BackgroundLight, DsNeutral.SurfaceMutedLight
        )
        val darkSurfaces = listOf(
            DsNeutral.BackgroundDark, DsNeutral.SurfaceDark,
            DsNeutral.SurfaceSoftDark, DsNeutral.SurfaceMutedDark
        )
        for (lamp in LampColor.values()) {
            val light = ThemeState(lamp = lamp, isDark = false)
            val dark = ThemeState(lamp = lamp, isDark = true)
            for (surface in lightSurfaces) {
                assertTrue(
                    "$lamp light accentText on $surface: ${ratio(light.accentTextColor, surface)}",
                    ratio(light.accentTextColor, surface) >= WcagContrast.AA_TEXT
                )
            }
            for (surface in darkSurfaces) {
                assertTrue(
                    "$lamp dark accentText on $surface: ${ratio(dark.accentTextColor, surface)}",
                    ratio(dark.accentTextColor, surface) >= WcagContrast.AA_TEXT
                )
            }
        }
    }

    @Test fun `magenta and violet dark accent text were below AA before the guard`() {
        // Raw hues on the dark card: magenta 4.20, violet 3.93.
        assertTrue(ratio(LampColor.MAGENTA.primary, DsNeutral.SurfaceDark) < WcagContrast.AA_TEXT)
        assertTrue(ratio(LampColor.VIOLET.primary, DsNeutral.SurfaceDark) < WcagContrast.AA_TEXT)
        for (lamp in listOf(LampColor.MAGENTA, LampColor.VIOLET)) {
            val guarded = ThemeState(lamp = lamp, isDark = true).accentTextColor
            assertTrue(ratio(guarded, DsNeutral.SurfaceDark) >= WcagContrast.AA_TEXT)
            // Guard lightens in dark theme, never darkens toward the card.
            assertTrue(
                WcagContrast.relativeLuminance(guarded.toArgb()) >=
                    WcagContrast.relativeLuminance(lamp.primary.toArgb())
            )
        }
    }

    @Test fun `danger success warning text clear AA in both themes`() {
        val light = ThemeState(isDark = false)
        val dark = ThemeState(isDark = true)
        // Raw red on the dark card was 3.44 with no text token at all.
        assertTrue(ratio(DsSemantic.Danger, DsNeutral.SurfaceDark) < WcagContrast.AA_TEXT)
        for ((theme, surfaces) in listOf(
            light to listOf(DsNeutral.SurfaceLight, DsNeutral.SurfaceMutedLight),
            dark to listOf(DsNeutral.SurfaceDark, DsNeutral.SurfaceMutedDark)
        )) {
            for (surface in surfaces) {
                assertTrue(ratio(theme.dangerTextColor, surface) >= WcagContrast.AA_TEXT)
                assertTrue(ratio(theme.successTextColor, surface) >= WcagContrast.AA_TEXT)
                assertTrue(ratio(theme.warningTextColor, surface) >= WcagContrast.AA_TEXT)
            }
        }
        // Hue family survives the guard (still recognisably red).
        val (hue, _, _) = WcagContrast.toHsl(dark.dangerTextColor.toArgb())
        assertTrue("danger hue $hue", hue < 20f || hue > 340f)
    }

    @Test fun `accent icon clears non-text AA on its light tile`() {
        // Raw gold on white = 1.53, turquoise = 2.93: both under 3:1.
        assertTrue(ratio(LampColor.GOLD.primary, Color.White) < WcagContrast.AA_NON_TEXT)
        for (lamp in LampColor.values()) {
            val light = ThemeState(lamp = lamp, isDark = false)
            val tile = lamp.primary.copy(alpha = 0.10f).compositeOver(DsNeutral.SurfaceLight)
            val guarded = Color(
                WcagContrast.forBorderOn(lamp.primary.toArgb(), tile.toArgb())
            )
            assertTrue("$lamp icon on tile", ratio(guarded, tile) >= WcagContrast.AA_NON_TEXT)
            assertTrue(
                "$lamp accentIconColor on card",
                ratio(light.accentIconColor, DsNeutral.SurfaceLight) >= WcagContrast.AA_NON_TEXT
            )
        }
    }

    @Test fun `status text guarded on its own chip clears AA`() {
        val statuses = listOf(
            DsSemantic.Success, DsSemantic.Warning, DsSemantic.Danger,
            DsSemantic.Violet, DsSemantic.Info, DsSemantic.Disabled
        )
        for (status in statuses) {
            for (bg in listOf(DsNeutral.SurfaceLight, DsNeutral.SurfaceDark)) {
                val chip = status.copy(alpha = 0.10f).compositeOver(bg)
                val text = Color(WcagContrast.forTextOn(status.toArgb(), chip.toArgb()))
                assertTrue(
                    "status $status on chip over $bg: ${ratio(text, chip)}",
                    ratio(text, chip) >= WcagContrast.AA_TEXT
                )
            }
        }
    }

    // ── Nav clearance geometry ──────────────────────────────────────

    @Test fun `content clearance clears the capsule and the FAB`() {
        // Capsule top edge: bottom margin + capsule height above the
        // screen bottom (excluding the system-bar inset it pads for).
        // The capsule's own top padding is transparent space above the
        // visual capsule, so it does not raise the top edge: 10 + 60.
        val capsuleTop = DsSpacing.NavCapsuleBottomMargin + DsSpacing.NavCapsuleHeight
        assertEquals(70.dp, capsuleTop)
        // Last card must end above the capsule with a readable gap,
        // with allowance for the system-bar inset the capsule pads
        // for but page content does not.
        assertTrue(DsSpacing.NavClearance >= capsuleTop + 12.dp + 10.dp)
        // FAB anchors above the capsule, not inside its band (was 72dp).
        assertTrue(DsSpacing.FabClearance >= capsuleTop + 12.dp)
        // Users list bottom padding clears FAB top (anchor + 48) + gap.
        assertTrue(152.dp >= DsSpacing.FabClearance + 48.dp + 12.dp)
    }

    // ── Sheet frame + flick ─────────────────────────────────────────

    @Test fun `top frame scales with font and caps`() {
        assertEquals(88f, appSheetTopFrameHeightDp(1f), 0.01f)
        assertTrue(appSheetTopFrameHeightDp(1.3f) > 88f)
        assertTrue(appSheetTopFrameHeightDp(2f) > appSheetTopFrameHeightDp(1.3f))
        // Capped: extreme font scales do not eat the form.
        assertEquals(
            appSheetTopFrameHeightDp(1.75f), appSheetTopFrameHeightDp(3f), 0.01f
        )
        // Small fonts never shrink the frame below the proven 88dp.
        assertEquals(88f, appSheetTopFrameHeightDp(0.85f), 0.01f)
        assertEquals(36f, appSheetHandleTapHeightDp(1f), 0.01f)
        assertTrue(appSheetHandleTapHeightDp(1.5f) > 36f)
    }

    @Test fun `flick dismiss needs a deliberate throw`() {
        // Old 250dp/s threshold: scroll-release drift dismissed.
        assertFalse(appSheetShouldDismissOnRelease(30f, 250f, dragGatePassed = false))
        assertFalse(appSheetShouldDismissOnRelease(30f, 400f, dragGatePassed = false))
        // Fast but barely travelled: still drift, springs back.
        assertFalse(appSheetShouldDismissOnRelease(10f, 900f, dragGatePassed = false))
        // Deliberate flick: fast and travelled.
        assertTrue(appSheetShouldDismissOnRelease(40f, 700f, dragGatePassed = false))
        assertTrue(appSheetShouldDismissOnRelease(24f, 600f, dragGatePassed = false))
        // 25% drag gate unchanged, at any velocity including zero.
        assertTrue(appSheetShouldDismissOnRelease(150f, 0f, dragGatePassed = true))
        // No downward travel never dismisses.
        assertFalse(appSheetShouldDismissOnRelease(0f, 2000f, dragGatePassed = true))
        // Upward (negative) velocity never flick-dismisses.
        assertFalse(appSheetShouldDismissOnRelease(40f, -900f, dragGatePassed = false))
    }

    @Test fun `slow frame drag tracks the finger 1 to 1 without reversal`() {
        // Simulate the feedback loop that trembled: the finger moves down
        // 2px per event in root space and the sheet follows it exactly, so
        // the LOCAL y never changes. Local deltas would read 0/negative
        // and step the sheet back up; root deltas must stay +2 every event.
        val layoutTopY = 400f
        var fingerRootY = 440f
        var translationY = 0f
        var lastRootY = appSheetRootDragPosition(
            Offset(100f, layoutTopY + (fingerRootY - layoutTopY - translationY)),
            translationY
        ).y
        assertEquals(fingerRootY, lastRootY, 0.001f)
        repeat(20) {
            fingerRootY += 2f
            val localY = fingerRootY - layoutTopY - translationY
            val rootY = appSheetRootDragPosition(
                Offset(100f, layoutTopY + localY), translationY
            ).y
            assertEquals("root delta must equal finger travel", 2f, rootY - lastRootY, 0.001f)
            // Sheet follows the finger 1:1.
            translationY += rootY - lastRootY
            lastRootY = rootY
        }
        assertEquals(40f, translationY, 0.001f)
    }

    @Test fun `root drag position also covers detent growth`() {
        // Growing moves the layout top up; localToRoot already reflects
        // that, so a still finger keeps the same root y while the sheet
        // grows under it (no phantom delta either way).
        val fingerRootY = 440f
        var layoutTopY = 400f
        repeat(10) {
            layoutTopY -= 6f // sheet grows 6px per event
            val localY = fingerRootY - layoutTopY
            val rootY = appSheetRootDragPosition(
                Offset(100f, layoutTopY + localY), 0f
            ).y
            assertEquals(fingerRootY, rootY, 0.001f)
        }
    }
}
