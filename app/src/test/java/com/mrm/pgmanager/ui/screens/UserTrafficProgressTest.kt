package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class UserTrafficProgressTest {
    @Test fun `label rounds to nearest integer independently of warning thresholds`() {
        assertEquals(9, userTrafficProgress(87, 1000).roundedPercent)
        assertEquals(UserTrafficProgress(.697f, 70, TrafficBand.NORMAL), userTrafficProgress(697, 1000))
        assertEquals(UserTrafficProgress(.7f, 70, TrafficBand.WARNING), userTrafficProgress(700, 1000))
        assertEquals(UserTrafficProgress(.897f, 90, TrafficBand.WARNING), userTrafficProgress(897, 1000))
        assertEquals(UserTrafficProgress(.9f, 90, TrafficBand.DANGER), userTrafficProgress(900, 1000))
    }

    @Test fun `non-divisible byte limits cross thresholds only once reached`() {
        assertEquals(TrafficBand.NORMAL, userTrafficProgress(70, 101).band)
        assertEquals(TrafficBand.WARNING, userTrafficProgress(71, 101).band)
        assertEquals(TrafficBand.WARNING, userTrafficProgress(90, 101).band)
        assertEquals(TrafficBand.DANGER, userTrafficProgress(91, 101).band)
    }

    @Test fun `unlimited and out of range usage preserve safe bar values`() {
        assertEquals(UserTrafficProgress(0f, 0, TrafficBand.NO_LIMIT), userTrafficProgress(50, 0))
        assertEquals(UserTrafficProgress(0f, 0, TrafficBand.NORMAL), userTrafficProgress(-1, 100))
        assertEquals(UserTrafficProgress(1f, 100, TrafficBand.DANGER), userTrafficProgress(Long.MAX_VALUE, 100))
    }

    @Test fun `details card bands switch at 50 80 and 100 percent`() {
        assertEquals(UsageCardBand.GREEN, usageCardBand(0, 1000))
        assertEquals(UsageCardBand.GREEN, usageCardBand(499, 1000))
        assertEquals(UsageCardBand.ORANGE, usageCardBand(500, 1000))
        assertEquals(UsageCardBand.ORANGE, usageCardBand(799, 1000))
        assertEquals(UsageCardBand.DEEP_ORANGE, usageCardBand(800, 1000))
        assertEquals(UsageCardBand.DEEP_ORANGE, usageCardBand(999, 1000))
        assertEquals(UsageCardBand.RED, usageCardBand(1000, 1000))
        assertEquals(UsageCardBand.RED, usageCardBand(1500, 1000))
    }

    @Test fun `details card band overrides for exhausted on-hold and unlimited`() {
        assertEquals(UsageCardBand.RED, usageCardBand(10, 1000, exhausted = true))
        assertEquals(UsageCardBand.RED, usageCardBand(10, 0, exhausted = true))
        assertEquals(UsageCardBand.ON_HOLD, usageCardBand(900, 1000, onHold = true))
        assertEquals(UsageCardBand.UNLIMITED, usageCardBand(900, 0))
        assertEquals(UsageCardBand.GREEN, usageCardBand(-5, 1000))
    }

    @Test fun `tick count rounds fraction over forty thin ticks with a minimum of one`() {
        assertEquals(0, usageTickCount(0f))
        assertEquals(1, usageTickCount(0.001f))
        assertEquals(6, usageTickCount(0.14f))
        assertEquals(20, usageTickCount(0.5f))
        assertEquals(38, usageTickCount(0.94f))
        assertEquals(40, usageTickCount(1f))
    }

    @Test fun `tick count is safe for out of range fractions`() {
        assertEquals(0, usageTickCount(-0.5f))
        assertEquals(0, usageTickCount(Float.NaN))
        assertEquals(40, usageTickCount(2f))
    }

    @Test fun `fill surface sits at fraction of the real card height`() {
        // 200px card: the surface line crosses at height * (1 - fraction).
        assertEquals(0f, usageFillHeightPx(200f, 0f), 0.001f)
        assertEquals(200f, usageFillTopPx(200f, 0f), 0.001f)
        assertEquals(62f, usageFillHeightPx(200f, 0.31f), 0.001f)
        assertEquals(138f, usageFillTopPx(200f, 0.31f), 0.001f)
        assertEquals(144f, usageFillHeightPx(200f, 0.72f), 0.001f)
        assertEquals(56f, usageFillTopPx(200f, 0.72f), 0.001f)
        assertEquals(200f, usageFillHeightPx(200f, 1f), 0.001f)
        assertEquals(0f, usageFillTopPx(200f, 1f), 0.001f)
    }

    @Test fun `fill geometry is safe for out of range values`() {
        assertEquals(0f, usageFillHeightPx(200f, Float.NaN), 0.001f)
        assertEquals(200f, usageFillTopPx(200f, Float.NaN), 0.001f)
        assertEquals(0f, usageFillHeightPx(200f, -0.5f), 0.001f)
        assertEquals(200f, usageFillHeightPx(200f, 2f), 0.001f)
        assertEquals(0f, usageFillHeightPx(0f, 0.5f), 0.001f)
        assertEquals(0f, usageFillTopPx(Float.NaN, 0.5f), 0.001f)
    }
}
