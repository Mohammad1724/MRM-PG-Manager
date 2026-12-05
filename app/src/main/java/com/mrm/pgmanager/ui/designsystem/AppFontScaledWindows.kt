package com.mrm.pgmanager.ui.designsystem

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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

/** دو لنگرِ موتورِ شیتِ سفارشی: باز (چسبیده به پایینِ صفحه) و بسته (بیرون از صفحه). */
internal enum class AppSheetValue { Open, Closed }

/**
 * استیتِ شیت‌های پایینیِ اپ روی موتورِ سفارشیِ خودِ اپ.
 *
 * چرا موتورِ سفارشی: ModalBottomSheet متریال از بیرون قابل مهار نبود — شش
 * نسخه وصله روی confirmValueChange و settleِ آن هر بار یک مسیر را درست و
 * مسیرِ دیگری را خراب کرد (غیب‌شدنِ وسطِ درگ، گیرکردنِ پنجرهٔ نامرئی روی
 * صفحه). این‌جا درگ، آستانه و انیمیشن همه دستِ خودِ اپ است:
 *
 * - بستن فقط با مسافت است: ۲۵٪ ارتفاعِ شیت، با کفِ ۵۶dp و سقفِ ۱۲۰dp.
 *   flickِ تنها هرگز نمی‌بندد (آستانهٔ سرعت بی‌نهایت است) تا «یه ذره
 *   کشیدم، بسته شد» برنگردد.
 * - انیمیشنِ settle فنری است — همان حسِ آهنربایی: جذبِ قاطع به سمتِ
 *   لنگر با سرعتِ خودِ ژست و کمی برگشتِ نرم در انتها.
 * - وسطِ درگ هیچ مسیری برای بستن وجود ندارد؛ onDismissRequest فقط وقتی
 *   صدا می‌شود که انیمیشنِ بسته‌شدن کامل روی لنگرِ بسته نشسته باشد، پس
 *   غیب‌شدنِ وسطِ کشیدن و پنجرهٔ گیرکرده ساختاراً ناممکن است.
 *
 * قراردادِ گاردِ صفحه همان قبلی است: confirmValueChange با SheetValue
 * قبل از هر بسته‌شدنی پرسیده می‌شود (مثلاً گاردِ تغییراتِ ذخیره‌نشده در
 * ادیتورها) و وتوی آن شیت را سرِ جایش برمی‌گرداند.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
internal class AppSheetState(
    private val confirmValueChange: (SheetValue) -> Boolean,
    density: Density
) {
    internal val minDragPx: Float = with(density) { 56.dp.toPx() }
    internal val capDragPx: Float = with(density) { 120.dp.toPx() }

    internal val dragState: AnchoredDraggableState<AppSheetValue> = AnchoredDraggableState(
        initialValue = AppSheetValue.Closed,
        positionalThreshold = { totalDistance: Float ->
            (totalDistance * 0.25f).coerceIn(minDragPx, capDragPx)
        },
        velocityThreshold = { Float.MAX_VALUE },
        // تنظیمِ «کاهشِ حرکت» اپ (MotionPrefs) این‌جا هم اعمال می‌شود:
        // فنر و سرخوردنِ فلینگ جای خود را به پرشِ فوری و اصطکاکِ بالا
        // می‌دهند تا شیت عملاً بی‌حرکت جابه‌جا شود.
        snapAnimationSpec = if (MotionPrefs.reduceMotion) snap()
            else spring(dampingRatio = 0.88f, stiffness = 400f),
        decayAnimationSpec = if (MotionPrefs.reduceMotion) exponentialDecay(frictionMultiplier = 8f)
            else exponentialDecay(),
        confirmValueChange = { target ->
            when (target) {
                AppSheetValue.Closed -> confirmValueChange(SheetValue.Hidden)
                AppSheetValue.Open -> confirmValueChange(SheetValue.Expanded)
            }
        }
    )

    internal var sheetHeightPx: Float = 0f

    var isVisible: Boolean by mutableStateOf(false)
        internal set

    suspend fun show() {
        dragState.animateTo(AppSheetValue.Open)
    }

    /** پرسیدنِ گاردِ صفحه برای یک بستنِ برنامه‌ای (لمسِ اسکریم یا دکمهٔ برگشت). */
    internal fun confirmDismiss(): Boolean = confirmValueChange(SheetValue.Hidden)

    /** هدفِ settle برای فلینگ‌های اسکرولِ تودرتو؛ همان قانونِ آستانهٔ درگ. */
    internal fun settleTarget(): AppSheetValue {
        val threshold = (sheetHeightPx * 0.25f).coerceIn(minDragPx, capDragPx)
        return if (dragState.offset >= threshold) AppSheetValue.Closed else AppSheetValue.Open
    }

    /** هم‌گام‌کردنِ لنگرها با ارتفاعِ تازهٔ شیت (بدونِ منطقِ ورود). */
    internal fun syncAnchors(heightPx: Float) {
        if (heightPx <= 0f || heightPx == sheetHeightPx) return
        sheetHeightPx = heightPx
        dragState.updateAnchors(
            DraggableAnchors {
                AppSheetValue.Open at 0f
                AppSheetValue.Closed at heightPx
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun rememberAppSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true }
): AppSheetState {
    val density = LocalDensity.current
    return remember { AppSheetState(confirmValueChange, density) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val state = sheetState
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    var entryStarted by remember { mutableStateOf(false) }
    var dismissNotified by remember { mutableStateOf(false) }

    fun notifyDismiss() {
        if (dismissNotified) return
        dismissNotified = true
        state.isVisible = false
        // بسته‌شدنِ کاملِ شیت یک تیکِ لمسی می‌گیرد؛ چون این تابع با
        // گاردِ dismissNotified دقیقاً یک بار صدا می‌شود، هپتیک هم
        // دقیقاً یک بار است (وسطِ درگ و وسطِ انیمیشن هرگز).
        com.mrm.pgmanager.utils.Haptics.tick(context)
        currentOnDismiss()
    }

    // بستنِ برنامه‌ای (اسکریم/برگشت): اول گارد، بعد انیمیشنِ فنری تا
    // لنگرِ بسته، و خبرِ بستن فقط در پایانِ انیمیشن.
    fun tryClose() {
        if (dismissNotified) return
        if (!state.confirmDismiss()) return
        scope.launch {
            state.dragState.animateTo(AppSheetValue.Closed)
            notifyDismiss()
        }
    }

    // بسته‌شدنِ درگی وقتی انیمیشنش کامل روی لنگرِ بسته نشست، همان یک بار
    // خبر داده می‌شود. وسطِ درگ و وسطِ انیمیشن هیچ خبری نیست.
    //
    // گاردِ presented: در لحظهٔ ساخته‌شدن، استیت روی Closed و بدونِ
    // انیمیشن است و entryStarted هم با اولین اندازه‌گیری true می‌شود —
    // قبل از آنکه کوروتینِ ورود اصلاً انیمیشنِ بازشدن را شروع کند. بدونِ
    // این گارد، همین وضعیتِ آغازین «بسته‌شدن» خوانده می‌شد و شیت درجا
    // بسته می‌شد (باگِ لمسِ کاربر: فقط ویبره، بدونِ پنجره). پس بستن فقط
    // وقتی خبر داده می‌شود که شیت واقعاً روی صفحه آمده باشد (آفستش از
    // لنگرِ بسته کمتر شده باشد).
    var presented by remember { mutableStateOf(false) }
    // تغییرِ ارتفاعی که وسطِ درگ رسیده و اعمالش به نشستنِ شیت افتاده است.
    var pendingHeightPx by remember { mutableStateOf(0f) }
    LaunchedEffect(state) {
        snapshotFlow {
            Triple(
                state.dragState.isAnimationRunning,
                state.dragState.currentValue,
                state.dragState.offset
            )
        }.collect { (running, value, offset) ->
            val h = state.sheetHeightPx
            if (h > 0f && !offset.isNaN() && offset < h - 0.5f) presented = true
            if (pendingHeightPx > 0f && !offset.isNaN() && offset <= 0f) {
                val pending = pendingHeightPx
                pendingHeightPx = 0f
                state.syncAnchors(pending)
            }
            // شرطِ آفست: مقدارِ استیت به‌تنهایی کافی نیست — «بسته» فقط
            // وقتی بسته است که آفست واقعاً روی لنگرِ بسته نشسته باشد.
            if (!running && value == AppSheetValue.Closed && entryStarted && presented &&
                h > 0f && !offset.isNaN() && offset >= h - 0.5f
            ) {
                notifyDismiss()
            }
        }
    }

    // پلِ اسکرولِ تودرتو: کشیدنِ محتوای اسکرولی وقتی به سقفش رسید شیت را
    // پایین می‌کشد، و کشیدنِ رو به بالا اول شیتِ پایین‌آمده را سرِ جایش
    // برمی‌گرداند، بعد محتوا را اسکرول می‌کند — همان رفتارِ شیتِ متریال.
    val nestedConnection = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y >= 0f || state.dragState.offset <= 0f) return Offset.Zero
                return Offset(0f, state.dragState.dispatchRawDelta(available.y))
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y <= 0f) return Offset.Zero
                return Offset(0f, state.dragState.dispatchRawDelta(available.y))
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                // فلینگِ رو به بالا همیشه مالِ محتواست (اسکرول به تهِ
                // فهرست)؛ شیتِ بازشده چیزی برایش ندارد. نسخهٔ قبلی هر
                // فلینگی را وقتی شیت حتی کمی جابه‌جا بود می‌بلعید و شیت
                // را سرِ جایش می‌نشاند — اسکرولِ پنجرهٔ کاربر «به آخر
                // نمی‌رسید» چون تکانهٔ هر سوایپ خورده می‌شد. فقط فلینگِ
                // رو به پایین (جهتِ بستن) مالِ شیت است.
                if (available.y <= 0f) return Velocity.Zero
                if (state.dragState.offset <= 0f) return Velocity.Zero
                state.dragState.animateTo(state.settleTarget())
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y <= 0f) return Velocity.Zero
                if (state.dragState.offset <= 0f) return Velocity.Zero
                state.dragState.animateTo(state.settleTarget())
                return available
            }
        }
    }

    Dialog(
        onDismissRequest = { tryClose() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        CompositionLocalProvider(
            LocalDensity provides parentDensity,
            LocalContentColor provides contentColor
        ) {
            Box(Modifier.fillMaxSize()) {
                // اسکریم: هرچه شیت پایین‌تر می‌رود کم‌رنگ‌تر می‌شود؛ لمسش
                // یعنی بستن.
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val h = state.sheetHeightPx
                            val o = state.dragState.offset
                            alpha = if (h > 0f && !o.isNaN()) {
                                1f - (o / h).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        }
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable { tryClose() }
                )
                // سقفِ ارتفاعِ یکپارچهٔ موتور: ۹۲٪ ارتفاعِ صفحه. قبلاً
                // سقفی نبود و هر کال‌سایت سقفِ دستیِ خودش را داشت (۶۸۰
                // تا ۷۲۰dp ناهماهنگ)؛ روی صفحهٔ کوتاه یا فونتِ بزرگ شیت
                // می‌توانست از بالای صفحه بیرون بزند.
                val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.92f
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .heightIn(max = maxSheetHeight)
                        .nestedScroll(nestedConnection)
                        .offset {
                            val o = state.dragState.offset
                            IntOffset(0, if (o.isNaN()) 100_000 else o.roundToInt())
                        }
                        .background(containerColor, shape)
                        .onSizeChanged { intSize ->
                            val h = intSize.height.toFloat()
                            if (h > 0f && h != state.sheetHeightPx) {
                                val offsetNow = state.dragState.offset
                                if (!entryStarted) {
                                    state.syncAnchors(h)
                                    entryStarted = true
                                    scope.launch {
                                        state.isVisible = true
                                        state.dragState.animateTo(AppSheetValue.Open)
                                    }
                                } else if (offsetNow.isNaN() || offsetNow <= 0f) {
                                    // شیت سرِ جای بازش است: تغییرِ ارتفاع
                                    // (لودِ بخش‌های محتوا) بی‌خطر اعمال می‌شود.
                                    state.syncAnchors(h)
                                } else {
                                    // وسطِ درگ/جابه‌جایی ارتفاع عوض شده
                                    // (لودِ سکشن‌ها، عوض‌کردنِ تبِ ادیتور):
                                    // لنگرها را الان عوض نمی‌کنیم — آفست
                                    // زیرِ انگشت clamp می‌شد، شیت «از زیرِ
                                    // انگشت درمی‌رفت و می‌رفت بالا» و اگر
                                    // روی لنگرِ بستهٔ تازه می‌نشست، بسته‌شدنِ
                                    // بی‌انیمیشن رخ می‌داد. اعمالش می‌افتد
                                    // به وقتی شیت سرِ جایش نشست (ناظرِ بالا).
                                    pendingHeightPx = h
                                }
                            }
                        }
                ) {
                    // ناحیهٔ دستگیره: درگ از این‌جا مستقیم خودِ شیت را
                    // می‌کشد؛ محتوای اسکرولی از پلِ تودرتوی بالا می‌آید.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .anchoredDraggable(state.dragState, Orientation.Vertical)
                    ) {
                        if (dragHandle != null) {
                            dragHandle()
                        } else {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .background(
                                            theme.borderColor.copy(alpha = 0.5f),
                                            DsRadius.Full
                                        )
                                )
                            }
                        }
                    }
                    content()
                }
            }
        }
    }
}
