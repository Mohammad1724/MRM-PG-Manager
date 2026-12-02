package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrm.pgmanager.ui.theme.LocalThemeState
import java.util.WeakHashMap

/**
 * A dialog or popup owns a separate Compose view, which supplies its own density.
 * Carry the already-scaled parent density into the window rather than multiplying
 * the font scale again. The app baseline and system font preference stay in sync.
 */
@Composable
internal fun AppDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    val parentDensity = LocalDensity.current
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        CompositionLocalProvider(LocalDensity provides parentDensity, content = content)
    }
}

@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val parentDensity = LocalDensity.current
    val theme = LocalThemeState.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = DsRadius.Md,
        containerColor = theme.dialogBgColor,
        tonalElevation = 0.dp,
        border = BorderStroke(DsBorder.Hairline, theme.borderColor)
    ) {
        val menuScope = this
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            menuScope.content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class SheetStateRef {
    var state: SheetState? = null

    // لنگرِ بسته (آفستِ شیت وقتی کاملاً پنهان است) از تاریخچهٔ آفستِ خودِ
    // استیت یاد گرفته می‌شود: بیشترین آفستی که هنگامِ Hidden دیده شده.
    // این مقدار هنگامِ درگ آلوده نمی‌شود، چون وسطِ درگ مقدارِ فعلی هنوز
    // Expanded است. (نسخهٔ اول لنگرِ باز را هم از آفستِ زنده یاد می‌گرفت و
    // وسطِ درگ دنبالِ انگشت حرکت می‌کرد، پس کسرِ کشیدگی همیشه ~۰ می‌شد و
    // گیت عملاً کار نمی‌کرد.)
    var hiddenPos: Float = Float.NaN

    // ارتفاعِ خودِ شیت که AppModalBottomSheet با onSizeChanged اندازه
    // می‌گیرد؛ مسیرِ حرکتِ شیت از باز تا بسته دقیقاً همین ارتفاع است.
    var sheetHeightPx: Float = Float.NaN
}

// رجیستریِ استیت ← رف، تا AppModalBottomSheet بتواند ارتفاعِ اندازه‌گرفته
// را به همان رفی برساند که rememberAppSheetState ساخته است.
@OptIn(ExperimentalMaterial3Api::class)
private val sheetStateRefs = WeakHashMap<SheetState, SheetStateRef>()

/**
 * استیتِ مشترکِ همهٔ شیت‌های پایینیِ اپ — با بستنِ سخت‌گیرانه.
 *
 * چرا: پیش‌فرضِ متریال برای settle این است که یک flickِ رو به پایین با سرعتِ
 * معمولیِ دست، حتی بعد از چند میلی‌متر کشیدن، شیت را می‌بندد؛ کاربر گزارش
 * کرد «یه ذره می‌کشم پایین، کامل بسته می‌شه». این‌جا `confirmValueChange`
 * بستنِ ژستی را فقط وقتی تأیید می‌کند که شیت دست‌کم ۳۵٪ از مسیرِ باز تا
 * بسته کشیده شده باشد؛ کمتر از آن برمی‌گردد سرِ جایش. بستنِ برنامه‌ای
 * (دکمهٔ بستن، لمسِ اسکریم، hide()) وقتی شیت سرِ جایش است اتفاق می‌افتد —
 * کسرِ کشیدگی آن‌جا ~۰ است و همیشه مجاز می‌ماند. `confirmValueChange`ای که
 * خودِ صفحه می‌دهد (مثلِ گاردِ تغییراتِ ذخیره‌نشده در ادیتورها) بعد از این
 * گیت صدا می‌شود و تصمیمِ نهایی با اوست.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberAppSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true }
): SheetState {
    val ref = remember { SheetStateRef() }
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && !sheetDragDismissAllowed(ref)) {
                false
            } else {
                confirmValueChange(target)
            }
        }
    )
    ref.state = state
    sheetStateRefs[state] = ref
    LaunchedEffect(state) {
        snapshotFlow { runCatching { state.requireOffset() }.getOrNull() to state.currentValue }
            .collect { (offset, value) ->
                if (offset == null) return@collect
                if (value == SheetValue.Hidden && (ref.hiddenPos.isNaN() || offset > ref.hiddenPos)) {
                    ref.hiddenPos = offset
                }
            }
    }
    return state
}

@OptIn(ExperimentalMaterial3Api::class)
private fun sheetDragDismissAllowed(ref: SheetStateRef): Boolean {
    val state = ref.state ?: return true
    val offset = runCatching { state.requireOffset() }.getOrNull() ?: return true
    val hidden = ref.hiddenPos
    val span = ref.sheetHeightPx
    if (hidden.isNaN() || span.isNaN() || span <= 0f) return true
    // کسرِ پیموده‌شده از لنگرِ باز تا بسته: در استراحت آفست = hidden - span
    // است (کسر ۰) و در بسته‌شدنِ کامل آفست = hidden (کسر ۱).
    val fraction = 1f - (hidden - offset) / span
    return fraction <= 0.002f || fraction >= 0.35f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    containerColor: Color,
    contentColor: Color,
    tonalElevation: Dp,
    shape: Shape,
    dragHandle: @Composable (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit
) {
    val parentDensity = LocalDensity.current
    val scaledDragHandle: (@Composable () -> Unit)? = if (dragHandle == null) null else {
        {
            CompositionLocalProvider(LocalDensity provides parentDensity) {
                dragHandle()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        shape = shape,
        dragHandle = scaledDragHandle
    ) {
        val sheetScope = this
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            // ارتفاعِ واقعیِ محتوای شیت برای گیتِ بستن با کشیدن لازم است
            // (مسیرِ باز تا بسته = ارتفاعِ شیت)؛ این‌جا اندازه گرفته و در
            // رفِ همان استیت ثبت می‌شود.
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { intSize ->
                        sheetStateRefs[sheetState]?.sheetHeightPx = intSize.height.toFloat()
                    }
            ) {
                sheetScope.content()
            }
        }
    }
}
