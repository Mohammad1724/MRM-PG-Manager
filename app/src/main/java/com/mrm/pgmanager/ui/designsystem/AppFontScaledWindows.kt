package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.ime
import androidx.core.view.WindowCompat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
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
            SyncDialogStatusBarAppearance()
            com.mrm.pgmanager.ui.components.WindowFeedbackSurface(content = content)
        }
    }
}

/** Set icon contrast on the modal window, never on the hosting Activity. */
@Composable
internal fun SyncDialogStatusBarAppearance() {
    val view = LocalView.current
    val darkTheme = LocalThemeState.current.isDark
    if (!view.isInEditMode) SideEffect {
        findDialogWindow(view)?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !darkTheme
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

/**
 * استیتِ شیت‌های پایینیِ اپ روی ModalBottomSheet استانداردِ متریال.
 *
 * تاریخچه: یک موتورِ درگِ سفارشی (AnchoredDraggable با فنرِ «آهنربایی»)
 * در ۲۰۲۶-۱۲-۰۵ ساخته شد، اما روی گوشیِ کاربر رفتارهای خرابِ پیاپی داد
 * (بسته‌شدنِ درجا هنگامِ بازشدن، غیب‌شدنِ وسطِ درگ، پنجرهٔ نامرئیِ
 * گیرکرده، و در آخر آویزان‌ماندنِ شیت وسطِ راه) و به تصمیمِ خودِ کاربر
 * حذف شد. این‌جا فقط مکانیزمِ خودِ متریال است و هیچ منطقِ درگِ دستی‌ای
 * وجود ندارد:
 *
 * - skipPartiallyExpanded = true: شیت فقط دو لنگر دارد (بازِ کامل و
 *   بسته)؛ درگِ کوتاه با settleِ خودِ متریال سرِ جایش برمی‌گردد و
 *   بستن کشیدنِ عمدی می‌خواهد — همان «سخت‌گیری»ای که کاربر از اول
 *   خواسته بود.
 * - گیتِ فاصله (۲۰۲۶-۱۲-۰۶): نشستن روی Hidden فقط وقتی از
 *   confirmValueChange رد می‌شود که شیت دستِ‌کم ۲۵٪ از ارتفاعِ خودش
 *   کشیده شده باشد؛ فلیکِ تندِ کوتاه دیگر نمی‌بنددش. بستنِ برنامه‌ای
 *   (دکمه، اسکریم، برگشت) از confirmDismiss می‌گذرد و گیت ندارد.
 * - گاردِ صفحه (مثلاً تغییراتِ ذخیره‌نشده) از confirmValueChange روی
 *   مقدارِ Hidden پرسیده می‌شود؛ وتوی آن شیت را باز نگه می‌دارد.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal class AppSheetState(
    internal val m3State: SheetState,
    internal val dismissPolicy: SheetDismissPolicy,
    private val confirmValueChange: (SheetValue) -> Boolean
) {
    val isVisible: Boolean get() = m3State.isVisible


    suspend fun show() {
        m3State.show()
    }

    /** پرسیدنِ گاردِ صفحه برای یک بستنِ برنامه‌ای (لمسِ اسکریم یا دکمهٔ برگشت). */
    internal fun confirmDismiss(): Boolean = confirmValueChange(SheetValue.Hidden)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberAppSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true }
): AppSheetState {
    val policy = remember { SheetDismissPolicy() }
    val currentConfirm by rememberUpdatedState(confirmValueChange)
    // ارجاعِ ساده به خودِ استیت برای خواندنِ آفستِ زنده در لحظهٔ تصمیمِ
    // نشستن؛ در متریال ۱.۳ آفستِ شیت فقط با requireOffset() خوانده می‌شود
    // (anchors و offset عمومی نیستند). لنگرها را SheetDismissPolicy از
    // اندازهٔ واقعیِ پنجره می‌گیرد، نه از آفستِ متحرک.
    val ref = remember { AppSheetStateRef() }
    val m3State = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            target != SheetValue.Hidden ||
                (policy.allowsHide(
                    ref.state?.let { runCatching { it.requireOffset() }.getOrNull() }
                ) && currentConfirm(SheetValue.Hidden))
        }
    )
    ref.state = m3State
    return remember(m3State, policy) {
        AppSheetState(m3State, policy) { target -> currentConfirm(target) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class AppSheetStateRef {
    var state: SheetState? = null
}

/**
 * Body gestures: an upward drag grows the sheet live under the finger before
 * the body scrolls (grow first, then scroll, as approved). Once the tall
 * height is reached, leftover upward motion reaches the body. A downward drag
 * reaches the body first; at its top, leftovers shrink the sheet under the
 * finger. The sheet never settles to Hidden from body scroll — dismissal is
 * owned by the dismiss handle and Material's drag.
 */
internal class AdaptiveSheetBodyScroll : NestedScrollConnection {
    /** 0 = compact height, 1 = tall height. Live from the gesture. */
    var progress by mutableStateOf(0f)
        private set
    /** True while a drag is resizing; controls no-animate tracking. */
    var dragging by mutableStateOf(false)
        private set
    /** Resting open height, decided at settle. */
    var expanded by mutableStateOf(false)
        private set

    private var canExpand = false
    private var imeOpen = false
    private var expandRangePx = 1f
    /** Any delta bigger than this is a synthetic script (e.g. semantics ScrollBy), not a physical frame. */
    private var maxDragStepPx = 512f

    fun updateLayout(hitsCompactCap: Boolean, imeOpen: Boolean, expandRangePx: Int, maxDragStepPx: Int = 512) {
        canExpand = hitsCompactCap
        this.imeOpen = imeOpen
        this.expandRangePx = expandRangePx.coerceAtLeast(1).toFloat()
        this.maxDragStepPx = maxDragStepPx.coerceAtLeast(1).toFloat()
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || imeOpen) return Offset.Zero
        if (kotlin.math.abs(available.y) > maxDragStepPx) return Offset.Zero
        if (available.y < 0f && canExpand && progress < 1f) {
            dragging = true
            // Grow live under the finger before the body sees any upward delta.
            progress = (progress - available.y / expandRangePx).coerceIn(0f, 1f)
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val remainder = available.y.coerceAtLeast(0f)
        if (source != NestedScrollSource.UserInput || imeOpen) return Offset(0f, remainder)
        if (kotlin.math.abs(available.y) > maxDragStepPx) return Offset(0f, remainder)
        if (available.y < 0f && canExpand && progress < 1f) {
            dragging = true
            // Child exhausted (body at its end): grow the sheet live under the finger.
            progress = (progress - available.y / expandRangePx).coerceIn(0f, 1f)
        } else if (available.y > 0f && progress > 0f) {
            dragging = true
            // Body is at its top: shrink the sheet under the finger.
            progress = (progress - available.y / expandRangePx).coerceIn(0f, 1f)
        }
        // Never forward toward-the-top leftovers toward Material's dismiss anchor.
        return Offset(0f, remainder)
    }


    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        dragging = false
        // Velocity-aware settle: an upward fling biases toward the tall height so a
        // partial drag does not snap back to compact.
        val biasTall = available.y < -1200f && canExpand && !imeOpen
        val target = if (progress >= 0.12f || (biasTall && progress > 0.02f)) 1f else 0f
        progress = target
        expanded = target == 1f
        // Consume all leftover velocity: the sheet must never settle to Hidden from body scroll.
        return Velocity.Zero
    }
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
    val context = LocalContext.current
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val bodyScroll = remember(sheetState) { AdaptiveSheetBodyScroll() }
    // 0 = compact, 1 = tall. While dragging, progress tracks the finger with no
    // animation; after release, the remaining distance animates to the resting height.
    val expansion by animateFloatAsState(
        targetValue = bodyScroll.progress,
        animationSpec = if (bodyScroll.dragging) snap() else tween(260),
        label = "sheetTwoHeight"
    )
    // شیت با ساخته‌شدنِ این کامپوزبل باز می‌شود (قراردادِ همهٔ کال‌سایت‌ها:
    // دیالوگ فقط وقتی در کامپوزیشن است که باید دیده شود) و با رفتنش از
    // کامپوزیشن هم از بین می‌رود.
    LaunchedEffect(sheetState) {
        if (!sheetState.m3State.isVisible) sheetState.m3State.show()
    }
    if (sheetState.isVisible) {
        val statusBars = WindowInsets.statusBars
        val ime = WindowInsets.ime
        // Rise the whole sheet by the same amount the cap grows, so the bottom stays flush.
        val windowHeightPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
        val topClearancePx = statusBars.getTop(LocalDensity.current) + with(LocalDensity.current) { 16.dp.roundToPx() }
        val risePx = if (ime.getBottom(LocalDensity.current) > 0) 0f else 0.20f * (windowHeightPx - topClearancePx) * expansion
        ModalBottomSheet(
            onDismissRequest = {
                // بسته‌شدنِ کاملِ شیت یک تیکِ لمسی می‌گیرد؛ این تابع تنها
                // مسیرِ رسیدنِ خبرِ بستن به صفحه است و متریال آن را دقیقاً
                // یک بار، پس از نشستنِ شیت روی لنگرِ بسته صدا می‌زند.
                com.mrm.pgmanager.utils.Haptics.tick(context)
                currentOnDismiss()
            },
            sheetState = sheetState.m3State,
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                // هندسهٔ گیتِ بستن از اندازهٔ واقعیِ همین پنجره خوانده
                // می‌شود (بیرون از لنگرهای داخلیِ متریال): ارتفاعِ قابلِ
                // استفاده و ارتفاعِ کاملِ خودِ شیت.
                val riseInt = risePx.toInt()
                sheetState.dismissPolicy.updateLayout(
                    fullHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else 0,
                    sheetHeight = placeable.height
                )
                layout(placeable.width, placeable.height) {
                    placeable.place(0, -riseInt)
                }
            },
            containerColor = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shape = shape,
            dragHandle = dragHandle?.let { handle ->
                {
                    CompositionLocalProvider(LocalDensity provides parentDensity) {
                        handle()
                    }
                }
            }
        ) {
            CompositionLocalProvider(LocalDensity provides parentDensity) {
                SyncDialogStatusBarAppearance()
                // Constrain the body, not the draggable surface's coordinate
                // space: both heights stay anchored to the bottom of the window.
                val bodyHeightLimit = Modifier.layout { measurable, constraints ->
                    val keyboardOpen = ime.getBottom(this) > 0
                    val maxHeight: Int = if (constraints.hasBoundedHeight) {
                        val topClearance = statusBars.getTop(this) + 16.dp.roundToPx()
                        val available = (constraints.maxHeight - topClearance).coerceAtLeast(constraints.minHeight)
                        val cap = if (keyboardOpen) available.toFloat()
                        else (0.65f + (0.85f - 0.65f) * expansion) * available
                        cap.toInt().coerceAtLeast(constraints.minHeight).coerceAtMost(available)
                    } else constraints.maxHeight
                    val body = measurable.measure(constraints.copy(maxHeight = maxHeight))
                    bodyScroll.updateLayout(
                        hitsCompactCap = !bodyScroll.expanded && constraints.hasBoundedHeight && body.height == maxHeight,
                        imeOpen = keyboardOpen,
                        expandRangePx = if (constraints.hasBoundedHeight) (0.20f * (constraints.maxHeight - statusBars.getTop(this) - 16.dp.roundToPx())).toInt() else 1,
                        maxDragStepPx = with(parentDensity) { 128.dp.roundToPx() }
                    )
                    layout(body.width, body.height) { body.place(0, 0) }
                }
                Column(bodyHeightLimit.nestedScroll(bodyScroll)) {
                    com.mrm.pgmanager.ui.components.WindowFeedbackSurface {
                        Column(content = content)
                    }
                }
            }
        }
    }
}

/** Match the compact starting height; short bodies may measure smaller. */
internal fun appSheetBodyHeightCap(available: Int, imeOpen: Boolean, expanded: Boolean = false): Int =
    if (imeOpen) available else (available * if (expanded) 0.85f else 0.65f).toInt()
