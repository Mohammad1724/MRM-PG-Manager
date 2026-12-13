package com.mrm.pgmanager.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.screens.metaTextOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * ریاضیاتِ کنتراستِ فاز ۷.۱ — روی JVM، بدونِ Compose و بدونِ دستگاه.
 *
 * چرا مهم است؟ چون «رنگِ متنیِ اکسنت» در زمانِ اجرا محاسبه می‌شود (برای هر
 * چراغ و رنگِ سفارشیِ کاربر). اگر این تابع اشتباه کند، متن روی سطحِ روشن
 * ناخوانا می‌شود و هیچ تستِ دیگری آن را نمی‌گیرد.
 */
class WcagContrastTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private val white = argb(255, 255, 255)
    private val black = argb(0, 0, 0)

    @Test fun `node action text meets AA on light dark and amoled cards`() {
        val cards = listOf(white, argb(20, 30, 51), argb(19, 19, 22))
        val accents = listOf(argb(59, 130, 246), argb(250, 204, 21), argb(52, 119, 223), argb(24, 96, 70), white, black)
        for (card in cards) for (accent in accents) {
            assertTrue(WcagContrast.ratio(WcagContrast.forTextOn(accent, card), card) >= 4.5)
        }
    }

    @Test fun `user metadata meets AA on normal and selected card surfaces`() {
        val blue = Color(0xFF3B82F6)
        for ((page, card) in listOf(
            DsNeutral.BackgroundLight to DsNeutral.SurfaceLight,
            DsNeutral.BackgroundDark to DsNeutral.SurfaceDark
        )) {
            for (surface in listOf(card, blue.copy(alpha = 0.12f).compositeOver(page))) {
                for ((ink, fillAlpha) in listOf(DsSemantic.Violet to 0f, DsSemantic.Violet to 0.10f, DsSemantic.Info to 0.10f)) {
                    val fill = ink.copy(alpha = fillAlpha).compositeOver(surface)
                    assertTrue(WcagContrast.ratio(metaTextOn(ink, fill).toArgb(), fill.toArgb()) >= 4.5)
                }
            }
        }
    }

    // ── پایه ────────────────────────────────────────────────────────────

    @Test fun `black on white is the maximum ratio`() {
        assertEquals(21.0, WcagContrast.ratio(black, white), 0.01)
    }

    @Test fun `identical colors are always ratio one`() {
        assertEquals(1.0, WcagContrast.ratio(argb(120, 130, 140), argb(120, 130, 140)), 0.001)
    }

    @Test fun `ratio is symmetric`() {
        val a = argb(0x5B, 0x64, 0x72)
        val b = argb(0xF8, 0xF9, 0xFA)
        assertEquals(WcagContrast.ratio(a, b), WcagContrast.ratio(b, a), 0.0001)
    }

    @Test fun `known token ratios match the palette table`() {
        // همان اعدادی که در §۳ سند اندازه‌گیری شده بود.
        assertEquals(5.98, WcagContrast.ratio(argb(0x5B, 0x64, 0x72), white), 0.05)   // Tertiary
        assertEquals(4.83, WcagContrast.ratio(argb(0x6B, 0x72, 0x80), white), 0.05)   // Muted
        assertEquals(2.54, WcagContrast.ratio(argb(0x9C, 0xA3, 0xAF), white), 0.05)   // MutedLight (غیرفعال)
        assertEquals(5.02, WcagContrast.ratio(argb(0x15, 0x80, 0x3D), white), 0.05)   // SuccessText
        assertEquals(5.02, WcagContrast.ratio(argb(0xB4, 0x53, 0x09), white), 0.05)   // WarningText
    }

    // ── ترکیبِ alpha (مرزهای نیمه‌شفاف) ──────────────────────────────────

    @Test fun `mixing with alpha one returns the foreground`() {
        assertEquals(argb(0x70, 0x71, 0x74), WcagContrast.mix(argb(0x70, 0x71, 0x74), white, 1.0))
    }

    @Test fun `mixing with alpha zero returns the background`() {
        assertEquals(white, WcagContrast.mix(black, white, 0.0))
    }

    @Test fun `legacy white fourteen percent border fails contrast on dark`() {
        // مرزِ «سفیدِ ۱۴٪» روی سطحِ تیره مضحک‌الوصف کم‌کنتراست بود؛ اینجا فقط
        // ثابت می‌کنیم ترکیبِ alpha همان چیزی را می‌دهد که فکر می‌کنیم.
        val darkSurface = argb(0x19, 0x1A, 0x1E)
        val blended = WcagContrast.mix(white, darkSurface, 0.14)
        assertTrue("۱۴٪ سفید نباید AA مرز را رد کند", WcagContrast.ratio(blended, darkSurface) < WcagContrast.AA_NON_TEXT)
    }

    // ── forTextOn: قلبِ کار ─────────────────────────────────────────────

    @Test fun `gold accent becomes readable on white without losing its hue`() {
        val gold = argb(0xFA, 0xCC, 0x15)
        val text = WcagContrast.forTextOn(gold, white)

        assertTrue(
            "طلاییِ متنی باید AA شود: ${WcagContrast.ratio(text, white)}",
            WcagContrast.ratio(text, white) >= WcagContrast.AA_TEXT
        )
        // لمسِ هنری: فام باید در خانوادهٔ گرمِ طلایی بماند (نه خاکستری/آبی).
        val (hue, sat, _) = WcagContrast.toHsl(text)
        assertTrue("فام باید در بازهٔ ۳۰..۷۰ باشد ولی $hue است", hue in 30f..70f)
        assertTrue("اشباعِ رنگ نباید صفر شود", sat > 0.5f)
    }

    @Test fun `already accessible colors are returned untouched`() {
        val ink = argb(0x1A, 0x1F, 0x2E)
        assertEquals(ink, WcagContrast.forTextOn(ink, white))
    }

    @Test fun `dark theme direction is inverted`() {
        // روی سطحِ تیره باید روشن‌تر شود، نه تیره‌تر.
        val emerald = argb(0x20, 0xA3, 0x6B)
        val darkSurface = argb(0x0E, 0x0F, 0x12)
        val text = WcagContrast.forTextOn(emerald, darkSurface)

        assertTrue(WcagContrast.ratio(text, darkSurface) >= WcagContrast.AA_TEXT)
        assertTrue(
            "نسخهٔ تیره باید روشن‌تر از اصل باشد",
            WcagContrast.relativeLuminance(text) >= WcagContrast.relativeLuminance(emerald)
        )
    }

    @Test fun `every lamp accent reaches AA as text on its theme background`() {
        // همان ۶ چراغِ اپ + یک رنگِ سفارشیِ نمونه — همه باید عبور کنند.
        val lamps = mapOf(
            "GOLD" to argb(0xFA, 0xCC, 0x15),
            "MAGENTA" to argb(0xD6, 0x4D, 0x8C),
            "TURQUOISE" to argb(0x16, 0xA9, 0x9A),
            "SKY_BLUE" to argb(0x3B, 0x82, 0xF6),
            "VIOLET" to argb(0x8B, 0x5C, 0xF6),
            "EMERALD" to argb(0x20, 0xA3, 0x6B)
        )
        for ((name, accent) in lamps) {
            val onLight = WcagContrast.forTextOn(accent, argb(0xF8, 0xF9, 0xFA))
            val onDark = WcagContrast.forTextOn(accent, argb(0x0E, 0x0F, 0x12))
            assertTrue(
                "$name روی سطحِ روشن AA نشد (${WcagContrast.ratio(onLight, argb(0xF8, 0xF9, 0xFA))})",
                WcagContrast.ratio(onLight, argb(0xF8, 0xF9, 0xFA)) >= WcagContrast.AA_TEXT
            )
            assertTrue(
                "$name روی سطحِ تیره AA نشد (${WcagContrast.ratio(onDark, argb(0x0E, 0x0F, 0x12))})",
                WcagContrast.ratio(onDark, argb(0x0E, 0x0F, 0x12)) >= WcagContrast.AA_TEXT
            )
        }
    }

    @Test fun `border helper uses the non-text threshold`() {
        // مرزها ۳:۱ می‌خواهند نه ۴٫۵ — همان توکنی که در پالت تصحیح شد.
        val border = argb(0x85, 0x8D, 0x9B)
        val page = argb(0xF8, 0xF9, 0xFA)
        assertTrue(WcagContrast.ratio(border, page) >= WcagContrast.AA_NON_TEXT)
        assertTrue(
            "مرز نباید به‌جای AA مرز، آستانهٔ متن را رد کند (بی‌دلیل تیره می‌شد)",
            WcagContrast.ratio(border, page) < WcagContrast.AA_TEXT
        )
    }

    @Test fun `content on custom accents meets AA across the color cube`() {
        val navyInk = argb(0x0D, 0x15, 0x26)
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val accent = argb(r, g, b)
            val content = WcagContrast.contentOnAccent(accent, navyInk)
            // The painted pair is content on accentSurfaceForContent
            // (ThemeState.primaryFill): when neither navy nor white
            // reaches AA on the raw accent, the surface darkens until
            // white does — black content read as a hole in the pill.
            // Asserting against the raw accent would demand the black
            // content this design deliberately removed.
            val surface = WcagContrast.accentSurfaceForContent(accent, navyInk)
            assertTrue(
                "Accent $r,$g,$b has insufficient content contrast: ${WcagContrast.ratio(content, surface)}",
                WcagContrast.ratio(content, surface) >= WcagContrast.AA_TEXT
            )
        }
    }

    @Test fun `text on a midtone surface chooses the accessible direction`() {
        val surface = argb(0x99, 0x99, 0x99)
        val result = WcagContrast.forTextOn(argb(0x88, 0x88, 0x88), surface)
        assertTrue(WcagContrast.ratio(result, surface) >= WcagContrast.AA_TEXT)
    }

    @Test fun `text contrast reaches AA on sampled opaque backgrounds`() {
        val foregrounds = listOf(argb(0x88, 0x88, 0x88), argb(0xDC, 0x26, 0x26), argb(0xFA, 0xCC, 0x15))
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val surface = argb(r, g, b)
            for (foreground in foregrounds) {
                val result = WcagContrast.forTextOn(foreground, surface)
                assertTrue("Surface $r,$g,$b must reach AA", WcagContrast.ratio(result, surface) >= WcagContrast.AA_TEXT)
            }
        }
    }

    @Test fun `danger button content contrasts with its light and dark surfaces`() {
        val danger = argb(0xDC, 0x26, 0x26) // Matches GlassRed (DsSemantic.Danger).
        for (surface in listOf(argb(0xFF, 0xFF, 0xFF), argb(0x19, 0x1A, 0x1E), argb(0x13, 0x13, 0x16))) {
            val background = WcagContrast.mix(danger, surface, 0.12)
            val content = WcagContrast.forTextOn(danger, background)
            assertTrue("Danger content must contrast with its tinted surface", WcagContrast.ratio(content, background) >= WcagContrast.AA_TEXT)
        }
    }

    @Test fun `hsl round trip keeps the color`() {
        val c = argb(0x8B, 0x5C, 0xF6)
        val (h, s, l) = WcagContrast.toHsl(c)
        val back = WcagContrast.fromHsl(h, s, l)
        assertTrue(abs(((back shr 16) and 0xFF) - 0x8B) <= 2)
        assertTrue(abs(((back shr 8) and 0xFF) - 0x5C) <= 2)
        assertTrue(abs((back and 0xFF) - 0xF6) <= 2)
    }
}
