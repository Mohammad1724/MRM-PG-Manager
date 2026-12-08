package com.mrm.pgmanager.ui.dialogs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationSubmissionTest {
    @Test fun `repeated confirmation before dismissal is single use`() {
        val submission = ConfirmationSubmission()
        assertTrue(submission.tryClaim("", null))
        assertFalse(submission.tryClaim("", null))
    }

    @Test fun `wrong word does not consume the confirmation`() {
        val submission = ConfirmationSubmission()
        assertFalse(submission.tryClaim("wrong", "DELETE"))
        assertTrue(submission.tryClaim(" DELETE ", "DELETE"))
        assertFalse(submission.tryClaim("DELETE", "DELETE"))
    }

    @Test fun `new confirmation has independent lifetime`() {
        assertTrue(ConfirmationSubmission().tryClaim("حذف", "حذف"))
        assertTrue(ConfirmationSubmission().tryClaim("حذف", "حذف"))
    }
}
