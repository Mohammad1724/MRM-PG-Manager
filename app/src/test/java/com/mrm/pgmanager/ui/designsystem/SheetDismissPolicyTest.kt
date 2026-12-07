package com.mrm.pgmanager.ui.designsystem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetDismissPolicyTest {
    private fun policy(fullHeight: Int = 1000, sheetHeight: Int = 800) =
        SheetDismissPolicy().apply { updateLayout(fullHeight, sheetHeight) }

    @Test fun `short downward flick cannot dismiss even if its velocity is high`() {
        // Expanded=200, Hidden=1000. سرعت عمداً ورودیِ تصمیم نیست.
        val policy = policy()
        listOf(200.01f, 200.5f, 201f, 208f, 240f, 360f, 399f).forEach {
            assertFalse("A short drag at $it must return to Expanded", policy.allowsHide(it))
        }
    }

    @Test fun `deliberate drag closes at twenty five percent or beyond`() {
        val policy = policy()
        assertTrue(policy.allowsHide(400f))
        assertTrue(policy.allowsHide(700f))
        assertTrue(policy.allowsHide(1000f))
    }

    @Test fun `successive drag frames do not move the expanded anchor`() {
        val policy = policy()
        // گاردِ قبلی expandedPos را در هر فریم برابرِ آفست می‌گذاشت؛ کسر صفر
        // می‌شد و تمامِ این جابه‌جایی‌های کوچک به‌اشتباه مجاز بودند.
        (201..399).forEach { offset ->
            assertFalse("Expanded anchor drifted at $offset", policy.allowsHide(offset.toFloat()))
        }
        assertTrue(policy.allowsHide(400f))
    }

    @Test fun `returning toward the top after a long drag does not latch permission to close`() {
        val policy = policy()
        assertTrue(policy.allowsHide(600f))
        assertFalse(policy.allowsHide(220f))
        assertFalse(policy.allowsHide(200.5f))
    }

    @Test fun `explicit dismissal at the expanded anchor remains possible`() {
        assertTrue(policy().allowsHide(200f))
    }

    @Test fun `upward overscroll does not prevent explicit dismissal`() {
        assertTrue(policy().allowsHide(195f))
    }

    @Test fun `short sheets use their own travel not the screen height`() {
        val policy = policy(sheetHeight = 200)
        assertFalse(policy.allowsHide(805f))
        assertFalse(policy.allowsHide(849f))
        assertTrue(policy.allowsHide(850f))
    }

    @Test fun `full height sheets have an expanded anchor at zero`() {
        val policy = policy(sheetHeight = 1000)
        assertTrue(policy.allowsHide(0f))
        assertFalse(policy.allowsHide(1f))
        assertFalse(policy.allowsHide(249f))
        assertTrue(policy.allowsHide(250f))
    }

    @Test fun `oversized content clamps the expanded anchor to zero like Material`() {
        val policy = policy(sheetHeight = 1400)
        assertFalse(policy.allowsHide(249f))
        assertTrue(policy.allowsHide(250f))
    }

    @Test fun `opening the keyboard updates both anchors without learning animated positions`() {
        val policy = policy()
        policy.updateLayout(fullHeight = 600, sheetHeight = 550)
        assertTrue(policy.allowsHide(50f))
        assertFalse(policy.allowsHide(51f))
        assertFalse(policy.allowsHide(187f))
        assertTrue(policy.allowsHide(188f))
    }

    @Test fun `content growth and shrinking immediately replace the old anchors`() {
        val policy = policy(sheetHeight = 200)
        policy.updateLayout(fullHeight = 1000, sheetHeight = 800)
        assertTrue(policy.allowsHide(200f))
        assertFalse(policy.allowsHide(210f))
        policy.updateLayout(fullHeight = 1000, sheetHeight = 200)
        assertTrue(policy.allowsHide(800f))
        assertFalse(policy.allowsHide(810f))
    }

    @Test fun `rotation replaces the old window geometry`() {
        val policy = policy()
        policy.updateLayout(fullHeight = 500, sheetHeight = 500)
        assertFalse(policy.allowsHide(124f))
        assertTrue(policy.allowsHide(125f))
    }

    @Test fun `unmeasured sheets and unavailable offsets fail closed`() {
        assertFalse(SheetDismissPolicy().allowsHide(500f))
        val policy = policy()
        assertFalse(policy.allowsHide(null))
        assertFalse(policy.allowsHide(Float.NaN))
        assertFalse(policy.allowsHide(Float.POSITIVE_INFINITY))
        assertFalse(policy.allowsHide(Float.NEGATIVE_INFINITY))
    }

    @Test fun `empty or unbounded layout invalidates previously measured anchors`() {
        val policy = policy()
        policy.updateLayout(fullHeight = 1000, sheetHeight = 0)
        assertFalse(policy.allowsHide(1000f))
        policy.updateLayout(fullHeight = 0, sheetHeight = 800)
        assertFalse(policy.allowsHide(0f))
        policy.updateLayout(fullHeight = 1000, sheetHeight = 800)
        assertTrue(policy.allowsHide(480f))
    }

    @Test fun `policies for separate sheets cannot contaminate each other`() {
        val tall = policy(sheetHeight = 800)
        val short = policy(sheetHeight = 200)
        assertTrue(short.allowsHide(800f))
        assertFalse(tall.allowsHide(220f))
        short.updateLayout(fullHeight = 500, sheetHeight = 300)
        assertFalse(tall.allowsHide(220f))
        assertTrue(tall.allowsHide(480f))
    }
}
