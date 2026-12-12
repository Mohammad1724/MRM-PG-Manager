package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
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
internal fun CoreConfigPageFrame(
    title: String,
    subtitle: String?,
    windowTag: String,
    closeTag: String,
    onClose: () -> Unit,
    closeEnabled: Boolean = true,
    footer: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
    content: @Composable () -> Unit
) {
    val theme = LocalThemeState.current
    // مثلِ صفحهٔ اصلیِ ویرایشگر: روییِ داخلِ درختِ اکتیویتی، نه پنجرهٔ
    // دیالوگ — پنجره‌های تمام‌صفحه فوتر را زیرِ لبهٔ نمایش می‌انداختند.
    com.mrm.pgmanager.ui.components.AppEditorPage(onBack = { if (closeEnabled) onClose() }, key = windowTag) {
        Box(
            Modifier.fillMaxSize().background(theme.dialogBgColor)
                .testTag(windowTag)
        ) {
                Column(Modifier.fillMaxSize()) {
                    // سربرگِ تخت عینِ دیالوگِ پنل: عنوان + زیرعنوان + بستن، بدونِ
                    // سطحِ کارتی/حاشیه — قابِ کارتی حسِ «شیتِ کشویی» می‌داد و کاربر
                    // سعی می‌کرد صفحه را با کشیدن ببندد (بازبینیِ مرحلهٔ ۱).
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = DsSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // برگشت در لبهٔ شروع؛ Prev آینه‌ای است و شورون رو به عقب می‌ایستد.
                        HostEditorSmallIconButton(
                            icon = AppIcon.Prev, label = stringResource(R.string.cd_back),
                            enabled = closeEnabled, tag = closeTag, onClick = onClose
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                title, Modifier.semantics { heading() },
                                fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.inkColor
                            )
                            if (subtitle != null) {
                                Text(subtitle, fontSize = DsFont.Body, color = theme.mutedColor)
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                    Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
                    Row(
                        Modifier.fillMaxWidth().background(theme.dialogBgColor)
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) { footer() }
                }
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
    var text by rememberSaveable { mutableStateOf(configJson) }
    val initialText by rememberSaveable { mutableStateOf(configJson) }
    var discardConfirm by rememberSaveable { mutableStateOf(false) }
    val guardedClose: () -> Unit = {
        if (enabled) { if (text != initialText) discardConfirm = true else onClose() }
    }
    val valid = remember(text) { coreJsonValid(text) }
    val lineCount = remember(text) { if (text.isEmpty()) 0 else text.count { it == '\n' } + 1 }
    CoreConfigPageFrame(
        title = stringResource(R.string.core_json_title),
        subtitle = coreName,
        windowTag = "core_json_window",
        closeTag = "core_json_close",
        onClose = guardedClose,
        closeEnabled = enabled,
        footer = {
            com.mrm.pgmanager.ui.components.PGTextButton(
                stringResource(R.string.cancel), onClick = guardedClose,
                modifier = Modifier.weight(0.35f).testTag("core_json_cancel"), enabled = enabled
            )
            PGPrimaryButton(
                stringResource(R.string.action_done),
                onClick = { onApply(text); onClose() },
                modifier = Modifier.weight(0.65f).testTag("core_json_done"),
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
                    fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                    color = if (valid) theme.successTextColor else theme.dangerTextColor
                )
                Text(
                    stringResource(R.string.nl_lines_count, lineCount),
                    fontSize = DsFont.Body, color = theme.mutedColor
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
                            fontFamily = FontFamily.Monospace, fontSize = DsFont.Body,
                            lineHeight = 18.sp, color = theme.inkColor,
                            textDirection = TextDirection.Ltr
                        ),
                        cursorBrush = SolidColor(theme.accentPrimary)
                    )
                }
            }
        }
    }
    if (discardConfirm) {
        com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
            title = stringResource(R.string.host_editor_discard_title),
            message = stringResource(R.string.core_editor_discard_message),
            confirmLabel = stringResource(R.string.host_editor_discard),
            danger = true,
            onDismiss = { discardConfirm = false },
            onConfirm = { if (enabled) { discardConfirm = false; onClose() } }
        )
    }

}
