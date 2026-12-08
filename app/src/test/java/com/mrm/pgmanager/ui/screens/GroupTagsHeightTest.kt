package com.mrm.pgmanager.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class GroupTagsHeightTest {
    @Test fun `tall windows show more tags without growing unbounded`() {
        assertEquals(280, groupTagsMaxHeight(700, imeOpen = false))
        assertEquals(320, groupTagsMaxHeight(1000, imeOpen = false))
    }

    @Test fun `short windows and open keyboard keep the list compact`() {
        assertEquals(190, groupTagsMaxHeight(400, imeOpen = false))
        assertEquals(190, groupTagsMaxHeight(800, imeOpen = true))
    }
}
