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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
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

// Form body gestures scroll fields; only gestures outside the body (e.g. the
// drag handle) should move the sheet toward dismissal. Keep upward deltas free.
private object EditorSheetScrollBoundary : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, available.y.coerceAtLeast(0f))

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
    protectBodyScroll: Boolean = false,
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
        val statusBars = WindowInsets.statusBars
        val ime = WindowInsets.ime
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
                // ستونِ واسط فقط حاملِ اتصالِ بلعندهٔ تکانه است (نگاه کنید به
                // SheetScrollFlingSink)؛ چیدمانِ محتوا عینِ قبل می‌ماند چون
                // همهٔ کال‌سایت‌ها یک ریشهٔ واحد در اسکوپِ ستون می‌گذارند.
                // WindowFeedbackSurface (از خطِ اصلی) میزبانِ فیدبکِ داخلِ
                // همان پنجره است؛ ستونِ داخلی‌اش اسکوپِ ستونیِ محتوا را مثلِ
                // قبل نگه می‌دارد و لنگرهای شیت را دست نمی‌زند.
                // Cap the measured body inside the draggable surface. Capping
                // the outer modifier also shrinks the coordinate space used by
                // the sheet anchors, leaving the clearance below the sheet.
                val bodyHeightLimit = Modifier.layout { measurable, constraints ->
                    val bodyConstraints = if (constraints.hasBoundedHeight) {
                        val topClearance = statusBars.getTop(this) + 16.dp.roundToPx()
                        val available = (constraints.maxHeight - topClearance).coerceAtLeast(constraints.minHeight)
                        // Keep room for the form when the keyboard already shrinks the viewport.
                        val maxBodyHeight = appSheetBodyHeightCap(available, imeOpen = ime.getBottom(this) > 0)
                        constraints.copy(maxHeight = maxBodyHeight.coerceAtLeast(constraints.minHeight))
                    } else constraints
                    val body = measurable.measure(bodyConstraints)
                    layout(body.width, body.height) { body.place(0, 0) }
                }
                val scrollBoundary = if (protectBodyScroll) EditorSheetScrollBoundary else SheetScrollFlingSink
                Column(bodyHeightLimit.nestedScroll(scrollBoundary)) {
                    com.mrm.pgmanager.ui.components.WindowFeedbackSurface {
                        Column(content = content)
                    }
                }
            }
        }
    }
}

/** Match the compact Template starting height; short bodies may measure smaller. */
internal fun appSheetBodyHeightCap(available: Int, imeOpen: Boolean): Int =
    if (imeOpen) available else (available * 0.65f).toInt()
