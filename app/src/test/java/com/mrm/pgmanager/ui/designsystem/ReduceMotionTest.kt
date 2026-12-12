package com.mrm.pgmanager.ui.designsystem

import androidx.compose.animation.core.snap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قراردادِ «کاهش انیمیشن» — و دلیلِ اینکه تست‌های Compose می‌توانند به idle برسند.
 *
 * `MotionPrefs.reduceMotion` پرچمِ سراسریِ اپ است (از تنظیماتِ اپ و تنظیمِ سیستم
 * روشن می‌شود). دو محل از آن سرِ باز درمی‌آمدند: پلکانِ ورودِ ردیف‌ها
 * ([ListIntro]) و چرخشِ بی‌پایانِ دکمهٔ رفرش. اولی حالا کلاً ساخته نمی‌شود؛
 * این تست همان را قفل می‌کند، چون اگر روزی برگردد، تست‌هایِ صفحه‌ای (مثلِ
 * `ApiKeysScreenTest`) روی `waitForIdle` می‌خوابند و کلِ اجرا سرخ می‌شود.
 */
class ReduceMotionTest {

    @After fun tearDown() {
        MotionPrefs.reduceMotion = false
    }

    @Test fun `list intro staggers when motion is allowed`() {
        MotionPrefs.reduceMotion = false
        val intro = ListIntro(System.nanoTime())
        assertTrue("با حرکتِ عادی ردیف‌های اول باید انیمیت شوند", intro.shouldAnimate(0))
    }

    @Test fun `list intro is fully skipped under reduce motion`() {
        MotionPrefs.reduceMotion = true
        val intro = ListIntro(System.nanoTime())
        // فقط «مدتِ صفر» کافی نیست: خودِ delay و Animatable هم نباید ساخته شوند،
        // وگرنه یک کارِ معلق روی Composition می‌ماند.
        (0 until ListIntro.MAX_ITEMS + 3).forEach { index ->
            assertFalse("ایندهکسِ $index هم نباید انیمیت شود", intro.shouldAnimate(index))
        }
    }

    @Test fun `effective duration collapses to zero under reduce motion`() {
        MotionPrefs.reduceMotion = false
        assertTrue(MotionPrefs.ms(DsDuration.Normal) > 0)
        MotionPrefs.reduceMotion = true
        assertTrue(MotionPrefs.ms(DsDuration.Normal) == 0)
    }
    @Test fun `transitions re-read motion preference after first access`() {
        MotionPrefs.reduceMotion = false
        val normalDialog = DsTransition.dialogEnter
        val normalBanner = DsTransition.bannerExit
        MotionPrefs.reduceMotion = true
        assertFalse(normalDialog == DsTransition.dialogEnter)
        assertFalse(normalBanner == DsTransition.bannerExit)
        MotionPrefs.reduceMotion = false
        assertTrue(normalDialog == DsTransition.dialogEnter)
    }


    @Test fun `sheet springs and hub switch collapse under reduce motion`() {
        MotionPrefs.reduceMotion = false
        val normalHub = DsTransition.hubSwitch(1)
        assertFalse(DsAnim.sheetSettle<Float>() == snap<Float>())
        MotionPrefs.reduceMotion = true
        // Sheet family snaps to the detent; the hub switch must not keep a
        // default-duration fade alive under reduce-motion.
        assertEquals(snap<Float>(), DsAnim.sheetEntry<Float>())
        assertEquals(snap<Float>(), DsAnim.sheetSettle<Float>())
        assertEquals(snap<Float>(), DsAnim.sheetHandle<Float>())
        assertFalse(normalHub == DsTransition.hubSwitch(1))
    }

    @Test fun `banner and field-error transitions collapse under reduce motion`() {
        MotionPrefs.reduceMotion = false
        val bannerEnter = DsTransition.bannerEnter
        val bannerExit = DsTransition.bannerExit
        val expandEnter = DsTransition.expandEnter
        val expandExit = DsTransition.expandExit
        MotionPrefs.reduceMotion = true
        // Zero durations: DsBannerSlot arrival/departure is instant,
        // and the exit settles immediately so the slot uncomposes.
        assertFalse(bannerEnter == DsTransition.bannerEnter)
        assertFalse(bannerExit == DsTransition.bannerExit)
        assertFalse(expandEnter == DsTransition.expandEnter)
        assertFalse(expandExit == DsTransition.expandExit)
    }

    @Test fun `state crossfade collapses under reduce motion and when instant`() {
        MotionPrefs.reduceMotion = false
        val normal = DsTransition.stateCrossfade()
        // Permission-loss style instant swap differs from the fade
        // even with motion allowed.
        assertFalse(normal == DsTransition.stateCrossfade(instant = true))
        MotionPrefs.reduceMotion = true
        // Zero durations: skeleton -> content is an instant swap.
        assertFalse(normal == DsTransition.stateCrossfade())
    }

    @Test fun `fab scroll visibility accumulates instead of flickering`() {
        val fab = FabScrollVisibility(thresholdPx = 48f)
        // Jitter around zero never toggles.
        repeat(20) { fab.onScrollDelta(-3f); fab.onScrollDelta(3f) }
        assertTrue(fab.visible)
        // Sustained downward travel hides; sustained upward shows.
        fab.onScrollDelta(-20f); fab.onScrollDelta(-20f)
        assertTrue(fab.visible)
        fab.onScrollDelta(-20f)
        assertFalse(fab.visible)
        fab.onScrollDelta(10f); fab.onScrollDelta(-10f)
        assertFalse(fab.visible)
        fab.onScrollDelta(60f)
        assertTrue(fab.visible)
    }

    @Test fun `backdrop shapes are cached and quantised`() {
        assertTrue(dsBackdropShape(0f) === dsBackdropShape(0.01f))
        assertTrue(dsBackdropShape(1f) === dsBackdropShape(0.99f))
        assertFalse(dsBackdropShape(0f) === dsBackdropShape(1f))
        assertTrue(dsSheetTopShape(0f) === dsSheetTopShape(0.01f))
        assertFalse(dsSheetTopShape(0f) === dsSheetTopShape(1f))
    }

    @Test fun `tab switch collapses under reduce motion`() {
        MotionPrefs.reduceMotion = false
        val normal = DsTransition.tabSwitch<Int>(forward = true)
        MotionPrefs.reduceMotion = true
        assertFalse(normal == DsTransition.tabSwitch<Int>(forward = true))
    }

    @Test fun `dialog exit delay collapses under reduce motion`() {
        MotionPrefs.reduceMotion = false
        assertEquals(DsDuration.Fast.toLong(), appDialogExitDelayMs())
        MotionPrefs.reduceMotion = true
        assertEquals(0L, appDialogExitDelayMs())
    }
}
