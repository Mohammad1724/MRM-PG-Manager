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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrm.pgmanager.ui.theme.LocalThemeState
import java.util.WeakHashMap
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

    // کف و سقفِ آستانهٔ بستن با کشیدن، به پیکسل (از density ساخته می‌شوند):
    // آستانه = ۲۵٪ ارتفاعِ شیت، ولی نه کمتر از ۵۶dp و نه بیشتر از ۱۲۰dp —
    // تا روی شیت‌های بلند هم بستن کشیدنِ «تا نصفه» نخواهد (بازخوردِ کاربر).
    var minDragPx: Float = Float.NaN
    var capDragPx: Float = Float.NaN

    // وضعیتِ ژستِ جاری: آیا ناظرِ اشاره‌گر انگشت را پایین می‌بیند، اوجِ
    // کشیدگیِ این ژست چقدر بوده، و آخرین حرکتِ آفست کی بوده (پشتوانهٔ
    // سیگنالِ لمس: اگر ناظر فشاری را از دست بدهد، تازگیِ حرکتِ آفست
    // وسطِ ژست‌بودن را لو می‌دهد).
    var observerDown: Boolean = false
    var peakDragPx: Float = 0f
    var lastMoveMs: Long = 0L

    // پرچمِ یک‌بارمصرف: بستنی که ناظرِ ژست بعد از رهاکردن و ردشدن از
    // آستانه استارت زده مجاز است؛ گیت با اولین مصرف آن را پاک می‌کند.
    var armedClose: Boolean = false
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
 * کرد «یه ذره می‌کشم پایین، کامل بسته می‌شه».
 *
 * روش (نسخهٔ ۶): تصمیمِ بستن با خودِ اپ است، نه با settleِ متریال. تا وقتی
 * انگشت روی شیت است، رفتن به Hidden همیشه وتو می‌شود — شیت وسطِ کشیدن
 * هیچ‌وقت غیب نمی‌شود (نسخهٔ ۳ که آستانه را سبک کرد همین باگ را داشت؛
 * نسخهٔ ۴ با ناظرِ اشاره‌گرِ ناپایدار گهگاه لمس را از دست می‌داد؛ نسخهٔ ۵
 * با شنوندهٔ MotionEvent در محیطِ تست اصلاً فعال نمی‌شد و تستِ کشیدنِ
 * ادیتور قرمز شد). این‌جا ناظرِ اشاره‌گر (در AppModalBottomSheet) با
 * remember پایدار است و پایین/بالا رفتنِ انگشت را ثبت می‌کند، و گیت
 * علاوه بر آن از «تازگیِ حرکتِ آفست» هم به‌عنوانِ پشتوانه استفاده
 * می‌کند؛ وقتی انگشت رها شد، اگر اوجِ کشیدگی از آستانه گذشته باشد (۲۵٪
 * ارتفاعِ شیت، با کفِ ۵۶dp و سقفِ ۱۲۰dp) ناظر خودش hide() را با پرچم
 * صدا می‌زند تا شیت با انیمیشنِ عادی سر بخورد و بسته شود، وگرنه شیت
 * سرِ جایش برمی‌گردد. بستنِ برنامه‌ای
 * (دکمهٔ بستن، لمسِ اسکریم، hide()) وقتی شیت سرِ جایش است اتفاق می‌افتد —
 * کشیدگی آن‌جا ~۰ است و همیشه مجاز می‌ماند. `confirmValueChange`ای که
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
    val density = LocalDensity.current
    ref.minDragPx = with(density) { 56.dp.toPx() }
    ref.capDragPx = with(density) { 120.dp.toPx() }
    sheetStateRefs[state] = ref
    LaunchedEffect(state) {
        var lastOffset = Float.NaN
        snapshotFlow { runCatching { state.requireOffset() }.getOrNull() to state.currentValue }
            .collect { (offset, value) ->
                if (offset == null) return@collect
                if (value == SheetValue.Hidden && (ref.hiddenPos.isNaN() || offset > ref.hiddenPos)) {
                    ref.hiddenPos = offset
                }
                if (value == SheetValue.Expanded) {
                    val span = ref.sheetHeightPx
                    val hidden = ref.hiddenPos
                    if (!span.isNaN() && !hidden.isNaN() && span > 0f) {
                        val drag = span - (hidden - offset)
                        if (drag > ref.peakDragPx) ref.peakDragPx = drag
                        if (drag <= 2f) ref.peakDragPx = 0f
                    }
                    if (!lastOffset.isNaN() && kotlin.math.abs(offset - lastOffset) > 0.5f) {
                        ref.lastMoveMs = System.currentTimeMillis()
                    }
                    lastOffset = offset
                }
            }
    }
    return state
}

// آستانهٔ بستن با کشیدن به پیکسل؛ وقتی ارتفاعِ شیت هنوز معلوم نیست،
// بی‌نهایت برمی‌گردد تا هیچ بستنِ ژستی‌ای شانسی تأیید نشود.
private fun sheetDragThresholdPx(ref: SheetStateRef): Float {
    val span = ref.sheetHeightPx
    if (span.isNaN() || span <= 0f) return Float.MAX_VALUE
    val lo = if (ref.minDragPx.isNaN()) 0f else ref.minDragPx
    val hi = if (ref.capDragPx.isNaN()) Float.MAX_VALUE else ref.capDragPx
    return (span * 0.25f).coerceIn(lo, hi)
}

@OptIn(ExperimentalMaterial3Api::class)
private fun sheetDragDismissAllowed(ref: SheetStateRef): Boolean {
    // بستنی که ناظرِ ژست استارت زده (پرچمِ یک‌بارمصرف) همیشه مجاز است.
    if (ref.armedClose) {
        ref.armedClose = false
        return true
    }
    val state = ref.state ?: return true
    val offset = runCatching { state.requireOffset() }.getOrNull() ?: return true
    val hidden = ref.hiddenPos
    val span = ref.sheetHeightPx
    if (hidden.isNaN() || span.isNaN() || span <= 0f) return true
    // مسافتِ کشیده‌شده از لنگرِ باز: در استراحت آفست = hidden - span است
    // (مسافت ۰) و در بسته‌شدنِ کامل آفست = hidden (مسافت = span).
    val drag = span - (hidden - offset)
    if (drag <= 2f) return true
    // وسطِ ژست (انگشت پایین است، یا آفست همین الان تکان خورده) Hidden
    // همیشه وتو می‌شود؛ غیب‌شدنِ وسطِ کشیدن باید ناممکن بماند.
    if (ref.observerDown) return false
    if (System.currentTimeMillis() - ref.lastMoveMs < 120L) return false
    // ژست تمام شده و شیت سرِ جای لنگرش نیست: تصمیم با اوجِ اندازه‌گرفته.
    return ref.peakDragPx >= sheetDragThresholdPx(ref)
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
    // ناظرِ اشاره‌گرِ شیت: رویدادها را فقط می‌خواند (گذرِ Initial) و هیچ
    // رویدادی را مصرف نمی‌کند. مادیفایر با remember ساخته می‌شود تا وسطِ
    // ژست با ری‌کامپوز restart نشود و فشاری را از دست ندهد (نقصِ نسخهٔ ۴
    // همین restart بود). هنگامِ رهاکردن، اگر اوجِ کشیدگی از آستانه گذشته
    // باشد، بستن را خودش با hide() استارت می‌زند (پرچمِ armedClose).
    val sheetRef = sheetStateRefs[sheetState]
    val closeScope = rememberCoroutineScope()
    val dragObserver = remember(sheetState, sheetRef) {
        if (sheetRef == null) Modifier else Modifier.pointerInput(sheetState) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val anyPressed = event.changes.any { it.pressed }
                    if (anyPressed && !sheetRef.observerDown) {
                        sheetRef.observerDown = true
                        sheetRef.peakDragPx = 0f
                    } else if (!anyPressed && sheetRef.observerDown) {
                        sheetRef.observerDown = false
                        if (sheetRef.peakDragPx >= sheetDragThresholdPx(sheetRef)) {
                            sheetRef.armedClose = true
                            closeScope.launch { runCatching { sheetState.hide() } }
                        }
                    }
                }
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = dragObserver,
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
