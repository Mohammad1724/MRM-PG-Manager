package com.mrm.pgmanager

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.theme.LampColor
import com.mrm.pgmanager.ui.theme.ThemeState
import com.mrm.pgmanager.ui.theme.materialColorScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage 7: contrast / roles / settings layer / a11y.
 *
 * The audit numbers this locks: raw gold text on white 1.53, muted text
 * on the muted surface 4.39, light checkbox border 1.92, raw warning
 * text on white 3.19 and raw danger text on the dark card 3.44, plus
 * Material3 primary/secondary pairs that fell below AA (violet).
 */
class Stage7ContrastRolesTest {

    private fun ratio(fg: Color, bg: Color): Double =
        WcagContrast.ratio(fg.toArgb(), bg.toArgb())

    private fun assertAa(label: String, fg: Color, bg: Color) =
        assertTrue("$label ${ratio(fg, bg)}", ratio(fg, bg) >= WcagContrast.AA_TEXT)

    @Test fun `material3 role pairs clear AA for every lamp and theme`() {
        val themes = LampColor.values().flatMap { lamp ->
            listOf(ThemeState(lamp = lamp), ThemeState(lamp = lamp, isDark = true))
        } + listOf(
            ThemeState(customColor = Color(0xFFFACC15)),
            ThemeState(customColor = Color(0xFF8B5CF6), isDark = true),
            ThemeState(customColor = Color(0xFF16A99A)),
            ThemeState(customColor = Color(0xFFD64D8C), isDark = true)
        )
        for (theme in themes) {
            val scheme = theme.materialColorScheme()
            val where = "${theme.lamp} dark=${theme.isDark} custom=${theme.customColor}"
            assertAa("$where primary", scheme.onPrimary, scheme.primary)
            assertAa("$where primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
            assertAa("$where secondary", scheme.onSecondary, scheme.secondary)
            assertAa("$where secondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer)
            assertAa("$where tertiary", scheme.onTertiary, scheme.tertiary)
            assertAa("$where tertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer)
            assertAa("$where background", scheme.onBackground, scheme.background)
            assertAa("$where surface", scheme.onSurface, scheme.surface)
            assertAa("$where surfaceVariant", scheme.onSurfaceVariant, scheme.surfaceVariant)
            assertAa("$where inverseSurface", scheme.inverseOnSurface, scheme.inverseSurface)
            assertAa("$where inversePrimary", scheme.inversePrimary, scheme.inverseSurface)
            assertAa("$where error", scheme.onError, scheme.error)
            assertAa("$where errorContainer", scheme.onErrorContainer, scheme.errorContainer)
            // Primary/secondary also serve as foreground (TextButton
            // label, progress indicator) on the surface.
            assertAa("$where primary on surface", scheme.primary, scheme.surface)
            assertAa("$where secondary on surface", scheme.secondary, scheme.surface)
            assertTrue(
                "$where outline ${ratio(scheme.outline, scheme.surface)}",
                ratio(scheme.outline, scheme.surface) >= WcagContrast.AA_NON_TEXT
            )
        }
    }

    @Test fun `muted text clears AA on the muted surface`() {
        // Was 4.39 (#6B7280 on #F2F4F7): search fields, chips and
        // segmented tracks all put muted text on that surface.
        assertAa("muted on muted", DsNeutral.Muted, DsNeutral.SurfaceMutedLight)
        assertAa("muted on white", DsNeutral.Muted, DsNeutral.SurfaceLight)
        assertAa("muted on page", DsNeutral.Muted, DsNeutral.BackgroundLight)
        val light = ThemeState()
        assertAa("mutedColor on searchBg", light.mutedColor, light.searchBgColor)
        val dark = ThemeState(isDark = true)
        assertAa("mutedColor dark on searchBg", dark.mutedColor, dark.searchBgColor)
    }

    @Test fun `checkbox border clears non-text AA in light theme`() {
        // Was 1.92 (#B8BBC2 on white): the unchecked box was barely
        // visible, so its state could not be identified.
        for (surface in listOf(
            DsNeutral.SurfaceLight, DsNeutral.BackgroundLight, DsNeutral.SurfaceMutedLight
        )) {
            assertTrue(
                "checkbox border on $surface ${ratio(DsNeutral.CheckboxBorderLight, surface)}",
                ratio(DsNeutral.CheckboxBorderLight, surface) >= WcagContrast.AA_NON_TEXT
            )
        }
        assertTrue(
            ratio(DsNeutral.CheckboxBorderDark, DsNeutral.SurfaceDark) >=
                WcagContrast.AA_NON_TEXT
        )
    }

    @Test fun `selected edge delineates the primary fill on adjacent surfaces`() {
        for (lamp in LampColor.values()) {
            val light = ThemeState(lamp = lamp)
            assertTrue(
                "$lamp light edge on white ${ratio(light.primaryEdge, DsNeutral.SurfaceLight)}",
                ratio(light.primaryEdge, DsNeutral.SurfaceLight) >= WcagContrast.AA_NON_TEXT
            )
            assertTrue(
                "$lamp light edge on track ${ratio(light.primaryEdge, light.searchBgColor)}",
                ratio(light.primaryEdge, light.searchBgColor) >= WcagContrast.AA_NON_TEXT
            )
            val dark = ThemeState(lamp = lamp, isDark = true)
            assertTrue(
                "$lamp dark edge on card ${ratio(dark.primaryEdge, dark.cardSurfaceColor)}",
                ratio(dark.primaryEdge, dark.cardSurfaceColor) >= WcagContrast.AA_NON_TEXT
            )
            // Content on the selected fill stays AA (violet included).
            assertAa("$lamp selected content", light.onPrimary, light.primaryFill)
            assertAa("$lamp dark selected content", dark.onPrimary, dark.primaryFill)
        }
    }

    @Test fun `warning and danger text tokens clear AA on every surface`() {
        val light = ThemeState()
        val dark = ThemeState(isDark = true)
        for (surface in listOf(
            DsNeutral.SurfaceLight, DsNeutral.BackgroundLight, DsNeutral.SurfaceMutedLight
        )) {
            assertAa("warning light", light.warningTextColor, surface)
            assertAa("danger light", light.dangerTextColor, surface)
        }
        for (surface in listOf(
            DsNeutral.BackgroundDark, DsNeutral.SurfaceDark,
            DsNeutral.SurfaceSoftDark, DsNeutral.SurfaceMutedDark
        )) {
            assertAa("warning dark", dark.warningTextColor, surface)
            assertAa("danger dark", dark.dangerTextColor, surface)
        }
    }
}
