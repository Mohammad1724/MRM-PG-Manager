package com.mrm.pgmanager.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics

/** پیش‌نویسِ تبِ بازدیدشده زنده می‌ماند، ولی تبِ غیرفعال رسم/فوکوس/خوانده نمی‌شود. */
@Composable
internal fun RetainedSettingsTab(active: Boolean, content: @Composable () -> Unit) {
    Layout(content = content, modifier = if (active) Modifier else Modifier.clearAndSetSemantics { }) { children, constraints ->
        if (!active) layout(0, 0) { }
        else {
            val measured = children.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            layout(constraints.maxWidth, measured.maxOfOrNull { it.height } ?: 0) {
                measured.forEach { it.place(0, 0) }
            }
        }
    }
}

internal class SettingsDraftRegistry {
    private val entries = mutableStateMapOf<Any, Boolean>()
    val isDirty: Boolean get() = entries.values.any { it }
    fun update(key: Any, dirty: Boolean) { entries[key] = dirty }
    fun remove(key: Any) { entries.remove(key) }
}

internal val LocalSettingsDrafts = staticCompositionLocalOf<SettingsDraftRegistry?> { null }

@Composable
internal fun TrackSettingsDraft(dirty: Boolean) {
    val registry = LocalSettingsDrafts.current ?: return
    val key = remember { Any() }
    SideEffect { registry.update(key, dirty) }
    DisposableEffect(registry, key) { onDispose { registry.remove(key) } }
}
