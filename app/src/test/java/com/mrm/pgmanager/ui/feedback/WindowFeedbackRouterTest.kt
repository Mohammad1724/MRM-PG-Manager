package com.mrm.pgmanager.ui.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowFeedbackRouterTest {
    @Test fun empty_router_falls_back_to_root() {
        assertFalse(WindowFeedbackRouter<String>().deliver("root"))
    }

    @Test fun only_top_window_receives_and_disposal_restores_parent() {
        val router = WindowFeedbackRouter<String>()
        val received = mutableListOf<String>()
        val parent = router.register(1) { received.add("parent:$it") }
        val child = router.register(2) { received.add("child:$it") }
        assertTrue(router.deliver("one"))
        router.unregister(child)
        assertTrue(router.deliver("two"))
        router.unregister(parent)
        assertFalse(router.deliver("three"))
        assertEquals(listOf("child:one", "parent:two"), received)
    }

    @Test fun newest_sibling_wins_but_lower_depth_never_steals() {
        val router = WindowFeedbackRouter<Int>()
        val received = mutableListOf<Int>()
        router.register(2) { received.add(it) }
        val sibling = router.register(2) { received.add(it * 10) }
        router.register(1) { error("Lower window received event") }
        router.deliver(1)
        router.unregister(sibling)
        router.deliver(2)
        assertEquals(listOf(10, 2), received)
    }

    @Test fun unavailable_window_allows_root_fallback() {
        val router = WindowFeedbackRouter<String>()
        router.register(1) { false }
        assertFalse(router.deliver("message"))
    }
    @Test fun broadcast_uses_independent_queues_and_top_identity_tracks_disposal() {
        val tops = mutableListOf<Any?>()
        val router = WindowFeedbackRouter<String> { tops.add(it) }
        val parentEvents = mutableListOf<String>()
        val childEvents = mutableListOf<String>()
        val parent = router.register(1) { parentEvents.add(it) }
        val child = router.register(2) { childEvents.add(it) }
        router.broadcast("success before close")
        assertEquals(listOf("success before close"), parentEvents)
        assertEquals(parentEvents, childEvents)
        assertEquals(child, tops.last())
        router.unregister(child)
        assertEquals(parent, tops.last())
        router.unregister(parent)
        assertEquals(null, tops.last())
    }

}
