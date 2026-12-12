package com.mrm.pgmanager.ui.components

import com.mrm.pgmanager.data.model.TrafficPoint
import org.junit.Assert.assertEquals
import org.junit.Test

/** مقیاس نمودار: سری صفر سقف «۱» جعلی ندارد و کسرها امن‌اند. */
class ChartScaleTest {

    private fun pts(vararg values: Long) = values.mapIndexed { i, v -> TrafficPoint("t$i", v) }

    @Test fun `zero series ceiling is zero not one`() {
        assertEquals(0L, chartCeiling(pts(0, 0, 0)))
        assertEquals(0L, chartCeiling(emptyList()))
    }

    @Test fun `ceiling is the real maximum`() {
        assertEquals(9L, chartCeiling(pts(3, 9, 4)))
    }

    @Test fun `resample preserves endpoints and interpolates`() {
        assertEquals(listOf(0f, 5f, 10f), resampleSeries(listOf(0f, 10f), 3))
        assertEquals(listOf(0f, 10f), resampleSeries(listOf(0f, 4f, 10f), 2))
        assertEquals(listOf(7f, 7f, 7f), resampleSeries(listOf(7f), 3))
        assertEquals(emptyList<Float>(), resampleSeries(emptyList(), 3))
    }

    @Test fun `morph lerps values and ceiling in absolute units`() {
        assertEquals(listOf(5f, 15f), morphSeries(listOf(0f, 10f), listOf(10f, 20f), 0.5f))
        assertEquals(listOf(0f, 10f), morphSeries(listOf(0f, 10f), listOf(10f, 20f), 0f))
        assertEquals(150f, morphCeiling(100f, 200f, 0.5f), 1e-6f)
        assertEquals(0f, chartFractionOf(5f, 0f), 1e-6f)
        assertEquals(0.5f, chartFractionOf(75f, 150f), 1e-6f)
    }

    @Test fun `fraction with zero ceiling sits on the baseline`() {
        assertEquals(0f, chartFraction(0L, 0L), 1e-6f)
        assertEquals(0.5f, chartFraction(5L, 10L), 1e-6f)
        assertEquals(1f, chartFraction(20L, 10L), 1e-6f)
    }
}
