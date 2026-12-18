package com.mrm.pgmanager.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TemplateOrderTest {
    private fun item(id: Int) = UserTemplateItem(id = id, name = "t$id")

    @Test
    fun storedOrderFirstNewAppendDeletedDrop() {
        val list = listOf(item(1), item(2), item(3), item(4))
        assertEquals(
            listOf(3, 1, 2, 4),
            list.inStoredTemplateOrder(listOf(3, 99, 1)).map { it.id }
        )
    }

    @Test
    fun emptyOrderKeepsPanelOrder() {
        val list = listOf(item(2), item(1))
        assertEquals(listOf(2, 1), list.inStoredTemplateOrder(emptyList()).map { it.id })
    }
}
