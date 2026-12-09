package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import com.mrm.pgmanager.ui.designsystem.DsRadius
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.view.WindowCompat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.SheetValue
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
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
/**
 * استیتِ شیت‌های پایینیِ اپ. نسخهٔ دوم: شیت کاملاً سفارشی است؛ نه از
 * ModalBottomSheet متریال استفاده می‌شود.
 *
 * - دو ارتفاعِ استراحت (فشرده ~۶۵٪ و بلند ~۸۵٪)؛ ارتفاع با ژِسچر بدنه
 *   **زنده** زیر انگشت بالا و پایین می‌رود؛ لبهٔ پایینی همیشه به پایینِ
 *   صفحه می‌چسبد (وضعیتِ آفست با لنگری مستقل جابه‌جا نمی‌شود).
 * - بستن فقط از: کشیدنِ هندل (≥۲۵٪ ارتفاع با فِلیکِ سریع)، لمسِ اسکرَم،
 *   Back سیستم/پیش‌نمایش Back، و دکمه‌های صریحِ صفحه (×/Cancel/Back).
 *   اسکرولِ بدنه هیچ‌وقت شیت را نمی‌بندد.
 * - گاردِ خام‌شدن (پیش از بسته‌شدن) با confirmValueChange روی Hidden
 *   اعمال می‌شود؛ وتو شیت را سرِ جایش نگه می‌دارد.
 * - حرکت‌ها: ورود با اسلایدِ نرم از پایین + محوِ اسکرَم؛ خروج مشابه؛
 *   پیش‌نمایش Back با کوچک‌شدنِ شیت همراه می‌شود.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal class AppSheetState(
    internal val dismissPolicy: SheetDismissPolicy,
    private val confirmValueChange: (SheetValue) -> Boolean
) {
    var isVisible by mutableStateOf(false)
        internal set

    suspend fun show() {
        isVisible = true
    }

    internal fun setHidden() {
        isVisible = false
    }

    /** پرسیدنِ گاردِ صفحه برای یک بستنِ برنامه‌ای (لمسِ اسکرَم یا دکمهٔ برگشت). */
    internal fun confirmDismiss(): Boolean = confirmValueChange(SheetValue.Hidden)
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun rememberAppSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true }
): AppSheetState {
    val policy = remember { SheetDismissPolicy() }
    val currentConfirm by rememberUpdatedState(confirmValueChange)
    return remember(policy) { AppSheetState(policy) { target -> currentConfirm(target) } }
}

/** Body gesture handling for the two-detent sheet. Tracks the gesture's dominant
 * direction first; a gesture can only grow OR shrink the sheet, never both, so a
 * quick downward swipe can never grow the sheet out from under its start point. */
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

    private enum class GestureMode { None, Grow, Shrink }

    private var mode = GestureMode.None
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
        // The approved gesture order: the FIRST upward finger drag grows the sheet live
        // under the finger (consuming deltas here, before the body may scroll); only once
        // the sheet reaches its tall height does the body start scrolling. An upward drag
        // is a positive scroll delta in Compose; a downward drag is negative.
        if (source == NestedScrollSource.UserInput && !imeOpen && kotlin.math.abs(available.y) <= maxDragStepPx) {
            if (mode == GestureMode.None && available.y != 0f) {
                mode = if (available.y > 0f && canExpand) GestureMode.Grow else GestureMode.Shrink
            }
            if (mode == GestureMode.Grow && available.y > 0f && canExpand && progress < 1f) {
                dragging = true
                val needed = (1f - progress) * expandRangePx
                val delta = available.y.coerceAtMost(needed)
                progress = (progress + delta / expandRangePx).coerceIn(0f, 1f)
                // Consume only the portion needed to grow; the rest scrolls the body.
                return Offset(0f, delta)
            }
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && !imeOpen && kotlin.math.abs(available.y) <= maxDragStepPx) {
            if (mode == GestureMode.None && available.y != 0f) {
                mode = if (available.y > 0f && canExpand) GestureMode.Grow else GestureMode.Shrink
            }
            if (mode == GestureMode.Shrink && available.y < 0f && progress > 0f) {
                dragging = true
                // Body is at its top: shrink the sheet back toward compact under the finger.
                val delta = (-available.y).coerceAtMost(progress * expandRangePx)
                progress = (progress - delta / expandRangePx).coerceIn(0f, 1f)
                return Offset(0f, -delta)
            }
        }
        // Everything the body could not consume is swallowed here: the body path can
        // never forward a leftover down/up swipe to the sheet's dismiss path.
        return Offset(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        dragging = false
        mode = GestureMode.None
        // Velocity-aware settle: an upward fling biases toward the tall height so a
        // partial drag does not snap back to compact.
        val biasTall = available.y > 1200f && canExpand && !imeOpen
        val target = if (progress >= 0.12f || (biasTall && progress > 0.02f)) 1f else 0f
        progress = target
        expanded = target == 1f
        return Velocity.Zero
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    val density = LocalDensity.current
    val context = LocalContext.current
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val scope = rememberCoroutineScope()
    val bodyScroll = remember(sheetState) { AdaptiveSheetBodyScroll() }
    // 0 = compact, 1 = tall. در طولِ ژست این مقدار با snap تغییر می‌کند.
    val expansion by animateFloatAsState(
        targetValue = bodyScroll.progress,
        animationSpec = if (bodyScroll.dragging) snap() else tween(230),
        label = "sheetTwoHeight"
    )
    val windowHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
    // آفستِ عمودیِ شیت (px): صفر = حالتِ استراحت؛ >۰ = به‌سوی پایین رفته.
    val sheetOffset = remember { Animatable(windowHeightPx.toFloat()) }
    var sheetTravelPx by remember { mutableIntStateOf(windowHeightPx) }
    var hiding by remember { mutableStateOf(false) }
    var predictiveScale by remember { mutableFloatStateOf(1f) }
    val sheetColor = containerColor
    val contentTint = contentColor

    LaunchedEffect(sheetState) { if (!sheetState.isVisible) sheetState.show() }
    if (sheetState.isVisible) {
        val statusBars = WindowInsets.statusBars
        val ime = WindowInsets.ime
        val keyboardOpen = ime.getBottom(density) > 0
        val statusTop = statusBars.getTop(density) + with(density) { 16.dp.roundToPx() }
        // ورودِ شیت: اسلاید از پایین + محوِ محتوا تا صفر.
        LaunchedEffect(Unit) { sheetOffset.animateTo(0f, tween(280)) }
        val travel = (sheetTravelPx + with(density) { 64.dp.roundToPx() }).coerceAtLeast(1).toFloat()
        val scrimAlpha = (1f - sheetOffset.value / travel).coerceIn(0f, 0.92f)
        val hide: suspend () -> Unit = {
            hiding = true
            sheetOffset.animateTo(travel, tween(210))
            sheetState.setHidden()
            com.mrm.pgmanager.utils.Haptics.tick(context)
            currentOnDismiss()
        }
        val dismissViaGate: () -> Unit = {
            if (!hiding && sheetState.confirmDismiss()) scope.launch { hide() }
        }

        Dialog(
            onDismissRequest = dismissViaGate,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            SyncDialogStatusBarAppearance()
            androidx.activity.compose.PredictiveBackHandler(enabled = !hiding) { events ->
                try {
                    events.collect { event -> predictiveScale = 1f - (event.progress * 0.12f) }
                    predictiveScale = 1f
                    dismissViaGate()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    predictiveScale = 1f
                }
            }
            Box(Modifier.fillMaxSize()) {
                // اسکرَم: لمسِ بیرونِ شیت با همان قانونِ گیت (پیش از بستن می‌پرسد).
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f * scrimAlpha))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            enabled = !hiding,
                            onClick = dismissViaGate
                        )
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = sheetOffset.value
                            scaleX = predictiveScale
                            scaleY = predictiveScale
                        }
                        .onSizeChanged { sheetTravelPx = it.height },
                    shape = shape,
                    color = sheetColor,
                    contentColor = contentTint,
                    tonalElevation = tonalElevation,
                    shadowElevation = 12.dp
                ) {
                    CompositionLocalProvider(LocalDensity provides parentDensity) {
                        Column {
                            // هندل: تنها ناحیهٔ کشیدنِ شیت برای بستن؛ با اشارهٔ لمس می‌ماند.
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(hiding) {
                                        if (hiding) return@pointerInput
                                        var totalY = 0f
                                        var velocityY = 0f
                                        val flingPx = with(parentDensity) { 125.dp.toPx() }
                                        detectDragGestures(
                                            onDragStart = { totalY = 0f; velocityY = 0f },
                                            onDrag = { change, dragAmount ->
                                                val dy = dragAmount.y
                                                velocityY = 0.8f * velocityY + 0.2f * dy * 60f
                                                if (dy > 0f || totalY > 0f) {
                                                    totalY = (totalY + dy).coerceAtLeast(0f)
                                                    change.consume()
                                                    scope.launch { sheetOffset.snapTo(totalY) }
                                                }
                                            },
                                            onDragEnd = {
                                                // قانونِ بستن: دست‌کم ۲۵٪ از ارتفاعِ شیت کشیده شود
                                                // یا فِلیکِ سریعِ رو‌به‌پایین — همان گیتِ قبلی.
                                                sheetState.dismissPolicy.updateLayout(sheetTravelPx, sheetTravelPx)
                                                val shouldHide = totalY > 0f &&
                                                    (sheetState.dismissPolicy.allowsHide(totalY) || velocityY > flingPx)
                                                if (shouldHide && sheetState.confirmDismiss()) {
                                                    hiding = true
                                                    scope.launch { hide() }
                                                } else {
                                                    scope.launch {
                                                        sheetOffset.animateTo(
                                                            0f,
                                                            spring(
                                                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                                                            )
                                                        )
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch { sheetOffset.animateTo(0f, tween(200)) }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                dragHandle?.invoke()
                            }
                            // محدودیتِ ارتفاعِ بدنه؛ یال پایینی همیشه به تهِ صفحه می‌چسبد.
                            val bodyHeightLimit = Modifier.layout { measurable, constraints ->
                                val keyboardOpenInner = ime.getBottom(this) > 0
                                val minBody = maxOf(1, constraints.minHeight)
                                val maxHeight: Int = if (constraints.hasBoundedHeight) {
                                    val topClearance = statusBars.getTop(this) + 16.dp.roundToPx()
                                    val available = (constraints.maxHeight - topClearance).coerceAtLeast(minBody)
                                    val cap = if (keyboardOpenInner) available.toFloat()
                                    else (0.65f + (0.85f - 0.65f) * expansion) * available
                                    cap.toInt().coerceAtLeast(minBody).coerceAtMost(available)
                                } else maxOf(1, constraints.maxHeight)
                                val body = measurable.measure(constraints.copy(maxHeight = maxHeight))
                                bodyScroll.updateLayout(
                                    hitsCompactCap = !bodyScroll.expanded && constraints.hasBoundedHeight && body.height == maxHeight,
                                    imeOpen = keyboardOpenInner,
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
        }
    }
}

/** Match the compact starting height; short bodies may measure smaller. */
internal fun appSheetBodyHeightCap(available: Int, imeOpen: Boolean, expanded: Boolean = false): Int =
    if (imeOpen) available else (available * if (expanded) 0.85f else 0.65f).toInt()
