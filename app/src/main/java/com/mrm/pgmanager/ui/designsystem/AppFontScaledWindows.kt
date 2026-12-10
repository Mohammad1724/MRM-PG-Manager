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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.view.WindowCompat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.tween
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

/**
 * Body gesture handling for the two-detent sheet.
 *
 * [progress] is the live height fraction while a gesture owns the sheet
 * (0 = compact, 1 = tall). There is deliberately no "expanded" latch gating
 * growth: regrowth is allowed whenever progress < 1 and the content fills
 * the current cap, so reversing direction mid-gesture never locks the sheet.
 * [expanded] is derived, for callers/tests only.
 */
internal class AdaptiveSheetBodyScroll : NestedScrollConnection {
    var progress by mutableFloatStateOf(0f)
        private set
    var dragging by mutableStateOf(false)
        private set
    val expanded: Boolean get() = !dragging && progress >= 1f

    private var canExpand = false
    private var imeOpen = false
    private var expandRangePx = 1f
    private var gestureStartProgress = 0f

    /**
     * True once the body itself has scrolled downward (toward its top) in the
     * current touch. While set, downward leftover at the body top must NOT
     * shrink the sheet: the touch that scrolled the body to its top ends
     * there, and only the next touch — starting with the body already at its
     * top — may shrink the sheet. Reset at gesture end (post-fling, settle,
     * or the cancelled-gesture observer via [endGestureIfIdle]).
     */
    private var childScrolledDownThisGesture = false

    /** Monotonic scroll-activity counter, for idle gesture-end detection. */
    private var scrollActivity = 0
    fun scrollActivityCount(): Int = scrollActivity

    /**
     * Current animated height fraction, supplied by the composable. On the
     * first delta of a grab, progress is seeded from it so grabbing the sheet
     * mid-settle does not jump.
     */
    var expansionValue: () -> Float = { progress }

    /** Called on release: animate the height from [releaseProgress] to [target]. */
    var onSettle: ((releaseProgress: Float, target: Float, velocityPerSec: Float) -> Unit)? = null

    /** Called when a grab starts, so a running settle animation can be cancelled. */
    var onGrab: (() -> Unit)? = null

    fun updateLayout(hitsCompactCap: Boolean, imeOpen: Boolean, expandRangePx: Int) {
        canExpand = hitsCompactCap
        this.imeOpen = imeOpen
        this.expandRangePx = expandRangePx.coerceAtLeast(1).toFloat()
    }

    private fun beginGestureIfNeeded() {
        if (dragging) return
        onGrab?.invoke()
        progress = expansionValue().coerceIn(0f, 1f)
        gestureStartProgress = progress
        dragging = true
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) scrollActivity++
        // The first upward drag raises the sheet live under the finger: deltas are
        // consumed here, before the body may scroll, until the sheet reaches its
        // tall height. Only the portion needed to finish the rise is consumed;
        // the remaining delta flows on to the body seamlessly.
        if (source == NestedScrollSource.UserInput && !imeOpen &&
            available.y < 0f && canExpand && progress < 1f
        ) {
            beginGestureIfNeeded()
            val needed = (1f - progress) * expandRangePx
            val delta = (-available.y).coerceAtMost(needed)
            progress = (progress + delta / expandRangePx).coerceIn(0f, 1f)
            return Offset(0f, -delta)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || imeOpen) return Offset.Zero
        scrollActivity++
        if (consumed.y > 0f) childScrolledDownThisGesture = true
        if (available.y < 0f && canExpand && progress < 1f) {
            // Child exhausted (body at its end): grow the sheet live under the finger.
            beginGestureIfNeeded()
            val needed = (1f - progress) * expandRangePx
            val delta = (-available.y).coerceAtMost(needed)
            progress = (progress + delta / expandRangePx).coerceIn(0f, 1f)
            return Offset(0f, -delta)
        }
        if (available.y > 0f && progress > 0f && !childScrolledDownThisGesture) {
            // Body is at its top and was already there when this touch began:
            // shrink the sheet under the finger. Only the portion that
            // actually moves the sheet is reported consumed; the excess is
            // not eaten, so arrival at compact has no dead zone. If this same
            // touch scrolled the body to its top, the leftover stays
            // unconsumed (the body's own overscroll shows the top was hit)
            // and the sheet keeps its height until the next touch.
            beginGestureIfNeeded()
            val delta = available.y.coerceAtMost(progress * expandRangePx)
            progress = (progress - delta / expandRangePx).coerceIn(0f, 1f)
            return Offset(0f, delta)
        }
        return Offset.Zero
    }

    /** Upward handle drag grows the sheet the same way a body drag does. */
    fun growFromHandle(deltaPx: Float) {
        if (imeOpen || !canExpand || progress >= 1f || deltaPx <= 0f) return
        beginGestureIfNeeded()
        progress = (progress + deltaPx / expandRangePx).coerceIn(0f, 1f)
    }

    /**
     * Two-detent magnet settle. [velocityY] is the leftover fling velocity in
     * px/s (negative = upward). A fling only biases the settle when this
     * gesture actually moved the sheet, and a downward fling never collapses
     * a sheet that is still near tall — it lands on the nearest detent.
     */
    fun settle(velocityY: Float = 0f) {
        childScrolledDownThisGesture = false
        if (!dragging) return
        dragging = false
        val releaseProgress = progress
        val movedUp = releaseProgress - gestureStartProgress > 0.01f
        val movedDown = gestureStartProgress - releaseProgress > 0.01f
        val target = when {
            velocityY < -1200f && canExpand && !imeOpen && movedUp && releaseProgress > 0.02f -> 1f
            velocityY > 1200f && movedDown && releaseProgress < 0.85f -> 0f
            releaseProgress >= 0.5f -> 1f
            else -> 0f
        }
        progress = target
        val velocityPerSec = (-velocityY / expandRangePx).coerceIn(-8f, 8f)
        onSettle?.invoke(releaseProgress, target, velocityPerSec)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // Gesture end either way: the next touch may shrink the sheet again.
        // A fling the sheet never took part in (body scrolling mid-content,
        // including a body fling that lands on its top) must not move it.
        childScrolledDownThisGesture = false
        if (!dragging) return Velocity.Zero
        settle(available.y)
        return Velocity.Zero
    }

    /**
     * Cancelled-gesture safety net, called by the pointer observer after a
     * short delay. Acts only if no scroll activity happened since the
     * observer fired, so it can never clear state belonging to a new touch
     * that already started.
     */
    fun endGestureIfIdle(activityAtUp: Int) {
        if (activityAtUp != scrollActivity) return
        childScrolledDownThisGesture = false
        if (dragging) settle()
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
    // 0 = compact, 1 = tall. Single source of truth for the animated height:
    // during a drag the layout reads bodyScroll.progress directly (layout-phase
    // read, no recomposition per move event); on release this Animatable is
    // seeded at the release progress and springs to the detent, so there is
    // never a desync jump when the sheet is grabbed mid-settle.
    val expansion = remember(sheetState) { Animatable(0f) }
    var expansionJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    SideEffect {
        bodyScroll.expansionValue = { expansion.value }
        bodyScroll.onGrab = { expansionJob?.cancel() }
        bodyScroll.onSettle = { releaseProgress, target, velocityPerSec ->
            expansionJob?.cancel()
            expansionJob = scope.launch {
                expansion.snapTo(releaseProgress)
                expansion.animateTo(
                    target,
                    spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                    ),
                    initialVelocity = velocityPerSec
                )
            }
        }
    }
    val windowHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
    // آفستِ عمودیِ شیت (px): صفر = حالتِ استراحت؛ >۰ = به‌سوی پایین رفته.
    val sheetOffset = remember { Animatable(windowHeightPx.toFloat()) }
    var sheetTravelPx by remember { mutableIntStateOf(windowHeightPx) }
    // Handle-drag offset: written synchronously during the drag (no per-event
    // coroutine), animated only on spring-back via handleAnim.
    var handleDragPx by remember { mutableFloatStateOf(0f) }
    var handleDragging by remember { mutableStateOf(false) }
    // Top-frame drag (handle strip + header): accumulated downward travel and
    // a real velocity tracker for the flick gate.
    var frameTotalY by remember { mutableFloatStateOf(0f) }
    val frameVelocityTracker = remember {
        androidx.compose.ui.input.pointer.util.VelocityTracker()
    }
    val handleAnim = remember { Animatable(0f) }
    var handleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var hiding by remember { mutableStateOf(false) }
    var predictiveScale by remember { mutableFloatStateOf(1f) }
    val sheetColor = containerColor
    val contentTint = contentColor

    LaunchedEffect(sheetState) { if (!sheetState.isVisible) sheetState.show() }
    if (sheetState.isVisible) {
        val statusBars = WindowInsets.statusBars
        val ime = WindowInsets.ime
        // ورودِ شیت: اسلاید از پایین + محوِ محتوا تا صفر.
        LaunchedEffect(Unit) { sheetOffset.animateTo(0f, tween(280)) }
        val travel = (sheetTravelPx + with(density) { 64.dp.roundToPx() }).coerceAtLeast(1).toFloat()
        val hide: suspend () -> Unit = {
            hiding = true
            // Travel computed at call time: the frame-drag detector captures
            // this lambda, and the sheet may have grown since.
            val hideTravel = (sheetTravelPx + with(density) { 64.dp.roundToPx() })
                .coerceAtLeast(1).toFloat()
            sheetOffset.animateTo(hideTravel, tween(210))
            sheetState.setHidden()
            com.mrm.pgmanager.utils.Haptics.tick(context)
            currentOnDismiss()
        }
        val dismissViaGate: () -> Unit = {
            // Mark hiding before launching so a fast double-tap cannot fire
            // onDismissRequest twice.
            if (!hiding && sheetState.confirmDismiss()) {
                hiding = true
                scope.launch { hide() }
            }
        }

        // Top-frame drag state machine, shared by the whole frame area
        // (handle strip + header row). Down = dismiss path (25%/flick gate),
        // up = grow, exactly as the handle-only drag behaved before.
        fun frameSpringBack() {
            handleDragging = false
            handleJob?.cancel()
            handleJob = scope.launch {
                handleAnim.snapTo(handleDragPx)
                handleAnim.animateTo(
                    0f,
                    spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                    )
                )
                handleDragPx = 0f
            }
        }
        fun frameDragStart() {
            // Seed from the current offset so re-grabbing mid-spring-back
            // does not jump.
            handleJob?.cancel()
            frameTotalY = if (handleDragging) handleDragPx else handleAnim.value
            handleDragPx = frameTotalY
            handleDragging = true
            frameVelocityTracker.resetTracking()
        }
        fun frameDrag(dy: Float, uptimeMillis: Long, position: Offset) {
            frameVelocityTracker.addPosition(uptimeMillis, position)
            if (dy < 0f && frameTotalY <= 0f) {
                // Upward frame drag grows the sheet, same as a body drag.
                bodyScroll.growFromHandle(-dy)
            } else if (dy > 0f || frameTotalY > 0f) {
                frameTotalY = (frameTotalY + dy).coerceAtLeast(0f)
                handleDragPx = frameTotalY
            }
        }
        fun frameDragEnd() {
            val velocityY = frameVelocityTracker.calculateVelocity().y
            // If this drag grew the sheet, settle it.
            bodyScroll.settle(velocityY)
            // Flick threshold in px/s (250dp/s), real tracker measurement.
            val flingPxPerSec = with(parentDensity) { 250.dp.toPx() }
            // قانونِ بستن: دست‌کم ۲۵٪ از ارتفاعِ شیت کشیده شود یا فِلیکِ
            // سریعِ رو‌به‌پایین — همان گیتِ قبلی.
            sheetState.dismissPolicy.updateLayout(sheetTravelPx, sheetTravelPx)
            val shouldHide = frameTotalY > 0f &&
                (sheetState.dismissPolicy.allowsHide(frameTotalY) || velocityY > flingPxPerSec)
            if (shouldHide && sheetState.confirmDismiss()) {
                hiding = true
                handleDragging = false
                scope.launch { hide() }
            } else {
                frameSpringBack()
            }
        }
        fun frameDragCancel() {
            bodyScroll.settle()
            frameSpringBack()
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
                        // Alpha read in the draw phase: entry/exit/handle-drag
                        // motion does not recompose the dialog per frame.
                        .graphicsLayer {
                            val offsetNow = sheetOffset.value +
                                if (handleDragging) handleDragPx else handleAnim.value
                            alpha = (1f - offsetNow / travel).coerceIn(0f, 0.92f)
                        }
                        .background(Color.Black.copy(alpha = 0.32f))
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
                            translationY = sheetOffset.value +
                                if (handleDragging) handleDragPx else handleAnim.value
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
                      Box {
                        Column {
                            // هندل فقط نشانهٔ بصری است؛ کشیدن از کلِ قابِ بالایی
                            // (نوارِ هندل + ردیفِ هدر) با اورلیِ پایین انجام می‌شود.
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                dragHandle?.invoke()
                            }
                            // محدودیتِ ارتفاعِ بدنه؛ یال پایینی همیشه به تهِ صفحه می‌چسبد.
                            val bodyHeightLimit = Modifier.layout { measurable, constraints ->
                                val keyboardOpenInner = ime.getBottom(this) > 0
                                val minBody = maxOf(1, constraints.minHeight)
                                // Height fraction read here, in the layout phase:
                                // live progress while dragging, animated value while
                                // settling. Move events relayout, never recompose.
                                val expansionNow =
                                    if (bodyScroll.dragging) bodyScroll.progress else expansion.value
                                val maxHeight: Int = if (constraints.hasBoundedHeight) {
                                    val topClearance = statusBars.getTop(this) + 16.dp.roundToPx()
                                    val available = (constraints.maxHeight - topClearance).coerceAtLeast(minBody)
                                    val cap = if (keyboardOpenInner) available.toFloat()
                                    else (0.65f + (0.85f - 0.65f) * expansionNow) * available
                                    cap.toInt().coerceAtLeast(minBody).coerceAtMost(available)
                                } else maxOf(1, constraints.maxHeight)
                                val body = measurable.measure(constraints.copy(maxHeight = maxHeight))
                                bodyScroll.updateLayout(
                                    // Content fills the cap (2px tolerance: exact
                                    // equality made growth flicker off). No expanded
                                    // latch — regrowth works at any progress < 1.
                                    hitsCompactCap = constraints.hasBoundedHeight &&
                                        body.height >= maxHeight - 2,
                                    imeOpen = keyboardOpenInner,
                                    expandRangePx = if (constraints.hasBoundedHeight) (0.20f * (constraints.maxHeight - statusBars.getTop(this) - 16.dp.roundToPx())).toInt() else 1
                                )
                                layout(body.width, body.height) { body.place(0, 0) }
                            }
                            // Gesture-end safety net: a cancelled gesture never calls
                            // onPostFling, which would leave the sheet frozen
                            // mid-detent. Observe up/cancel without consuming; the
                            // short delay lets a normal fling settle first.
                            val settleOnGestureEnd = Modifier.pointerInput(bodyScroll) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(
                                            androidx.compose.ui.input.pointer.PointerEventPass.Final
                                        )
                                        if (event.changes.any {
                                                it.previousPressed && !it.pressed
                                            }
                                        ) {
                                            // Unconditional: also clears the
                                            // scrolled-to-top flag when the sheet
                                            // never joined the gesture. The idle
                                            // check keeps a fast next touch safe.
                                            val activityAtUp = bodyScroll.scrollActivityCount()
                                            scope.launch {
                                                kotlinx.coroutines.delay(80)
                                                bodyScroll.endGestureIfIdle(activityAtUp)
                                            }
                                        }
                                    }
                                }
                            }
                            Column(bodyHeightLimit.nestedScroll(bodyScroll).then(settleOnGestureEnd)) {
                                com.mrm.pgmanager.ui.components.WindowFeedbackSurface {
                                    Column(content = content)
                                }
                            }
                        }
                        // Top-frame drag area: handle strip (~20dp) + header row
                        // (~68dp: 10dp padding + 48dp close target + 10dp) = 88dp.
                        // The observer consumes nothing until a vertical drag
                        // passes touch slop, so header buttons (X, back, actions)
                        // keep their taps and press feedback; on takeover it
                        // consumes in the Initial pass, which cancels the child
                        // press/scroll, and drives the frame state machine.
                        // Sheets without a handle opted out of drag-dismiss
                        // (their top is a scrollable form), so no overlay there.
                        if (dragHandle != null) {
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(88.dp)
                                    // Pure gesture observer: never a semantics
                                    // node, so it cannot merge with or occlude
                                    // the header buttons underneath it.
                                    .clearAndSetSemantics { }
                                    .pointerInput(hiding) {
                                        if (hiding) return@pointerInput
                                        awaitPointerEventScope {
                                            while (true) {
                                                val down = awaitPointerEvent(
                                                    androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                                ).changes.firstOrNull {
                                                    !it.previousPressed && it.pressed
                                                } ?: continue
                                                val id = down.id
                                                val startPos = down.position
                                                var lastY = down.position.y
                                                var takenOver = false
                                                while (true) {
                                                    val event = awaitPointerEvent(
                                                        androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                                    )
                                                    val change = event.changes
                                                        .firstOrNull { it.id == id } ?: break
                                                    if (event.changes.count { it.pressed } > 1) {
                                                        if (takenOver) frameDragCancel()
                                                        break
                                                    }
                                                    if (!change.pressed) {
                                                        if (takenOver) frameDragEnd()
                                                        break
                                                    }
                                                    val totalDy = change.position.y - startPos.y
                                                    val totalDx = change.position.x - startPos.x
                                                    if (!takenOver) {
                                                        val slop = viewConfiguration.touchSlop
                                                        if (kotlin.math.abs(totalDy) > slop &&
                                                            kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx)
                                                        ) {
                                                            takenOver = true
                                                            frameDragStart()
                                                            // Apply only the travel beyond
                                                            // slop so takeover does not jump.
                                                            frameDrag(
                                                                totalDy - kotlin.math.sign(totalDy) * slop,
                                                                change.uptimeMillis, change.position
                                                            )
                                                            change.consume()
                                                        }
                                                    } else {
                                                        frameDrag(
                                                            change.position.y - lastY,
                                                            change.uptimeMillis, change.position
                                                        )
                                                        change.consume()
                                                    }
                                                    lastY = change.position.y
                                                }
                                            }
                                        }
                                    }
                            )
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
