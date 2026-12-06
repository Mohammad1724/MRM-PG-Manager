package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.Job
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import org.junit.Test

class SessionMemoryTest {
    @Test fun `same account and remount retrieve the same in-memory draft and progress`() {
        val memory = SessionMemory()
        val account = Session("panel", "token", "admin")
        memory.bind(account)
        val draft = memory.bucket("editor")
        val state = draft.retain("text") { StringBuilder("unfinished") }
        memory.bind(account.copy())
        assertSame(state, memory.bucket("editor").retain("text") { StringBuilder("lost") })
        memory.bind(null)
    }
    @Test fun `account switch clears drafts and cancels jobs without replay`() {
        val memory = SessionMemory()
        memory.bind(Session("panel", "a", "admin"))
        val old = memory.bucket("operation")
        assertTrue(old.scope.coroutineContext[Job]!!.isActive)
        memory.bind(Session("panel", "b", "other"))
        assertFalse(old.scope.coroutineContext[Job]!!.isActive)
        assertNotSame(old, memory.bucket("operation"))
        memory.bind(null)
    }
    @Test fun `explicit discard releases only its own draft`() {
        val memory = SessionMemory()
        val editor = memory.bucket("editor")
        val bulk = memory.bucket("bulk")
        memory.forget("editor")
        assertNotSame(editor, memory.bucket("editor"))
        assertSame(bulk, memory.bucket("bulk"))
        memory.bind(Session("new", "", ""))
    }
}
