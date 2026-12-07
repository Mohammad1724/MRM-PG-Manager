package com.mrm.pgmanager.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * ثبتِ «کثیف بودن» پیش‌نویس‌های تب‌های تنظیماتِ پنل.
 *
 * خودِ تب‌ها حالا صفحه‌های پیجرند و همه ساخته می‌مانند تا پیش‌نویس‌ها حفظ
 * شوند؛ این ثبت فقط می‌گوید آیا جایی تغییرِ ذخیره‌نشده هست یا نه (گاردِ
 * برگشت و قفلِ ناوبریِ شل از آن می‌خوانند).
 */
internal class SettingsDraftRegistry {
    private val entries = mutableStateMapOf<Any, Boolean>()
    private val tabEntries = mutableStateMapOf<String, Boolean>()
    val isDirty: Boolean get() = entries.values.any { it }
    /** تب‌هایی که پیش‌نویسِ ذخیره‌نشده دارند — نقطهٔ روی برچسبِ تب از این می‌خواند. */
    val dirtyTabs: Set<String> get() = tabEntries.filterValues { it }.keys
    fun update(key: Any, dirty: Boolean, tab: String? = null) {
        entries[key] = dirty
        if (tab != null) tabEntries[tab] = dirty
    }
    fun remove(key: Any, tab: String? = null) {
        entries.remove(key)
        if (tab != null) tabEntries.remove(tab)
    }
}

internal val LocalSettingsDrafts = staticCompositionLocalOf<SettingsDraftRegistry?> { null }

@Composable
internal fun TrackSettingsDraft(dirty: Boolean, tab: String? = null) {
    val registry = LocalSettingsDrafts.current ?: return
    val key = remember { Any() }
    SideEffect { registry.update(key, dirty, tab) }
    DisposableEffect(registry, key, tab) { onDispose { registry.remove(key, tab) } }
}
