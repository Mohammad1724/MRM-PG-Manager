package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class GroupTagsHeightTest {
    @Test fun `tag list caps at six rows and shrinks with the keyboard`() {
        assertEquals(288, groupTagsMaxHeight(imeOpen = false))
        assertEquals(144, groupTagsMaxHeight(imeOpen = true))
    }

    @Test fun `larger text keeps a whole number of taller rows`() {
        assertEquals(360, groupTagsMaxHeight(imeOpen = false, rowHeightDp = 60))
        assertEquals(180, groupTagsMaxHeight(imeOpen = true, rowHeightDp = 60))
    }
}
