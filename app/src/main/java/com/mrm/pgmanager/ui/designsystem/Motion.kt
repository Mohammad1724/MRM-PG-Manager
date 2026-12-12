package com.mrm.pgmanager.ui.designsystem

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * سیستمِ حرکتِ اپ.
 *
 * هدف: همهٔ انیمیشن‌ها از یک مجموعهٔ کوچکِ منحنی و مدت‌زمان تغذیه شوند تا اپ
 * «یک‌دست» حس شود. سه اصل رعایت شده:
 *
 *  ۱. **ورود کند‌شونده، خروج تند‌شونده.** چیزی که وارد می‌شود باید آرام بایستد
 *     (decelerate) و چیزی که می‌رود باید سریع برود (accelerate) — این کاری است
 *     که چشم انتظارش را دارد و باعث می‌شود رابط «سبک» حس شود.
 *  ۲. **خروج کوتاه‌تر از ورود.** انتظارِ کاربر برای ناپدید شدنِ چیزی، آزاردهنده
 *     است؛ پس مدت‌زمانِ خروج تقریباً ۰.۷ برابرِ ورود گرفته شده.
 *  ۳. **فاصلهٔ حرکت کم.** جابه‌جاییِ زیاد (مثلاً از کفِ صفحه) کند به‌نظر می‌رسد؛
 *     حرکت‌های کوتاه با محوشدن ترکیب می‌شوند.
 *
 * منحنی‌ها از مجموعهٔ «emphasized» متریال ۳ گرفته شده‌اند که برای حرکت‌های
 * بزرگ (شیت، صفحه) طراحی شده و از FastOutSlowIn طبیعی‌تر است.
 */
/**
 * «کاهش انیمیشن» (فاز ۷.۳) — پرچمِ زندهٔ اپ.
 *
 * چرا پرچم و نه `LocalMotionDurationScale`؟ چون آن ترکیب‌محلی در Compose 1.7
 * عمومی نشده؛ اسکیلِ مدت‌زمان در آن نسخه از **کوروتین‌کانتکستِ** پنجره خوانده
 * می‌شود (و همین باعث می‌شود تنظیمِ سیستمیِ «حذفِ انیمیشن» خودکار رعایت شود).
 * پس اسکیلِ *اپ* را همان‌جا اعمال می‌کنیم که خودِ اپ انیمیشن می‌سازد: [DsAnim].
 * تمام ۲۷ محلِ انیمیشنِ اپ از همین توابع می‌گذرند، پس یک پرچم کافی است.
 *
 * مدت‌زمانِ صفر یعنی «پرشِ فوری» — دقیقاً همان چیزی که کاربرِ حساس به حرکت
 * می‌خواهد، نه نسخهٔ کوتاه‌شدهٔ حرکت.
 */
object MotionPrefs {
    var reduceMotion by mutableStateOf(false)

    /** مدت‌زمانِ مؤثر: صفر وقتی کاهشِ حرکت روشن است. */
    fun ms(base: Int): Int = if (reduceMotion) 0 else base
}

object DsEasing {
    /** حرکت‌های معمولی: شروعِ قاطع، پایانِ نرم. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** ورودِ عناصر بزرگ — آخرش خیلی نرم می‌ایستد. */
    val Decelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** خروجِ عناصر — سریع کنده می‌شود. */
    val Accelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** برای تغییرِ رنگ/آلفا که نباید حس «پرش» بدهد. */
    val Linear: Easing = CubicBezierEasing(0f, 0f, 1f, 1f)
}

/** مدت‌زمان‌ها بر حسبِ میلی‌ثانیه — عمداً کم‌تعداد و پله‌ای. */
object DsDuration {
    const val Quick = 120     // بازخوردِ لمس، تغییرِ رنگ
    const val Fast = 190      // چیپ، آیکون، بَج
    const val Normal = 260    // کارت، شیت، جابه‌جاییِ محتوا
    const val Slow = 380      // صفحهٔ کامل، شمارشِ اعداد
    const val Counter = 700   // بالا رفتنِ عددِ آمار
    const val Shimmer = 900   // سوسوی اسکلتِ بارگذاری
}

/**
 * اسپک‌های آمادهٔ جنریک. جنریک بودنشان مهم است: نسخهٔ قدیمی `DsMotion` فقط
 * `tween<Float>` بود و برای انیمیشنِ رنگ/اندازه قابل استفاده نبود، برای همین
 * هرجا رنگ انیمیت می‌شد، عددهای دستی تکرار می‌شدند.
 */
object DsAnim {
    fun <T> quick(): FiniteAnimationSpec<T> = tween(MotionPrefs.ms(DsDuration.Quick), easing = DsEasing.Standard)
    fun <T> fast(): FiniteAnimationSpec<T> = tween(MotionPrefs.ms(DsDuration.Fast), easing = DsEasing.Standard)
    fun <T> normal(): FiniteAnimationSpec<T> = tween(MotionPrefs.ms(DsDuration.Normal), easing = DsEasing.Standard)
    fun <T> enter(): FiniteAnimationSpec<T> = tween(MotionPrefs.ms(DsDuration.Normal), easing = DsEasing.Decelerate)
    fun <T> exit(): FiniteAnimationSpec<T> = tween(MotionPrefs.ms(DsDuration.Fast), easing = DsEasing.Accelerate)
    fun <T> counter(): FiniteAnimationSpec<T> = tween(MotionPrefs.ms(DsDuration.Counter), easing = DsEasing.Decelerate)

    /** فنرِ بی‌نوسان برای بازخوردِ لمس و جابه‌جاییِ کوچک. */
    fun <T> snappy(): FiniteAnimationSpec<T> =
        if (MotionPrefs.reduceMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /**
     * خانوادهٔ فنرِ شیت — یک خانواده با سه نقش، همه بی‌نوسان (damping=1) تا
     * شیت هیچ‌وقت از لنگرش رد نشود: ورود کمی نرم‌تر از نشستن روی لنگر، و
     * بازخوردِ هندل تندتر چون جابه‌جایی‌اش ریز است. مقادیر همان‌هایی‌اند که
     * شیت قبلاً inline داشت؛ اینجا نام گرفتند تا از سیستم حرکت بیرون نمانند.
     * «کاهش انیمیشن» = snap، مثل بقیهٔ فنرها.
     */
    fun <T> sheetEntry(): FiniteAnimationSpec<T> =
        if (MotionPrefs.reduceMotion) snap()
        else spring(dampingRatio = 1f, stiffness = 420f)

    fun <T> sheetSettle(): FiniteAnimationSpec<T> =
        if (MotionPrefs.reduceMotion) snap()
        else spring(dampingRatio = 1f, stiffness = 480f)

    fun <T> sheetHandle(): FiniteAnimationSpec<T> =
        if (MotionPrefs.reduceMotion) snap()
        else spring(dampingRatio = 1f, stiffness = 600f)

    /** فنرِ کمی سرزنده برای ظاهر شدنِ عناصرِ شاخص. */
    fun <T> bouncy(): FiniteAnimationSpec<T> =
        if (MotionPrefs.reduceMotion) snap()
        else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
}

/** ترکیب‌های آمادهٔ ورود/خروج. */
object DsTransition {

    /** دیالوگ/پاپ‌آپ: کمی بزرگ می‌شود و محو می‌آید. */
    val dialogEnter: EnterTransition get() =
        fadeIn(DsAnim.enter()) + scaleIn(initialScale = 0.94f, animationSpec = DsAnim.enter())
    val dialogExit: ExitTransition get() =
        fadeOut(DsAnim.exit()) + scaleOut(targetScale = 0.96f, animationSpec = DsAnim.exit())

    /** صفحهٔ تمام‌صفحه‌ای که روی محتوا می‌آید (مثل تنظیمات). */
    val screenEnter: EnterTransition get() =
        fadeIn(DsAnim.enter()) +
            slideInVertically(DsAnim.enter()) { full -> full / 12 } +
            scaleIn(initialScale = 0.98f, animationSpec = DsAnim.enter())
    val screenExit: ExitTransition get() =
        fadeOut(DsAnim.exit()) +
            slideOutVertically(DsAnim.exit()) { full -> full / 14 }

    /** بازوبستهٔ بخشِ آکاردئونی. */
    val expandEnter: EnterTransition get() =
        expandVertically(DsAnim.enter(), expandFrom = androidx.compose.ui.Alignment.Top) +
            fadeIn(DsAnim.fast())
    val expandExit: ExitTransition get() =
        shrinkVertically(DsAnim.exit(), shrinkTowards = androidx.compose.ui.Alignment.Top) +
            fadeOut(tween(MotionPrefs.ms(DsDuration.Quick)))

    /** نوار/پیامِ موقتی که از بالا سُر می‌خورد. */
    val bannerEnter: EnterTransition get() =
        fadeIn(DsAnim.enter()) + expandVertically(DsAnim.enter()) +
            slideInVertically(DsAnim.enter()) { -it / 3 }
    val bannerExit: ExitTransition get() =
        fadeOut(DsAnim.exit()) + shrinkVertically(DsAnim.exit())

    /**
     * Crossfade between whole-body states (loading skeleton / error /
     * empty / no-results / content): the entering state fades in on
     * [DsAnim.enter], the leaving one fades out on [DsAnim.exit], and
     * the height difference animates on the enter spec instead of
     * stepping. [instant] snaps both fades and the size transform —
     * used when the target state must hide what was shown immediately
     * (permission loss), and implicitly under reduce-motion, where
     * every duration here is already zero.
     */
    fun stateCrossfade(instant: Boolean = false): ContentTransform =
        if (instant) {
            ContentTransform(
                fadeIn(snap()),
                fadeOut(snap()),
                sizeTransform = SizeTransform(clip = true) { _, _ -> snap() }
            )
        } else {
            ContentTransform(
                fadeIn(DsAnim.enter()),
                fadeOut(DsAnim.exit()),
                sizeTransform = SizeTransform(clip = true) { _, _ -> DsAnim.enter() }
            )
        }

    /**
     * جابه‌جاییِ هابِ مدیریت پنل ↔ بخش: ورود از سمتِ «بعدی» (علامت را فراخوان
     * با توجه به RTL حساب می‌کند)، خروج به سمتِ مخالف، هر دو با اسپکِ سیستم.
     * قبلاً این گذار اسپکِ پیش‌فرضِ Compose داشت (fade سیصدمیلی‌ثانیه‌ای) و
     * در «کاهش انیمیشن» هم همان fade می‌ماند؛ حالا مدت‌ها از [DsAnim] می‌آیند
     * و در کاهشِ حرکت صفرند، یعنی تعویضِ فوری بدون هیچ محوشدنی. اندازه هم با
     * همان اسپکِ ورود تغییر می‌کند تا فنرِ پیش‌فرضِ SizeTransform جداگانه
     * حرکت نکند (هدرِ هاب زیرعنوان دارد و بخش ندارد).
     */
    fun hubSwitch(sign: Int): ContentTransform =
        ContentTransform(
            slideInHorizontally(DsAnim.enter()) { sign * it / 4 } + fadeIn(DsAnim.enter()),
            slideOutHorizontally(DsAnim.exit()) { -sign * it / 4 } + fadeOut(DsAnim.exit()),
            sizeTransform = SizeTransform(clip = true) { _, _ -> DsAnim.enter() }
        )

    /**
     * جابه‌جاییِ محتوای تب‌ها. جهت از روی اینکه تبِ جدید سمتِ راست است یا چپ
     * تعیین می‌شود تا حرکت با مدلِ ذهنیِ کاربر جور دربیاید.
     */
    fun <S> tabSwitch(forward: Boolean): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        val dir = if (forward) 1 else -1
        (fadeIn(DsAnim.enter()) + slideInHorizontallySmall(dir))
            .togetherWith(fadeOut(tween(MotionPrefs.ms(DsDuration.Quick))) + slideOutHorizontallySmall(-dir))
            .using(SizeTransform(clip = true) { _, _ -> DsAnim.enter() })
    }

    private fun slideInHorizontallySmall(dir: Int): EnterTransition =
        androidx.compose.animation.slideIn(DsAnim.enter()) { full -> IntOffset(dir * full.width / 14, 0) }

    private fun slideOutHorizontallySmall(dir: Int): ExitTransition =
        androidx.compose.animation.slideOut(DsAnim.exit()) { full -> IntOffset(dir * full.width / 14, 0) }
}

/**
 * Animated banner slot: expand/fade/slide in, shrink/fade out
 * ([DsTransition.bannerEnter]/[DsTransition.bannerExit]; zero
 * durations under reduce-motion, so both collapse to instant).
 *
 * The slot composes only while visible or while the exit is still
 * running, then leaves composition entirely — an always-composed
 * AnimatedVisibility in a spacedBy column would leave a phantom
 * spacing gap above the list forever, which is why banners used to
 * be conditional and therefore sudden. Callers retain the leaving
 * content themselves (text/state) so the exit renders the same
 * banner that was shown, not an empty shell.
 *
 * A banner already visible at first composition does not animate in
 * (transition seeded at the initial state); one that appears later
 * does. That matches toast/error arrival without making every
 * screen entry replay its banners.
 */
@Composable
fun DsBannerSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = DsTransition.bannerEnter,
    exit: ExitTransition = DsTransition.bannerExit,
    content: @Composable () -> Unit
) {
    var composed by remember { mutableStateOf(visible) }
    val transitionState = remember { MutableTransitionState(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            transitionState.targetState = true
        } else {
            transitionState.targetState = false
        }
    }
    LaunchedEffect(transitionState) {
        androidx.compose.runtime.snapshotFlow {
            transitionState.isIdle && !transitionState.currentState
        }.collect { settledHidden -> if (settledHidden) composed = false }
    }
    if (composed) {
        AnimatedVisibility(
            visibleState = transitionState,
            modifier = modifier,
            enter = enter,
            exit = exit
        ) { content() }
    }
}

/**
 * Blocks pointer input and clears semantics while [leaving] — for
 * retained exit content (banner slots, crossfade layers) whose
 * buttons must not fire and whose text must not be read after the
 * state already changed.
 */
fun Modifier.dsLeavingBlock(leaving: Boolean): Modifier =
    if (!leaving) this
    else this.clearAndSetSemantics {}
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                        .changes.forEach { it.consume() }
                }
            }
        }

/**
 * Shared loading / error / empty / no-results / content crossfade for
 * whole-body surfaces (dashboard, statistics, users, node logs, panel
 * settings, pickers). One state value drives one [AnimatedContent]:
 * skeleton -> content, error -> retry -> content and search
 * no-results all fade instead of swapping in one frame, and the size
 * transform animates the height step between a state card and the
 * content.
 *
 * Contract for callers:
 *  - [state] is a snapshot key: render from the value handed to
 *    [content], not from live variables that may already describe the
 *    next state, so the leaving layer never flashes new data and the
 *    entering layer never shows stale data. (Account switches reset
 *    composition via key(session) above these screens, so a leaving
 *    layer can never carry the previous account.)
 *  - [instantWhen] marks transitions that must replace the current
 *    state in the same frame (content -> error after permission loss
 *    hiding cached data); reduce-motion is always instant via
 *    zero-duration specs.
 *  - [contentKey] separates "which state" from "which snapshot": a
 *    Content(stats) state whose stats refresh in place keeps the
 *    same content key, so no crossfade replays over live data and
 *    counters/colours animate inside the content instead.
 *  - The leaving layer is removed from semantics and blocks pointer
 *    input, so TalkBack never reads both states and a fading retry /
 *    clear-filter button cannot fire after the state already changed.
 */
@Composable
fun <S> DsStateCrossfade(
    state: S,
    modifier: Modifier = Modifier,
    label: String = "dsStateCrossfade",
    instantWhen: (from: S, to: S) -> Boolean = { _, _ -> false },
    contentKey: (S) -> Any? = { it },
    content: @Composable (S) -> Unit
) {
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            DsTransition.stateCrossfade(instantWhen(initialState, targetState))
        },
        modifier = modifier,
        label = label,
        contentKey = contentKey
    ) { current ->
        Box(Modifier.dsLeavingBlock(contentKey(current) != contentKey(state))) {
            content(current)
        }
    }
}

/**
 * Cached backdrop corner shapes. The root backdrop and the sheet
 * surface morph their corner radius every animation frame; building
 * a fresh RoundedCornerShape per frame allocated in the draw phase.
 * Radius is quantised to whole dp (imperceptible at these sizes)
 * and served from prebuilt tables: backdrop 0..24dp all corners,
 * sheet top corners 8..24dp.
 */
private val backdropShapes: List<androidx.compose.foundation.shape.RoundedCornerShape> =
    (0..24).map { androidx.compose.foundation.shape.RoundedCornerShape(it.dp) }
private val sheetTopShapes: List<androidx.compose.foundation.shape.RoundedCornerShape> =
    (8..24).map { androidx.compose.foundation.shape.RoundedCornerShape(topStart = it.dp, topEnd = it.dp) }

fun dsBackdropShape(depth: Float): androidx.compose.foundation.shape.RoundedCornerShape =
    backdropShapes[(24f * depth.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 24)]

fun dsSheetTopShape(morph: Float): androidx.compose.foundation.shape.RoundedCornerShape =
    sheetTopShapes[((24f - 16f * morph.coerceIn(0f, 1f)).roundToInt() - 8).coerceIn(0, 16)]

/**
 * Enter-only branch transition for login / lock / main / account
 * switch. The leaving branch is removed in the same frame — never
 * faded out — so account data cannot linger on screen after lock,
 * logout, session expiry or an account switch; only the entering
 * branch fades/slides in. [branchKey] identifies the branch (and,
 * for main, the account), so a switch replays the enter animation
 * for the new account while the old one is already gone. Dialogs,
 * deep links and account names stay gated by the caller's existing
 * unlock checks; this only animates what is already allowed to
 * compose. Reduce-motion specs are zero-duration (instant).
 */
@Composable
fun DsBranchEnter(branchKey: Any?, content: @Composable () -> Unit) {
    val progress = remember(branchKey) {
        androidx.compose.animation.core.Animatable(0f)
    }
    LaunchedEffect(branchKey) {
        progress.animateTo(1f, DsAnim.enter())
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 12.dp.toPx()
        }
    ) { content() }
}

/**
 * FAB scroll-direction visibility without flicker.
 *
 * The old per-event 2px threshold toggled the FAB on every jitter
 * of scroll direction (finger tremor, fling settle, overscroll
 * bounce). Deltas now accumulate in one direction and the FAB
 * toggles only after [thresholdPx] of sustained travel; reversing
 * direction resets the accumulator. Negative delta = scrolling
 * down through content (hide), positive = back up (show).
 */
class FabScrollVisibility(private val thresholdPx: Float = 48f) {
    var visible by mutableStateOf(true)
        private set
    private var accumulated = 0f

    fun onScrollDelta(deltaY: Float) {
        if (deltaY == 0f) return
        if ((deltaY < 0f) != (accumulated < 0f)) accumulated = 0f
        accumulated += deltaY
        when {
            accumulated <= -thresholdPx -> { visible = false; accumulated = 0f }
            accumulated >= thresholdPx -> { visible = true; accumulated = 0f }
        }
    }

    /** Force visible (e.g. back at top / selection cleared). */
    fun show() { visible = true; accumulated = 0f }
}

@Composable
fun rememberFabScrollVisibility(): FabScrollVisibility = remember { FabScrollVisibility() }

/**
 * Accordion chevron rotation: one ChevronDown icon rotates 0 -> 180
 * on [DsAnim.normal] instead of swapping ChevronDown/ChevronUp in
 * one frame. The angle is read inside the graphicsLayer block, so
 * the rotation recomposes nothing per frame; reduce-motion snaps.
 * Apply to the icon's modifier at every accordion/dropdown site so
 * the gesture is uniform app-wide.
 */
@Composable
fun Modifier.dsChevronRotation(expanded: Boolean): Modifier {
    val rotation = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = DsAnim.normal(),
        label = "dsChevronRotation"
    )
    return this.graphicsLayer { rotationZ = rotation.value }
}

/**
 * Uniform accordion body: expand/fade in and shrink/fade out on
 * [DsTransition.expandEnter]/[DsTransition.expandExit] (instant
 * under reduce-motion). While collapsing, the leaving form fields
 * are pointer-blocked and out of semantics, so a field or button
 * cannot be tapped or read after the section already closed.
 * Content that must stay composed while collapsed (retained
 * drafts) keeps its state in the caller, as before.
 */
@Composable
fun DsAccordionContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = expanded,
        modifier = modifier,
        enter = DsTransition.expandEnter,
        exit = DsTransition.expandExit
    ) {
        Box(Modifier.dsLeavingBlock(!expanded)) { content() }
    }
}

/**
 * عددی که به‌جای پرش، تا مقدارِ جدید بالا می‌رود.
 *
 * برای آمارِ داشبورد: وقتی رفرش می‌کنی، عوض‌شدنِ ناگهانیِ اعداد حس «تکان» داشت؛
 * با شمارشِ کوتاه، تغییر دیده می‌شود بدون اینکه آزاردهنده باشد.
 */
/**
 * Counter start behaviour, uniform on dashboard, statistics and the
 * users header: on first composition the value sweeps from zero to
 * the target on [DsAnim.counter] — the same start the ring arcs
 * already had, so number and arc move together instead of the arc
 * sweeping under a static number. Later refreshes glide from the
 * previous value. Under reduce-motion the first value is the target
 * itself: no zero flash, no running clock.
 */
@Composable
private fun rememberCounterStarted(): Boolean {
    var started by remember { mutableStateOf(MotionPrefs.reduceMotion) }
    LaunchedEffect(Unit) { started = true }
    return started
}

@Composable
fun animatedCount(target: Int): Int {
    val started = rememberCounterStarted()
    val value by androidx.compose.animation.core.animateIntAsState(
        targetValue = if (started) target else 0,
        animationSpec = DsAnim.counter(),
        label = "animatedCount"
    )
    return value
}

private val LongVectorConverter: TwoWayConverter<Long, AnimationVector1D> =
    TwoWayConverter(
        convertToVector = { AnimationVector(it.toFloat()) },
        convertFromVector = { it.value.toLong() }
    )

/** Byte counter: same start/glide behaviour as [animatedCount]. */
@Composable
fun animatedBytes(target: Long): Long {
    // No animateLongAsState and no Long.VectorConverter in
    // animation-core 1.7, so the converter is spelled out here.
    val started = rememberCounterStarted()
    val animatable = remember {
        Animatable<Long, AnimationVector1D>(0L, LongVectorConverter)
    }
    LaunchedEffect(started, target) {
        animatable.animateTo(if (started) target else 0L, DsAnim.counter())
    }
    return animatable.value
}

/** Fractional counter (percents): same behaviour as [animatedCount]. */
@Composable
fun animatedFloatValue(target: Float): Float {
    val started = rememberCounterStarted()
    val value by animateFloatAsState(
        targetValue = if (started) target else 0f,
        animationSpec = DsAnim.counter(),
        label = "animatedFloatValue"
    )
    return value
}

/**
 * ورودِ پلکانیِ آیتم‌های لیست در اولین نمایش.
 *
 * فقط ردیف‌های اولِ روی صفحه ([MAX_ITEMS]) و فقط در پنجرهٔ کوتاهی بعد از ساختِ
 * لیست ([WINDOW_MS]) انیمیت می‌شوند؛ آیتم‌هایی که بعداً با اسکرول، فیلتر یا
 * رفرشِ بی‌صدا می‌آیند بدون انیمیشن ظاهر می‌شوند تا اسکرولِ تند «چشمک» نزند.
 * حرکت = محوشدن + ۱۴dp بالا آمدن، همه در graphicsLayer (نه recomposition، نه relayout).
 */
class ListIntro internal constructor(private val bornAtNanos: Long) {
    /**
     * «کاهش انیمیشن» اینجا هم رعایت می‌شود (و نه فقط با مدتِ صفر): ردیف‌ها از
     * همان اول با آلفای یک و بدونِ `delay` ساخته می‌شوند. دلیلِ `!reduceMotion`
     * علاوه بر دسترس‌پذیری، قطعی‌بودنِ تست‌های Compose است — تا وقتی یک
     * `Animatable` روی صفحه جریان دارد، تست هیچ‌وقت به idle نمی‌رسد.
     */
    fun shouldAnimate(index: Int): Boolean =
        !MotionPrefs.reduceMotion &&
            index in 0 until MAX_ITEMS && (System.nanoTime() - bornAtNanos) / 1_000_000L < WINDOW_MS

    companion object {
        const val MAX_ITEMS = 10
        const val WINDOW_MS = 900L
        const val STAGGER_MS = 38L
    }
}

/** یک [ListIntro] برای هر بارِ ساخته‌شدنِ لیست (با پاک‌شدنِ لیست از ترکیب، دوباره از نو). */
@Composable
fun rememberListIntro(): ListIntro = remember { ListIntro(System.nanoTime()) }

@Composable
fun Modifier.listIntro(intro: ListIntro, index: Int): Modifier {
    val animate = remember { intro.shouldAnimate(index) }
    if (!animate) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index * ListIntro.STAGGER_MS)
        progress.animateTo(1f, tween(DsDuration.Slow, easing = DsEasing.Decelerate))
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 14.dp.toPx()
    }
}

/**
 * چرخشِ پیوسته تا وقتی [spinning] درست است، و ایستادنِ نرم روی صفر وقتی تمام شد.
 *
 * برای دکمه‌های رفرش: قبلاً آیکون با یک اسپینرِ گرد عوض می‌شد و لحظهٔ تعویض
 * پرش داشت. حالا خودِ آیکون می‌چرخد؛ حرکت پیوسته است و جای دکمه ثابت می‌ماند.
 *
 * چرخش عملاً «بی‌پایان» است (تا تمام شدنِ `spinning`)، پس در حالتِ «کاهش
 * انیمیشن» کلاً ساخته نمی‌شود: همان آیکونِ ساکن، بدونِ هیچ انیمیشنی که
 *Composition را بیدار نگه دارد.
 */
@Composable
fun Modifier.spinWhile(spinning: Boolean): Modifier {
    // نکتهٔ مهمِ کارایی: انیمیشنِ بی‌نهایت فقط وقتی ساخته می‌شود که واقعاً
    // بچرخد. نسخهٔ قبلی همیشه یک rememberInfiniteTransition داشت و زاویه را در
    // صفر ضرب می‌کرد؛ یعنی روی هر صفحه‌ای که دکمهٔ رفرش داشت (چهار صفحه) یک
    // انیمیشنِ دائمی در جریان بود و اپ هیچ‌وقت به حالتِ بی‌کار نمی‌رسید — هم
    // باتری می‌خورد، هم با انیمیشنِ جابه‌جاییِ صفحه‌ها رقابت می‌کرد.
    var angle by remember { mutableStateOf(0f) }
    // چرخش با یک انیمیشنِ قابلِ لغو پیش می‌رود و در پایان نرم روی صفر می‌ایستد،
    // تا آیکون کج نماند.
    LaunchedEffect(spinning) {
        if (spinning && !MotionPrefs.reduceMotion) {
            val start = angle
            val clock = androidx.compose.animation.core.Animatable(start)
            clock.animateTo(
                targetValue = start + 100_000f,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = (100_000f / 360f * 950f).toInt(),
                    easing = DsEasing.Linear
                )
            ) { angle = value % 360f }
        } else if (angle != 0f) {
            val rest = (360f - angle % 360f) % 360f
            val from = angle
            androidx.compose.animation.core.Animatable(0f).animateTo(
                targetValue = 1f,
                animationSpec = DsAnim.normal()
            ) { angle = (from + rest * value) % 360f }
            angle = 0f
        }
    }
    return this.graphicsLayer { rotationZ = angle }
}

/**
 * بازخوردِ لمس: عنصر موقعِ فشردن کمی جمع می‌شود و با فنر برمی‌گردد.
 *
 * چرا جدا از `clickable`: خیلی از سطح‌های اپ (کارت، ردیف، چیپ) ripple دارند
 * ولی هیچ بازخوردِ حرکتی ندارند؛ این مودیفایر بدونِ دست‌زدن به منطقِ کلیک،
 * همان حسِ «فشرده شد» را اضافه می‌کند.
 *
 * ### چرا با Modifier.Node نوشته شده
 * نسخهٔ اول با `composed { }` بود. `composed` یعنی مودیفایر باید در هر
 * ترکیب‌بندی دوباره materialize شود، قابلِ مقایسه و skip نیست، و به‌ازای هر
 * محلِ استفاده یک زنجیرهٔ تازه می‌سازد. این مودیفایر در بیش از بیست جا و از
 * جمله روی ردیف‌های فهرستِ کاربران استفاده می‌شود، پس هزینه‌اش ضرب می‌شد در
 * تعدادِ آیتم‌های روی صفحه.
 *
 * نسخهٔ فعلی یک گرهٔ سبک است: نه ترکیب‌بندی لازم دارد، نه هر بار آبجکتِ تازه؛
 * انیمیشن هم فقط ناحیهٔ نقاشیِ خودش را باطل می‌کند و چرخهٔ recomposition را
 * اصلاً بیدار نمی‌کند.
 *
 * @param scale اندازهٔ جمع‌شدگی. برای سطح‌های بزرگ‌تر عددِ نزدیک‌تر به ۱ بهتر است.
 */
fun Modifier.pressScale(
    scale: Float = 0.96f,
    enabled: Boolean = true
): Modifier = this then PressScaleElement(scale, enabled)

private data class PressScaleElement(
    val scale: Float,
    val enabled: Boolean
) : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode(scale, enabled)
    override fun update(node: PressScaleNode) = node.update(scale, enabled)
    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["scale"] = scale
        properties["enabled"] = enabled
    }
}

// Compose 1.7 treats a delegating pointer node as a PointerInputModifierNode when density
// changes. Implement the interface here and forward to the gesture handler explicitly.
private class PressScaleNode(
    private var pressedScale: Float,
    private var enabled: Boolean
) : DelegatingNode(), DrawModifierNode, PointerInputModifierNode {

    private val current = Animatable(1f)
    private var animation: Job? = null

    private val pointer = delegate(
        SuspendingPointerInputModifierNode {
            // ⚠️ فقط «ناظر»: این نود هرگز رویدادِ لمس را مصرف نمی‌کند.
            // نسخهٔ قبلی با detectTapGestures اولین down را consume می‌کرد؛ اگر `.clickable`
            // «بیرونی‌تر» از pressScale بود (clickable.pressScale — درونی‌تر = زودتر رویداد را می‌گیرد)،
            // لمس هرگز به clickable نمی‌رسید و دکمه کار نمی‌کرد. حالا ترتیبِ این دو مهم نیست.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                animateTo(pressedScale)
                // تا رها شدن یا لغو منتظر می‌مانیم تا مقیاس در حالتِ فشرده گیر نکند.
                // down/up را clickable مصرف می‌کند (عادی)؛ فقط مصرفِ «حرکت» (اسکرول/کشیدن) = لغو.
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    if (event.changes.all { !it.pressed }) break
                    if (event.changes.any { it.isConsumed && it.positionChanged() }) break
                }
                animateTo(1f)
            }
        }
    )

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        pointer.onPointerEvent(pointerEvent, pass, bounds)
    }

    override fun onCancelPointerInput() {
        pointer.onCancelPointerInput()
        resetPressFeedback()
    }

    override fun onDensityChange() {
        pointer.onDensityChange()
        resetPressFeedback()
    }

    override fun onViewConfigurationChange() {
        pointer.onViewConfigurationChange()
        resetPressFeedback()
    }

    private fun resetPressFeedback() {
        animation?.cancel()
        if (isAttached && current.value != 1f) animateTo(1f)
    }

    fun update(scale: Float, enabled: Boolean) {
        pressedScale = scale
        if (this.enabled != enabled) {
            this.enabled = enabled
            pointer.resetPointerInputHandler()
            if (!enabled) animateTo(1f)
        }
    }

    private fun animateTo(target: Float) {
        if (!enabled && target != 1f) return
        animation?.cancel()
        animation = this.coroutineScope.launch {
            current.animateTo(
                targetValue = target,
                animationSpec = DsAnim.snappy()
            ) { invalidateDraw() }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = current.value
        if (s == 1f) drawContent() else scale(s, s) { this@draw.drawContent() }
    }
}

/**
 * همان [pressScale] ولی برای جایی که خودِ عنصر `clickable` دارد و نباید
 * رویدادِ لمس مصرف شود؛ اینجا از interactionSourceِ موجود خوانده می‌شود.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    scale: Float = 0.96f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val current by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = DsAnim.snappy(),
        label = "pressScaleShared"
    )
    return this.graphicsLayer { scaleX = current; scaleY = current }
}

/**
 * نشانگرِ «مشغولم» — تنها راهِ ساختنِ اسپینرِ درون‌خطی در اپ.
 *
 * چرا یک کامپوزبلِ جدا و نه `CircularProgressIndicator` خام در هر صفحه:
 * اسپینرِ بی‌پایان دو جا گران می‌آید.
 *
 *  ۱. کاربری که «کاهش انیمیشن» را روشن کرده، چرخشِ مداوم دقیقاً همان محرکِ
 *     ناخوشایند است. یک کمانِ ساکن همان پیام را می‌رساند: «کارت هنوز زنده است،
 *     منتظر بمان» — بدونِ حرکت.
 *  ۲. برای آزمون، هر انیمیشنِ بی‌پایان یعنی `waitForIdle` که برنمی‌گردد
 *     (قاعدهٔ §۳ `docs/CI.md`). با همین یک نقطه، صفحه‌ها و دیالوگ‌ها در حالتِ
 *     «کاهش انیمیشن» قابلِ آزمون می‌مانند، بی‌آنکه رفتارِ تولید عوض شود.
 *
 * @param color رنگِ خودِ نشانگر؛ فراخوان آن را از تم می‌گیرد (کنتراست با سطح).
 */
@Composable
fun MrmBusyIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    strokeWidth: Dp = 2.dp
) {
    if (!MotionPrefs.reduceMotion) {
        CircularProgressIndicator(
            modifier = modifier.size(size),
            color = color,
            strokeWidth = strokeWidth
        )
        return
    }
    Canvas(modifier.size(size)) {
        val stroke = strokeWidth.toPx().coerceAtMost(this.size.minDimension / 2f)
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
            size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

/**
 * انیمیشنِ آیتمِ فهرست با اسپکِ سیستم به‌جای پیش‌فرضِ `animateItem`.
 *
 * پیش‌فرضِ Compose فنرِ placement و fadeهای خودش را دارد و «کاهش انیمیشن» را
 * نمی‌شناسد؛ ردیف‌ها در آن حالت هم جابه‌جا و محو می‌شدند. اینجا placement
 * همان فنرِ بی‌نوسانِ پیش‌فرض است ([DsAnim.snappy] دقیقاً همان damping و
 * stiffness را دارد) و fadeها از سیستم می‌آیند؛ در کاهشِ حرکت هر سه snap
 * می‌شوند و ردیف سرِ جایش ظاهر می‌شود.
 */
fun LazyItemScope.dsAnimateItem(): Modifier = Modifier.animateItem(
    fadeInSpec = DsAnim.enter(),
    placementSpec = DsAnim.snappy(),
    fadeOutSpec = DsAnim.exit()
)

/** Grid twin of [dsAnimateItem]: grid items live in [LazyGridItemScope]. */
fun androidx.compose.foundation.lazy.grid.LazyGridItemScope.dsAnimateItem(): Modifier =
    Modifier.animateItem(
        fadeInSpec = DsAnim.enter(),
        placementSpec = DsAnim.snappy(),
        fadeOutSpec = DsAnim.exit()
    )

/**
 * The same crossfade for state cards that live inside a lazy list
 * (inventory screens, where header/search scroll with the rows and
 * the list itself cannot be wrapped in [DsStateCrossfade] without
 * losing lazy composition, drag-reorder and item placement). The
 * skeleton / error / empty / no-results item fades out on
 * [DsAnim.exit] while the entering rows or the next state card fade
 * in on [DsAnim.enter] and placement animates on the shared spring,
 * so skeleton -> content and content -> no-results overlap as a
 * crossfade instead of a one-frame swap. Reduce-motion snaps all
 * three specs. Keys must differ per state (callers already key every
 * state item) or the item would morph in place instead of crossing.
 */
fun LazyItemScope.dsStateItem(): Modifier = dsAnimateItem()

/**
 * نشانگرِ pull-to-refresh با احترام به «کاهش انیمیشن» — تنها راهِ ساختنش.
 *
 * نشانگرِ پیش‌فرضِ متریال موقعِ رفرش اسپینرِ چرخان نشان می‌دهد و پرچمِ
 * کاهشِ حرکت را نمی‌شناسد. در حالتِ عادی همان نشانگرِ متریال است؛ در کاهشِ
 * حرکت یک دیسکِ ساکن با همان کمانِ ثابتِ [MrmBusyIndicator] می‌نشیند و فقط
 * وقتی دیده می‌شود که رفرش در جریان است یا کاربر در حالِ کشیدن است
 * (جابه‌جایی‌اش دستِ خودِ کاربر است، نه حرکتِ خودکار).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsPullRefreshIndicator(
    isRefreshing: Boolean,
    state: PullToRefreshState,
    modifier: Modifier = Modifier,
    containerColor: Color,
    color: Color
) {
    if (!MotionPrefs.reduceMotion) {
        PullToRefreshDefaults.Indicator(
            isRefreshing = isRefreshing,
            state = state,
            modifier = modifier,
            containerColor = containerColor,
            color = color
        )
        return
    }
    if (!isRefreshing && state.distanceFraction <= 0f) return
    Box(
        modifier.padding(top = 8.dp).size(40.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        MrmBusyIndicator(color = color, size = 24.dp, strokeWidth = 2.5.dp)
    }
}
