package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class GroupTagsHeightTest {
    @Test fun `tall windows show more tags without growing unbounded`() {
        assertEquals(432, groupTagsMaxHeight(700, imeOpen = false))
        assertEquals(576, groupTagsMaxHeight(1000, imeOpen = false))
    }

    @Test fun `short windows and open keyboard keep the list compact`() {
        assertEquals(144, groupTagsMaxHeight(350, imeOpen = false))
        assertEquals(144, groupTagsMaxHeight(800, imeOpen = true))
    }
}
