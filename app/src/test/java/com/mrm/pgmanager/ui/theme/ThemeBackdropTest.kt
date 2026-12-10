package com.mrm.pgmanager.ui.theme

import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeBackdropTest {

    @Test
    fun `light backdrop is the light page background, never black`() {
        val theme = ThemeState(isDark = false)
        assertEquals(DsNeutral.BackgroundLight, theme.backdropColor)
        assertNotEquals(Color.Black, theme.backdropColor)
    }

    @Test
    fun `dark backdrop is the dark page background`() {
        val theme = ThemeState(isDark = true)
        assertEquals(DsNeutral.BackgroundDark, theme.backdropColor)
    }

    @Test
    fun `amoled backdrop stays pure black`() {
        val theme = ThemeState(isDark = true, amoledDark = true)
        assertEquals(Color.Black, theme.backdropColor)
    }
}
