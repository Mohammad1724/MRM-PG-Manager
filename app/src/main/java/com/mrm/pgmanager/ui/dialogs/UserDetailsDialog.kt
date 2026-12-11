package com.mrm.pgmanager.ui.dialogs

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.data.api.PanelApi
import androidx.compose.ui.platform.testTag
import com.mrm.pgmanager.data.model.*
import androidx.compose.foundation.layout.Spacer
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.*
import com.mrm.pgmanager.ui.theme.*
import com.mrm.pgmanager.ui.screens.TrafficBand
import com.mrm.pgmanager.ui.screens.USAGE_TICK_COUNT
import com.mrm.pgmanager.ui.screens.usageFillHeightPx
import com.mrm.pgmanager.ui.screens.usageFillTopPx
import com.mrm.pgmanager.ui.screens.usageTickCount
import com.mrm.pgmanager.ui.screens.userTrafficProgress
import com.mrm.pgmanager.utils.formatCompactCount
import com.mrm.pgmanager.utils.*
import kotlinx.coroutines.launch

/**
 * همان منطقِ فهرست (`DateLogic.daysLeft` + `daysLeftText`) تا «امروز/منقضی/N روز»
 * در کارت و در جزئیات یکی باشد؛ قبلاً اینجا یک پارسرِ جداگانه داشت که صفر روز را
 * «۰ روز» نشان می‌داد و offsetهای غیر از Z را به‌درستی نمی‌خواند.
 */
@Composable
private fun daysLeftLabel(expire: String?): String = daysLeftText(expire)

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = DsFont.Caption,
        fontWeight = FontWeight.Bold,
        color = LocalThemeState.current.mutedColor.copy(alpha = 0.7f),
        letterSpacing = 0.4.sp,
        modifier = Modifier.padding(start = DsSpacing.Xxs, bottom = 1.dp)
    )
}

/**
 * کارتِ مصرفِ فشردهٔ جزئیات کاربر (انتخابِ کاربر «ب خیلی کوتاه» + گزینهٔ
 * «الف» برای پس‌زمینه): ته‌رنگِ روشنِ لهجه در تمِ روشن و ته‌رنگِ عمیق در
 * تمِ تیره — نه نزدیک‌مشکیِ قبلی که وسطِ تمِ روشن سنگین بود — با سطحِ
 * پرشدن از پایین و ۴۰ تیکِ باریکِ هم‌قد (هر تیک ۲٫۵٪)، جای حلقهٔ
 * دایره‌ای را گرفت تا در حالتِ کوچکِ شیت اکشن‌ها بدون اسکرول دیده شوند.
 * متن از تم می‌آید و درصد/تیک از همان فام با گاردِ کنتراستِ WCAG ساخته
 * می‌شوند تا روی هر لهجه‌ای AA بمانند. فقط هشدار معنایی است و لهجه را
 * کنار می‌زند: کهربایی از ۷۰٪، قرمز از ۹۰٪/منقضی/محدود.
 * نامحدود: بدون تیک و پرشدن، فقط مقدار مصرف و ∞.
 */
@Composable
private fun UsageTicksCard(
    used: Long,
    limit: Long,
    usedLabel: String,
    totalLabel: String,
    leftLabel: String,
    unlimitedLabel: String,
    timeLeftValue: String,
    expireValue: String,
    exhausted: Boolean = false
) {
    val progress = userTrafficProgress(used, limit)
    val unlimited = progress.band == TrafficBand.NO_LIMIT
    // با بازشدنِ شیت، پرشدن و تیک‌ها از صفر تا مقدارشان می‌روند؛ تغییراتِ بعدی
    // (ریست/تمدید) از مقدارِ قبلی می‌لغزند. DsAnim در حالت کاهش حرکت صفر است.
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val animated by animateFloatAsState(
        targetValue = if (!started || unlimited) 0f else progress.fraction,
        animationSpec = DsAnim.counter(),
        label = "usageTicks"
    )
    // گزینهٔ «الف» (انتخابِ کاربر): پس‌زمینه دیگر نزدیک‌مشکی نیست — در تمِ
    // روشن ته‌رنگِ خیلی روشنِ لهجه (۹۰ تا ۹۶٪ به‌سمتِ سطح) با حاشیهٔ
    // ته‌رنگ‌دار، و در تمِ تیره/AMOLED ته‌رنگِ عمیقِ همان فام روی سطحِ کارت.
    // متن از خودِ تم می‌آید (جوهر/خاکستری) و درصد از همان فام با
    // WcagContrast.forTextOn روی بدترین پس‌زمینهٔ مؤثر (تیره‌ترین توقفِ
    // گرادیان + پرشدنِ کامل) ساخته می‌شود تا برای هر لهجه‌ای — از جمله
    // سفارشیِ روشن مثل سفید/زرد — AA بماند. هشدار معنایی است: کهربایی از
    // ۷۰٪، قرمز از ۹۰٪/منقضی/محدود، با همان رفتارِ ته‌رنگِ روشن.
    val theme = LocalThemeState.current
    val saturated = when (if (exhausted) TrafficBand.DANGER else progress.band) {
        TrafficBand.WARNING -> Color(0xFFF59E0B)
        TrafficBand.DANGER -> Color(0xFFEF4444)
        else -> theme.accentPrimary
    }
    val bgColors = if (theme.isDark) {
        listOf(
            lerp(saturated, theme.cardSurfaceColor, 0.84f),
            lerp(saturated, theme.cardSurfaceColor, 0.78f),
            lerp(saturated, theme.cardSurfaceColor, 0.72f)
        )
    } else {
        listOf(
            lerp(saturated, theme.cardSurfaceColor, 0.96f),
            lerp(saturated, theme.cardSurfaceColor, 0.93f),
            lerp(saturated, theme.cardSurfaceColor, 0.90f)
        )
    }
    // سطحِ پرشدن باید مثل سطحِ مایع خوانا باشد: ناحیهٔ زیرِ کسرِ مصرف
    // به‌وضوح عمیق‌تر/اشباع‌تر از ته‌رنگِ کارت است و خطِ سطح تمامِ عرض را
    // می‌بُرد — آلفای قبلی (۰٫۱۸ تا ۰٫۳۸) روی ته‌رنگِ هم‌فام محو می‌شد و
    // کاربر مرزش را نمی‌دید. حالا روشن ۰٫۳۸→۰٫۶۲ و تیره ۰٫۴۰→۰٫۶۵.
    val fillTopAlpha = if (theme.isDark) 0.40f else 0.38f
    val fillBottomAlpha = if (theme.isDark) 0.65f else 0.62f
    // بدترین پس‌زمینهٔ مؤثر زیرِ متن: تیره‌ترین توقفِ گرادیان (روشن‌ترین
    // در تمِ تیره) با پرشدنِ کامل روی آن؛ همهٔ متن‌ها و تیک‌ها روی همین
    // گارد می‌شوند تا داخلِ ناحیهٔ پرشده هم AA بمانند.
    val worstBg = saturated.copy(alpha = fillBottomAlpha).compositeOver(bgColors[2])
    // رنگِ پایهٔ تیک/خطِ سطح: همان فام، ولی اگر روی ناحیهٔ پرشده کنتراستِ
    // غیرمتنی (۳:۱) نداشت (لهجهٔ سفید/زرد در تمِ روشن، یا تیکِ هم‌فام روی
    // پرشدنِ اشباع) تا رسیدن به آن تیره/روشن می‌شود؛ هویتِ رنگی می‌ماند،
    // ناپدید نمی‌شود.
    val tickBase = Color(WcagContrast.forBorderOn(saturated.toArgb(), worstBg.toArgb()))
    val tickColors = if (theme.isDark) {
        listOf(lerp(tickBase, Color.White, 0.35f), tickBase)
    } else {
        listOf(lerp(tickBase, Color.White, 0.22f), lerp(tickBase, Color.Black, 0.10f))
    }
    // تیکِ خالی از همان رنگِ گاردشده با آلفاست تا هم روی ته‌رنگِ روشن و هم
    // داخلِ ناحیهٔ پرشدهٔ عمیق دیده شود (ردیفِ تیک‌ها بسته به کسرِ مصرف
    // گاهی بالای سطح و گاهی زیرِ آن می‌افتد).
    val emptyTick = tickBase.copy(alpha = 0.35f)
    // مقدارِ مصرف متنِ درشتِ ۲۱sp است (آستانهٔ AA آن ۳:۱) تا در تمِ تیره
    // روی لهجهٔ روشن بی‌جهت به متنِ تیره برنگردد؛ بقیهٔ متن‌ها ۴٫۵ می‌گیرند.
    val ink = Color(WcagContrast.forTextOn(theme.inkColor.toArgb(), worstBg.toArgb(), WcagContrast.AA_NON_TEXT))
    val muted = Color(
        WcagContrast.forTextOn(
            (if (theme.isDark) theme.mutedColor else theme.tertiaryColor).toArgb(),
            worstBg.toArgb()
        )
    )
    val accent = Color(WcagContrast.forTextOn(saturated.toArgb(), worstBg.toArgb()))
    // نوارِ پایین شفافِ ملایم است تا مرزِ پرشدن را نپوشاند و سطحِ مایع از
    // پشتش پیوسته دیده شود.
    val stripBg = saturated.copy(alpha = if (theme.isDark) 0.10f else 0.06f)
    val stripWorstBg = stripBg.compositeOver(worstBg)
    val stripInk = Color(WcagContrast.forTextOn(theme.inkColor.toArgb(), stripWorstBg.toArgb()))
    val stripAccent = Color(WcagContrast.forTextOn(saturated.toArgb(), stripWorstBg.toArgb()))
    val usageSummary = if (unlimited) {
        stringResource(R.string.ud_usage_summary_unlimited, usedLabel)
    } else {
        stringResource(R.string.ud_usage_summary, usedLabel, totalLabel, progress.roundedPercent, leftLabel)
    }
    val summary = usageSummary + " · " + stringResource(R.string.ud_remaining_time) + ": " + timeLeftValue +
        " · " + stringResource(R.string.ud_expire_date) + ": " + expireValue
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(bgColors))
            // سطحِ پرشدن از پایین به اندازهٔ کسرِ مصرف + خطِ سطح، رسم‌شده
            // روی ارتفاعِ واقعیِ کارت. فرزندِ fillMaxHeight(کسر) اینجا کار
            // نمی‌کند: کارت wrap-content است و داخلِ اسکرولِ عمودی با
            // ارتفاعِ بیشینهٔ نامحدود نشسته، پس ارتفاعِ فرزند به صفر جمع
            // می‌شد و فقط خطِ سطح در لبهٔ پایین می‌ماند (اسکرین‌شاتِ گوشی).
            .drawBehind {
                if (!unlimited) {
                    val fillHeight = usageFillHeightPx(size.height, animated)
                    if (fillHeight > 0f) {
                        val top = usageFillTopPx(size.height, animated)
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    saturated.copy(alpha = fillTopAlpha),
                                    saturated.copy(alpha = fillBottomAlpha)
                                ),
                                startY = top,
                                endY = size.height
                            ),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, fillHeight)
                        )
                        drawRect(
                            color = tickBase,
                            topLeft = Offset(0f, top),
                            size = Size(size.width, 2.5.dp.toPx())
                        )
                    }
                }
            }
            .border(BorderStroke(DsBorder.Hairline, saturated.copy(alpha = if (theme.isDark) 0.45f else 0.35f)), shape)
            .clearAndSetSemantics { contentDescription = summary }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Mid),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.ud_data_used),
                        fontSize = DsFont.Small,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    MrmText(
                        if (unlimited) usedLabel else "$usedLabel / $totalLabel",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        isTechnical = true
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    MrmText(
                        if (unlimited) "∞" else "${progress.roundedPercent}%",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                        isTechnical = true
                    )
                    Text(
                        if (unlimited) unlimitedLabel else stringResource(R.string.ud_data_left_value, leftLabel),
                        fontSize = DsFont.Small,
                        color = muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                }
            }
            if (!unlimited) {
                val filled = usageTickCount(animated)
                // تیک‌های باریک: عرضِ ثابتِ ۳dp و فاصلهٔ کشسان بینشان، نه
                // بلوک‌های پهنِ weight‌دارِ قبلی.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    repeat(USAGE_TICK_COUNT) { index ->
                        Box(
                            Modifier.width(3.dp).height(16.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(
                                    if (index < filled) Brush.verticalGradient(tickColors)
                                    else Brush.verticalGradient(listOf(emptyTick, emptyTick))
                                )
                        )
                    }
                }
            }
            // ردیفِ پایینِ کارت: زمانِ مانده (شروع) و تاریخِ انقضا (پایان) —
            // قبلاً دو مینی‌کارتِ جدا زیرِ کارت بودند. روی نوارِ ته‌رنگِ
            // ملایمِ همان فام می‌نشیند، نه نوارِ مشکیِ قبلی.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(stripBg)
                    .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    RoundedAppIcon(AppIcon.Timer, tint = stripAccent, size = 12.dp)
                    MrmText(
                        timeLeftValue,
                        fontSize = DsFont.Caption,
                        fontWeight = FontWeight.Bold,
                        color = stripInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        isTechnical = true
                    )
                }
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm, Alignment.End)
                ) {
                    RoundedAppIcon(AppIcon.Calendar, tint = stripAccent, size = 12.dp)
                    MrmText(
                        expireValue,
                        fontSize = DsFont.Caption,
                        fontWeight = FontWeight.Bold,
                        color = stripInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        isTechnical = true
                    )
                }
            }
        }
    }
}

private fun readableActionLabel(foreground: Color, fill: Color, surface: Color): Color =
    Color(WcagContrast.forTextOn(foreground.toArgb(), fill.compositeOver(surface).toArgb()))

@Composable
private fun CompactAction(
    icon: AppIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    isDestructive: Boolean = false,
    horizontal: Boolean = false
) {
    val theme = LocalThemeState.current
    val bg = when {
        isDestructive -> GlassRed.copy(0.10f)
        else -> theme.searchBgColor
    }
    val border = when {
        isDestructive -> GlassRed.copy(0.18f)
        else -> theme.borderColor
    }
    val labelColor = if (isDestructive) readableActionLabel(GlassRed, bg, theme.dialogBgColor) else theme.inkColor
    val tileModifier = modifier
        .clip(DsRadius.Md)
        .background(bg)
        .border(BorderStroke(DsBorder.Hairline, border), DsRadius.Md)
        .pressScale(0.96f)
        .clickable(onClick = onClick)
    if (horizontal) {
        // ردیفِ باریکِ افقی (فعال/غیرفعال کنارِ حذف، یا حذفِ تنها).
        Row(
            tileModifier.heightIn(min = 48.dp).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md, Alignment.CenterHorizontally)
        ) {
            RoundedAppIcon(icon, tint = tint ?: if (isDestructive) GlassRed else theme.inkColor, size = 14.dp)
            Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    } else {
        Column(
            tileModifier.padding(vertical = DsSpacing.Md, horizontal = DsSpacing.Xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            RoundedAppIcon(icon, tint = tint ?: if (isDestructive) GlassRed else theme.inkColor, size = 14.dp)
            Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun InfoRow(icon: AppIcon, label: String, value: String, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    Row(modifier.fillMaxWidth().padding(vertical = DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        RoundedAppIcon(icon, tint = theme.mutedColor, size = 12.dp)
        Text(label, fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.width(64.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        MrmText(value, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun UserDetailsDialog(
    user: PanelUser,
    onDismiss: () -> Unit,
    onSave: (UserEditorValues, String) -> Unit,
    onToggle: (PanelUser) -> Unit,
    onDelete: () -> Unit,
    onResetUsage: () -> Unit,
    onResetExpiry: (Int) -> Unit,
    onApplyTemplate: ((Int, String) -> Unit)? = null,
    session: Session? = null,
    debtorInfo: DebtorInfo? = null,
    onMarkDebtor: (() -> Unit)? = null,
    onClearDebt: (() -> Unit)? = null,
    /**
     * فاز ۶.۳ — «پیش‌نمایش از لیست + تازه‌سازیِ بی‌صدا».
     *
     * ورقه همان لحظه با دادهٔ لیست باز می‌شود (صفر انتظارِ شبکه) و بعد در
     * پس‌زمینه از پنل تازه می‌شود؛ نتیجه به لیست هم پس داده می‌شود تا ردیفِ
     * پشتِ ورقه با چیزی که کاربر دید یکی بماند.
     */
    onRefreshed: ((PanelUser) -> Unit)? = null,
    /** RBAC — اکشنِ مخرب برای ادمینِ بدونِ مجوز پنهان می‌شود (نامعلوم = مجاز). */
    canResetUsage: Boolean = true,
    canToggle: Boolean = true,
    canEdit: Boolean = true,
    editorSaving: Boolean = false,
    editorSaveBlocked: Boolean = false,
    editorError: String? = null,
    canDelete: Boolean = true,
    /**
     * باز کردنِ دیالوگِ «مدیریتِ دستگاه‌ها». جایِ دو ردیفِ درون‌خطی نشسته است:
     * ورقهٔ جزئیات فقط دو دستگاهِ اول را نشان می‌داد و راهی برای دیدنِ بقیه
     * نداشت، پس کاربرِ با پنج دستگاه عملاً قابلِ مدیریت نبود.
     */
    onManageDevices: (() -> Unit)? = null,
    suspended: Boolean = false,
    refreshKey: Long = 0L
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val detailsScrollState = rememberScrollState()
    val detailDraft = memory.bucket("details:${user.id}")
    var currentUser by detailDraft.retain("currentUser") { mutableStateOf(user) }
    var editOpen by detailDraft.retain("editOpen") { mutableStateOf(false) }
    var qrOpen by remember { mutableStateOf(false) }
    var usageConfirm by remember { mutableStateOf(false) }
    var expiryConfirm by remember { mutableStateOf(false) }
    var templatePickerOpen by detailDraft.retain("templatePickerOpen") { mutableStateOf(false) }
    var availableTemplates by remember { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var templatesLoading by remember { mutableStateOf(false) }
    var templatesFailed by remember { mutableStateOf(false) }
    var notesSheetOpen by remember { mutableStateOf(false) }
    var nextPlanBusy by detailDraft.retain("nextPlanBusy") { mutableStateOf(false) }
    var nextPlanUnconfirmed by detailDraft.retain("nextPlanUnconfirmed") { mutableStateOf(false) }
    var nextPlanConfirm by remember { mutableStateOf(false) }
    var debtConfirm by remember { mutableStateOf(false) }
    var devices by remember(user.id) { mutableStateOf<List<UserDevice>>(emptyList()) }
    var showMore by remember { mutableStateOf(false) }
    // IPهای فعال (nodes.stats) — null یعنی هنوز پرسیده نشده؛ فقط برای کاربرِ آنلاین خودکار پرسیده می‌شود
    // چون پنل باید از همهٔ نودهای سالم بپرسد.
    val canNodeStats = com.mrm.pgmanager.data.AdminAccess.can("nodes", "stats")
    // فهرستِ دستگاه‌ها مجوزِ جداگانه دارد (`hwids.read`)؛ بدونِ آن پنل ۴۰۳ می‌داد.
    val canReadHwids = com.mrm.pgmanager.data.AdminAccess.can("hwids", "read")
    var onlineIps by remember(user.id) { mutableStateOf<List<OnlineIp>?>(null) }
    var onlineIpsLoading by remember(user.id) { mutableStateOf(false) }
    // تاریخچهٔ گرفتنِ لینکِ اشتراک (users.read) — ۵ موردِ آخر + شمارِ کل.
    var subUpdates by remember(user.id) { mutableStateOf<SubUpdateList?>(null) }
    val nodeNames = remember(session) {
        session?.let { com.mrm.pgmanager.data.cache.PanelCache.get<List<PanelNode>>(com.mrm.pgmanager.data.cache.PanelCache.nodesKey(it)) }
            ?.associate { it.id to it.name } ?: emptyMap()
    }

    fun reloadDevices() {
        if (session == null || !canReadHwids) return
        scope.launch { runCatching { PanelApi.userDevices(session, currentUser.id) }.onSuccess { devices = it } }
    }
    fun loadOnlineIps() {
        if (session == null || !canNodeStats || onlineIpsLoading) return
        onlineIpsLoading = true
        scope.launch {
            runCatching { PanelApi.userOnlineIps(session, currentUser.id) }.onSuccess { onlineIps = it }
            onlineIpsLoading = false
        }
    }
    val openedAtVersion = remember(user.id) { refreshKey }
    LaunchedEffect(user.id, session, refreshKey) {
        reloadDevices()
        if (session != null) runCatching { PanelApi.userSubUpdates(session, currentUser.id, limit = 5) }.onSuccess { subUpdates = it }
        if (user.isOnline) loadOnlineIps()
        // تازه‌سازیِ بی‌صدا: هیچ اسپینری نشان داده نمی‌شود چون دادهٔ اولیه از خودِ
        // لیست آمده؛ این فقط اعداد را دقیق می‌کند (فاز ۶.۳).
        if (session != null) {
            runCatching { PanelApi.user(session, user) }.onSuccess { fresh ->
                if (fresh != currentUser) { currentUser = fresh; onRefreshed?.invoke(fresh) }
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (refreshKey != openedAtVersion) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        context.getString(R.string.editor_saved_refresh_failed)
                    )
                }
            }
        }
    }

    // The page keeps this details owner composed while managing devices.
    // Refresh the read-only preview when returning, without stacking windows.
    var wasSuspended by remember { mutableStateOf(false) }
    LaunchedEffect(suspended) {
        if (wasSuspended && !suspended) reloadDevices()
        wasSuspended = suspended
    }

    val copiedMsg = stringResource(R.string.ud_copied)
    val closeLabel = stringResource(R.string.ud_close)
    val copySubscriptionLabel = stringResource(R.string.us_copy_sub_link)
    val showQrLabel = stringResource(R.string.us_show_qr)
    val subFailedMsg = stringResource(R.string.ud_sub_failed)
    val unlimitedLabel = stringResource(R.string.ud_unlimited)

    fun ensureSub(onResult: (String) -> Unit) {
        if (currentUser.subUrl.isNotBlank()) onResult(currentUser.subUrl)
        else if (session != null) {
            scope.launch {
                runCatching { PanelApi.user(session, currentUser) }.onSuccess { currentUser = it; onResult(it.subUrl) }
                    .onFailure { com.mrm.pgmanager.ui.feedback.AppFeedback.error(subFailedMsg) }
            }
        } else onResult(currentUser.subUrl)
    }

    val unlimitedData = currentUser.dataLimit == 0L
    val totalLabel = if (unlimitedData) unlimitedLabel else formatBytes(currentUser.dataLimit)
    val remainingData = (currentUser.dataLimit - currentUser.usedTraffic).coerceAtLeast(0L)
    val isDisabled = currentUser.status == "disabled"
    val statusColor = when (currentUser.status) {
        "active" -> GlassGreen; "expired" -> GlassRed; "limited" -> GlassAmber
        "disabled" -> DsSemantic.Disabled; "on_hold" -> DsSemantic.Violet; else -> theme.mutedColor
    }
    val statusLabel = when (currentUser.status) {
        "active" -> stringResource(R.string.active)
        "expired" -> stringResource(R.string.expired)
        "limited" -> stringResource(R.string.limited)
        "disabled" -> stringResource(R.string.disabled)
        "on_hold" -> stringResource(R.string.on_hold)
        else -> currentUser.status
    }

    val detailsContent: @Composable () -> Unit = {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            // No caller height cap: a fixed max (was 720.dp) sits below the
            // tall detent on tall phones, so the sheet stops growing while
            // the drag keeps being consumed and the last row stays cut
            // under the gesture bar. The sheet's detent cap governs.
            Column(Modifier.fillMaxWidth().paneTitle(user.username).sheetBottomClearance().padding(bottom = DsSpacing.Md)) {
                // ── هدر جدید: آواتار مینیمال 28dp بدون گرادینت
                Row(
                    Modifier.fillMaxWidth().background(theme.cardSurfaceColor).padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    // آواتار جدید: مربع گرد 28dp با پس‌زمینه خنثی + حرف اول کوچک
                    Box(Modifier.size(28.dp).clip(DsRadius.Sm).background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm), contentAlignment = Alignment.Center) {
                        Text(currentUser.username.take(1).uppercase(), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = theme.mutedColor)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            MrmText(currentUser.username, fontSize = DsFont.Base, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                            if (currentUser.isOnline) Box(Modifier.size(6.dp).clip(CircleShape).background(GlassGreen))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).clip(CircleShape).background(statusColor))
                            Text(statusLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = statusColor)
                            Text("·", fontSize = DsFont.Caption, color = theme.mutedColor)
                            MrmText(lastSeenText(currentUser.onlineAt, currentUser.isOnline), fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, isTechnical = true)
                        }
                    }
                    com.mrm.pgmanager.ui.components.PGCloseButton(onClick = onDismiss)
                }
                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))

                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(detailsScrollState).padding(horizontal = DsSpacing.Lg).padding(top = DsSpacing.Mid, bottom = DsSpacing.Mid + SheetRubberOvershootMaxDp),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid), horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // کارتِ مصرفِ فشرده (تیک + پرشدن) به‌جای حلقهٔ دایره‌ای؛
                    // زمانِ مانده و تاریخِ انقضا ردیفِ پایینِ خودِ کارت‌اند.
                    UsageTicksCard(
                        used = currentUser.usedTraffic,
                        limit = currentUser.dataLimit,
                        usedLabel = formatBytes(currentUser.usedTraffic),
                        totalLabel = totalLabel,
                        leftLabel = formatBytes(remainingData),
                        unlimitedLabel = unlimitedLabel,
                        timeLeftValue = currentUser.onHoldDays?.let { stringResource(R.string.dl_on_hold_days, it) } ?: daysLeftLabel(currentUser.expire),
                        // on_hold هنوز شروع نشده، بی‌انقضا «نامحدود»، وگرنه
                        // تاریخِ شمسی مثل «ساخته شده» در همین شیت.
                        expireValue = when {
                            currentUser.onHoldDays != null -> stringResource(R.string.on_hold)
                            currentUser.expire.isNullOrBlank() || currentUser.expire == "0" || currentUser.expire == "null" -> unlimitedLabel
                            else -> JalaliCalendar.isoToShamsi(currentUser.expire).ifBlank { currentUser.expire!!.take(10) }
                        },
                        exhausted = currentUser.status == "expired" || currentUser.status == "limited"
                    )

                    // ── اکشن‌ها: ویرایش تمام‌عرض + ردیفِ سه‌تایی
                    // (قالب/ریستِ حجم/ریستِ زمان) و زیرش فعال/غیرفعالِ پهن
                    // کنارِ حذف (انتهای ردیف، تا در RTL هم آینه شود) تا در
                    // حالتِ کوچکِ شیت همه بدون اسکرول دیده شوند.
                    // بدون برچسبِ «مدیریت».
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        if (canEdit) PGPrimaryButton(
                            text = stringResource(R.string.ud_edit),
                            onClick = { editOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                            icon = AppIcon.Edit,
                            compact = true
                        )
                        if (canEdit || canResetUsage) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            if (canEdit) CompactAction(icon = AppIcon.Template, label = stringResource(R.string.ud_template), onClick = { templatePickerOpen = true }, modifier = Modifier.weight(1f))
                            if (canResetUsage) CompactAction(icon = AppIcon.Reset, label = stringResource(R.string.ud_reset_data), onClick = { usageConfirm = true }, modifier = Modifier.weight(1f))
                            if (canEdit) CompactAction(icon = AppIcon.Calendar, label = stringResource(R.string.ud_reset_time), onClick = { expiryConfirm = true }, modifier = Modifier.weight(1f))
                        }
                        if (canToggle || canDelete) Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            if (canToggle) CompactAction(
                                icon = if (isDisabled) AppIcon.CheckCircle else AppIcon.StatusDisabled,
                                label = stringResource(if (isDisabled) R.string.ud_enable else R.string.ud_disable),
                                onClick = { onToggle(currentUser) },
                                modifier = Modifier.weight(3f).fillMaxHeight(),
                                tint = if (isDisabled) GlassGreen else GlassAmber,
                                horizontal = true
                            )
                            if (canDelete) CompactAction(
                                icon = AppIcon.Delete,
                                label = stringResource(R.string.ud_delete),
                                onClick = { onDelete() },
                                // بدونِ فعال/غیرفعال، حذف تمام‌عرض و افقی
                                // می‌شود تا ردیف خالیِ سه‌چهارم نماند.
                                modifier = if (canToggle) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f),
                                isDestructive = true,
                                horizontal = !canToggle
                            )
                        }
                    }

                    if (!currentUser.note.isNullOrBlank()) {
                        Row(
                            Modifier.heightIn(min = 48.dp).fillMaxWidth().clip(DsRadius.Md).clickable { notesSheetOpen = true }.background(theme.accentPrimary.copy(0.06f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.12f)), DsRadius.Md)
                                .pressScale(0.98f).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            RoundedAppIcon(AppIcon.Note, tint = theme.accentPrimary, size = 12.dp)
                            Text(currentUser.note!!.trim(), fontSize = DsFont.Caption, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("↗", fontSize = DsFont.Caption, color = theme.accentTextColor)
                        }
                    }

                    // اشتراک پایینِ اکشن‌ها و یادداشت است (انتخابِ کاربر): چیزی
                    // نیست که هر بار لازم باشد و بالای اکشن‌ها Disable را هل می‌داد.
                    // یک ردیفِ باریک بدون برچسبِ بخش — متنِ لینک
                    // خوانا نیست، پس فقط میزبان/مسیرِ بریده + کپی و QR با
                    // هدفِ لمسیِ ۴۸dp می‌ماند.
                    Row(
                        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md).padding(start = DsSpacing.Mid, end = DsSpacing.Xs, top = DsSpacing.Xs, bottom = DsSpacing.Xs),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                    ) {
                        RoundedAppIcon(AppIcon.Link, tint = theme.mutedColor, size = 13.dp)
                        MrmText(currentUser.subUrl.ifBlank { "—" }, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true, modifier = Modifier.weight(1f))
                        Row {
                            Box(Modifier.size(48.dp).clip(CircleShape).clickable { ensureSub { url -> val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; cb.setPrimaryClip(android.content.ClipData.newPlainText("Sub", url)); com.mrm.pgmanager.ui.feedback.AppFeedback.success(copiedMsg) } }.background(theme.searchBgColor).semantics { contentDescription = copySubscriptionLabel }.pressScale(0.9f), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Copy, tint = theme.inkColor, size = 16.dp) }
                            Box(Modifier.size(48.dp).clip(CircleShape).clickable { ensureSub { qrOpen = true } }.background(theme.searchBgColor).semantics { contentDescription = showQrLabel }.pressScale(0.9f), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Qr, tint = theme.inkColor, size = 16.dp) }
                        }
                    }

                    // اطلاعات بیشتر — همان کارتِ کشوییِ یکدستِ بقیهٔ بخش‌های این شیت.
                    DetailsSectionCard(
                        icon = AppIcon.ListRows,
                        title = stringResource(R.string.ud_more),
                        summary = null,
                        expanded = showMore,
                        onToggle = { showMore = !showMore }
                    ) {
                        if (currentUser.groupNames.isNotEmpty()) InfoRow(AppIcon.Folder, stringResource(R.string.ud_group_names), currentUser.groupNames.joinToString("، "))
                        currentUser.createdAt?.takeIf { it.isNotBlank() }?.let { InfoRow(AppIcon.Calendar, stringResource(R.string.ud_created_at), JalaliCalendar.isoToShamsi(it).ifBlank { it.take(10) }) }
                        if (currentUser.lifetimeUsedTraffic > currentUser.usedTraffic) InfoRow(AppIcon.Storage, stringResource(R.string.ud_lifetime), formatBytes(currentUser.lifetimeUsedTraffic))
                        currentUser.ownerAdmin?.let { InfoRow(AppIcon.User, stringResource(R.string.ud_owner), it) }
                    }

                    // دستگاه‌ها: خلاصه + ورود به دیالوگِ کاملِ مدیریت (فقط با
                    // مجوزِ hwids.read؛ بدونِ آن پنل ۴۰۳ می‌داد).
                    if (session != null && canReadHwids && (devices.isNotEmpty() || currentUser.hwidLimit != null)) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            SectionLabel(stringResource(R.string.ud_devices))
                            Column(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md).padding(DsSpacing.Md), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                    val deviceCountLabel = when (val limit = currentUser.hwidLimit) {
                                        null -> stringResource(R.string.ud_devices_count_default, devices.size)
                                        0 -> stringResource(R.string.ud_devices_count_unlimited, devices.size)
                                        else -> stringResource(R.string.ud_devices_count, devices.size, limit)
                                    }
                                    Text(deviceCountLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                    if (onManageDevices != null) Box(Modifier.heightIn(min = 48.dp).clip(DsRadius.Full).clickable { onManageDevices() }.background(theme.accentPrimary.copy(0.10f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.26f)), DsRadius.Full).pressScale(0.95f).padding(horizontal = DsSpacing.Md), contentAlignment = Alignment.Center) { Text(stringResource(R.string.ud_devices_manage), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = readableActionLabel(theme.accentPrimary, theme.accentPrimary.copy(0.10f), theme.dialogBgColor)) }
                                }
                                if (devices.isEmpty()) Text(stringResource(R.string.ud_devices_empty), fontSize = DsFont.Caption, color = theme.mutedColor)
                                devices.take(3).forEach { d ->
                                    Row(Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        MrmText(listOfNotNull(d.deviceModel, d.deviceOs).joinToString(" · ").ifBlank { d.hwid.take(10) }, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        d.lastUsedAt?.let { Text(lastSeenText(it, false), fontSize = DsFont.Small, color = theme.mutedColor, maxLines = 1) }
                                    }
                                }
                                if (devices.size > 3) Text(stringResource(R.string.ud_devices_more, devices.size - 3), fontSize = DsFont.Small, color = theme.mutedColor)
                            }
                        }
                    }

                    // ── IPهای آنلاین (فقط با مجوزِ nodes.stats)
                    if (session != null && canNodeStats) {
                        OnlineIpsCard(
                            ips = onlineIps,
                            loading = onlineIpsLoading,
                            nodeNames = nodeNames,
                            onCheck = { loadOnlineIps() }
                        )
                    }

                    // ── تاریخچهٔ گرفتنِ اشتراک
                    subUpdates?.let { list -> SubscriptionFetchesCard(list) }

                    currentUser.nextPlan?.let { np ->
                        Column(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.accentPrimary.copy(0.06f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.15f)), DsRadius.Md).padding(DsSpacing.Md), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                RoundedAppIcon(AppIcon.Template, tint = theme.accentPrimary, size = 11.dp)
                                Text(stringResource(R.string.ud_next_plan), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                if (session != null) Box(Modifier.heightIn(min = 48.dp).clip(DsRadius.Full).clickable(enabled = !nextPlanBusy && !nextPlanUnconfirmed && canEdit) { nextPlanConfirm = true }.background(theme.primaryBrush).border(BorderStroke(1.dp, theme.primaryEdge), DsRadius.Full).pressScale(0.95f).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)) { Text(stringResource(if (nextPlanBusy) R.string.login_step_connecting else R.string.ud_next_plan_activate), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.onPrimary) }
                            }
                            if (nextPlanUnconfirmed) Text(stringResource(R.string.err_write_unconfirmed), color = GlassRed)
                            Text("${np.dataLimit?.let { formatBytes(it) } ?: unlimitedLabel} · ${(np.expireSeconds ?: 0L) / 86400L}d", fontSize = DsFont.Caption, color = theme.mutedColor)
                        }
                    }

                    if (debtorInfo != null) {
                        Row(
                            Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(DsRadius.Md).clickable { debtConfirm = true }.background(GlassRed.copy(0.06f)).border(BorderStroke(DsBorder.Hairline, GlassRed.copy(0.15f)), DsRadius.Md)
                                .pressScale(0.98f).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Mid),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            RoundedAppIcon(AppIcon.Warning, tint = GlassRed, size = 14.dp)
                            Text(stringResource(R.string.ud_debt_of, debtorInfo.amount.toString(), debtorInfo.currency), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = GlassRed, modifier = Modifier.weight(1f))
                            Text("›", fontSize = DsFont.Base, color = theme.mutedColor)
                        }
                    }

                }
            }
        }
    }

    // Keep one window and swap its contents when opening the editor.
    val editorExit = remember(user.id) { UserEditorSheetExit() }
    if (!suspended && !templatePickerOpen && !notesSheetOpen && !qrOpen) {
        val sheetState = rememberAppSheetState {
            if (editOpen) {
                editorExit.requestReturn?.invoke()
                false
            } else !editorSaving
        }
        UserSheet(state = sheetState, onDismiss = { if (!editOpen && !editorSaving) onDismiss() }) {
            // Details <-> edit slide inside the one sheet: edit enters from
            // the end side, returning reverses it (direction follows the
            // layout direction). Both states fill the detent height, so
            // the sheet height never jumps; reduce-motion collapses the
            // DsAnim durations to zero (instant swap).
            val layoutDirection = LocalLayoutDirection.current
            AnimatedContent(
                targetState = editOpen,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val endSign = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
                    val dir = if (targetState) endSign else -endSign
                    (slideInHorizontally(DsAnim.enter()) { width -> dir * width / 4 } +
                        fadeIn(DsAnim.enter()))
                        .togetherWith(
                            slideOutHorizontally(DsAnim.exit()) { width -> -dir * width / 5 } +
                                fadeOut(DsAnim.exit())
                        )
                        .using(SizeTransform(clip = false))
                },
                label = "userSheetDetailsEdit"
            ) { editing ->
                Box(Modifier.fillMaxSize()) {
                    if (editing) {
                        UserEditorDialog(initial = currentUser, onDismiss = { editOpen = false }, onSave = onSave,
                            onApplyTemplateToUser = onApplyTemplate, onRevoked = { updated -> currentUser = updated },
                            session = session, saving = editorSaving, saveError = editorError, saveBlocked = editorSaveBlocked,
                            detailsExit = editorExit, onCloseSheet = { editOpen = false; onDismiss() })
                    } else {
                        detailsContent()
                    }
                }
            }
        }
    }

    if (templatePickerOpen) {
        LaunchedEffect(Unit) {
            templatesLoading = true; templatesFailed = false
            val result = runCatching { session?.let { PanelApi.userTemplates(it) } ?: emptyList() }
            availableTemplates = result.getOrDefault(emptyList()); templatesFailed = result.isFailure; templatesLoading = false
        }
        BulkApplyTemplateDialog(templates = availableTemplates, selectedCount = 1, onDismiss = { if (!editorSaving) templatePickerOpen = false }, onApply = { id, note -> onApplyTemplate?.invoke(id, note) }, isLoading = templatesLoading, loadFailed = templatesFailed, saving = editorSaving, saveError = editorError, saveBlocked = editorSaveBlocked, draftKey = "apply-template:${user.id}")
    }
    if (notesSheetOpen) NotesSheetDialog(note = currentUser.note.orEmpty(), canEdit = canEdit, onDismiss = { notesSheetOpen = false }, onEdit = { notesSheetOpen = false; editOpen = true })
    if (qrOpen) SubscriptionQrDialog(user = currentUser, onDismiss = { qrOpen = false })
    if (usageConfirm) ConfirmActionDialog(title = stringResource(R.string.ud_reset_data_title), message = stringResource(R.string.ud_reset_data_msg), onDismiss = { usageConfirm = false }, onConfirm = { usageConfirm = false; currentUser = currentUser.copy(usedTraffic = 0L); onResetUsage() })
    if (nextPlanConfirm && session != null) ConfirmActionDialog(
        title = stringResource(R.string.ud_next_plan_activate_title), message = stringResource(R.string.ud_next_plan_activate_msg),
        onDismiss = { nextPlanConfirm = false }, onConfirm = {
            nextPlanConfirm = false
            if (!nextPlanBusy) {
                nextPlanBusy = true
                detailDraft.scope.launch {
                    val appContext = context.applicationContext
                    try {
                        PanelApi.activateNextPlan(session, currentUser)
                        nextPlanUnconfirmed = true
                        com.mrm.pgmanager.ui.feedback.AppFeedback.success(appContext.getString(R.string.action_done))
                        try {
                            currentUser = PanelApi.user(session, currentUser)
                            nextPlanUnconfirmed = false
                            onRefreshed?.invoke(currentUser)
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) {
                            com.mrm.pgmanager.ui.feedback.AppFeedback.error(appContext.getString(R.string.ux_plan_applied_refresh_failed))
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) {
                        nextPlanUnconfirmed = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(com.mrm.pgmanager.utils.ApiErrorMapper.friendly(appContext, e))
                    }
                    finally { nextPlanBusy = false }
                }
            }
        }
    )
    if (debtConfirm && debtorInfo != null) ConfirmActionDialog(title = stringResource(R.string.ud_debt_clear_title), message = if (session?.let { debtorInfo.canAutoEnable(it.baseUrl, currentUser.id, currentUser.username) } == true) stringResource(R.string.ud_debt_clear_msg_reenable, currentUser.username) else stringResource(R.string.ud_debt_clear_msg, currentUser.username), confirmLabel = stringResource(R.string.ud_debt_clear_action), onDismiss = { debtConfirm = false }, onConfirm = { debtConfirm = false; onClearDebt?.invoke() })
    if (expiryConfirm) ResetExpiryDurationDialog(onDismiss = { expiryConfirm = false }, onConfirm = { days -> expiryConfirm = false; onResetExpiry(days) })
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NotesSheetDialog(note: String, canEdit: Boolean, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val copiedMsg = stringResource(R.string.ud_note_copied)
    val sheetState = rememberAppSheetState()
    AppModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor, tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } }
    ) {
        Column(Modifier.fillMaxWidth().sheetBottomClearance().padding(bottom = DsSpacing.Md)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                Box(Modifier.size(32.dp).clip(DsRadius.Md).background(theme.accentPrimary.copy(0.12f)), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Note, tint = theme.accentPrimary, size = 16.dp) }
                Text(stringResource(R.string.ud_note_sheet_title), fontSize = DsFont.Base, fontWeight = FontWeight.ExtraBold, color = theme.inkColor, modifier = Modifier.weight(1f))
                Box(Modifier.size(48.dp).clip(DsRadius.Full).clickable(onClick = onDismiss).background(theme.searchBgColor).pressScale(0.9f), contentAlignment = Alignment.Center) { Text("×", fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.mutedColor) }
            }
            Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = DsSpacing.Xl).padding(top = DsSpacing.Screen, bottom = DsSpacing.Screen + SheetRubberOvershootMaxDp), verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                androidx.compose.foundation.text.selection.SelectionContainer { Text(note.trim(), fontSize = DsFont.Base, color = theme.inkColor, lineHeight = 20.sp) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Lg), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGSecondaryButton(
                    text = stringResource(R.string.ud_note_copy),
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cb.setPrimaryClip(android.content.ClipData.newPlainText("note", note))
                        com.mrm.pgmanager.ui.feedback.AppFeedback.success(copiedMsg)
                    },
                    modifier = Modifier.weight(1f),
                    icon = AppIcon.Copy
                )
                PGPrimaryButton(
                    text = stringResource(R.string.ud_note_edit), enabled = canEdit,
                    onClick = { onDismiss(); onEdit() },
                    modifier = Modifier.weight(1f),
                    icon = AppIcon.Edit
                )
            }
        }
    }
}

/** چند ردیفِ آخرِ «گرفتنِ اشتراک» نشان داده می‌شود؛ بقیه با یک خطِ «+N» جمع می‌شود. */
internal const val SUB_FETCH_ROWS = 4

/**
 * کارتِ «IPهای آنلاین» — از تنهٔ [UserDetailsDialog] جدا شد تا مستقل رندر و تست شود.
 *
 * سه تغذیهٔ چگالی نسبت به نسخهٔ قبلی:
 *  ۱) خطِ خلاصه عددِ خامِ اتصال‌ها را می‌نوشت (پنل شمارشِ تجمعی می‌دهد؛ گزارشِ کاربر
 *     «1791007477 connections» بود) → حالا فشرده: «1.79B».
 *  ۲) دکمهٔ «بررسی» از کفِ ۴۰dp به ۳۲dp آمد.
 *  ۳) ردیفِ هر IP به‌جای پخش‌کردنِ فاصله با `weight` روی خودِ آی‌پی، آی‌پی + نامِ نود +
 *     تعداد را کنارِ هم می‌چیند و فقط نامِ نود کشسان است.
 */
@Composable
internal fun OnlineIpsCard(
    ips: List<OnlineIp>?,
    loading: Boolean,
    nodeNames: Map<Int, String>,
    onCheck: () -> Unit,
    initiallyExpanded: Boolean = false
) {
    val theme = LocalThemeState.current
    // درخواستِ کاربر: این بخش‌ها کارتِ کشویی باشند — پیش‌فرض بسته، با خلاصهٔ یک‌خطی
    // روی ردیفِ هدر که در هر دو حالت دیده می‌شود تا همیشه بدانی چه خبر است.
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val summary = when {
        ips == null -> stringResource(R.string.ud_online_ips_unknown)
        ips.isEmpty() -> stringResource(R.string.ud_online_ips_empty)
        else -> stringResource(
            R.string.ud_ips_summary, ips.size,
            formatCompactCount(ips.sumOf { it.connections.toLong() })
        )
    }
    DetailsSectionCard(
        icon = AppIcon.Wifi,
        title = stringResource(R.string.ud_online_ips),
        summary = summary,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        testTag = "ips_header"
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            val totalConn = ips?.sumOf { it.connections.toLong() } ?: 0L
            Text(
                when {
                    ips == null -> stringResource(R.string.ud_online_ips_unknown)
                    ips.isEmpty() -> stringResource(R.string.ud_online_ips_empty)
                    ips.size == 1 -> stringResource(R.string.ud_online_ips_count_one, ips.size, formatCompactCount(totalConn))
                    else -> stringResource(R.string.ud_online_ips_count, ips.size, formatCompactCount(totalConn))
                },
                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.heightIn(min = 48.dp).clip(DsRadius.Full).clickable(enabled = !loading) { onCheck() }
                    .background(theme.accentPrimary.copy(0.10f)).pressScale(0.95f)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(if (loading) R.string.ud_checking else R.string.ud_check),
                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.accentTextColor
                )
            }
        }
        ips?.take(6)?.forEach { entry ->
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                MrmText(entry.ip, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                MrmText(
                    nodeNames[entry.nodeId] ?: stringResource(R.string.st_node_unknown, entry.nodeId),
                    fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // عددِ خامِ پنل می‌تواند میلیاردی باشد («1791007477 conn.») و نامِ نود را
                // له کند؛ همان خطِ خلاصه، فشرده می‌شود.
                Text(stringResource(R.string.ud_connections, formatCompactCount(entry.connections.toLong())), fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1)
            }
        }
        if (ips != null && ips.size > 6) Text(stringResource(R.string.ud_more_items, ips.size - 6), fontSize = DsFont.Caption, color = theme.mutedColor)
    }
}

/**
 * کارتِ کشوییِ بخش‌های جزئیات: هدرِ یکدست (کاشیِ آیکون + عنوان + خلاصه + شورونِ واقعی)
 * و بدنه‌ای که **داخلِ همان کارت**، زیرِ یک جداکنندهٔ مویی، باز می‌شود.
 *
 * قبلاً هدر ردیفی شناور با گلیفِ متنیِ `▴/▾` بود و بدنه کارتِ جداگانه‌ای زیرش —
 * با زبانِ کارتیِ بقیهٔ اپ هم‌خوانی نداشت (گزارشِ کاربر). خلاصه در هر دو حالت روی
 * هدر می‌ماند تا در حالتِ بسته هم بدانی چه خبر است. کلِ هدر لمس‌پذیر است؛ شرحِ
 * دسترس‌پذیری = «عنوان، باز/بستنِ بخش» و اکشنِ لمس را خودِ clickable می‌سازد
 * (نمی‌خواهیم با onClickِ دستی، سمنتیکِ دکمه را خنثی کنیم).
 */
@Composable
private fun DetailsSectionCard(
    icon: AppIcon,
    title: String,
    summary: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    val expandLabel = stringResource(R.string.cd_expand)
    val collapseLabel = stringResource(R.string.cd_collapse)
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .pressScale(0.98f)
                .semantics(mergeDescendants = true) {
                    contentDescription = "$title, " + if (expanded) collapseLabel else expandLabel
                }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            Box(
                Modifier.size(30.dp).clip(DsRadius.Sm).background(theme.accentPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(icon, tint = theme.accentPrimary, size = 15.dp)
            }
            Text(title, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
            if (summary != null) {
                Text(
                    summary, fontSize = DsFont.Caption, color = theme.mutedColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            RoundedAppIcon(if (expanded) AppIcon.ChevronUp else AppIcon.ChevronDown, tint = theme.mutedColor, size = 16.dp)
        }
        AnimatedVisibility(visible = expanded, enter = DsTransition.expandEnter, exit = DsTransition.expandExit) {
            Column {
                // جداکنندهٔ مویی باکس است، نه HorizontalDivider — همان ضخامتِ DsBorder.Hairline.
                Box(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Md).height(0.7.dp).background(theme.borderColor))
                Column(
                    Modifier.padding(DsSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) { content() }
            }
        }
    }
}

/**
 * کارتِ «تاریخچهٔ گرفتنِ اشتراک».
 *
 * قبلاً هر ردیف **دو خط** بود (نامِ کلاینت بالا، آی‌پی زیرش) → هر ردیف ~۳۸dp و پنج ردیف
 * شیت را پر می‌کرد. حالا یک خط است: «کلاینت · آی‌پی … زمان» با حاشیهٔ عمودیِ ۵dp
 * (≈۲۴dp هر ردیف) و از [SUB_FETCH_ROWS] ردیف بیشتر نشان داده نمی‌شود.
 */
@Composable
internal fun SubscriptionFetchesCard(list: SubUpdateList, initiallyExpanded: Boolean = false) {
    val theme = LocalThemeState.current
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val latest = list.updates.firstOrNull()?.createdAt
    val summary = if (list.count == 0) {
        stringResource(R.string.ud_sub_updates_empty)
    } else {
        stringResource(
            R.string.ud_fetches_summary, list.count,
            latest?.let { lastSeenShort(it, false).ifBlank { JalaliCalendar.isoToShamsi(it) } } ?: "—"
        )
    }
    DetailsSectionCard(
        icon = AppIcon.Download,
        title = stringResource(R.string.ud_sub_updates),
        summary = summary,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        testTag = "fetches_header"
    ) {
        Text(
            if (list.count == 0) stringResource(R.string.ud_sub_updates_empty)
            else stringResource(R.string.ud_sub_updates_count, list.count),
            fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor
        )
        list.updates.take(SUB_FETCH_ROWS).forEach { u ->
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm)
                    .testTag("sub_fetch_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                MrmText(
                    u.client.ifBlank { "—" }, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true,
                    modifier = Modifier.weight(1f, fill = false)
                )
                u.ip?.let { ip ->
                    MrmText(
                        ip, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, isTechnical = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.weight(1f))
                MrmText(
                    lastSeenShort(u.createdAt, false).ifBlank { JalaliCalendar.isoToShamsi(u.createdAt) },
                    fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, isTechnical = true
                )
            }
        }
        if (list.updates.size > SUB_FETCH_ROWS) {
            Text(stringResource(R.string.ud_more_items, list.updates.size - SUB_FETCH_ROWS), fontSize = DsFont.Caption, color = theme.mutedColor)
        }
    }
}
