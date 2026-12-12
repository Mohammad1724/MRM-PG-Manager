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

    @Test fun `fraction with zero ceiling sits on the baseline`() {
        assertEquals(0f, chartFraction(0L, 0L), 1e-6f)
        assertEquals(0.5f, chartFraction(5L, 10L), 1e-6f)
        assertEquals(1f, chartFraction(20L, 10L), 1e-6f)
    }
}
