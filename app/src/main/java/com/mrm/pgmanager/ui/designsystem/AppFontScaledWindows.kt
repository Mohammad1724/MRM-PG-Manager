package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import com.mrm.pgmanager.ui.designsystem.DsRadius
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.mrm.pgmanager.R
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.IntOffset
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
    // TalkBack pane name announced when the dialog opens; without it the
    // sheet is just "dialog" and the user must explore to learn where
    // they are. Callers that already set paneTitle on their root may omit.
    paneTitle: String? = null,
    content: @Composable () -> Unit
) {
    val parentDensity = LocalDensity.current
    // Enter/exit for every dialog from this one shared point
    // (DsTransition.dialogEnter/dialogExit; reduce-motion durations are
    // zero, so both collapse to instant). Entry starts on first
    // composition via a transition state seeded false -> true, so the
    // content (and its semantics) is present from the first frame and
    // only fades/scales in.
    val transitionState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }
    var exiting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    // Scrim/back dismissal is intercepted so the exit can play before the
    // caller removes the dialog. Some callers veto dismissal (busy
    // confirm, running bulk create): if the dialog is still composed
    // after the callback, the veto held and the content animates back
    // in instead of leaving an invisible dialog behind. If the caller
    // did remove it, this composition (and the coroutine) is disposed
    // and the restore never runs. Programmatic closes from inside the
    // content (confirm/cancel buttons flipping caller state) still
    // remove the window instantly — only the window owner can animate
    // those, and retaining disposed content would break the
    // LocalChoiceWindow seam and stale-state safety.
    val requestDismiss: () -> Unit = {
        if (!exiting) {
            exiting = true
            transitionState.targetState = false
            scope.launch {
                delay(appDialogExitDelayMs())
                currentOnDismiss()
                delay(50)
                exiting = false
                transitionState.targetState = true
            }
        }
    }
    Dialog(onDismissRequest = requestDismiss, properties = properties) {
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            SyncDialogStatusBarAppearance()
            SyncWindowSecurity()
            val animatedContent: @Composable () -> Unit = {
                AnimatedVisibility(
                    visibleState = transitionState,
                    enter = DsTransition.dialogEnter,
                    exit = DsTransition.dialogExit
                ) {
                    Box {
                        content()
                        if (exiting) {
                            // During the exit the content is leaving: block
                            // pointer input and TalkBack activation so a
                            // confirm cannot fire after dismissal was
                            // already decided.
                            Box(
                                Modifier.matchParentSize()
                                    .clearAndSetSemantics {}
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent().changes
                                                    .forEach { it.consume() }
                                            }
                                        }
                                    }
                            )
                        }
                    }
                }
            }
            if (paneTitle.isNullOrBlank()) {
                com.mrm.pgmanager.ui.components.WindowFeedbackSurface(content = animatedContent)
            } else {
                Box(Modifier.semantics { this.paneTitle = paneTitle }) {
                    com.mrm.pgmanager.ui.components.WindowFeedbackSurface(content = animatedContent)
                }
            }
        }
    }
}

/** Exit wait before the dismiss callback fires; zero under reduce-motion. */
internal fun appDialogExitDelayMs(): Long = MotionPrefs.ms(DsDuration.Fast).toLong()

/**
 * Pin the sheet's Dialog window to the display itself. With
 * decorFitsSystemWindows=false the platform may size/position the dialog
 * window taller than the visible display (observed on the user's Samsung:
 * the bottom-pinned sheet ran ~32dp past the screen bottom, half-cutting
 * the floating Cancel/Save footer in group/template editors even though
 * callers apply navigationBarsPadding). MATCH_PARENT + top gravity +
 * no NO_LIMITS flag keeps the window exactly on-screen, so the sheet's
 * bottom edge is the screen's bottom edge and caller inset padding lifts
 * footers clear of the gesture bar as intended.
 */
private fun applySheetWindowPin(window: android.view.Window) {
    val attrs = window.attributes
    val gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
    val flags = attrs.flags and
        android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() or
        android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    if (attrs.width != android.view.WindowManager.LayoutParams.MATCH_PARENT ||
        attrs.height != android.view.WindowManager.LayoutParams.MATCH_PARENT ||
        attrs.gravity != gravity || attrs.flags != flags
    ) {
        attrs.width = android.view.WindowManager.LayoutParams.MATCH_PARENT
        attrs.height = android.view.WindowManager.LayoutParams.MATCH_PARENT
        attrs.gravity = gravity
        attrs.flags = flags
        window.attributes = attrs
    }
}

@Composable
internal fun PinSheetWindowToDisplay() {
    val view = LocalView.current
    if (!view.isInEditMode) {
        // Compose's DialogLayout may reset the window layout after this
        // SideEffect (updateProperties setLayout(MATCH_PARENT, WRAP_CONTENT),
        // internalOnMeasure setLayout(MATCH_PARENT, MATCH_PARENT)), and the
        // window manager may resolve MATCH_PARENT to display pixels in the
        // attributes. Reapply on every recomposition and after every decor
        // layout change; the differs-guard in applySheetWindowPin keeps
        // this from looping once the pin sticks.
        SideEffect { findDialogWindow(view)?.let(::applySheetWindowPin) }
        DisposableEffect(view) {
            val window = findDialogWindow(view)
            val listener = android.view.View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                window?.let(::applySheetWindowPin)
            }
            window?.decorView?.addOnLayoutChangeListener(listener)
            onDispose { window?.decorView?.removeOnLayoutChangeListener(listener) }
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
 * - دو ارتفاعِ استراحت (فشرده ~۶۵٪ و بلند ~۹۵٪)؛ ارتفاع با ژِسچر بدنه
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

    /**
     * Animated programmatic close, registered by [AppModalBottomSheet]
     * while it is composed. (force, afterDismiss) -> started.
     */
    internal var closeHandler: ((Boolean, () -> Unit) -> Boolean)? = null

    /**
     * Synchronous close latch: [closeHandler] captures the composed
     * `hiding` snapshot, so two taps in one frame (X + action row,
     * multi-touch) could both pass before recomposition. This flips
     * in the same call that starts the exit; reset when the sheet
     * (re)enters composition.
     */
    internal var closeStarted = false

    /**
     * Close from inside the content (X, Cancel, an action row) through
     * the same exit animation as scrim/back/drag instead of removing
     * the window in one frame. The page guard ([confirmDismiss]) is
     * consulted exactly once: a veto (dirty draft -> discard dialog,
     * busy save) leaves the sheet untouched and [afterDismiss] never
     * runs. On approval the exit plays, then the caller's
     * onDismissRequest removes the sheet, then [afterDismiss] runs
     * (open the editor/confirm the action chose) — so the next surface
     * never stacks over a sheet that is still leaving. Returns false
     * when the close did not start (veto, already leaving, or the
     * sheet is not composed).
     */
    fun requestClose(afterDismiss: () -> Unit = {}): Boolean =
        closeHandler?.invoke(false, afterDismiss) ?: false

    /**
     * Animated close for a decision already made — discard confirmed,
     * save succeeded, debt cleared — where asking the guard again
     * would re-open the discard dialog or veto on the just-saved
     * draft. Same exit/removal/[afterDismiss] order as [requestClose],
     * without consulting [confirmDismiss]. Callers must still apply
     * their own busy checks before calling this.
     */
    fun closeNow(afterDismiss: () -> Unit = {}): Boolean =
        closeHandler?.invoke(true, afterDismiss) ?: false
}

/**
 * Whether a close may start. The guard is consulted only for an
 * unforced close that is not already leaving, and exactly once:
 * a second tap during the exit (or a forced close after the discard
 * decision) must not re-ask it and re-open the discard dialog.
 */
internal fun appSheetShouldStartClose(
    hiding: Boolean,
    force: Boolean,
    confirm: () -> Boolean
): Boolean = !hiding && (force || confirm())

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
 * Shared backdrop depth for the iOS-style background scale-down. The sheet
 * lives in a separate Dialog window, so the activity content behind it can
 * only react through shared snapshot state: each open sheet publishes its
 * depth (0 = absent, 1 = fully present and tall) under its own token, and
 * the activity root reads the maximum in its graphicsLayer (draw phase, so
 * per-frame updates never recompose the screens behind). Stacked sheets
 * compose by max, never by sum, so two sheets do not double-shrink the
 * background.
 */
internal object SheetBackdrop {
    // Token -> (open order, depth). Order lets an underlying sheet react
    // only to sheets opened after it (stack depth), while the activity
    // background reacts to the maximum of all of them.
    private val contributions = mutableMapOf<Any, Pair<Int, Float>>()
    private var nextOrder = 0
    // Bumped on every contribution change so layer/draw-phase readers of
    // depthAbove() invalidate in sync with the sheet above them.
    private var version by mutableIntStateOf(0)
    var depth by mutableFloatStateOf(0f)
        private set

    fun update(token: Any, value: Float) {
        val order = contributions[token]?.first ?: ++nextOrder
        contributions[token] = order to value.coerceIn(0f, 1f)
        depth = contributions.values.maxOfOrNull { it.second } ?: 0f
        version++
    }

    fun remove(token: Any) {
        contributions.remove(token)
        depth = contributions.values.maxOfOrNull { it.second } ?: 0f
        version++
    }

    /** Depth contributed by sheets opened after [token] (0 when this
     * sheet is on top, or before its first publish). Read in the layer
     * or draw phase: the version read subscribes the caller to changes
     * from sheets above, synced with their entry/exit/drag travel. */
    fun depthAbove(token: Any): Float {
        version // subscribe
        val myOrder = contributions[token]?.first ?: return 0f
        return contributions.values
            .filter { it.first > myOrder }
            .maxOfOrNull { it.second } ?: 0f
    }
}

/** Underlying-sheet scale when another sheet covers it: 1 on top,
 * 0.97 fully covered — a step shallower than the activity background's
 * 0.96, so the stack reads as layered cards, not a collapse. */
internal fun appSheetStackScale(depthAbove: Float): Float =
    1f - 0.03f * depthAbove.coerceIn(0f, 1f)

/** Dim over an underlying sheet, matching the background dim. */
internal fun appSheetStackDimAlpha(depthAbove: Float): Float =
    0.18f * depthAbove.coerceIn(0f, 1f)

/** Backdrop depth from sheet presence (entry/exit/dismiss-drag travel,
 * 0..1) and detent expansion (0 compact, 1 tall): a compact sheet already
 * pushes the background most of the way back; rising to tall deepens it
 * the rest. */
internal fun appSheetBackdropDepth(presence: Float, expansion: Float): Float =
    presence.coerceIn(0f, 1f) * (0.75f + 0.25f * expansion.coerceIn(0f, 1f))

/** Background scale at a backdrop depth: 1 at rest, 0.96 fully covered. */
internal fun appSheetBackdropScale(depth: Float): Float =
    1f - 0.04f * depth.coerceIn(0f, 1f)

/** Auto-expand decision when the keyboard appears: expand once per IME
 * show, only on a closed->open transition observed AFTER sheet entry
 * (wasOpen == null is the entry baseline: a keyboard already open from
 * search behind the sheet is not a transition and must not expand it),
 * only when focus is inside the sheet (create autofocus, tapping a
 * field), never while the user is dragging the sheet or it is leaving,
 * and not when already tall. If the user shrinks the sheet afterwards
 * (handle tap), nothing re-expands it until the keyboard is hidden and
 * shown again. */
internal fun appSheetShouldExpandOnIme(
    wasOpen: Boolean?,
    isOpen: Boolean,
    expansion: Float,
    dragging: Boolean,
    hiding: Boolean,
    focusInsideSheet: Boolean
): Boolean = wasOpen == false && isOpen && focusInsideSheet &&
    expansion < 0.99f && !dragging && !hiding

/** Detent toggle target for a handle tap: nearest-detent flip. */
internal fun appSheetToggleTarget(expansion: Float): Float =
    if (expansion >= 0.5f) 0f else 1f

/**
 * Top-frame drag height in dp: handle strip (~20dp) + header row (~68dp)
 * at fontScale 1. The header grows with the font (title wraps, labels
 * scale), so a fixed 88dp frame lagged behind it at large fonts and the
 * lower part of the header stopped dragging. Scale the header part with
 * fontScale, capped so the frame never eats the form at extreme scales.
 */
internal fun appSheetTopFrameHeightDp(fontScale: Float): Float =
    20f + 68f * fontScale.coerceIn(1f, 1.75f)

/** Handle tap-to-toggle strip height in dp, scaled like the frame. */
internal fun appSheetHandleTapHeightDp(fontScale: Float): Float =
    36f * fontScale.coerceIn(1f, 1.5f)

/**
 * Flick-to-dismiss velocity floor (dp/s). The old 250dp/s fired on an
 * ordinary scroll-release over the header — a slow drag ending with any
 * downward drift dismissed the sheet. 550dp/s is a deliberate throw;
 * combined with the minimum travel below, a release that merely drifts
 * springs back, while the 25%-of-height drag gate is unchanged.
 */
internal const val AppSheetFlickVelocityDpPerSec = 550f

/** Minimum downward travel (dp) before a flick may dismiss. */
internal const val AppSheetFlickMinTravelDp = 24f

/**
 * Release decision for the top-frame drag: dismiss on the 25% drag gate
 * ([dragGatePassed], from SheetDismissPolicy) or on a deliberate flick —
 * fast enough AND travelled far enough that it cannot be scroll drift.
 */
internal fun appSheetShouldDismissOnRelease(
    travelDp: Float,
    velocityDpPerSec: Float,
    dragGatePassed: Boolean
): Boolean = travelDp > 0f && (dragGatePassed ||
    (velocityDpPerSec > AppSheetFlickVelocityDpPerSec &&
        travelDp >= AppSheetFlickMinTravelDp))

/**
 * Finger position in root coordinates for the top-frame drag.
 *
 * The detector receives positions in the sheet Column's LOCAL space, but
 * the sheet itself moves with the drag (graphicsLayer translationY) and
 * grows/shrinks with detent travel (layout height). Local deltas therefore
 * feed back on themselves: finger +2px, sheet +2px, next local delta ~0 or
 * negative, sheet steps back up — the visible tremble on a slow pull, and
 * a velocity tracker fed noise. [localToRoot] already accounts for both
 * the layout placement (including height growth) AND the layer
 * translation, so adding the translation again double-counts it: every
 * move event then reports the finger travel plus the sheet's own travel,
 * the sheet races ahead of the finger and crosses the dismiss gate after
 * a short pull. Root deltas from [localToRoot] alone are exactly the
 * finger's travel: 1:1, never reversing while the finger keeps moving
 * one way.
 */
internal fun appSheetRootDragPosition(
    localToRoot: Offset,
    @Suppress("UNUSED_PARAMETER") sheetTranslationYPx: Float
): Offset = localToRoot

/** TalkBack custom actions offered on the sheet handle. */
internal enum class AppSheetAccessibilityAction { Expand, Collapse, Dismiss }

/**
 * Actions for the handle's current detent: the opposite detent travel
 * plus dismiss. Sheets without a handle (no drag-dismiss) offer none —
 * their dismissal stays scrim/back, as for sighted users.
 */
internal fun appSheetAccessibilityActions(
    isTall: Boolean,
    hasHandle: Boolean
): List<AppSheetAccessibilityAction> = when {
    !hasHandle -> emptyList()
    isTall -> listOf(
        AppSheetAccessibilityAction.Collapse,
        AppSheetAccessibilityAction.Dismiss
    )
    else -> listOf(
        AppSheetAccessibilityAction.Expand,
        AppSheetAccessibilityAction.Dismiss
    )
}

/** Body height cap in px. Without the keyboard this is the detent cap
 * (65%..95% of available). With the keyboard rising, the cap grows with
 * the IME inset on top of the compact detent (never past available), so
 * the sheet top rises smoothly with the keyboard instead of jumping to
 * full height the moment the inset turns non-zero; the detent cap still
 * wins when it is taller (auto-expanded sheet). */
internal fun appSheetBodyHeightCapPx(
    availablePx: Int,
    expansion: Float,
    imeInsetPx: Int,
    imeFromSheetFocus: Boolean
): Int {
    val detent = (0.65f + 0.30f * expansion.coerceIn(0f, 1f)) * availablePx
    // A keyboard left open behind the sheet (search) must not inflate
    // the compact detent: only an in-sheet focus earns the IME growth.
    val withIme = if (imeFromSheetFocus) {
        0.65f * availablePx + imeInsetPx.coerceAtLeast(0)
    } else {
        detent
    }
    return maxOf(detent, minOf(availablePx.toFloat(), withIme)).toInt()
        .coerceIn(1, availablePx.coerceAtLeast(1))
}

/** End-of-form clearance added inside sheets so the last item can always
 * scroll fully clear of the floating footer and gesture bar. (Named for
 * the rubber-band overshoot it once matched; body scroll now hard-stops
 * at both detents — no overshoot past tall, none below compact — so
 * leftover travel stays unconsumed and the body's own edge effect
 * absorbs it instead of the window bouncing or showing dismiss travel.) */
internal val SheetRubberOvershootMaxDp = 24.dp

/** Minimum bottom clearance inside a sheet, on top of the caller's own
 * margin. In the sheet's Dialog window (decorFitsSystemWindows=false)
 * the navigation-bar inset is reported as ~0 on the user's Samsung, so
 * navigationBarsPadding alone left the floating footer flush with the
 * display bottom and its bottom edge clipped by the gesture bar. */
internal val SheetBottomClearanceFloorDp = 20.dp

/** Bottom clearance for sheet content: the larger of the reported
 * navigation-bar inset, the IME inset (keyboard open: content rides
 * above the keyboard, no extra floor stacked on top), and the floor.
 * Max, never sum, so a correctly reported inset is not double-padded. */
internal fun appSheetBottomClearance(navigationBarInset: Dp, imeInset: Dp = 0.dp): Dp =
    maxOf(navigationBarInset, imeInset, SheetBottomClearanceFloorDp)

/** Replaces navigationBarsPadding()+imePadding() inside sheets: same
 * insets, but with the [SheetBottomClearanceFloorDp] floor for when the
 * dialog window reports no navigation inset. Existing caller margins
 * stay in place after this, so total clearance is floor/inset + margin. */
/**
 * Auto-focus for create-form sheets: request focus on the first field
 * once, after the entry spring has mostly settled, so the keyboard
 * rises with the sheet (and the IME auto-expand takes it tall) instead
 * of fighting the entry travel. Create only — edit/details never call
 * this with enabled=true. One shot per composition: if the user
 * dismisses the keyboard, nothing re-requests focus.
 */
@Composable
internal fun rememberSheetAutoFocus(enabled: Boolean): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(enabled) {
        if (enabled) {
            kotlinx.coroutines.delay(380)
            runCatching { requester.requestFocus() }
        }
    }
    return requester
}

@Composable
internal fun Modifier.sheetBottomClearance(): Modifier {
    // Insets are read in the layout phase, not composition: while
    // the keyboard animates, only relayout runs — the sheet form
    // does not recompose on every IME frame.
    val navigationBars = WindowInsets.navigationBars
    val ime = WindowInsets.ime
    return layout { measurable, constraints ->
        val clearancePx = appSheetBottomClearance(
            navigationBars.getBottom(this).toDp(),
            ime.getBottom(this).toDp()
        ).roundToPx()
        val maxHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - clearancePx).coerceAtLeast(0)
        } else constraints.maxHeight
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = constraints.minHeight.coerceAtMost(maxHeight),
                maxHeight = maxHeight
            )
        )
        layout(placeable.width, placeable.height + clearancePx) {
            placeable.place(0, 0)
        }
    }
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
     * Raw overshoot travel seeded by grabbing mid-settle outside [0, 1],
     * signed. Drags hard-stop at both detents and settle velocity is
     * clamped to the no-overshoot bound, so this is normally always
     * zero; the unwind paths stay as a safety net so a seeded overshoot
     * still returns smoothly instead of jumping.
     */
    private var rawOvershootPx = 0f
    private var overshootMaxPx = 48f

    /** Rubber-band curve: 1:1 at first, asymptoting at [overshootMaxPx]. */
    private fun rubberPx(rawPx: Float): Float =
        overshootMaxPx * (1f - kotlin.math.exp(-rawPx / overshootMaxPx))

    private fun rawForOvershootPx(visiblePx: Float): Float {
        val fraction = (visiblePx / overshootMaxPx).coerceIn(0f, 0.999f)
        return -overshootMaxPx * kotlin.math.ln(1f - fraction)
    }

    /**
     * True once the body itself has scrolled downward (toward its top) in the
     * current touch. While set, downward leftover at the body top must NOT
     * shrink the sheet: the touch that scrolled the body to its top ends
     * there, and only the next touch — starting with the body already at its
     * top — may shrink the sheet. Reset at gesture end (post-fling, settle,
     * or the cancelled-gesture observer via [endGestureIfIdle]) and,
     * crucially, the moment a genuinely new touch lands ([onNewTouchDown]):
     * the idle reset is delayed and skipped if scroll activity resumed, so
     * rapid repeat touches would otherwise inherit the previous touch's
     * block forever and the sheet would never shrink until the user pauses.
     */
    private var childScrolledDownThisGesture = false

    /** Monotonic scroll-activity counter, for idle gesture-end detection. */
    private var scrollActivity = 0
    fun scrollActivityCount(): Int = scrollActivity

    /**
     * A new pointer went down after every previous pointer was up: this is
     * a fresh touch, so it starts unblocked even if it lands within the
     * idle-reset delay or catches a running fling. The touch that scrolled
     * the body to its top still cannot shrink — its own down happened
     * before the flag was set.
     */
    fun onNewTouchDown() {
        childScrolledDownThisGesture = false
    }

    /**
     * Current animated height fraction, supplied by the composable. On the
     * first delta of a grab, progress is seeded from it so grabbing the sheet
     * mid-settle does not jump.
     */
    var expansionValue: () -> Float = { progress }

    /**
     * Height fraction the user actually sees right now. During a settle
     * [progress] already holds the target detent while the animated value
     * is still travelling, so gating growth on [progress] alone leaks
     * upward drags to the body while the sheet is visibly still expanding
     * (progress == 1, sheet at 60%). Growth decisions must use this.
     */
    private fun effectiveProgress(): Float =
        if (dragging) progress else expansionValue()

    /** Called on release: animate the height from [releaseProgress] to [target]. */
    var onSettle: ((releaseProgress: Float, target: Float, velocityPerSec: Float) -> Unit)? = null

    /** Called when a grab starts, so a running settle animation can be cancelled. */
    var onGrab: (() -> Unit)? = null

    fun updateLayout(
        hitsCompactCap: Boolean,
        imeOpen: Boolean,
        expandRangePx: Int,
        overshootMaxPx: Int = 48
    ) {
        // Latch while a growth drag is under way: as the cap rises past a
        // form whose natural height sits between the detents, the measured
        // body stops filling the cap and hitsCompactCap flips false
        // mid-gesture — without the latch the remaining upward travel
        // would leak into body scrolling before the sheet is tall. (The
        // body minimum height is the detent itself, so in practice the
        // cap is always filled and every sheet can grow; the latch stays
        // as the guard for any future wrap-content caller.)
        canExpand = hitsCompactCap ||
            (dragging && progress > 0.01f && progress < 0.99f)
        this.imeOpen = imeOpen
        this.expandRangePx = expandRangePx.coerceAtLeast(1).toFloat()
        this.overshootMaxPx = overshootMaxPx.coerceAtLeast(1).toFloat()
    }

    /**
     * Grow by [deltaPx] of upward finger travel; returns the consumed px.
     * Unwinds below-compact rubber first, then grows inside [0, 1] and
     * hard-stops at tall: travel past tall is left unconsumed (body edge
     * effect / nothing for a frame drag) rather than rubber-banding the
     * window taller and springing back, which reads as a bounce.
     */
    private fun applyGrowth(deltaPx: Float): Float {
        var remaining = deltaPx
        if (rawOvershootPx < 0f) {
            val unwind = remaining.coerceAtMost(-rawOvershootPx)
            rawOvershootPx += unwind
            remaining -= unwind
            progress = if (rawOvershootPx < 0f) -rubberPx(-rawOvershootPx) / expandRangePx else 0f
        }
        if (remaining > 0f && progress < 1f) {
            val needed = (1f - progress) * expandRangePx
            val used = remaining.coerceAtMost(needed)
            progress = (progress + used / expandRangePx).coerceAtMost(1f)
            remaining -= used
        }
        return deltaPx - remaining
    }

    /**
     * Shrink by [deltaPx] of downward finger travel; returns consumed px.
     * Unwinds any above-tall seed first, then shrinks inside [0, 1] and
     * hard-stops at compact, symmetric with the tall hard stop: travel
     * past compact stays unconsumed (body edge effect) instead of
     * rubber-banding below the detent, which moved the window down like
     * a dismiss in progress even though body scroll can never dismiss.
     * Dismiss travel visuals belong to the top-frame drag only.
     */
    private fun applyShrink(deltaPx: Float): Float {
        var remaining = deltaPx
        if (rawOvershootPx > 0f) {
            val unwind = remaining.coerceAtMost(rawOvershootPx)
            rawOvershootPx -= unwind
            remaining -= unwind
            progress = if (rawOvershootPx > 0f) 1f + rubberPx(rawOvershootPx) / expandRangePx else 1f
        }
        if (remaining > 0f && progress > 0f) {
            val used = remaining.coerceAtMost(progress * expandRangePx)
            progress = (progress - used / expandRangePx).coerceAtLeast(0f)
            remaining -= used
        }
        return deltaPx - remaining
    }

    private fun beginGestureIfNeeded() {
        if (dragging) return
        onGrab?.invoke()
        // Seed from the animated value (may sit in rubber overshoot if the
        // sheet is grabbed mid spring-back) so the grab never jumps.
        progress = expansionValue()
        rawOvershootPx = when {
            progress > 1f -> rawForOvershootPx((progress - 1f) * expandRangePx)
            progress < 0f -> -rawForOvershootPx(-progress * expandRangePx)
            else -> 0f
        }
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
            available.y < 0f && canExpand && effectiveProgress() < 1f
        ) {
            beginGestureIfNeeded()
            // Hard stop at tall: only the rise is consumed, the rest of
            // the delta flows on to the body.
            return Offset(0f, -applyGrowth(-available.y))
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || imeOpen) return Offset.Zero
        scrollActivity++
        if (consumed.y > 0f) childScrolledDownThisGesture = true
        if (available.y < 0f && canExpand &&
            (effectiveProgress() < 1f || rawOvershootPx < 0f)
        ) {
            // Child exhausted (body at its end) while the sheet can still
            // rise: grow it live under the finger, hard-stopping at tall.
            // Already tall, the leftover stays unconsumed so the body's own
            // edge effect absorbs it and the window never bounces; the
            // sheet also stays out of the gesture, so the end fling cannot
            // settle-spring it either.
            beginGestureIfNeeded()
            return Offset(0f, -applyGrowth(-available.y))
        }
        if (available.y > 0f && !childScrolledDownThisGesture &&
            effectiveProgress() > 0f
        ) {
            // Body is at its top and was already there when this touch began:
            // shrink the sheet under the finger. Only the portion that
            // actually moves the sheet is reported consumed; the excess is
            // not eaten, so arrival at compact has no dead zone. If this same
            // touch scrolled the body to its top, the leftover stays
            // unconsumed (the body's own overscroll shows the top was hit)
            // and the sheet keeps its height until the next touch.
            beginGestureIfNeeded()
            // Hard stop at compact: only the shrink is consumed, excess
            // stays unconsumed. Already compact, the gate above keeps the
            // sheet out of the gesture entirely, so continued downward
            // body scroll shows no dismiss travel and the end fling
            // cannot settle-dip it below the detent either.
            return Offset(0f, applyShrink(available.y))
        }
        return Offset.Zero
    }

    /** Upward frame drag grows the sheet, hard-stopping at tall. */
    fun growFromHandle(deltaPx: Float) {
        if (imeOpen || !canExpand || deltaPx <= 0f) return
        // Already tall: no growth, no gesture — dragging the frame up
        // further must not move the window top at all.
        if (effectiveProgress() >= 1f && rawOvershootPx >= 0f) return
        beginGestureIfNeeded()
        applyGrowth(deltaPx)
    }

    /**
     * Downward frame drag first unwinds any above-tall seed before it may
     * become dismiss travel. Returns the px consumed by unwinding.
     */
    fun unwindOvershoot(deltaPx: Float): Float {
        if (deltaPx <= 0f || rawOvershootPx <= 0f) return 0f
        beginGestureIfNeeded()
        return applyShrink(deltaPx)
    }

    /**
     * Two-detent magnet settle. [velocityY] is the leftover fling velocity
     * in px/s (negative = upward). The detent is chosen by projecting where
     * the sheet would come to rest under deceleration — release progress
     * plus velocity over a short horizon — so the settle continues the
     * finger's throw instead of snapping to the nearest detent. Guards: a
     * gesture that never moved the sheet settles to the nearest detent, and
     * a downward throw never collapses a sheet still near tall.
     */
    fun settle(velocityY: Float = 0f) {
        childScrolledDownThisGesture = false
        if (!dragging) return
        dragging = false
        val releaseProgress = progress
        val movedUp = releaseProgress - gestureStartProgress > 0.01f
        val movedDown = gestureStartProgress - releaseProgress > 0.01f
        val rawVelocityPerSec = (-velocityY / expandRangePx).coerceIn(-10f, 10f)
        val projected = if (movedUp || movedDown) {
            releaseProgress + rawVelocityPerSec * PROJECTION_SECONDS
        } else {
            releaseProgress
        }
        val target = when {
            // Keyboard open: growth is disabled, keep the nearest detent.
            imeOpen -> if (releaseProgress >= 0.5f) 1f else 0f
            projected >= 0.5f && (canExpand || releaseProgress >= 0.5f) -> 1f
            // Near tall, a downward throw lands back on tall, never collapses.
            projected < 0.5f && releaseProgress >= 0.85f -> 1f
            else -> 0f
        }
        // Clamp the spring's initial velocity toward the target to the
        // critically-damped no-overshoot bound (omega * distance, omega =
        // sqrt(stiffness 480) in the settle spring): a hard upward fling
        // released at/near tall would otherwise carry the window past the
        // detent and spring back — the same visible bounce as rubber
        // overshoot. Velocity away from the target is kept: it is the
        // throw continuing before the spring pulls back.
        val omega = kotlin.math.sqrt(480f)
        val velocityPerSec = when {
            target > releaseProgress ->
                rawVelocityPerSec.coerceAtMost(omega * (target - releaseProgress))
            target < releaseProgress ->
                rawVelocityPerSec.coerceAtLeast(-omega * (releaseProgress - target))
            else -> 0f
        }
        progress = target
        rawOvershootPx = 0f
        onSettle?.invoke(releaseProgress, target, velocityPerSec)
    }

    private companion object {
        /** Deceleration horizon for the resting-position projection. */
        const val PROJECTION_SECONDS = 0.22f
    }

    /**
     * An upward fling belongs to the sheet until it is tall: without this,
     * the drag portion grows the sheet but the fling momentum scrolls the
     * body while the window is still expanding. Consuming the velocity
     * here settles the sheet with the throw instead; once tall (or with
     * short content / keyboard open) the body flings normally.
     */
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (imeOpen || !canExpand || available.y >= 0f ||
            effectiveProgress() >= 1f
        ) {
            return Velocity.Zero
        }
        beginGestureIfNeeded()
        settle(available.y)
        return Velocity(0f, available.y)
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
    // TalkBack pane name for the sheet (see AppDialog.paneTitle).
    paneTitle: String? = null,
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
                // Velocity-consistent spring: the settle continues the
                // finger's throw (initialVelocity) with no bounce past the
                // detent. Reduce-motion snaps straight to the detent.
                expansion.animateTo(
                    target,
                    DsAnim.sheetSettle(),
                    initialVelocity = velocityPerSec
                )
                // Subtle mechanical tick as the sheet clicks into its detent
                // (only when it actually travelled there).
                if (kotlin.math.abs(releaseProgress - target) > 0.03f) {
                    com.mrm.pgmanager.utils.Haptics.tick(context)
                }
            }
        }
    }
    // Entry offset seed, capped at the physical display like every other
    // sheet height: screenHeightDp can describe the inflated dialog
    // window, not the visible display.
    val displayHeightPx = context.resources.displayMetrics.heightPixels
    val windowHeightPx = appSheetRootHeightPx(
        with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() },
        displayHeightPx
    )
    // آفستِ عمودیِ شیت (px): صفر = حالتِ استراحت؛ >۰ = به‌سوی پایین رفته.
    val sheetOffset = remember { Animatable(windowHeightPx.toFloat()) }
    var sheetTravelPx by remember { mutableIntStateOf(windowHeightPx) }
    // Measured-overflow correction (px): how far the sheet root is shifted
    // up so its bottom edge lands exactly on the display's bottom edge.
    // Written only from the root's onGloballyPositioned measurement.
    var rootCorrectionPx by remember { mutableIntStateOf(0) }
    // Handle-drag offset: written synchronously during the drag (no per-event
    // coroutine), animated only on spring-back via handleAnim.
    var handleDragPx by remember { mutableFloatStateOf(0f) }
    var handleDragging by remember { mutableStateOf(false) }
    // Top-frame drag (handle strip + header): accumulated downward travel and
    // a real velocity tracker for the flick gate.
    var frameTotalY by remember { mutableFloatStateOf(0f) }
    var dismissThresholdCrossed by remember { mutableStateOf(false) }
    val frameVelocityTracker = remember {
        androidx.compose.ui.input.pointer.util.VelocityTracker()
    }
    val handleAnim = remember { Animatable(0f) }
    var handleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var hiding by remember { mutableStateOf(false) }
    var focusInsideSheet by remember { mutableStateOf(false) }
    var predictiveScale by remember { mutableFloatStateOf(1f) }
    // Token under which this sheet publishes its backdrop depth; removed
    // when the sheet leaves composition so the background always recovers.
    val backdropToken = remember { Any() }
    DisposableEffect(backdropToken) {
        onDispose { SheetBackdrop.remove(backdropToken) }
    }
    val sheetColor = containerColor
    val contentTint = contentColor

    LaunchedEffect(sheetState) { if (!sheetState.isVisible) sheetState.show() }
    if (sheetState.isVisible) {
        val statusBars = WindowInsets.statusBars
        val navigationBars = WindowInsets.navigationBars
        val ime = WindowInsets.ime
        // ورودِ شیت: اسلاید از پایین + محوِ محتوا تا صفر.
        LaunchedEffect(Unit) {
            // Spring entry, velocity-consistent with the settle spring,
            // instead of a fixed-duration tween.
            sheetOffset.animateTo(
                0f,
                DsAnim.sheetEntry()
            )
        }
        // Publish backdrop depth in sync with entry/exit travel, the
        // frame-drag dismiss travel, detent expansion and predictive back,
        // so the activity content behind scales down as the sheet rises
        // and recovers as it leaves. snapshotFlow reads the same snapshot
        // states the layer phases read; the write lands in SheetBackdrop,
        // whose only reader is the root graphicsLayer (draw phase).
        LaunchedEffect(backdropToken) {
            androidx.compose.runtime.snapshotFlow {
                val travelPx = (sheetTravelPx + with(density) { 64.dp.roundToPx() })
                    .coerceAtLeast(1).toFloat()
                val offsetNow = sheetOffset.value +
                    if (handleDragging) handleDragPx else handleAnim.value
                val presence = (1f - offsetNow / travelPx).coerceIn(0f, 1f) *
                    predictiveScale.coerceIn(0f, 1f)
                val expansionNow =
                    if (bodyScroll.dragging) bodyScroll.progress else expansion.value
                appSheetBackdropDepth(presence, expansionNow)
            }.collect { SheetBackdrop.update(backdropToken, it) }
        }
        val travel = (sheetTravelPx + with(density) { 64.dp.roundToPx() }).coerceAtLeast(1).toFloat()
        val hide: suspend (() -> Unit) -> Unit = { afterDismiss ->
            hiding = true
            // Travel computed at call time: the frame-drag detector captures
            // this lambda, and the sheet may have grown since.
            val hideTravel = (sheetTravelPx + with(density) { 64.dp.roundToPx() })
                .coerceAtLeast(1).toFloat()
            // Exit from the motion system (Fast + Accelerate; reduce-motion
            // collapses to zero) instead of a raw 210ms default-easing tween.
            // A drag dismissal already travelled part of the way:
            // continue from there instead of replaying the full exit
            // from the resting position (the sheet visibly jumped back
            // up and closed a second time).
            val dragTravel = if (handleDragging) handleDragPx else handleAnim.value
            sheetOffset.animateTo(
                (hideTravel - dragTravel).coerceAtLeast(sheetOffset.value),
                DsAnim.exit()
            )
            sheetState.setHidden()
            com.mrm.pgmanager.utils.Haptics.tick(context)
            // Caller removal first (onDismissRequest must remove the
            // sheet — the guard already decided), then whatever the
            // closing action chose to open/run next.
            currentOnDismiss()
            afterDismiss()
        }
        // One close path for scrim/back/drag/TalkBack AND programmatic
        // closes (X, action rows, save): the guard is asked exactly
        // once unless the decision was already made (force), hiding
        // flips before launching so a double-tap cannot fire
        // onDismissRequest or the after-action twice, and the backdrop
        // depth follows the same exit travel as a drag dismissal.
        val startClose: (Boolean, () -> Unit) -> Boolean = { force, afterDismiss ->
            if (appSheetShouldStartClose(hiding || sheetState.closeStarted, force) {
                    sheetState.confirmDismiss()
                }
            ) {
                sheetState.closeStarted = true
                hiding = true
                scope.launch { hide(afterDismiss) }
                true
            } else false
        }
        val dismissViaGate: () -> Unit = { startClose(false) {} }
        SideEffect { sheetState.closeHandler = startClose }
        DisposableEffect(sheetState) {
            sheetState.closeStarted = false
            onDispose { sheetState.closeHandler = null }
        }
        // Programmatic detent travel (keyboard auto-expand, handle tap):
        // same critically-damped settle spring as a released drag. The
        // body-scroll progress is left alone — while not dragging the
        // layout reads this Animatable, and the next grab seeds progress
        // from it, so there is no desync jump.
        fun animateExpansionTo(target: Float, haptic: Boolean) {
            expansionJob?.cancel()
            expansionJob = scope.launch {
                expansion.animateTo(
                    target,
                    DsAnim.sheetSettle()
                )
                if (haptic) com.mrm.pgmanager.utils.Haptics.tick(context)
            }
        }
        // Handle tap toggles compact<->tall with the settle spring and a
        // tick. Ignored while dragging or leaving.
        fun toggleDetent() {
            if (hiding || bodyScroll.dragging) return
            animateExpansionTo(appSheetToggleTarget(expansion.value), haptic = true)
        }
        // Keyboard auto-expand: once per IME show the sheet rises to tall
        // so the focused field is not trapped under the keyboard. The cap
        // itself also grows with the IME inset (appSheetBodyHeightCapPx),
        // so the rise is smooth rather than a jump. A later user shrink
        // is respected until the next keyboard show.
        LaunchedEffect(Unit) {
            // Null until the first emission: that emission is the entry
            // baseline, not a transition — a search keyboard already
            // open when the sheet appears must not auto-expand it.
            var wasImeOpen: Boolean? = null
            androidx.compose.runtime.snapshotFlow { ime.getBottom(density) > 0 }
                .collect { isImeOpen ->
                    val expansionNow =
                        if (bodyScroll.dragging) bodyScroll.progress else expansion.value
                    if (appSheetShouldExpandOnIme(
                            wasImeOpen, isImeOpen, expansionNow,
                            bodyScroll.dragging, hiding, focusInsideSheet
                        )
                    ) {
                        animateExpansionTo(1f, haptic = false)
                    }
                    wasImeOpen = isImeOpen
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
                    DsAnim.sheetSettle()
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
                // Downward travel first unwinds any above-tall seed; only
                // the remainder becomes dismiss travel.
                val remaining = if (dy > 0f) dy - bodyScroll.unwindOvershoot(dy) else dy
                frameTotalY = (frameTotalY + remaining).coerceAtLeast(0f)
                handleDragPx = frameTotalY
                // One subtle tick as the drag crosses the dismiss threshold.
                sheetState.dismissPolicy.updateLayout(sheetTravelPx, sheetTravelPx)
                val crossed = frameTotalY > 0f &&
                    sheetState.dismissPolicy.allowsHide(frameTotalY)
                if (crossed && !dismissThresholdCrossed) {
                    com.mrm.pgmanager.utils.Haptics.tick(context)
                }
                dismissThresholdCrossed = crossed
            }
        }
        fun frameDragEnd() {
            dismissThresholdCrossed = false
            val velocityY = frameVelocityTracker.calculateVelocity().y
            // If this drag grew the sheet, settle it.
            bodyScroll.settle(velocityY)
            // قانونِ بستن: دست‌کم ۲۵٪ از ارتفاعِ شیت کشیده شود یا فِلیکِ
            // عمدیِ رو‌به‌پایین (سرعت + حداقل سفر؛ آستانهٔ قبلیِ ۲۵۰dp/s با
            // هر رهاکردنِ اسکرولی شیت را می‌بست).
            sheetState.dismissPolicy.updateLayout(sheetTravelPx, sheetTravelPx)
            val densityPxPerDp = parentDensity.density
            val shouldHide = appSheetShouldDismissOnRelease(
                travelDp = frameTotalY / densityPxPerDp,
                velocityDpPerSec = velocityY / densityPxPerDp,
                dragGatePassed = sheetState.dismissPolicy.allowsHide(frameTotalY)
            )
            if (shouldHide && appSheetShouldStartClose(
                    hiding || sheetState.closeStarted, false
                ) { sheetState.confirmDismiss() }
            ) {
                sheetState.closeStarted = true
                hiding = true
                scope.launch {
                    // Hand the drag offset to the animator before
                    // clearing the flag, or the layer source switches
                    // to a zero handleAnim and the sheet jumps back up.
                    handleAnim.snapTo(handleDragPx)
                    handleDragging = false
                    hide {}
                }
            } else {
                frameSpringBack()
            }
        }
        fun frameDragCancel() {
            dismissThresholdCrossed = false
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
            SyncWindowSecurity()
            PinSheetWindowToDisplay()
            androidx.activity.compose.PredictiveBackHandler(enabled = !hiding) { events ->
                try {
                    events.collect { event -> predictiveScale = 1f - (event.progress * 0.12f) }
                    predictiveScale = 1f
                    dismissViaGate()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    predictiveScale = 1f
                }
            }
            // MEASURED anchoring, not metrics arithmetic. Three metric
            // fixes (window pin, root height cap, display-derived detent
            // heights) all left the footer clipped identically on the
            // user's Samsung, because they only ever sized the root —
            // none measured where the root actually sits on screen. A
            // correctly-sized root placed a status-bar-height too low
            // (window positioned below the status bar, or gravity TOP
            // inside a window taller than the display) still puts the
            // bottom-pinned sheet and its footer past the visible
            // bottom, intact. So: measure the root's real bottom edge
            // on screen (positionOnScreen + height) against the real
            // display bottom (maximumWindowMetrics bounds, API 30+;
            // displayMetrics before that) and shift the root up by the
            // measured overflow. Self-correcting whatever the cause —
            // shifted window, inflated metrics, or both. Split-screen:
            // root bottom is above the display bottom, correction
            // clamps to 0. IME: root bottom does not move, no jump.
            // The offset is inside the measured coordinates, so the
            // correction accumulates (see appSheetOverflowCorrectionPx)
            // and settles when the measured bottom hits the target.
            Box(
                // fillMaxWidth, NOT fillMaxSize: fillMaxSize would coerce
                // the reported root height back up to the inflated window
                // height, undoing the cap below.
                Modifier.fillMaxWidth()
                    .offset { IntOffset(0, -rootCorrectionPx) }
                    .onGloballyPositioned { coords ->
                        val measuredBottomPx =
                            (coords.positionOnScreen().y + coords.size.height).toInt()
                        val displayBottomPx = appSheetDisplayBottomPx(context)
                        val next = appSheetOverflowCorrectionPx(
                            rootCorrectionPx, measuredBottomPx, displayBottomPx
                        )
                        if (next != rootCorrectionPx) rootCorrectionPx = next
                    }
                    .layout { measurable, constraints ->
                        val rootHeight = appSheetRootHeightPx(constraints.maxHeight, displayHeightPx)
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = rootHeight, maxHeight = rootHeight)
                        )
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
            ) {
                // اسکرَم: لمسِ بیرونِ شیت با همان قانونِ گیت (پیش از بستن می‌پرسد).
                Box(
                    Modifier.fillMaxSize()
                        // Alpha read in the draw phase: entry/exit/handle-drag
                        // motion does not recompose the dialog per frame.
                        .graphicsLayer {
                            // Draw-phase reads only: scrim deepens as the sheet
                            // rises (compact lighter, tall darker) and fades
                            // proportionally while it is dragged toward dismiss
                            // or entering/exiting.
                            val offsetNow = sheetOffset.value +
                                if (handleDragging) handleDragPx else handleAnim.value
                            val expansionNow =
                                if (bodyScroll.dragging) bodyScroll.progress else expansion.value
                            val base = 0.24f + 0.16f * expansionNow.coerceIn(0f, 1f)
                            alpha = base * (1f - offsetNow / travel).coerceIn(0f, 1f)
                        }
                        .background(Color.Black)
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
                            // Stack depth: a sheet opened over this one
                            // pushes it back (scale + dim below), synced
                            // with the covering sheet's travel. Anchored
                            // at the bottom edge so the sheet stays pinned
                            // to the display bottom / gesture bar.
                            val stackScale = appSheetStackScale(
                                SheetBackdrop.depthAbove(backdropToken)
                            )
                            scaleX = predictiveScale * stackScale
                            scaleY = predictiveScale * stackScale
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            // Corner morph + deepening shadow as the sheet
                            // rises: 24dp radius / 12dp elevation at compact,
                            // 8dp / 28dp at tall. Layer-phase reads, so drag
                            // frames never recompose the form.
                            val expansionNow =
                                if (bodyScroll.dragging) bodyScroll.progress else expansion.value
                            val morph = expansionNow.coerceIn(0f, 1f)
                            // Cached quantised shape: no per-frame allocation.
                            this.shape = dsSheetTopShape(morph)
                            clip = true
                            shadowElevation = (12f + 16f * morph).dp.toPx()
                        }
                        .drawWithContent {
                            drawContent()
                            val dim = appSheetStackDimAlpha(
                                SheetBackdrop.depthAbove(backdropToken)
                            )
                            if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
                        }
                        // While leaving, the sheet is decided: block
                        // pointer input (Initial pass, before children)
                        // and TalkBack activation so a second tap or
                        // action cannot fire during the exit — the
                        // programmatic-close path made this reachable
                        // from every X/action row, not just drags.
                        .then(
                            if (!hiding) Modifier
                            else Modifier.clearAndSetSemantics {}
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(
                                                androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                            ).changes.forEach { it.consume() }
                                        }
                                    }
                                }
                        )
                        .onFocusEvent { focusInsideSheet = it.hasFocus }
                        .onSizeChanged { sheetTravelPx = it.height }
                        .then(
                            if (paneTitle.isNullOrBlank()) Modifier
                            else Modifier.semantics { this.paneTitle = paneTitle }
                        ),
                    shape = shape,
                    color = sheetColor,
                    contentColor = contentTint,
                    tonalElevation = tonalElevation,
                    shadowElevation = 0.dp
                ) {
                    CompositionLocalProvider(LocalDensity provides parentDensity) {
                        // Top-frame drag (handle strip ~20dp + header row ~68dp
                        // at fontScale 1, scaled with the font — see
                        // appSheetTopFrameHeightDp), attached to the sheet Column itself as
                        // part of layout — NOT an overlay sibling above the
                        // content. The overlay design broke the discard dialog
                        // in sheet-editor tests (dialog never opened), so it
                        // was replaced, not patched. This ancestor observer
                        // consumes nothing until a vertical drag starting in
                        // the top frame passes touch slop, so header buttons
                        // (X, back, actions) keep their taps and press
                        // feedback; on takeover it consumes in the Initial
                        // pass, which cancels the child press/scroll, and
                        // drives the frame state machine. Sheets without a
                        // handle opted out of drag-dismiss (their top is a
                        // scrollable form), so no detector there.
                        // Latest layout coordinates of the sheet Column, for
                        // root-space drag math (see appSheetRootDragPosition).
                        // Plain holder, not snapshot state: writing it during
                        // layout must not recompose the sheet per drag frame.
                        val columnCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
                        val topFrameDrag = if (dragHandle == null) Modifier else
                            Modifier.pointerInput(hiding) {
                                if (hiding) return@pointerInput
                                val frameHeightPx = appSheetTopFrameHeightDp(fontScale).dp.toPx()
                                awaitPointerEventScope {
                                    while (true) {
                                        val down = awaitPointerEvent(
                                            androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                        ).changes.firstOrNull {
                                            !it.previousPressed && it.pressed
                                        } ?: continue
                                        val id = down.id
                                        val startPos = down.position
                                        // Root-space finger position: localToRoot
                                        // covers layout placement/growth, plus the
                                        // sheet's current layer translation.
                                        fun rootPos(local: Offset): Offset {
                                            val coords = columnCoords[0]
                                            val inRoot = if (coords != null && coords.isAttached) {
                                                coords.localToRoot(local)
                                            } else local
                                            val translationY = sheetOffset.value +
                                                if (handleDragging) handleDragPx else handleAnim.value
                                            return appSheetRootDragPosition(inRoot, translationY)
                                        }
                                        val startRoot = rootPos(startPos)
                                        val downUptime = down.uptimeMillis
                                        // Touch began below the top frame: body
                                        // territory — ignore this pointer entirely.
                                        val inFrame = startPos.y <= frameHeightPx
                                        // Tap-to-toggle zone: the handle strip's
                                        // centre. Deliberately not the whole
                                        // header row — header buttons (X, back)
                                        // sit in the corners and robustTap does
                                        // not consume its tap, so a whole-frame
                                        // tap would toggle under their taps too.
                                        val inHandleTapZone = startPos.y <= appSheetHandleTapHeightDp(fontScale).dp.toPx() &&
                                            startPos.x >= size.width * 0.3f &&
                                            startPos.x <= size.width * 0.7f
                                        var lastRootY = startRoot.y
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
                                                if (takenOver) {
                                                    frameDragEnd()
                                                } else if (inHandleTapZone &&
                                                    change.uptimeMillis - downUptime < 350 &&
                                                    (rootPos(change.position) - startRoot).getDistance() <=
                                                    viewConfiguration.touchSlop
                                                ) {
                                                    // Short, still tap on the
                                                    // handle: flip detent. A
                                                    // drag past slop takes over
                                                    // above and never reaches
                                                    // this branch.
                                                    toggleDetent()
                                                }
                                                break
                                            }
                                            if (!inFrame) continue
                                            val rootNow = rootPos(change.position)
                                            val totalDy = rootNow.y - startRoot.y
                                            val totalDx = rootNow.x - startRoot.x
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
                                                        change.uptimeMillis, rootNow
                                                    )
                                                    change.consume()
                                                }
                                            } else {
                                                frameDrag(
                                                    rootNow.y - lastRootY,
                                                    change.uptimeMillis, rootNow
                                                )
                                                change.consume()
                                            }
                                            lastRootY = rootNow.y
                                        }
                                    }
                                }
                            }
                        Column(
                            topFrameDrag.onGloballyPositioned { columnCoords[0] = it }
                        ) {
                            // هندل فقط نشانهٔ بصری است؛ کشیدن از کلِ قابِ بالایی
                            // (نوارِ هندل + ردیفِ هدر) با آشکارسازِ روی ستون انجام می‌شود.
                            // Handle feedback: the pill widens, thickens and
                            // darkens while the frame is being dragged, so the
                            // grab is visible. Animated state is read only in
                            // the layer/draw phase.
                            val handleGrab by animateFloatAsState(
                                targetValue = if (handleDragging) 1f else 0f,
                                animationSpec = DsAnim.sheetHandle(),
                                label = "sheetHandleGrab"
                            )
                            // TalkBack: the handle announces its detent and
                            // offers Expand/Collapse + Dismiss as custom
                            // actions — the same travels as handle tap and
                            // frame drag, through the same gates (dismiss
                            // still asks confirmDismiss, so a dirty draft
                            // vetoes exactly as a drag would). derivedState
                            // so drag frames do not recompose for semantics.
                            val sheetIsTall by remember {
                                derivedStateOf {
                                    (if (bodyScroll.dragging) bodyScroll.progress
                                    else expansion.value) >= 0.5f
                                }
                            }
                            val handleLabel = stringResource(R.string.sheet_handle)
                            val expandLabel = stringResource(R.string.sheet_expand)
                            val collapseLabel = stringResource(R.string.sheet_collapse)
                            val dismissLabel = stringResource(R.string.sheet_dismiss)
                            val stateLabel = stringResource(
                                if (sheetIsTall) R.string.sheet_state_tall
                                else R.string.sheet_state_compact
                            )
                            val handleSemantics = if (dragHandle == null) Modifier else
                                Modifier.semantics(mergeDescendants = true) {
                                    contentDescription = handleLabel
                                    stateDescription = stateLabel
                                    customActions = appSheetAccessibilityActions(
                                        sheetIsTall, hasHandle = true
                                    ).map { action ->
                                        when (action) {
                                            AppSheetAccessibilityAction.Expand ->
                                                CustomAccessibilityAction(expandLabel) {
                                                    animateExpansionTo(1f, haptic = true); true
                                                }
                                            AppSheetAccessibilityAction.Collapse ->
                                                CustomAccessibilityAction(collapseLabel) {
                                                    animateExpansionTo(0f, haptic = true); true
                                                }
                                            AppSheetAccessibilityAction.Dismiss ->
                                                CustomAccessibilityAction(dismissLabel) {
                                                    dismissViaGate(); true
                                                }
                                        }
                                    }
                                }
                            Box(
                                Modifier.fillMaxWidth().then(handleSemantics).graphicsLayer {
                                    scaleX = 1f + 0.4f * handleGrab
                                    scaleY = 1f + 0.6f * handleGrab
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                if (dragHandle != null) {
                                    Box(
                                        Modifier.offset(y = 2.dp).width(36.dp).height(4.dp)
                                            .graphicsLayer { alpha = handleGrab }
                                            .clip(DsRadius.Full)
                                            .background(contentTint.copy(alpha = 0.45f))
                                    )
                                }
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
                                // Available excludes BOTH system bars: the sheet is
                                // bottom-pinned to the screen edge (decorFitsSystemWindows
                                // = false), so without subtracting the gesture/navigation
                                // inset the tall detent's usable height runs under the
                                // gesture bar and the last row can never clear it.
                                val available = if (constraints.hasBoundedHeight) {
                                    appSheetAvailableHeight(
                                        constraints.maxHeight,
                                        displayHeightPx,
                                        statusBars.getTop(this),
                                        navigationBars.getBottom(this),
                                        16.dp.roundToPx()
                                    ).coerceAtLeast(minBody)
                                } else minBody
                                val maxHeight: Int = if (constraints.hasBoundedHeight) {
                                    // Cap grows with the IME inset instead of
                                    // jumping straight to full height when
                                    // the keyboard appears.
                                    appSheetBodyHeightCapPx(
                                        available, expansionNow, ime.getBottom(this),
                                        focusInsideSheet
                                    ).coerceAtLeast(minBody).coerceAtMost(available)
                                } else maxOf(1, constraints.maxHeight)
                                // Minimum body height IS the detent: short
                                // content (template editor, QR, quick
                                // action) opens at the same compact height
                                // as long forms instead of wrapping its
                                // content and looking like a smaller sheet.
                                // Content stays top-aligned; floating
                                // footers anchor to the detent bottom via
                                // their weight Box, with empty space above
                                // them. The body therefore always fills the
                                // cap, so frame/body up-drag can grow any
                                // sheet to tall and down-drag shrinks it —
                                // one size language for every sheet.
                                val body = measurable.measure(
                                    constraints.copy(
                                        minHeight = if (constraints.hasBoundedHeight) maxHeight
                                        else constraints.minHeight,
                                        maxHeight = maxHeight
                                    )
                                )
                                bodyScroll.updateLayout(
                                    // Content fills the cap (2px tolerance: exact
                                    // equality made growth flicker off). No expanded
                                    // latch — regrowth works at any progress < 1.
                                    hitsCompactCap = constraints.hasBoundedHeight &&
                                        body.height >= maxHeight - 2,
                                    imeOpen = keyboardOpenInner,
                                    expandRangePx = if (constraints.hasBoundedHeight) (0.30f * available).toInt() else 1,
                                    overshootMaxPx = SheetRubberOvershootMaxDp.roundToPx()
                                )
                                layout(body.width, body.height) { body.place(0, 0) }
                            }
                            // Gesture-end safety net: a cancelled gesture never calls
                            // onPostFling, which would leave the sheet frozen
                            // mid-detent. Observe up/cancel without consuming; the
                            // short delay lets a normal fling settle first.
                            val settleOnGestureEnd = Modifier.pointerInput(bodyScroll) {
                                awaitPointerEventScope {
                                    var anyPointerDown = false
                                    while (true) {
                                        val event = awaitPointerEvent(
                                            androidx.compose.ui.input.pointer.PointerEventPass.Final
                                        )
                                        val anyDownNow = event.changes.any { it.pressed }
                                        if (anyDownNow && !anyPointerDown) {
                                            // Fresh touch (also when catching a
                                            // fling): it must not inherit the
                                            // previous touch's shrink block.
                                            // A second finger mid-touch does
                                            // not reset — anyPointerDown is
                                            // already true then.
                                            bodyScroll.onNewTouchDown()
                                        }
                                        anyPointerDown = anyDownNow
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
                                    // Content column fills the detent body so
                                    // fillMaxHeight/fillMaxSize callers (editor
                                    // scaffolds anchoring floating footers)
                                    // measure against the cap, not wrapped
                                    // content height.
                                    Column(Modifier.fillMaxHeight(), content = content)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Usable sheet height: the SMALLER of window and physical display
 * height (the dialog window measures taller than the display on the
 * user's Samsung — detents computed from it put the body, and the
 * footer anchored to its bottom, past the visible bottom in both
 * states), minus status bar, top gap, and the navigation/gesture-bar
 * inset. In split-screen the window is shorter and wins. Detent
 * fractions, the IME cap and the expansion range all derive from
 * this, never from the raw window height. */
internal fun appSheetAvailableHeight(
    maxHeightPx: Int,
    displayHeightPx: Int,
    statusTopPx: Int,
    navigationBottomPx: Int,
    topGapPx: Int
): Int = (appSheetRootHeightPx(maxHeightPx, displayHeightPx) -
    statusTopPx - topGapPx - navigationBottomPx).coerceAtLeast(1)

/** Detent body height; also the minimum, so short bodies open full-size. */
internal fun appSheetBodyHeightCap(available: Int, imeOpen: Boolean, expanded: Boolean = false): Int =
    if (imeOpen) available else (available * if (expanded) 0.95f else 0.65f).toInt()

/** Sheet root height: the dialog window's height, capped at the physical
 * display height so a window that measures taller than the display can
 * never push the bottom-pinned sheet (and its footer) past the visible
 * bottom edge. */
internal fun appSheetRootHeightPx(constraintsMaxHeightPx: Int, displayHeightPx: Int): Int =
    if (displayHeightPx > 0) minOf(constraintsMaxHeightPx, displayHeightPx)
    else constraintsMaxHeightPx

/** Real display bottom edge in screen px: maximumWindowMetrics bounds
 * (the largest window the display can host — trustworthy physical
 * pixels, unlike displayMetrics which may describe an inflated area)
 * on API 30+, displayMetrics height before that. */
internal fun appSheetDisplayBottomPx(context: android.content.Context): Int {
    if (android.os.Build.VERSION.SDK_INT >= 30) {
        val windowManager = context.getSystemService(android.view.WindowManager::class.java)
        val bottom = windowManager?.maximumWindowMetrics?.bounds?.bottom ?: 0
        if (bottom > 0) return bottom
    }
    return context.resources.displayMetrics.heightPixels
}

/** Next measured-overflow correction for the sheet root. The measured
 * bottom already includes the current correction (the offset is inside
 * the measured coordinates), so the correction accumulates the
 * remaining overflow and settles at exactly the shift that lands the
 * root bottom on the display bottom. Clamped at 0: a root ending
 * above the display bottom (split-screen top window) is never pushed
 * down. A 1px deadband keeps sub-pixel rounding from oscillating. */
internal fun appSheetOverflowCorrectionPx(
    currentCorrectionPx: Int,
    measuredRootBottomOnScreenPx: Int,
    displayBottomPx: Int
): Int {
    if (displayBottomPx <= 0) return currentCorrectionPx
    val overflowPx = measuredRootBottomOnScreenPx - displayBottomPx
    if (kotlin.math.abs(overflowPx) <= 1) return currentCorrectionPx
    return (currentCorrectionPx + overflowPx).coerceAtLeast(0)
}
