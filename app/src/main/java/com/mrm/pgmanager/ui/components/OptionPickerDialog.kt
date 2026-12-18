package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.primarySurface

/**
 * دیالوگِ انتخابِ تک‌گزینه‌ایِ مشترک — یکدست‌سازیِ ۲۰۲۶-۱۲-۰۶: فیلتر/مرتب‌سازی/گروهٔ
 * کاربران هر سه همین قاب و همین ردیف را گرفتند و انتخابگرِ نقشِ ادمین هم
 * (مرحلهٔ ۳ یکدست‌سازیِ مدیریتِ پنل) روی همین کامپوننت آمد تا قابِ آینه‌ایِ
 * خودش را نگه ندارد.
 *
 * [emptyState] اختیاری است: وقتی فهرست خالی است و دلیلش باید دیده شود
 * (بدونِ مجوز/در حالِ بارگذاری/خطا/هیچ‌کدام) اینجا رندر می‌شود؛ [content]
 * همچنان اجرا می‌شود تا اکشن‌های پایانی (مثل «لغو») در حالتِ خالی هم بمانند.
 * پیش‌فرض `null` است و رفتارِ صدا‌کننده‌های قبلی را عوض نمی‌کند.
 */
@Composable
internal fun OptionPickerDialog(
    title: String,
    onDismiss: () -> Unit,
    emptyState: (@Composable ColumnScope.() -> Unit)? = null,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    LocalChoiceWindow.current.Show(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Lg).verticalScroll(rememberScrollState()).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else DsSpacing.Xs)
        ) {
            Text(title, fontSize = DsFont.Base, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.padding(bottom = DsSpacing.Xs))
            // Empty-state slot arrives/leaves animated; the leaving
            // lambda is retained for the exit and cleared from
            // semantics while leaving. Content (search, cancel)
            // stays composed in both states.
            var retainedEmpty by remember {
                mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(emptyState)
            }
            SideEffect { if (emptyState != null) retainedEmpty = emptyState }
            DsBannerSlot(visible = emptyState != null) {
                Box(
                    if (emptyState == null) Modifier.clearAndSetSemantics {}
                    else Modifier
                ) {
                    retainedEmpty?.invoke(this@Column)
                }
            }
            content()
        }
    }
}

/** ردیفِ گزینه در [OptionPickerDialog]: هدفِ لمسیِ کاملِ ۴۸dp؛ انتخاب‌شده با سطحِ لهجه و تیکِ پایانی. */
@Composable
internal fun PickerOptionRow(label: String, selected: Boolean, modifier: Modifier = Modifier, compact: Boolean = false, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        modifier.fillMaxWidth().then(if (compact) Modifier.height(48.dp) else Modifier.heightIn(min = 48.dp)).clip(DsRadius.Sm)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            Modifier.fillMaxWidth().then(if (compact) Modifier.height(48.dp) else Modifier.heightIn(min = 48.dp))
                .clip(DsRadius.Sm)
                .then(if (!compact || selected) Modifier.primarySurface(theme, selected, DsRadius.Sm, idle = theme.searchBgColor, idleBorder = theme.borderColor) else Modifier)
                .padding(horizontal = DsSpacing.FieldHorizontal),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tight line height: the default Persian line box inflated compact
            // rows and top-aligned the label (same fix as template rows).
            // Compact labels may wrap to two lines inside the 48dp cell.
            Text(label, fontSize = DsFont.Body, lineHeight = DsFont.Body * 1.2f, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = dsAnimateColor(if (selected) theme.onPrimary else theme.inkColor, "pickerOptionContent"), maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (selected) {
                RoundedAppIcon(AppIcon.Check, tint = theme.onPrimary, size = 14.dp, modifier = Modifier.padding(start = DsSpacing.Sm))
            }
        }
        if (compact && !selected) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = DsSpacing.FieldHorizontal)
                .heightIn(min = DsBorder.Hairline).background(theme.borderSubtle))
        }
    }
}
