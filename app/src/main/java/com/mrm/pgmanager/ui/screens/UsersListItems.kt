package com.mrm.pgmanager.ui.screens

import android.content.Context
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import androidx.compose.animation.animateColorAsState
import kotlin.math.roundToInt
import androidx.compose.animation.core.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.Dialog
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserFilter
import com.mrm.pgmanager.data.model.ViewMode
import com.mrm.pgmanager.data.model.UserEditorValues
import com.mrm.pgmanager.data.model.UserSort
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.model.UserPeriodRecord
import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.dialogs.*
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.GlassShape
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.ThemeState
import com.mrm.pgmanager.utils.DateLogic
import com.mrm.pgmanager.utils.JalaliCalendar
import com.mrm.pgmanager.utils.lastSeenText
import com.mrm.pgmanager.utils.lastSeenShort
import com.mrm.pgmanager.utils.formatBytes
import com.mrm.pgmanager.utils.remainingWithTotalText
import com.mrm.pgmanager.utils.remainingWithTotalTextShort
import com.mrm.pgmanager.utils.NotificationHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.temporal.ChronoUnit

import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsElevation
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsTileRadius

/* ──────────────────────────────────────────────────────────────────────────
 *  کارت‌ها و ردیف‌های فهرستِ کاربران
 *
 *  سه نمای فهرست (شبکه‌ای / فشرده / ریز) و نشان‌های کوچکی که داخلشان تکرار
 *  می‌شوند. قبلاً همه‌شان با خودِ صفحه در یک فایلِ ۱۵۰۰ خطی بودند و پیدا کردنِ
 *  اینکه یک بَج کجا رندر می‌شود، اسکرول می‌خواست.
 *
 *  دیده‌شدن از فایلِ صفحه: `internal` (نه `private`) چون هم‌پکیج‌اند ولی
 *  هم‌فایل نیستند.
 * ────────────────────────────────────────────────────────────────────────── */


@Composable
internal fun daysLeftText(expire: String?): String = com.mrm.pgmanager.utils.daysLeftText(expire)

/** نشانگر کوچک بدهکار (سکه قرمز) کنار نام کاربری */
@Composable
internal fun DebtorBadge(compact: Boolean = false) {
    val theme = LocalThemeState.current
    val size = if (compact) 16.dp else 18.dp
    Box(
        Modifier.size(size).clip(DsRadius.Full)
            .background(GlassRed.copy(0.14f))
            .border(BorderStroke(0.8.dp, GlassRed.copy(0.32f)), DsRadius.Full),
        contentAlignment = Alignment.Center
    ) {
        RoundedAppIcon(AppIcon.Money, tint = metaIconOn(GlassRed, GlassRed.copy(0.14f).compositeOver(theme.cardSurfaceColor)), size = if (compact) 10.dp else 11.dp)
    }
}

/**
 * تعداد دستگاه‌های ثبت‌شده (HWID) — از **PasarGuard v5.5** در پاسخِ لیست کاربران
 * به‌صورتِ `hwid_count` می‌آید، پس این عدد **بدونِ هیچ درخواستِ اضافه‌ای** روی کارت
 * دیده می‌شود. `null` یعنی پنل عدد نداده (نقشِ بدونِ `hwids.read` یا پنلِ قدیمی) و
 * چیزی نشان داده نمی‌شود؛ صفر یک مقدارِ واقعی است و نمایش داده می‌شود.
 *
 * @param iconOnly برای ردیفِ micro که جای افقی‌اش تنگ است: فقط آیکون + عدد
 *   (توضیحِ کامل در `contentDescription` می‌ماند تا TalkBack همان را بخواند).
 */
internal fun metaTextOn(color: Color, surface: Color): Color = Color(
    com.mrm.pgmanager.ui.designsystem.WcagContrast.forTextOn(color.toArgb(), surface.toArgb())
)

/** Icon variant: non-text AA (>= 3:1) on the icon's own tinted chip. */
internal fun metaIconOn(color: Color, surface: Color): Color = Color(
    com.mrm.pgmanager.ui.designsystem.WcagContrast.forBorderOn(color.toArgb(), surface.toArgb())
)

@Composable
internal fun DeviceBadge(count: Int, compact: Boolean = false, iconOnly: Boolean = false, cardSurface: Color = LocalThemeState.current.cardSurfaceColor) {
    val theme = LocalThemeState.current
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    val countText = com.mrm.pgmanager.utils.localizedCount(count, isFa)
    // صفر = «دستگاهی ثبت نشده»؛ رنگِ خنثی تا با «چند دستگاه فعال» قاطی نشود.
    val tint = if (count > 0) DsSemantic.Info else theme.mutedColor
    val fill = tint.copy(alpha = 0.10f)
    val textTint = metaTextOn(tint, fill.compositeOver(cardSurface))
    // جهتِ داخلِ کادر قفلِ LTR است: عددِ دستگاه مثلِ بقیهٔ متن‌های فنی (مصرف، GB)
    // خوانده می‌شود، وگرنه آیکون در فارسی می‌رود یک طرفِ عدد و در انگلیسی طرفِ دیگر —
    // همان «یا عقبه یا جلو» که کاربر روی ردیف‌ها دید. *محلِ خودِ کادر* را ردیفِ والد
    // تعیین می‌کند (پایین ببین: UserMetaLine).
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier
                .heightIn(min = if (compact) 18.dp else 24.dp)
                .clip(DsRadius.Sm)
                .background(fill)
                .border(BorderStroke(DsBorder.Hairline, tint.copy(alpha = 0.22f)), DsRadius.Sm)
                .padding(horizontal = if (iconOnly) DsSpacing.Xs else DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
        ) {
            RoundedAppIcon(
                AppIcon.Device,
                contentDescription = if (iconOnly) pluralStringResource(R.plurals.us_devices_fmt, count, countText) else null,
                tint = tint,
                size = if (compact) 10.dp else 11.dp
            )
            MrmText(
                text = if (iconOnly) countText else pluralStringResource(R.plurals.us_devices_fmt, count, countText),
                fontSize = DsFont.Caption,
                fontWeight = FontWeight.Medium,
                color = textTint,
                maxLines = 1
            )
        }
    }
}
/**
 * خطِ دومِ ردیف‌های کاربر: [چیپِ تعدادِ دستگاه] بعد [آنلاین / آخرین دیدار].
 *
 * چرا این ترتیب (و نه «زمان، بعد دستگاه»): اولِ خط در هر دو زبان یک لبۀ **ثابت** است
 * (در فارسی راست، در انگلیسی چپ)، پس چیپِ دستگاه در هیچ ردیفی جابه‌جا نمی‌شود و
 * ردیف‌ها ستون‌وار زیرِ هم می‌نشینند. اگر چیپ آخر می‌آمد، پهنای متنِ اول باید ثابت
 * می‌شد — و «آخرین دیدار» زبان‌به‌زبان فرق دارد (en «5m» ~۱۶dp، fa «۵ دقیقه» ~۵۲dp)،
 * پس همان جابه‌جایی برمی‌گشت یا یک فاصلۀ مرده لازم می‌شد.
 *
 * `hwidCount == null` یعنی پنل عدد نداده (نقشِ بدونِ `hwids.read`)؛ آن‌وقت خط فقط
 * «آخرین دیدار» است و هیچ لبۀ لنگی خالی نمی‌ماند.
 */
@Composable
internal fun UserMetaLine(
    user: PanelUser,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 11.sp,
    iconSize: androidx.compose.ui.unit.Dp = 12.dp,
    badgeCompact: Boolean = false,
    badgeIconOnly: Boolean = false,
    groupName: String? = null,
    cardSurface: Color = LocalThemeState.current.cardSurfaceColor
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
    ) {
        user.hwidCount?.let { DeviceBadge(it, compact = badgeCompact, iconOnly = badgeIconOnly, cardSurface = cardSurface) }
        OnlineOrLastSeen(user, fontSize = fontSize, iconSize = iconSize)
        if (groupName != null) {
            Text(groupName, fontSize = fontSize, color = metaTextOn(DsSemantic.Violet, cardSurface), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** متنِ وضعیت برای کارت: اول وضعیت (غیرفعال/منقضی/محدود)، بعد روزِ مانده. */
@Composable
internal fun cardStatusText(
    user: PanelUser,
    renewalDate: String? = null,
    periodRecord: UserPeriodRecord? = null,
    templates: List<UserTemplateItem> = emptyList()
): String = when (user.status) {
    "disabled" -> stringResource(R.string.disabled)
    "expired" -> stringResource(R.string.expired)
    "limited" -> stringResource(R.string.limited)
    "on_hold" -> user.onHoldDays?.let { stringResource(R.string.dl_on_hold_days, it) } ?: stringResource(R.string.on_hold_users)
    else -> remainingWithTotalText(user, renewalDate, periodRecord, templates)
}

/** رنگِ یکدستِ باندِ مصرف — همان رنگ‌های کارتِ جزئیات، در هر سه نما. */
internal fun UsageBand.color(): Color = when (this) {
    UsageBand.GREEN, UsageBand.UNLIMITED -> DsSemantic.Success
    UsageBand.ORANGE -> Color(0xFFF59E0B)
    UsageBand.DEEP_ORANGE -> Color(0xFFEA580C)
    UsageBand.RED -> Color(0xFFDC2626)
    UsageBand.ON_HOLD -> DsSemantic.Violet
    UsageBand.DISABLED -> DsSemantic.Disabled
}

/**
 * رنگِ باند روی سطحِ کارت با گاردِ غیرمتنی ۳:۱ — نارنجیِ خام روی کارتِ
 * روشن نمی‌گیرد و تیره‌تر می‌شود؛ روی تیره همان رنگِ زنده می‌ماند.
 */
internal fun UsageBand.colorOn(surface: Color): Color = metaIconOn(color(), surface)

/** پیشرفتِ مصرفِ کاربر با وضعیتش: منقضی/محدود قرمز، در انتظار بنفش. */
internal fun PanelUser.usageProgress(): UserTrafficProgress = userTrafficProgress(
    usedTraffic, dataLimit,
    exhausted = status == "expired" || status == "limited",
    onHold = status == "on_hold" || onHoldDays != null,
    disabled = status == "disabled"
)

/**
 * Colour the fill starts from on first appearance: the green first band,
 * so an orange/red bar visibly passes through the bands as it fills.
 * Only for a plain active user — expired/limited/on-hold/disabled keep
 * their state colour from the first frame.
 */
private fun usageIntroFill(user: PanelUser, progress: UserTrafficProgress, surface: Color): Color? =
    if (user.status == "active" && progress.band in setOf(UsageBand.ORANGE, UsageBand.DEEP_ORANGE, UsageBand.RED)) {
        UsageBand.GREEN.colorOn(surface)
    } else null

/**
 * Percent label counting with the bar's shared animated fraction. Leaf
 * composable: only this text recomposes per frame, never the row.
 */
@Composable
private fun AnimatedUsagePercent(
    animated: AnimatedUsageFraction,
    unlimited: Boolean,
    color: Color,
    introColor: Color?,
    technical: Boolean
) {
    var colorStarted by remember {
        mutableStateOf(introColor == null || !animated.animateIntro)
    }
    LaunchedEffect(Unit) { colorStarted = true }
    val animatedColor by animateColorAsState(
        targetValue = if (colorStarted) color else introColor ?: color,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.counter(),
        label = "usagePercentColor"
    )
    val text = if (unlimited) "∞" else "${(animated.value * 100f).roundToInt()}%"
    if (technical) {
        MrmText(
            text = text,
            fontSize = DsFont.Caption,
            fontWeight = FontWeight.Bold,
            color = animatedColor,
            isTechnical = true
        )
    } else {
        Text(text, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = animatedColor)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LuxuryGridCard(
    user: PanelUser,
    selected: Boolean = false,
    onSelectToggle: () -> Unit = {},
    selectionEnabled: Boolean = true,
    /** False while a bulk action runs: open/more/share/long-press are gated, selection is not. */
    rowActionsEnabled: Boolean = true,
    onClick: () -> Unit,
    onShareSubscription: (PanelUser) -> Unit = {},
    onLongClick: (PanelUser) -> Unit = {},
    onMore: (PanelUser) -> Unit = {},
    debtorInfo: DebtorInfo? = null,
    renewalDate: String? = null,
    periodRecord: UserPeriodRecord? = null,
    templates: List<UserTemplateItem> = emptyList()
) {
    // PasarGuard-faithful: compact, no glass, thin progress, subtle status. Matches reference list screenshot.
    val theme = LocalThemeState.current
    val progress = user.usageProgress()
    val shape = DsRadius.Lg
    val cardFill = dsAnimateColor(if (selected) theme.accentPrimary.copy(alpha = 0.12f) else theme.cardSurfaceColor, "userSelectionBackground")
    val cardSurface = cardFill.compositeOver(theme.backgroundColor)
    val progressColor = progress.band.colorOn(cardSurface)
    val animatedProgress = rememberAnimatedUsageFraction(progress.fraction, "user:${user.id}:${user.username}")
    val introFill = usageIntroFill(user, progress, cardSurface)

    // نمای گرید: کارت شیشه‌ای با سایهٔ نرم و مرز ظریف design system جدید.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(BorderStroke(DsBorder.Hairline, dsAnimateColor(if (selected) theme.accentPrimary.copy(alpha = 0.24f) else theme.borderColor, "userSelectionBorder")), shape)
            .combinedClickable(enabled = rowActionsEnabled, role = Role.Button, onClick = onClick, onLongClick = { onLongClick(user) })
    ) {
        Column(Modifier.padding(DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
                CheckboxIcon(selected = selected, onToggle = onSelectToggle, enabled = selectionEnabled, itemName = user.username)
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                        MrmText(
                            text = user.username,
                            fontSize = DsFont.BodyLg,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            isTechnical = true,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (debtorInfo != null) DebtorBadge(compact = true)
                    }
                }
                if (user.note?.isNotBlank() == true) Box(Modifier.size(16.dp).clip(RoundedCornerShape(5.dp)).background(DsSemantic.Info.copy(0.16f)), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Note, tint = metaIconOn(DsSemantic.Info, DsSemantic.Info.copy(0.16f).compositeOver(cardSurface)), size = 11.dp) }
                UserStatusBadge(user)
            }
            MrmText(
                text = if (user.dataLimit == 0L) "${formatBytes(user.usedTraffic)} / " + stringResource(R.string.unlimited) else "${formatBytes(user.usedTraffic)} / ${formatBytes(user.dataLimit)}", 
                fontSize = DsFont.Caption, 
                fontWeight = FontWeight.Bold, 
                maxLines = 1, 
                overflow = TextOverflow.Ellipsis,
                isTechnical = true
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Text(cardStatusText(user, renewalDate, periodRecord, templates), fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.weight(1f), maxLines = 1)
                AnimatedUsagePercent(
                    animated = animatedProgress,
                    unlimited = user.dataLimit == 0L,
                    color = metaTextOn(progressColor, cardSurface),
                    introColor = introFill?.let { metaTextOn(it, cardSurface) },
                    technical = true
                )
            }
            // نوارِ نازکِ مصرف — ۴dp، انیمیت‌شونده (PGProgressBar در فازِ draw می‌کشد).
            PGProgressBar(progress = progress.fraction, animatedProgress = animatedProgress, modifier = Modifier.fillMaxWidth(), fill = progressColor, track = if (theme.isDark) Color.White.copy(0.12f) else DsNeutral.BackgroundAlt, introKey = "user:${user.id}:${user.username}", introFill = introFill)
            // فوترِ گرید دو ردیف است: اکشن‌ها + آخرین بازدید، و زیرشان چیپِ گروه
            // با ellipsis. قبلاً همه در یک ردیفِ اسکرول‌خورِ باریک بودند و چیپِ
            // گروه وسطِ کلمه در لبهٔ کارت بریده می‌شد.
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                // 8dp gap: each 40dp action's touch target expands to 48 (+4 a side);
// the old 6dp gap made the expansions overlap and steal edge taps.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
                    IconGridAction(AppIcon.More, enabled = rowActionsEnabled, contentDesc = stringResource(R.string.us_more_actions)) { onMore(user) }
                    IconGridAction(AppIcon.Share, enabled = rowActionsEnabled, contentDesc = stringResource(R.string.us_share_subscription, user.username)) { onShareSubscription(user) }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.heightIn(min = 24.dp).clip(DsRadius.Sm).background(dsAnimateColor(if (user.isOnline) GlassGreen.copy(0.12f) else theme.mutedColor.copy(0.10f), "onlineBadgeBackground")).border(BorderStroke(DsBorder.Hairline, dsAnimateColor(if (user.isOnline) GlassGreen.copy(0.18f) else theme.mutedColor.copy(0.12f), "onlineBadgeBorder")), DsRadius.Sm).padding(horizontal = DsSpacing.Md), contentAlignment = Alignment.Center) {
                        OnlineOrLastSeen(user, fontSize = DsFont.Caption, iconSize = 12.dp)
                    }
                }
                if (user.groupNames.isNotEmpty() || user.hwidCount != null) {
                    val groupFill = DsSemantic.Violet.copy(0.10f)
                    val groupText = metaTextOn(DsSemantic.Violet, groupFill.compositeOver(cardSurface))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                        if (user.groupNames.isNotEmpty()) {
                            Box(Modifier.weight(1f, fill = false).heightIn(min = 18.dp).clip(DsRadius.Sm).background(groupFill).padding(horizontal = DsSpacing.Sm), contentAlignment = Alignment.Center) {
                                Text(user.groupNames.first(), fontSize = DsFont.Caption, color = groupText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (user.groupNames.size > 1) {
                            Box(Modifier.heightIn(min = 18.dp).clip(DsRadius.Sm).background(groupFill).padding(horizontal = DsSpacing.Sm), contentAlignment = Alignment.Center) {
                                Text("+${user.groupNames.size - 1}", fontSize = DsFont.Caption, color = groupText, maxLines = 1)
                            }
                        }
                        // تعداد دستگاه از hwid_count پاسخِ لیست (PasarGuard v5.5).
                        user.hwidCount?.let { DeviceBadge(it, compact = true, cardSurface = cardSurface) }
                    }
                }
            }
        }
    }
}

/**
 * اگر کاربر آنلاین باشد فقط آیکونِ آنلاین نشان داده می‌شود (بدون کلمهٔ «آنلاین»)؛
 * در غیر این صورت زمانِ آخرین بازدید نمایش داده می‌شود.
 */
@Composable
internal fun OnlineOrLastSeen(
    user: PanelUser,
    fontSize: androidx.compose.ui.unit.TextUnit = 11.sp,
    iconSize: androidx.compose.ui.unit.Dp = 12.dp
) {
    val theme = LocalThemeState.current
    if (user.isOnline) {
        RoundedAppIcon(
            AppIcon.Wifi,
            contentDescription = stringResource(R.string.online),
            tint = metaIconOn(GlassGreen, theme.cardSurfaceColor),
            size = iconSize
        )
    } else {
        val seen = lastSeenShort(user.onlineAt, false)
        MrmText(
            text = if (seen.isBlank()) "—" else seen,
            fontSize = fontSize,
            color = theme.mutedColor,
            maxLines = 1
        )
    }
}

/**
 * وضعیت کاربر به‌صورت آیکونِ گرد — به‌جای بجِ متنی که فضای زیادی می‌گرفت.
 * هر وضعیت شکلِ آیکونِ متفاوتی دارد (نه فقط رنگ) تا برای کاربرانِ کوررنگ هم قابل تشخیص باشد.
 * توضیحِ متنی در `contentDescription` می‌ماند تا TalkBack بخواند و با نگه‌داشتنِ انگشت هم دیده شود.
 */
@Composable
internal fun UserStatusBadge(user: PanelUser, modifier: Modifier = Modifier, compact: Boolean = false) {
    val theme = LocalThemeState.current
    val (icon, color) = when (user.status) {
        "active" -> AppIcon.StatusActive to GlassGreen
        "disabled" -> AppIcon.StatusDisabled to DsSemantic.Disabled
        "expired" -> AppIcon.StatusExpired to GlassRed
        "limited" -> AppIcon.StatusLimited to GlassAmber
        "on_hold" -> AppIcon.StatusOnHold to DsSemantic.Violet
        else -> AppIcon.StatusActive to theme.mutedColor
    }
    val label = when (user.status) {
        "active" -> stringResource(R.string.active)
        "disabled" -> stringResource(R.string.disabled)
        "expired" -> stringResource(R.string.expired)
        "limited" -> stringResource(R.string.limited)
        "on_hold" -> stringResource(R.string.on_hold_users)
        else -> cardStatusText(user)
    }
    // آیکونِ کلید (ToggleOn/Off) پهن است، پس کادر بیضی‌شکل است نه دایره تا آیکون بریده نشود
    val h = if (compact) 18.dp else 22.dp
    val w = if (compact) 24.dp else 28.dp
    val shape = DsRadius.Full
    Box(
        modifier
            .width(w)
            .height(h)
            .clip(shape)
            .background(color.copy(alpha = 0.13f))
            .border(BorderStroke(DsBorder.Hairline, color.copy(alpha = 0.28f)), shape),
        contentAlignment = Alignment.Center
    ) {
        RoundedAppIcon(icon, contentDescription = label, tint = metaIconOn(color, color.copy(alpha = 0.13f).compositeOver(theme.cardSurfaceColor)), size = if (compact) 13.dp else 15.dp)
    }
}

internal fun copySubscription(context: Context, user: PanelUser) {
    if (user.subUrl.isBlank()) {
        com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.ud_sub_empty))
        return
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Sub", user.subUrl))
    com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.us_sub_copied))
}

@Composable
internal fun IconCardAction(icon: AppIcon, modifier: Modifier = Modifier, contentDesc: String, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        modifier.clip(DsRadius.Sm)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // ۱۳dp — هم‌اندازهٔ [IconRowAction] تا هر سه نما یک زبانِ آیکونی داشته باشند.
        Box(Modifier.size(24.dp).background(theme.searchBgColor.copy(alpha = 0.55f), DsRadius.Sm), contentAlignment = Alignment.Center) {
            RoundedAppIcon(icon, contentDescription = contentDesc, tint = if (enabled) theme.inkColor else theme.inkColor.copy(alpha = 0.4f), size = 13.dp)
        }
    }
}

@Composable
internal fun IconRowAction(icon: AppIcon, modifier: Modifier = Modifier, contentDesc: String, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        modifier.clip(DsRadius.Sm)
            .background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // ۱۳dp هم‌خانوادهٔ آیکون‌های کارت‌های آماری است و در کادرِ ۲۶dp تناسب دارد.
        RoundedAppIcon(icon, contentDescription = contentDesc, tint = if (enabled) theme.inkColor else theme.inkColor.copy(alpha = 0.4f), size = 13.dp)
    }
}

@Composable
internal fun IconGridAction(icon: AppIcon, contentDesc: String, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    // Keep the existing hit geometry while shrinking only the painted surface.
    Box(
        Modifier.size(40.dp).clip(DsRadius.Sm).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(28.dp).background(theme.searchBgColor.copy(alpha = 0.55f), DsRadius.Sm),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(icon, contentDescription = contentDesc, tint = if (enabled) theme.inkColor else theme.inkColor.copy(alpha = 0.4f), size = 16.dp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LuxuryCompactRow(
    user: PanelUser,
    selected: Boolean = false,
    onSelectToggle: () -> Unit = {},
    selectionEnabled: Boolean = true,
    /** False while a bulk action runs: open/more/share/long-press are gated, selection is not. */
    rowActionsEnabled: Boolean = true,
    onClick: () -> Unit,
    onShareSubscription: (PanelUser) -> Unit = {},
    onLongClick: (PanelUser) -> Unit = {},
    onMore: (PanelUser) -> Unit = {},
    debtorInfo: DebtorInfo? = null,
    renewalDate: String? = null,
    periodRecord: UserPeriodRecord? = null,
    templates: List<UserTemplateItem> = emptyList()
) {
    val theme = LocalThemeState.current
    val progress = user.usageProgress()
    val traffic = if (user.dataLimit == 0L) "${formatBytes(user.usedTraffic)} / " + stringResource(R.string.unlimited) else "${formatBytes(user.usedTraffic)} / ${formatBytes(user.dataLimit)}"
    val shape = DsRadius.Lg
    val cardFill = dsAnimateColor(if (selected) theme.accentPrimary.copy(alpha = 0.12f) else theme.cardSurfaceColor, "userSelectionBackground")
    val cardSurface = cardFill.compositeOver(theme.backgroundColor)
    val progressColor = progress.band.colorOn(cardSurface)
    val animatedProgress = rememberAnimatedUsageFraction(progress.fraction, "user:${user.id}:${user.username}")
    val introFill = usageIntroFill(user, progress, cardSurface)

    Box(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(BorderStroke(DsBorder.Hairline, dsAnimateColor(if (selected) theme.accentPrimary.copy(alpha = 0.24f) else theme.borderColor, "userSelectionBorder")), shape)
            .combinedClickable(enabled = rowActionsEnabled, role = Role.Button, onClick = onClick, onLongClick = { onLongClick(user) })
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                CheckboxIcon(selected = selected, onToggle = onSelectToggle, enabled = selectionEnabled, itemName = user.username)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                    MrmText(
                        user.username,
                        fontSize = DsFont.BodyLg,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        isTechnical = true
                    )
                    UserMetaLine(user, fontSize = DsFont.Caption, iconSize = 13.dp, badgeCompact = true, groupName = user.groupNames.firstOrNull(), cardSurface = cardSurface)
                }
                UserStatusBadge(user)
                if (debtorInfo != null) DebtorBadge()
                // فاصلهٔ ۲۰dp عمدی است: ناحیهٔ لمسِ هر دو دکمه تا ۴۸dp گسترش می‌یابد
                // (±۹dp)؛ با فاصلهٔ کمتر، گسترش‌ها هم‌پوشانی می‌کردند و لمسِ لبهٔ
                // دکمهٔ اشتراک‌گذاری به «بیشتر» می‌رسید (قراردادِ UsersShareActionTest).
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    IconCardAction(AppIcon.More, Modifier.size(COMPACT_ACTION_SIZE), enabled = rowActionsEnabled, contentDesc = stringResource(R.string.us_more_actions)) { onMore(user) }
                    IconCardAction(AppIcon.Share, Modifier.size(COMPACT_ACTION_SIZE), enabled = rowActionsEnabled, contentDesc = stringResource(R.string.us_share_subscription, user.username)) { onShareSubscription(user) }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                    Text(stringResource(R.string.traffic_usage_label), fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.mutedColor)
                    MrmText(traffic, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                    Text(stringResource(R.string.remaining_credit), fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.mutedColor)
                    MrmText(remainingWithTotalText(user, renewalDate, periodRecord, templates), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, isTechnical = false)
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGProgressBar(progress = progress.fraction, animatedProgress = animatedProgress, modifier = Modifier.weight(1f), fill = progressColor, track = if (theme.isDark) Color.White.copy(0.12f) else DsNeutral.BackgroundAlt, introKey = "user:${user.id}:${user.username}", introFill = introFill)
                AnimatedUsagePercent(
                    animated = animatedProgress,
                    unlimited = user.dataLimit == 0L,
                    color = metaTextOn(progressColor, cardSurface),
                    introColor = introFill?.let { metaTextOn(it, cardSurface) },
                    technical = false
                )
            }
        }
    }
}

/**
 * Keep a fixed usage column so traffic and remaining time stay legible; the name uses spare width.
 * One 26 dp share surface replaces the two former actions without increasing row height.
 * Compose expands its pointer target toward 48 dp, including within the clickable row.
 */
internal val MICRO_USAGE_WIDTH = 116.dp
internal val MICRO_ACTION_SIZE = 26.dp
internal val COMPACT_ACTION_SIZE = 30.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LuxuryMicroRow(
    user: PanelUser,
    selected: Boolean = false,
    onSelectToggle: () -> Unit = {},
    selectionEnabled: Boolean = true,
    /** False while a bulk action runs: open/more/share/long-press are gated, selection is not. */
    rowActionsEnabled: Boolean = true,
    onClick: () -> Unit,
    onShareSubscription: (PanelUser) -> Unit = {},
    onLongClick: (PanelUser) -> Unit = {},
    onMore: (PanelUser) -> Unit = {},
    debtorInfo: DebtorInfo? = null,
    renewalDate: String? = null,
    periodRecord: UserPeriodRecord? = null,
    templates: List<UserTemplateItem> = emptyList()
) {
    val theme = LocalThemeState.current
    val progress = user.usageProgress()
    val traffic = "${formatBytes(user.usedTraffic)}/${if (user.dataLimit == 0L) "∞" else formatBytes(user.dataLimit)}"
    val shape = DsRadius.Lg
    val cardFill = dsAnimateColor(if (selected) theme.accentPrimary.copy(alpha = 0.12f) else theme.cardSurfaceColor, "userSelectionBackground")
    val cardSurface = cardFill.compositeOver(theme.backgroundColor)
    val progressColor = progress.band.colorOn(cardSurface)
    val animatedProgress = rememberAnimatedUsageFraction(progress.fraction, "user:${user.id}:${user.username}")
    val introFill = usageIntroFill(user, progress, cardSurface)

    Box(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(BorderStroke(DsBorder.Hairline, dsAnimateColor(if (selected) theme.accentPrimary.copy(alpha = 0.24f) else theme.borderColor, "userSelectionBorder")), shape)
            .combinedClickable(enabled = rowActionsEnabled, role = Role.Button, onClick = onClick, onLongClick = { onLongClick(user) })
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Card)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            CheckboxIcon(selected = selected, onToggle = onSelectToggle, enabled = selectionEnabled, itemName = user.username)
            // عرضِ نام انعطاف‌پذیر است (قبلاً ۹۶dp ثابت = فضای خالیِ بی‌دلیل)؛ ستونِ مصرف عرضِ ثابتِ MICRO_USAGE_WIDTH دارد.
            Column(Modifier.weight(1f).testTag("micro_name"), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                MrmText(user.username, fontSize = DsFont.Body, fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                // در ردیفِ متراکم فقط آیکون+عدد؛ متنِ «دستگاه» جا ندارد و نام را می‌بُرد.
                UserMetaLine(user, fontSize = DsFont.Caption, iconSize = 11.dp, badgeCompact = true, badgeIconOnly = true, cardSurface = cardSurface)
            }
            UserStatusBadge(user, compact = true)
            if (debtorInfo != null) DebtorBadge(compact = true)
            Column(Modifier.width(MICRO_USAGE_WIDTH), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                // «روزِ مانده» اول و با سقفِ عرض اندازه‌گیری می‌شود؛ متنِ مصرف باقیِ جا را می‌گیرد و در
                // تنگنا با «…» کوتاه می‌شود — دیگر دو متن روی هم نمی‌افتند («7 GB/30 GB19»).
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    MrmText(traffic, modifier = Modifier.weight(1f, fill = false).testTag("micro_traffic"), fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                    val remainingShort = remainingWithTotalTextShort(user, renewalDate, periodRecord, templates)
                    val remainingFull = remainingWithTotalText(user, renewalDate, periodRecord, templates)
                    MrmText(remainingShort, modifier = Modifier.padding(start = DsSpacing.Xs).widthIn(max = 64.dp).semantics { contentDescription = remainingFull }.testTag("micro_remaining"), fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = false)
                }
                PGProgressBar(progress = progress.fraction, animatedProgress = animatedProgress, modifier = Modifier.fillMaxWidth().testTag("micro_bar"), fill = progressColor, track = if (theme.isDark) Color.White.copy(0.12f) else DsNeutral.BackgroundAlt, introKey = "user:${user.id}:${user.username}", introFill = introFill)
            }
            // ردیفِ میکرو دکمهٔ «بیشتر» ندارد: قراردادِ چگالی‌اش (عرضِ نام و نوارِ
            // مصرف) با یک اکشنِ دوم می‌شکند؛ لمسِ طولانی همان منو را باز می‌کند.
            IconRowAction(AppIcon.Share, Modifier.size(MICRO_ACTION_SIZE), enabled = rowActionsEnabled, contentDesc = stringResource(R.string.us_share_subscription, user.username)) { onShareSubscription(user) }
        }
    }
}
