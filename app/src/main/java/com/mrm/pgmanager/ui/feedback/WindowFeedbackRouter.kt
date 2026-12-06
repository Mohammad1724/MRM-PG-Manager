package com.mrm.pgmanager.ui.feedback

/** مستقل از Android: تعیین پنجرهٔ بالایی و fan-out به صفِ اختصاصی هر پنجره. */
internal class WindowFeedbackRouter<T>(private val onTopChanged: (Any?) -> Unit = {}) {
    private data class Sink<T>(val depth: Int, val send: (T) -> Boolean)
    private val windows = linkedMapOf<Any, Sink<T>>()

    private fun top(): Pair<Any, Sink<T>>? = windows.map { (token, sink) -> token to sink }.withIndex()
        .maxWithOrNull(compareBy<IndexedValue<Pair<Any, Sink<T>>>> { it.value.second.depth }.thenBy { it.index })
        ?.value

    @Synchronized
    fun register(depth: Int, send: (T) -> Boolean): Any = Any().also {
        windows[it] = Sink(depth, send)
        onTopChanged(top()?.first)
    }

    @Synchronized
    fun unregister(token: Any) {
        windows.remove(token)
        onTopChanged(top()?.first)
    }

    @Synchronized
    fun deliver(event: T): Boolean = top()?.second?.send?.invoke(event) ?: false

    /** هر host یک صف دارد، نه collectorهای رقیبِ یک Channel. فقط top رسم می‌شود. */
    @Synchronized
    fun broadcast(event: T) { windows.values.forEach { it.send(event) } }
}
