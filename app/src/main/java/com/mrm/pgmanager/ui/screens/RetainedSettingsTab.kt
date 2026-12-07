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
