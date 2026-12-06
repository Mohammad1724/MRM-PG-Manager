package com.mrm.pgmanager.ui.screens

import androidx.lifecycle.ViewModel
import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** RAM only: never SavedStateHandle/Bundle/disk. Cleared on account change and ViewModel disposal. */
internal class SessionMemory : ViewModel() {
    private var account: Session? = null
    private val buckets = mutableMapOf<String, MemoryDraft>()
    fun bind(session: Session?) {
        if (account == session) return
        buckets.values.forEach { it.clear() }
        buckets.clear()
        account = session
    }
    fun bucket(name: String): MemoryDraft = buckets.getOrPut(name) { MemoryDraft() }
    fun forget(name: String) { buckets.remove(name)?.clear() }
    override fun onCleared() {
        buckets.values.forEach { it.clear() }; buckets.clear(); account = null
    }
}

internal class MemoryDraft {
    private val values = mutableMapOf<String, Any?>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Suppress("UNCHECKED_CAST")
    fun <T> retain(key: String, init: () -> T): T = values.getOrPut(key, init) as T
    fun clear() { scope.cancel(); values.clear() }
}
