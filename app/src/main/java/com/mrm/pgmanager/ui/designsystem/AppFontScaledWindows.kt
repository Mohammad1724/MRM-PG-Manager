package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrm.pgmanager.ui.theme.LocalThemeState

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
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            com.mrm.pgmanager.ui.components.WindowFeedbackSurface(content = content)
        }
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

/** استیتِ متریال همراه با هندسهٔ واقعیِ همان پنجره؛ بدون کشِ سراسری. */
@OptIn(ExperimentalMaterial3Api::class)
internal class AppSheetState(
    val materialState: SheetState,
    val dismissPolicy: SheetDismissPolicy
) {
    val isVisible: Boolean get() = materialState.isVisible

    suspend fun show() = materialState.show()
}

/**
 * همهٔ شیت‌ها از حالتِ کاملاً باز شروع می‌شوند. برای بستن با کشیدن باید حداقل
 * ۳۵٪ مسیر تا پایین طی شود؛ سرعتِ یک flickِ کوتاه به‌تنهایی کافی نیست.
 *
 * لنگرها در AppModalBottomSheet از اندازهٔ واقعیِ پنجره به‌روز می‌شوند، پس
 * اسکرول، انیمیشنِ ورود و تغییر ارتفاع با کیبورد نقطهٔ شروع را جابه‌جا نمی‌کنند.
 * بستن در حالتِ استراحت (اسکریم/دسترسی‌پذیری) مجاز است و گاردهای خودِ صفحه
 * برای ذخیره‌سازی و تغییراتِ ذخیره‌نشده همچنان تصمیمِ نهایی را می‌گیرند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberAppSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true }
): AppSheetState {
    val policy = remember { SheetDismissPolicy() }
    val currentConfirm = rememberUpdatedState(confirmValueChange)
    // Callback در ساختِ SheetState ثبت می‌شود؛ مرجع برای خواندنِ آفستِ زنده است.
    val ref = remember { AppSheetStateRef() }
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            val allowed = target != SheetValue.Hidden || policy.allowsHide(
                ref.state?.let { runCatching { it.requireOffset() }.getOrNull() }
            )
            allowed && currentConfirm.value(target)
        }
    )
    ref.state = state
    return remember(state, policy) { AppSheetState(state, policy) }
}

@OptIn(ExperimentalMaterial3Api::class)
private class AppSheetStateRef {
    var state: SheetState? = null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: AppSheetState,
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
        sheetState = sheetState.materialState,
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            // این modifier بیرون از draggableAnchors متریال است؛ همان ارتفاع
            // قابل‌استفاده (پس از IME) و ارتفاعِ کاملِ Surface را می‌بیند.
            sheetState.dismissPolicy.updateLayout(
                fullHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else 0,
                sheetHeight = placeable.height
            )
            layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        },
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        shape = shape,
        dragHandle = scaledDragHandle
    ) {
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            com.mrm.pgmanager.ui.components.WindowFeedbackSurface {
                androidx.compose.foundation.layout.Column(content = content)
            }
        }
    }
}
