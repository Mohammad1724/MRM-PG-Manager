package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
    private val confirmValueChange: (SheetValue) -> Boolean
) {
    val isVisible: Boolean get() = m3State.isVisible

    suspend fun show() {
        m3State.show()
    }

    /** پرسیدنِ گاردِ صفحه برای یک بستنِ برنامه‌ای (لمسِ اسکریم یا دکمهٔ برگشت). */
    internal fun confirmDismiss(): Boolean = confirmValueChange(SheetValue.Hidden)
}

/**
 * کمینهٔ کشیدنی که بستنِ شیت با درگ لازم دارد، به‌صورت کسری از ارتفاعِ
 * خودِ شیت (تصمیمِ کاربر ۲۰۲۶-۱۲-۰۶: حدودِ ۱۰٪ می‌بست، بشود ۲۵٪).
 * سرعتِ فلیک به‌تنهایی کافی نیست؛ آفستِ واقعیِ شیت هنگامِ تصمیمِ نشستن
 * باید از این کسر گذشته باشد.
 */
private const val SHEET_DISMISS_MIN_DRAG_FRACTION = 0.25f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberAppSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true }
): AppSheetState {
    val currentConfirm by rememberUpdatedState(confirmValueChange)
    // ارجاعِ دیرهنگام به خودِ استیت: گیتِ فاصله در confirmValueChange به
    // آفست و لنگرهای همین استیت نیاز دارد، ولی استیت با همان لامبدا ساخته
    // می‌شود؛ لامبدا فقط هنگامِ نشستن صدا زده می‌شود که ارجاع تا آن موقع
    // پر شده است.
    var m3Ref by remember { mutableStateOf<SheetState?>(null) }
    val m3State = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target != SheetValue.Hidden) {
                true
            } else {
                val s = m3Ref
                val draggedEnough = if (s == null) {
                    true
                } else {
                    val anchors = s.anchors
                    if (
                        !anchors.hasPositionFor(SheetValue.Expanded) ||
                        !anchors.hasPositionFor(SheetValue.Hidden) ||
                        s.offset.isNaN()
                    ) {
                        true
                    } else {
                        val expanded = anchors.positionOf(SheetValue.Expanded)
                        val hidden = anchors.positionOf(SheetValue.Hidden)
                        val sheetHeight = hidden - expanded
                        sheetHeight <= 0f ||
                            (s.offset - expanded) / sheetHeight >= SHEET_DISMISS_MIN_DRAG_FRACTION
                    }
                }
                draggedEnough && currentConfirm(SheetValue.Hidden)
            }
        }
    )
    LaunchedEffect(m3State) { m3Ref = m3State }
    return remember(m3State) {
        AppSheetState(m3State) { target -> currentConfirm(target) }
    }
}

/**
 * قورت‌دهندهٔ تکانهٔ اسکرول برای همهٔ شیت‌های اپ.
 *
 * شکایتِ کاربر (۲۰۲۶-۱۲-۰۶): شیت‌ها موقعِ اسکرولِ محتوا اشتباهی بسته
 * می‌شوند. مکانیزمش این است: وقتی محتوای اسکرولی به ابتدای خودش می‌رسد،
 * سرعتِ باقی‌ماندهٔ فلیک از پلِ اسکرولِ تودرتو (onPostFling) به
 * AnchoredDraggable شیت می‌رسد و شیت روی لنگرِ بسته می‌نشیند. انتخابِ
 * کاربر: فقط همین انتقالِ تکانه کشته شود و بقیهٔ رفتار استوک بماند.
 *
 * این اتصال روی ریشهٔ محتوای شیت می‌نشیند — بینِ مدیریتِ اسکرولِ تودرتوی
 * خودِ متریال و محتوای اسکرولی — و در onPostFling همهٔ سرعتِ موجود را
 * مصرف‌شده برمی‌گرداند تا هیچ تکانه‌ای به درگِ شیت نرسد. درگِ عمدی دست
 * نخورده می‌ماند: درگ از دلتاهای اسکرول (onPostScroll) و settleِ خودِ
 * درگیبل تغذیه می‌شود، نه از onPostFling؛ و درگِ دستگیره هم بیرون از
 * محتواست. شیءِ بدونِ وضعیت و تک‌نمونه است تا بازترکیبی ساخته نشود.
 */
private object SheetScrollFlingSink : NestedScrollConnection {
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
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
    // شیت با ساخته‌شدنِ این کامپوزبل باز می‌شود (قراردادِ همهٔ کال‌سایت‌ها:
    // دیالوگ فقط وقتی در کامپوزیشن است که باید دیده شود) و با رفتنش از
    // کامپوزیشن هم از بین می‌رود.
    LaunchedEffect(sheetState) {
        if (!sheetState.m3State.isVisible) sheetState.m3State.show()
    }
    if (sheetState.isVisible) {
        ModalBottomSheet(
            onDismissRequest = {
                // بسته‌شدنِ کاملِ شیت یک تیکِ لمسی می‌گیرد؛ این تابع تنها
                // مسیرِ رسیدنِ خبرِ بستن به صفحه است و متریال آن را دقیقاً
                // یک بار، پس از نشستنِ شیت روی لنگرِ بسته صدا می‌زند.
                com.mrm.pgmanager.utils.Haptics.tick(context)
                currentOnDismiss()
            },
            sheetState = sheetState.m3State,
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
                // ستونِ واسط فقط حاملِ اتصالِ بلعندهٔ تکانه است (نگاه کنید به
                // SheetScrollFlingSink)؛ چیدمانِ محتوا عینِ قبل می‌ماند چون
                // همهٔ کال‌سایت‌ها یک ریشهٔ واحد در اسکوپِ ستون می‌گذارند.
                // WindowFeedbackSurface (از خطِ اصلی) میزبانِ فیدبکِ داخلِ
                // همان پنجره است؛ ستونِ داخلی‌اش اسکوپِ ستونیِ محتوا را مثلِ
                // قبل نگه می‌دارد و لنگرهای شیت را دست نمی‌زند.
                Column(Modifier.nestedScroll(SheetScrollFlingSink)) {
                    com.mrm.pgmanager.ui.components.WindowFeedbackSurface {
                        Column(content = content)
                    }
                }
            }
        }
    }
}
