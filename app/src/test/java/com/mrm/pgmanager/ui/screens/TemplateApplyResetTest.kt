package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Template apply as a renewal: the panel resets usage only when the
 * template's own `reset_usages` is true, so the app offers its own
 * reset toggle (default on) and must state the outcome honestly.
 * These tests lock the decision matrix and the panel-count
 * validation that guards the local period record / success claim.
 */
class TemplateApplyResetTest {

    // ── Extra reset decision ────────────────────────────────────────

    @Test fun `template that already resets usage needs no duplicate reset`() {
        assertFalse(templateApplyNeedsExtraUsageReset(templateResetUsages = true, resetUsageRequested = true))
        assertFalse(templateApplyNeedsExtraUsageReset(templateResetUsages = true, resetUsageRequested = false))
    }

    @Test fun `template without reset_usages gets the extra reset when the toggle is on`() {
        // The reported defect: a 10GB/30d renewal template with
        // reset_usages=false kept the old used traffic.
        assertTrue(templateApplyNeedsExtraUsageReset(templateResetUsages = false, resetUsageRequested = true))
    }

    @Test fun `unknown reset_usages counts as not resetting when the toggle is on`() {
        // read_simple picker entries do not report reset_usages; a
        // duplicate reset of zero usage is harmless, a skipped one
        // is the defect.
        assertTrue(templateApplyNeedsExtraUsageReset(templateResetUsages = null, resetUsageRequested = true))
    }

    @Test fun `toggle off never triggers the extra reset`() {
        assertFalse(templateApplyNeedsExtraUsageReset(templateResetUsages = false, resetUsageRequested = false))
        assertFalse(templateApplyNeedsExtraUsageReset(templateResetUsages = null, resetUsageRequested = false))
    }

    // ── Outcome shown to the admin ──────────────────────────────────

    @Test fun `outcome resets when the template resets or the toggle is on`() {
        assertEquals(
            TemplateUsageResetOutcome.RESETS,
            templateApplyUsageResetOutcome(templateResetUsages = true, resetUsageRequested = false)
        )
        assertEquals(
            TemplateUsageResetOutcome.RESETS,
            templateApplyUsageResetOutcome(templateResetUsages = false, resetUsageRequested = true)
        )
        assertEquals(
            TemplateUsageResetOutcome.RESETS,
            templateApplyUsageResetOutcome(templateResetUsages = null, resetUsageRequested = true)
        )
    }

    @Test fun `outcome keeps usage only when the template says so and the toggle is off`() {
        assertEquals(
            TemplateUsageResetOutcome.KEEPS,
            templateApplyUsageResetOutcome(templateResetUsages = false, resetUsageRequested = false)
        )
    }

    @Test fun `outcome is unknown when the panel did not report reset_usages and the toggle is off`() {
        assertEquals(
            TemplateUsageResetOutcome.UNKNOWN,
            templateApplyUsageResetOutcome(templateResetUsages = null, resetUsageRequested = false)
        )
    }

    // ── Panel count validation ──────────────────────────────────────

    @Test fun `full reported count is accepted`() {
        assertTrue(templateApplyCountAccepted(reportedCount = 1, selectedCount = 1))
        assertTrue(templateApplyCountAccepted(reportedCount = 5, selectedCount = 5))
    }

    @Test fun `zero or short reported count is rejected`() {
        assertFalse(templateApplyCountAccepted(reportedCount = 0, selectedCount = 1))
        assertFalse(templateApplyCountAccepted(reportedCount = 0, selectedCount = 5))
        assertFalse(templateApplyCountAccepted(reportedCount = 3, selectedCount = 5))
    }

    @Test fun `unreported count falls back to the successful response`() {
        // executeBulkCount returns null when the panel sends no
        // count; the HTTP success is then the only evidence.
        assertTrue(templateApplyCountAccepted(reportedCount = null, selectedCount = 1))
        assertTrue(templateApplyCountAccepted(reportedCount = null, selectedCount = 5))
    }

    @Test fun `empty selection is never a completed renewal`() {
        assertFalse(templateApplyCountAccepted(reportedCount = 0, selectedCount = 0))
        assertFalse(templateApplyCountAccepted(reportedCount = null, selectedCount = 0))
    }
}
