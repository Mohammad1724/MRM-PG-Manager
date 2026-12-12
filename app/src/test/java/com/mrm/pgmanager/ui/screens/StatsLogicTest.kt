package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.PanelNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** منطق خالصِ داشبورد/آمار: نسل درخواست، تعمیر نود انتخابی، latch هشدار. */
class StatsLogicTest {

    @Test fun `stale generation is not current after a newer request starts`() {
        val guard = GenerationGuard()
        val first = guard.next()
        assertTrue(guard.isCurrent(first))
        val second = guard.next()
        assertFalse(guard.isCurrent(first))
        assertTrue(guard.isCurrent(second))
    }

    @Test fun `deleted selected node repairs to all nodes`() {
        val selected = PanelNode(id = 2, name = "old")
        assertNull(repairSelectedNode(selected, listOf(PanelNode(id = 1, name = "a"))))
        assertNull(repairSelectedNode(selected, emptyList()))
        assertNull(repairSelectedNode(null, listOf(PanelNode(id = 1, name = "a"))))
    }

    @Test fun `renamed selected node repairs to the fresh name`() {
        val selected = PanelNode(id = 2, name = "old-name")
        val repaired = repairSelectedNode(selected, listOf(PanelNode(id = 2, name = "new-name")))
        assertEquals("new-name", repaired?.name)
    }

    @Test fun `alert fires once while condition holds and re-arms after it clears`() {
        assertEquals(true to true, alertTransition(condition = true, latched = false))
        // برگشت به تب با latch ماندگار: دوباره نمی‌فرستد.
        assertEquals(false to true, alertTransition(condition = true, latched = true))
        assertEquals(false to false, alertTransition(condition = false, latched = true))
        assertEquals(true to true, alertTransition(condition = true, latched = false))
    }
}
