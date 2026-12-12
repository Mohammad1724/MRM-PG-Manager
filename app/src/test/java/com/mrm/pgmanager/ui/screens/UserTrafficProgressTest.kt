package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class UserTrafficProgressTest {
    @Test fun `label rounds to nearest integer independently of band thresholds`() {
        assertEquals(9, userTrafficProgress(87, 1000).roundedPercent)
        // 62% is orange everywhere now (list and details share one rule).
        assertEquals(UserTrafficProgress(.62f, 62, UsageBand.ORANGE), userTrafficProgress(620, 1000))
        assertEquals(UserTrafficProgress(.697f, 70, UsageBand.ORANGE), userTrafficProgress(697, 1000))
    }

    @Test fun `unified bands switch at 50 80 and 100 percent`() {
        assertEquals(UsageBand.GREEN, userTrafficProgress(0, 1000).band)
        assertEquals(UsageBand.GREEN, userTrafficProgress(499, 1000).band)
        assertEquals(UsageBand.ORANGE, userTrafficProgress(500, 1000).band)
        assertEquals(UsageBand.ORANGE, userTrafficProgress(799, 1000).band)
        assertEquals(UsageBand.DEEP_ORANGE, userTrafficProgress(800, 1000).band)
        assertEquals(UsageBand.DEEP_ORANGE, userTrafficProgress(999, 1000).band)
        assertEquals(UsageBand.RED, userTrafficProgress(1000, 1000).band)
        assertEquals(UsageBand.RED, userTrafficProgress(1500, 1000).band)
    }

    @Test fun `non-divisible byte limits cross thresholds only once reached`() {
        // 101 bytes: 50% = 50.5 -> orange from 51; 80% = 80.8 -> deep orange from 81.
        assertEquals(UsageBand.GREEN, userTrafficProgress(50, 101).band)
        assertEquals(UsageBand.ORANGE, userTrafficProgress(51, 101).band)
        assertEquals(UsageBand.ORANGE, userTrafficProgress(80, 101).band)
        assertEquals(UsageBand.DEEP_ORANGE, userTrafficProgress(81, 101).band)
        assertEquals(UsageBand.DEEP_ORANGE, userTrafficProgress(100, 101).band)
        assertEquals(UsageBand.RED, userTrafficProgress(101, 101).band)
    }

    @Test fun `band overrides for exhausted on-hold and unlimited`() {
        assertEquals(UsageBand.RED, userTrafficProgress(10, 1000, exhausted = true).band)
        assertEquals(UsageBand.RED, userTrafficProgress(10, 0, exhausted = true).band)
        assertEquals(UsageBand.ON_HOLD, userTrafficProgress(900, 1000, onHold = true).band)
        assertEquals(UsageBand.UNLIMITED, userTrafficProgress(900, 0).band)
        assertEquals(UsageBand.GREEN, userTrafficProgress(-5, 1000).band)
    }

    @Test fun `unlimited expired and disabled are full, active unlimited empty`() {
        // Full ring/bar = 100: roundedPercent always mirrors fraction. The
        // percent label itself is never shown for unlimited (∞ instead).
        assertEquals(UserTrafficProgress(1f, 100, UsageBand.RED), userTrafficProgress(50, 0, exhausted = true))
        assertEquals(UserTrafficProgress(1f, 100, UsageBand.DISABLED), userTrafficProgress(50, 0, disabled = true))
        assertEquals(UserTrafficProgress(0f, 0, UsageBand.UNLIMITED), userTrafficProgress(50, 0))
        // Expired wins over disabled (the Ali-Arjmand screenshot state).
        assertEquals(UsageBand.RED, userTrafficProgress(50, 0, exhausted = true, disabled = true).band)
        assertEquals(UsageBand.DISABLED, userTrafficProgress(500, 1000, disabled = true).band)
    }

    @Test fun `unlimited and out of range usage preserve safe bar values`() {
        assertEquals(UserTrafficProgress(0f, 0, UsageBand.UNLIMITED), userTrafficProgress(50, 0))
        assertEquals(UserTrafficProgress(0f, 0, UsageBand.GREEN), userTrafficProgress(-1, 100))
        assertEquals(UserTrafficProgress(1f, 100, UsageBand.RED), userTrafficProgress(Long.MAX_VALUE, 100))
    }

    @Test fun `ring sweep is fraction of a full circle`() {
        assertEquals(0f, usageRingSweepDegrees(0f), 0.001f)
        assertEquals(50.4f, usageRingSweepDegrees(0.14f), 0.001f)
        assertEquals(180f, usageRingSweepDegrees(0.5f), 0.001f)
        assertEquals(219.6f, usageRingSweepDegrees(0.61f), 0.001f)
        assertEquals(360f, usageRingSweepDegrees(1f), 0.001f)
    }

    @Test fun `ring sweep is safe for out of range fractions`() {
        assertEquals(0f, usageRingSweepDegrees(-0.5f), 0.001f)
        assertEquals(0f, usageRingSweepDegrees(Float.NaN), 0.001f)
        assertEquals(360f, usageRingSweepDegrees(2f), 0.001f)
    }

    @Test fun `wave level sits at fraction of the real ring diameter`() {
        // 200px ring: the water surface crosses at diameter * (1 - fraction).
        assertEquals(200f, usageWaveLevelPx(200f, 0f), 0.001f)
        assertEquals(138f, usageWaveLevelPx(200f, 0.31f), 0.001f)
        assertEquals(78f, usageWaveLevelPx(200f, 0.61f), 0.001f)
        assertEquals(56f, usageWaveLevelPx(200f, 0.72f), 0.001f)
        assertEquals(0f, usageWaveLevelPx(200f, 1f), 0.001f)
    }

    @Test fun `wave geometry is safe for out of range values`() {
        assertEquals(200f, usageWaveLevelPx(200f, Float.NaN), 0.001f)
        assertEquals(200f, usageWaveLevelPx(200f, -0.5f), 0.001f)
        assertEquals(0f, usageWaveLevelPx(200f, 2f), 0.001f)
        assertEquals(0f, usageWaveLevelPx(0f, 0.5f), 0.001f)
        assertEquals(0f, usageWaveLevelPx(Float.NaN, 0.5f), 0.001f)
    }

    @Test fun `wave phase advances and wraps within one cycle`() {
        val cycle = 2f * Math.PI.toFloat()
        assertEquals(0.875f, usageWavePhaseAfter(0f, 0.5f, 1.75f), 0.001f)
        // Crossing the cycle boundary wraps instead of growing unbounded.
        assertEquals(0.25f, usageWavePhaseAfter(cycle - 0.5f, 0.75f / 1.75f, 1.75f), 0.001f)
        // Back layer at 0.62x speed lags the front layer.
        val front = usageWavePhaseAfter(0f, 1f, 1.75f)
        val back = usageWavePhaseAfter(0f, 1f, 1.75f * 0.62f)
        assertEquals(1.75f, front, 0.001f)
        assertEquals(1.085f, back, 0.001f)
    }

    @Test fun `wave phase ignores clock hiccups`() {
        assertEquals(1.2f, usageWavePhaseAfter(1.2f, 0f, 1.75f), 0.001f)
        assertEquals(1.2f, usageWavePhaseAfter(1.2f, -0.5f, 1.75f), 0.001f)
        assertEquals(1.2f, usageWavePhaseAfter(1.2f, Float.NaN, 1.75f), 0.001f)
    }
}
