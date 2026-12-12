package com.mrm.pgmanager.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.launch

private class EditorPageEntry(
    val token: Any,
    val key: Any?,
    val context: State<CompositionLocalContext>,
    val back: State<() -> Unit>,
    val content: State<@Composable ColumnScope.() -> Unit>
)

private class EditorPageRegistry {
    val entries = mutableStateListOf<EditorPageEntry>()

    /**
     * One entry per editor identity: re-registering the same key replaces
     * the previous entry instead of stacking an identical page underneath
     * (each back tap would otherwise pop one copy and reveal the next).
     */
    fun register(entry: EditorPageEntry) {
        if (entry.key != null) entries.removeAll { it.key == entry.key }
        entries.add(entry)
    }

    /** System Back: drop duplicate copies of the top editor, then guard-close it. */
    fun back() {
        val top = entries.lastOrNull() ?: return
        if (top.key != null) {
            entries.removeAll { it !== top && it.key == top.key }
        }
        top.back.value.invoke()
    }
}

private val LocalEditorPages = staticCompositionLocalOf<EditorPageRegistry?> { null }

/** Covered layers are translated this far (px) so hit testing misses them. */
private const val COVERED_OFFSCREEN_PX = 100_000f

/**
 * جهتِ ورودِ صفحهٔ ویرایشگر: از سمتِ «بعدی» می‌آید — در LTR از راست (+۱)،
 * در RTL از چپ (−۱)، همان قراردادِ هابِ مدیریت پنل. برعکسش یعنی در فارسی
 * صفحه از سمتِ برگشت وارد شود و مدلِ ذهنیِ جهت‌ها به‌هم بریزد.
 */
internal fun editorPageSlideSign(isRtl: Boolean): Int = if (isRtl) -1 else 1

/**
 * مقیاسِ صفحه زیرِ ژستِ برگشتِ پیش‌بینانه: تا ۰٫۹۲ جمع می‌شود. در «کاهش
 * انیمیشن» صفحه اصلاً زیرِ انگشت حرکت نمی‌کند (ژست مالِ کاربر است، ولی
 * تغییرِ مقیاسِ تمام‌صفحه همان محرکی است که آن تنظیم برای حذفش هست).
 */
internal fun editorPredictiveScale(progress: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 1f else 1f - 0.08f * progress.coerceIn(0f, 1f)

/** سهمِ جابه‌جاییِ افقیِ ژست از پهنای صفحه (جهت را لبهٔ ژست تعیین می‌کند). */
internal fun editorPredictiveTranslationFraction(progress: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 0f else 0.06f * progress.coerceIn(0f, 1f)

/**
 * Activity-tree pages, NOT dialog windows or full-height bottom sheets.
 * The base tree and covered pages stay composed so list positions, drafts and
 * parent editors survive a round trip. Only the top page is drawn/accessible.
 * Install only in the authenticated/unlocked branch, keyed to the session.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun EditorPageHost(onOpenChange: (Boolean) -> Unit = {}, content: @Composable () -> Unit) {
    val registry = remember { EditorPageRegistry() }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    // پیشرفتِ ژستِ برگشتِ پیش‌بینانه روی صفحهٔ بالایی؛ در فازِ رسم خوانده
    // می‌شود تا هر فریمِ ژست recomposition نسازد.
    val predictive = remember { Animatable(0f) }
    var predictiveEdgeSign by remember { mutableIntStateOf(1) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hostTheme = LocalThemeState.current
    val notify = rememberUpdatedState(onOpenChange)
    val open = registry.entries.isNotEmpty()
    LaunchedEffect(open) { notify.value(open) }
    DisposableEffect(Unit) { onDispose { notify.value(false) } }
    // فوکوس فقط هنگامِ بازشدنِ صفحهٔ تازه پاک می‌شود؛ هنگامِ برگشت به صفحهٔ
    // زیرین نباید فوکوسِ آن صفحه (مثلاً فیلدِ در حال ویرایش) پاک شود.
    var previousSize by remember { mutableIntStateOf(0) }
    LaunchedEffect(registry.entries.size) {
        if (registry.entries.size > previousSize) focus.clearFocus(force = true)
        previousSize = registry.entries.size
    }
    CompositionLocalProvider(LocalEditorPages provides registry) {
        // پس‌زمینهٔ اپ زیرِ صفحهٔ در حالِ ورود/ژست: لایهٔ پوشیده عمداً
        // بیرون از صفحه است (ضدِ سرقتِ لمس)، پس نوارِ خالیِ کنارِ صفحهٔ
        // لغزان باید رنگِ اپ را نشان دهد، نه سفیدیِ پنجره را.
        Box(Modifier.fillMaxSize().background(hostTheme.backgroundColor)) {
            val covered = registry.entries.isNotEmpty()
            Box(Modifier.fillMaxSize()
                .focusProperties { enter = { if (covered) FocusRequester.Cancel else FocusRequester.Default } }
                .focusGroup()
                // alpha=0 alone does NOT remove a layer from hit testing:
                // covered clickables (pager pages, tab bars, selection bars
                // under the editor) still receive taps and, in the Main
                // pointer pass, consume the up event before the top page's
                // own buttons see it — the editor back button then needs
                // repeated taps until nothing clickable remains underneath.
                // Translating the covered layer far offscreen keeps it
                // composed (state/drafts survive) but out of hit testing.
                .graphicsLayer {
                    alpha = if (covered) 0f else 1f
                    translationX = if (covered) COVERED_OFFSCREEN_PX else 0f
                }
                .then(if (covered) Modifier.semantics { invisibleToUser() } else Modifier)) {
                content()
            }
            registry.entries.toList().forEachIndexed { index, entry ->
                key(entry.token) {
                    val top = index == registry.entries.lastIndex
                    CompositionLocalProvider(entry.context.value) {
                        CompositionLocalProvider(
                            LocalPageActive provides top,
                            LocalEmbeddedInShell provides false
                        ) {
                            val theme = LocalThemeState.current
                            // ورودِ صفحه: لغزش از سمتِ بعدی + محوشدن، فقط
                            // با graphicsLayer (بدونِ relayout و بدونِ
                            // pointerInput تازه — لمس در حینِ ورود هم به
                            // خودِ صفحه می‌رسد و لایه‌های پوشیده همچنان
                            // بیرون از صفحه‌اند). در «کاهش انیمیشن» از
                            // همان اول روی مقدارِ نهایی ساخته می‌شود تا
                            // هیچ انیمیشنی در جریان نماند. صفحه‌ای که
                            // پوشیده ساخته شود (تو در تو) ورودش را همان‌جا
                            // تمام می‌کند و هنگامِ برگشت دوباره پخش نمی‌شود.
                            val enterProgress = remember(entry.token) {
                                Animatable(if (MotionPrefs.reduceMotion) 1f else 0f)
                            }
                            LaunchedEffect(entry.token) {
                                if (enterProgress.value < 1f) {
                                    enterProgress.animateTo(1f, DsAnim.enter())
                                }
                            }
                            Box(Modifier.fillMaxSize().zIndex(index + 1f)
                                .focusProperties { enter = { if (top) FocusRequester.Default else FocusRequester.Cancel } }
                                .focusGroup()
                                // Same hit-test exclusion as the covered base
                                // tree: a parent editor's back button sits at
                                // the exact spot of the child's and would
                                // otherwise steal its taps.
                                .graphicsLayer {
                                    if (top) {
                                        val enter = enterProgress.value
                                        val back = predictive.value
                                        alpha = enter
                                        translationX =
                                            editorPageSlideSign(isRtl) * (1f - enter) * size.width / 10f +
                                                predictiveEdgeSign *
                                                editorPredictiveTranslationFraction(
                                                    back, MotionPrefs.reduceMotion
                                                ) * size.width
                                        val scale = editorPredictiveScale(
                                            back, MotionPrefs.reduceMotion
                                        )
                                        scaleX = scale
                                        scaleY = scale
                                    } else {
                                        alpha = 0f
                                        translationX = COVERED_OFFSCREEN_PX
                                    }
                                }
                                .then(if (!top) Modifier.semantics { invisibleToUser() } else Modifier)
                                // NO pointerInput here: a Final-pass consume
                                // on this parent ate tap events before the
                                // header back button could complete its
                                // click on device (7-8 taps to close).
                                // Blank-space taps fall through to the
                                // covered base, which is translated
                                // offscreen and cannot be hit.
                                .background(theme.dialogBgColor).testTag("editor_page_surface")) {
                                WindowFeedbackSurface {
                                    Column(Modifier.fillMaxSize().statusBarsPadding()
                                        .navigationBarsPadding().imePadding(), content = entry.content.value)
                                }
                            }
                        }
                    }
                }
            }
            // Registered after the retained base tree and page content, so
            // covered screens cannot intercept the activity Back action.
            // Predictive: the top page scales/slides with the gesture while
            // it is still composed and live; the commit routes through the
            // exact same guarded registry back as the old BackHandler
            // (dirty/busy vetoes unchanged, asked exactly once). A vetoed
            // commit (discard dialog / busy) and a cancelled gesture settle
            // the page back to rest instead of leaving it shrunk. A clean
            // close removes the entry in the same frame as before — no
            // retained snapshot of a disposed editor is kept for an exit
            // animation, because its content lambda may read caller state
            // that was just cleared (stale/unsafe), and the gesture has
            // already carried the page most of the way out.
            androidx.activity.compose.PredictiveBackHandler(enabled = covered) { events ->
                var gestureToken: Any? = null
                var sawEvent = false
                try {
                    events.collect { event ->
                        if (!sawEvent) {
                            sawEvent = true
                            gestureToken = registry.entries.lastOrNull()?.token
                        }
                        // BackEventCompat.EDGE_LEFT (0): the finger travels
                        // right, so the page follows it right; from the
                        // right edge it follows left.
                        predictiveEdgeSign = if (event.swipeEdge == 0) 1 else -1
                        predictive.snapTo(event.progress.coerceIn(0f, 1f))
                    }
                    val topToken = registry.entries.lastOrNull()?.token
                    if (!sawEvent || gestureToken == topToken) {
                        registry.back()
                        if (topToken != null &&
                            registry.entries.lastOrNull()?.token == topToken
                        ) {
                            // Guard vetoed the close: settle back to rest.
                            scope.launch { predictive.animateTo(0f, DsAnim.exit()) }
                        } else {
                            predictive.snapTo(0f)
                        }
                    } else {
                        // The editor the gesture started on closed
                        // programmatically mid-gesture; do not let the
                        // commit fall through to the page underneath.
                        predictive.snapTo(0f)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    scope.launch { predictive.animateTo(0f, DsAnim.exit()) }
                }
            }
        }
    }
}

/** Register just the view; the calling editor continues to own its guarded state. */
@Composable
internal fun AppEditorPage(
    onBack: () -> Unit,
    // Stable editor identity (e.g. "host-editor"): duplicate registrations
    // of the same editor replace each other instead of stacking copies.
    key: Any? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val registry = LocalEditorPages.current
    val currentBack = rememberUpdatedState(onBack)
    val currentContent = rememberUpdatedState(content)
    val context = rememberUpdatedState(currentCompositionLocalContext)
    if (registry == null) {
        // Standalone previews/tests can embed a page without the application shell.
        BackHandler(onBack = onBack)
        Column(Modifier.fillMaxSize(), content = content)
    } else {
        val token = remember { Any() }
        DisposableEffect(registry, token) {
            val entry = EditorPageEntry(token, key, context, currentBack, currentContent)
            registry.register(entry)
            onDispose { registry.entries.remove(entry) }
        }
    }
}
