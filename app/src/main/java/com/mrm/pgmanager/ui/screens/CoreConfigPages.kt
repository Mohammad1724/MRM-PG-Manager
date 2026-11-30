package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * صفحه‌های تمام‌صفحهٔ ویرایشِ کانفیگِ کور (ماکاپِ تأییدشدهٔ کاربر، ۲۰۲۶-۱۱-۳۰) —
 * جای حالتِ بصری/JSONِ داخلِ شیت: هر ویرایشگر صفحهٔ خودش را دارد تا کانفیگِ کامل
 * جا شود. «تمام» در بصری تغییراتِ زنده را نگه می‌دارد؛ در JSON دکمهٔ «تمام»
 * متن را روی پیش‌نویس می‌نشاند و «لغو» آن را دور می‌اندازد.
 */
@Composable
private fun CoreConfigPageFrame(
    title: String,
    subtitle: String?,
    windowTag: String,
    closeTag: String,
    onClose: () -> Unit,
    footer: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
    content: @Composable () -> Unit
) {
    val theme = LocalThemeState.current
    AppDialog(
        onDismissRequest = onClose,
        // decorFitsSystemWindows = false: وگرنه پنجرهٔ دیالوگ از صفحه بلندتر
        // می‌شود و فوتر زیرِ لبهٔ نمایش می‌افتد؛ با این حالت اینست‌های واقعیِ
        // سیستم به کامپوز می‌رسند و خودمان اعمالشان می‌کنیم (بازبینیِ کاربر).
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(theme.dialogBgColor)
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding().testTag(windowTag)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            title, Modifier.semantics { heading() },
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, color = theme.inkColor
                        )
                        if (subtitle != null) {
                            Text(subtitle, fontSize = 12.sp, color = theme.mutedColor)
                        }
                    }
                    HostEditorSmallIconButton(
                        icon = AppIcon.Close, label = stringResource(R.string.cd_close),
                        enabled = true, tag = closeTag, onClick = onClose
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) { footer() }
            }
        }
    }
}

@Composable
internal fun CoreConfigVisualPage(
    coreName: String,
    configJson: String,
    isWireGuard: Boolean,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onClose: () -> Unit
) {
    CoreConfigPageFrame(
        title = stringResource(R.string.core_visual_title),
        subtitle = coreName,
        windowTag = "core_visual_window",
        closeTag = "core_visual_close",
        onClose = onClose,
        footer = {
            PGPrimaryButton(
                stringResource(R.string.action_done), onClick = onClose,
                modifier = Modifier.fillMaxWidth().testTag("core_visual_done"),
                icon = null, adorned = false
            )
        }
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            CoreVisualEditor(
                configJson = configJson,
                isWireGuard = isWireGuard,
                enabled = enabled,
                onChange = onChange
            )
        }
    }
}

/** قالب‌بندیِ JSON با تورفتگیِ ۲تایی؛ اگر پارس نشد همان متنِ خام برمی‌گردد. */
private fun prettyCoreJson(raw: String): String {
    val trimmed = raw.trim()
    return try {
        when {
            trimmed.startsWith("{") -> org.json.JSONObject(trimmed).toString(2)
            trimmed.startsWith("[") -> org.json.JSONArray(trimmed).toString(2)
            else -> raw
        }
    } catch (e: Exception) {
        raw
    }
}

private fun coreJsonValid(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    return try {
        when {
            trimmed.startsWith("{") -> { org.json.JSONObject(trimmed); true }
            trimmed.startsWith("[") -> { org.json.JSONArray(trimmed); true }
            else -> false
        }
    } catch (e: Exception) {
        false
    }
}

@Composable
internal fun CoreConfigJsonPage(
    coreName: String,
    configJson: String,
    enabled: Boolean,
    onApply: (String) -> Unit,
    onClose: () -> Unit
) {
    val theme = LocalThemeState.current
    var text by remember { mutableStateOf(configJson) }
    val valid = remember(text) { coreJsonValid(text) }
    val lineCount = remember(text) { if (text.isEmpty()) 0 else text.count { it == '\n' } + 1 }
    CoreConfigPageFrame(
        title = stringResource(R.string.core_json_title),
        subtitle = coreName,
        windowTag = "core_json_window",
        closeTag = "core_json_close",
        onClose = onClose,
        footer = {
            com.mrm.pgmanager.ui.components.PGTextButton(
                stringResource(R.string.cancel), onClick = onClose,
                modifier = Modifier.weight(1f).testTag("core_json_cancel"), enabled = enabled
            )
            PGPrimaryButton(
                stringResource(R.string.action_done),
                onClick = { onApply(text); onClose() },
                modifier = Modifier.weight(1f).testTag("core_json_done"),
                icon = null, adorned = false, enabled = enabled
            )
        }
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Text(
                    stringResource(if (valid) R.string.core_json_valid else R.string.core_json_invalid),
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (valid) DsSemantic.Success else DsSemantic.Danger
                )
                Text(
                    stringResource(R.string.nl_lines_count, lineCount),
                    fontSize = 12.sp, color = theme.mutedColor
                )
                Box(Modifier.weight(1f))
                PGSecondaryButton(
                    stringResource(R.string.core_json_format),
                    onClick = { text = prettyCoreJson(text) },
                    enabled = enabled && valid
                )
            }
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .background(theme.searchBgColor, DsRadius.Md)
                    .padding(12.dp)
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().testTag("core_editor_config"),
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                            lineHeight = 18.sp, color = theme.inkColor,
                            textDirection = TextDirection.Ltr
                        ),
                        cursorBrush = SolidColor(theme.accentPrimary)
                    )
                }
            }
        }
    }
}
