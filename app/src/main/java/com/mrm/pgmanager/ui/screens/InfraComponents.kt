package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.mrm.pgmanager.ui.designsystem.DsFont
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGStartAlign
import com.mrm.pgmanager.ui.components.PGBadge
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * اجزای مشترکِ سه بخشِ «زیرساختِ پنل» (هاست/کور/قالبِ کلاینت).
 *
 * چرا یک فایلِ جدا: هر سه بخش سربرگ و نوارِ پیامِ یکسان دارند و اگر هر کدام
 * نسخهٔ خودش را می‌داشت، بعد از اولین تغییرِ سبک، سه ظاهرِ کمی متفاوت می‌شد.
 * این‌ها `internal` هستند و بیرون از این پکیج استفاده نمی‌شوند.
 */

/** A single scroll viewport for tabs, section controls and lazy rows. */
@Composable
internal fun InfraScrollableContent(
    listTag: String,
    header: @Composable () -> Unit,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag(listTag),
            contentPadding = PaddingValues(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = DsSpacing.Xs, bottom = DsSpacing.Xl
            ),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            item(key = "infra_header") {
                Box(Modifier.fillMaxWidth().padding(bottom = DsSpacing.Xs)) { header() }
            }
            content()
        }
        overlay()
    }
}

/**
 * سرِبخشِ «زیرساختِ پنل»: عنوان + توضیح + شمارش + تازه‌سازی + ساخت.
 *
 * ناحیهٔ لمسیِ دکمه‌ها ۴۸dp است (کمینهٔ استانداردِ خودِ اپ) و برای صفحه‌خوان
 * `contentDescription` می‌گیرند — آیکونِ تنها بدونِ برچسب برای کاربرِ صفحه‌خوان
 * بی‌معناست.
 *
 * توضیح عمداً در خطِ *دوم* و با سراسرِ عرض است: قبلاً داخلِ همان Columnی بود که
 * کنارِ بجِ شمارش و دو دکمهٔ ۴۰dp جا می‌شد، پس به ~۲/۳ عرض می‌رسید و کلمهٔ آخرِ
 * جمله تنهایی به خطِ بعد می‌افتاد («…behind subscription / links»).
 */
@Composable
internal fun InfraSectionHeader(
    title: String,
    subtitle: String,
    count: Int?,
    onRefresh: () -> Unit,
    onAdd: (() -> Unit)?,
    addLabel: String
) {
    val theme = LocalThemeState.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            // weight با fill=false: عنوان تا جا دارد طبیعی اندازه می‌گیرد و اگر جا
            // نبود سه‌نقطه می‌خورد — وگرنه (به‌جای Spacerِ قبلی) عنوانِ بلند دکمه‌های
            // تازه‌سازی/افزودن را از ردیف بیرون می‌انداخت.
            Text(
                title, fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = PGStartAlign(),
                modifier = Modifier.weight(1f, fill = false)
            )
            if (count != null && count > 0) PGBadge("$count")
            InfraIconButton(
                icon = AppIcon.Refresh,
                description = stringResource(R.string.refresh),
                tint = theme.mutedColor,
                onClick = onRefresh
            )
            if (onAdd != null) InfraIconButton(
                icon = AppIcon.Add,
                description = addLabel,
                tint = theme.accentPrimary,
                onClick = onAdd
            )
        }
        Text(
            subtitle, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 2,
            textAlign = PGStartAlign()
        )
    }
}

/** A labeled icon action with an explicit minimum touch target. */
@Composable
internal fun InfraIconButton(
    icon: AppIcon,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    val iconTint = if (enabled) tint else theme.mutedColor.copy(0.5f)
    // همهٔ دکمه‌های آیکونیِ زیرساخت یک اندازه‌اند (بازبینیِ کاربر، ۲۰۲۶-۱۱-۳۰):
    // کاشیِ بصریِ ۳۶dp داخلِ ناحیهٔ لمسِ ۴۸dp — قبلاً فقط رفرش/بیشتر این‌طور
    // بودند و افزودن/بستن جعبهٔ پُرِ ۴۸dp می‌شدند و کنار هم ناهم‌اندازه دیده می‌شدند.
    val interaction = remember { MutableInteractionSource() }
    val visualTag = when (icon) {
        AppIcon.Refresh -> "infra_refresh_visual"
        AppIcon.More -> "infra_more_visual"
        else -> null
    }
    val iconTag = when (icon) {
        AppIcon.Refresh -> "infra_refresh_icon"
        AppIcon.More -> "infra_more_icon"
        else -> null
    }
    Box(
        Modifier.size(48.dp)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null) { onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(36.dp).then(if (visualTag != null) Modifier.testTag(visualTag) else Modifier)
                .clip(DsRadius.Sm).background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
                .indication(interaction, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(
                icon, tint = iconTint, size = 16.dp,
                modifier = if (iconTag != null) Modifier.testTag(iconTag) else Modifier
            )
        }
    }
}

/** یک اکشنِ نوارِ گروهیِ شناور. */
internal data class InfraBulkAction(
    val label: String,
    val danger: Boolean = false,
    val onClick: () -> Unit
)

/**
 * نوارِ عملیاتِ گروهیِ شناور (بازبینیِ کاربر، ۲۰۲۶-۱۱-۳۰) — مثلِ صفحهٔ کاربران:
 * کپسولی بالای صفحه روی محتوا می‌نشیند، نه اینکه داخلِ چیدمانِ هدر جا باز کند و
 * روی دکمه‌ها و جست‌وجو بیفتد. شمارش + اکشن‌های چیپیِ اسکرولی + بستن.
 */
@Composable
internal fun InfraBulkPopup(
    count: Int,
    actions: List<InfraBulkAction>,
    busy: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeState.current
    Row(
        modifier
            .shadow(8.dp, DsRadius.Full)
            .clip(DsRadius.Full)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full)
            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Text(
            stringResource(R.string.node_selected_fmt, count),
            fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor,
            maxLines = 1
        )
        Box(Modifier.width(1.dp).height(16.dp).background(theme.borderColor))
        Row(
            Modifier.weight(1f, fill = false)
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                com.mrm.pgmanager.ui.components.PGFilterChip(
                    label = action.label,
                    selected = false,
                    danger = action.danger
                ) { if (!busy) action.onClick() }
            }
        }
        InfraIconButton(
            icon = AppIcon.Close,
            description = stringResource(R.string.cd_close),
            tint = theme.inkColor,
            onClick = onClose
        )
    }
}

/** برچسبِ کوچکِ بالای فیلدهای فرم (هم‌سبکِ بقیهٔ دیالوگ‌های اپ). */
@Composable
internal fun InfraFieldLabel(text: String) {
    Text(
        text, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium,
        color = LocalThemeState.current.mutedColor
    )
}

/**
 * نوارِ پیامِ درون‌خطی (موفقیت/خطا) برای بخش‌هایی که Scaffold و pull-to-refresh
 * ندارند. `onClose` فقط برای خطا معنا دارد تا کاربر بتواند ببنددش.
 */
@Composable
internal fun InfraBanner(text: String, success: Boolean, onClose: (() -> Unit)? = null) {
    val theme = LocalThemeState.current
    // برچسب باید بیرون از `semantics {}` خوانده شود؛ آن لامبدا @Composable نیست.
    val closeLabel = stringResource(R.string.cd_close)
    val color = if (success) DsSemantic.Success else DsSemantic.Danger
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(color.copy(0.12f))
            .border(BorderStroke(DsBorder.Hairline, color.copy(0.26f)), DsRadius.Md)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(
            if (success) AppIcon.CheckCircle else AppIcon.Warning,
            tint = color, size = 14.dp
        )
        Text(
            text, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold,
            color = if (success) theme.successTextColor else color,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (onClose != null) Box(
            Modifier.size(28.dp).clip(DsRadius.Xs).clickable { onClose() }
                .semantics { contentDescription = closeLabel },
            contentAlignment = Alignment.Center
        ) { Text("×", fontSize = DsFont.BodyLg, color = color) }
    }
}

// ─────────────────────────────────────────────────────────────
//  جدولِ فشردهٔ ردیف‌ها — سرتیتر و بدنه از یک منبعِ وزن می‌گیرند
// ─────────────────────────────────────────────────────────────

/**
 * یک ستونِ جدولِ «زیرساخت».
 *
 * سرتیتر و هر ردیف **همین لیست** را می‌گیرند، پس لبهٔ چپِ هر خانه از تعریفِ
 * ستون می‌آید — نه از جهتِ خودِ متن. کارت‌هایِ قبلی دقیقاً همین را نداشتند:
 * نامِ فارسیِ یک هاست به راستِ ستون می‌چسبید و نامِ لاتینِ هاستِ بعدی به چپ،
 * و ردیف‌ها «چینش» نداشتند.
 */
internal data class InfraColumn(val labelRes: Int, val weight: Float)

/** یک آیتمِ منوی ⋮ . `danger` فقط رنگِ متن را عوض می‌کند، نه رفتار را. */
internal class InfraRowAction(val labelRes: Int, val danger: Boolean = false, val run: () -> Unit)

/**
 * دو خانهٔ ثابتِ دو سرِ ردیف: جایِ نقطهٔ وضعیت و جایِ دکمهٔ منو.
 * سرتیتر هم همین دو را رزرو می‌کند، وگرنه ستون‌ها از هم باز می‌شوند.
 */
private val InfraDotSlot = 12.dp
private val InfraActionSlot = 48.dp

/** Column headings share the same widths and scroll with the infrastructure controls. */
@Composable
internal fun InfraTableHeader(columns: List<InfraColumn>) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth()
            .padding(start = DsSpacing.Card, end = DsSpacing.Card, bottom = DsSpacing.Xxs),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(Modifier.size(InfraDotSlot))
        columns.forEach { c ->
            Text(
                stringResource(c.labelRes),
                fontSize = DsFont.Small,
                fontWeight = FontWeight.SemiBold,
                color = theme.mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = PGStartAlign(),
                modifier = Modifier.weight(c.weight)
            )
        }
        Box(Modifier.size(InfraActionSlot))
    }
}

/**
 * یک سطرِ تک‌خطی از جدول: [نام با نقطهٔ وضعیت] [ستون‌ها…] [⋮].
 *
 * چرا این شکلی: ردیفِ قبلی سه برچسبِ رنگی را در ستونی به عرضِ ~۱۸۰dp می‌ریخت
 * (۱۷۶dp از ۳۶۰dp را آیکونِ تزئینی و دو دکمهٔ ۴۰dpی می‌گرفت) و کارت ~۱۳۰dp
 * می‌شد؛ پنل همان اطلاعات را در یک سطرِ ~۲۸dpی می‌دهد. این‌جا هم همان اطلاعات
 * هست، فقط در ستون: اولویت و ینباند و نوع به‌جای چیپ، و عملگرها داخلِ منو.
 *
 * جایِ عملگرها **ثابت** است (`InfraActionSlot`)؛ پس `busy` بودن هم دیگر عرضِ
 * متن را عوض نمی‌کند (قبلاً اسپینر جای دو دکمه می‌نشست و ستون ~۶۲dp می‌پرید).
 */
/**
 * اسکلتِ بارگذاریِ لیست‌های زیرساخت (مرحلهٔ ۴ پولیش) — جای اسپینرِ تنها وسطِ
 * صفحه: ردیف‌های کارت‌مانند با همان هندسهٔ InfraTableRow و سوسوی هم‌ریتم با
 * اسکلتِ صفحهٔ کاربران؛ با «کاهشِ حرکت» ساکن می‌ماند.
 */
@Composable
internal fun InfraSkeletonRows(count: Int = 5) {
    val theme = LocalThemeState.current
    val infinite = androidx.compose.animation.core.rememberInfiniteTransition(label = "infraSkeleton")
    val shimmerAlpha = if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        infinite.animateFloat(
            initialValue = 0.35f, targetValue = 0.65f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(com.mrm.pgmanager.ui.designsystem.DsDuration.Shimmer),
                androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "alpha"
        )
    }
    val barColor = theme.searchBgColor
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        repeat(count) {
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                    .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                Box(
                    Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) }
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                    Box(
                        Modifier.fillMaxWidth(0.45f).height(12.dp).clip(DsRadius.Xs)
                            .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) }
                    )
                    Box(
                        Modifier.fillMaxWidth(0.7f).height(10.dp).clip(DsRadius.Xs)
                            .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) }
                    )
                }
                Box(
                    Modifier.size(24.dp).clip(DsRadius.Sm)
                        .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) }
                )
            }
        }
    }
}

@Composable
internal fun InfraTableRow(
    columns: List<InfraColumn>,
    name: String,
    cells: List<String>,
    dot: Color? = null,
    muted: Boolean = false,
    busy: Boolean = false,
    actions: List<InfraRowAction> = emptyList(),
    onEdit: (() -> Unit)? = null,
    // محتوای غنیِ زیرِ ردیف (مثلاً نسخه/مصرفِ نود) — داخلِ همان کارت می‌نشیند.
    footer: (@Composable () -> Unit)? = null,
    // انتخابِ گروهی، هم‌الگوی فهرستِ کاربران: مربعِ تیک همیشه کنارِ ردیف است و
    // فقط خودش انتخاب را عوض می‌کند؛ کلیکِ ردیف همچنان ویرایش را باز می‌کند.
    selected: Boolean? = null,
    onToggleSelect: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    // دستگیرهٔ درگ برای جابه‌جاییِ ردیف در فهرست (جایگزینِ دیالوگِ ترتیب).
    dragHandle: (@Composable () -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val slotWidth = if (onToggleSelect != null) 30.dp else InfraDotSlot
    Column(
        modifier.fillMaxWidth().clip(DsRadius.Lg)
            .background(if (selected == true) theme.accentPrimary.copy(alpha = 0.12f) else theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(if (onEdit != null) Modifier.clickable { onEdit() } else Modifier)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Xxs)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            if (dragHandle != null) {
                Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { dragHandle() }
            }
            Box(Modifier.width(slotWidth), contentAlignment = Alignment.Center) {
                if (onToggleSelect != null) {
                    com.mrm.pgmanager.ui.dialogs.CheckboxIcon(
                        selected = selected == true,
                        onToggle = onToggleSelect
                    )
                } else if (dot != null) {
                    Box(Modifier.size(7.dp).clip(DsRadius.Full).background(dot))
                }
            }
            Text(
                name,
                fontSize = DsFont.BodyLg,
                fontWeight = FontWeight.SemiBold,
                color = if (muted) theme.mutedColor else theme.inkColor,
                // نام‌های بلندِ پنل (قالب‌ها و تگ‌های اینباند) در یک خط جا نمی‌شدند و
                // همه با «…» بریده می‌شدند؛ دو خط، ردیف را فقط برای همان‌ها بلند می‌کند.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = PGStartAlign(),
                modifier = Modifier.weight(columns.first().weight)
            )
            // ستونِ کم‌مقدار «—» می‌گیرد، نه خطا: تعدادِ cells کارِ فراخوان است.
            columns.drop(1).forEachIndexed { i, c ->
                Text(
                    cells.getOrElse(i) { "—" },
                    fontSize = DsFont.Caption,
                    color = theme.mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = PGStartAlign(),
                    modifier = Modifier.weight(c.weight)
                )
            }
            InfraRowActions(busy = busy, actions = actions)
        }
        if (footer != null) {
            Box(Modifier.fillMaxWidth().padding(start = slotWidth + (if (dragHandle != null) 28.dp + DsSpacing.Sm else 0.dp) + DsSpacing.Sm, bottom = DsSpacing.Xs)) {
                footer()
            }
        }
    }
}

/** Preserve the same menu and busy slot in both table and narrow-screen rows. */
@Composable
internal fun InfraRowActions(busy: Boolean, actions: List<InfraRowAction>) {
    val theme = LocalThemeState.current
    val menuOpen = remember { mutableStateOf(false) }
    Box(Modifier.size(InfraActionSlot), contentAlignment = Alignment.Center) {
        if (busy) {
            MrmBusyIndicator(color = theme.accentPrimary, size = 16.dp, strokeWidth = 2.dp)
        } else if (actions.isNotEmpty()) {
            Box {
                InfraIconButton(
                    icon = AppIcon.More,
                    description = stringResource(R.string.act_more),
                    tint = theme.inkColor,
                    onClick = { menuOpen.value = true }
                )
                AppDropdownMenu(expanded = menuOpen.value, onDismissRequest = { menuOpen.value = false }) {
                    actions.forEach { action ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(action.labelRes),
                                    fontSize = DsFont.Body,
                                    color = if (action.danger) DsSemantic.Danger else theme.inkColor
                                )
                            },
                            onClick = { menuOpen.value = false; action.run() },
                            modifier = Modifier.heightIn(min = 40.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * جابه‌جاییِ ردیف‌ها با درگ از دستگیره — جایگزینِ دیالوگ‌های «ترتیب نمایش»
 * (دستورِ کاربر، ۲۰۲۶-۱۱-۳۰). دستگیره فقط ژستِ خودش را مصرف می‌کند، پس
 * اسکرولِ فهرست سالم می‌ماند؛ ردیفِ در حالِ درگ زیرِ انگشت حرکت می‌کند و
 * جابه‌جایی زنده روی همان فهرست اعمال می‌شود؛ رها که شد onDrop ذخیره می‌کند.
 * کلیدِ آیتم در طولِ درگ ثابت است تا ژست با عوض‌شدنِ ایندکس قطع نشود.
 */
internal class DragReorderController {
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    var dragDelta by mutableFloatStateOf(0f)
        private set
    private val heights = mutableMapOf<Any, Int>()
    private var moved = false

    private var indexOfKey: (Any) -> Int = { -1 }
    private var keyAt: (Int) -> Any = { }
    private var count: () -> Int = { 0 }
    private var onMove: (Int, Int) -> Unit = { _, _ -> }
    private var onDrop: () -> Unit = {}

    /** هر بار با لامبداهای تازه صدا زده می‌شود تا فهرستِ جاری خوانده شود. */
    fun bind(
        indexOfKey: (Any) -> Int,
        keyAt: (Int) -> Any,
        count: () -> Int,
        onMove: (Int, Int) -> Unit,
        onDrop: () -> Unit
    ) {
        this.indexOfKey = indexOfKey
        this.keyAt = keyAt
        this.count = count
        this.onMove = onMove
        this.onDrop = onDrop
    }

    fun itemModifier(key: Any): Modifier = Modifier
        .onSizeChanged { heights[key] = it.height }
        .then(
            if (draggingKey == key) Modifier.zIndex(2f)
                .offset { IntOffset(0, dragDelta.roundToInt()) }
            else Modifier
        )

    fun handleModifier(key: Any): Modifier = Modifier.pointerInput(key) {
        // فقط عمودی: جابه‌جاییِ ردیف ذاتاً عمودی است و کشیدنِ افقی باید به
        // پیجرِ تب‌ها برسد، نه اینکه دستگیره آن را ببلعد.
        detectVerticalDragGestures(
            onDragStart = {
                draggingKey = key
                dragDelta = 0f
                moved = false
            },
            onDragEnd = {
                draggingKey = null
                dragDelta = 0f
                if (moved) onDrop()
            },
            onDragCancel = {
                draggingKey = null
                dragDelta = 0f
            },
            onVerticalDrag = { change, dragAmount ->
                change.consume()
                val k = draggingKey ?: return@detectVerticalDragGestures
                var i = indexOfKey(k)
                if (i < 0) return@detectVerticalDragGestures
                dragDelta += dragAmount
                while (i < count() - 1) {
                    val belowHeight = heights[keyAt(i + 1)] ?: break
                    if (dragDelta <= belowHeight / 2f) break
                    onMove(i, i + 1)
                    dragDelta -= belowHeight
                    i++
                    moved = true
                }
                while (i > 0) {
                    val aboveHeight = heights[keyAt(i - 1)] ?: break
                    if (dragDelta >= -aboveHeight / 2f) break
                    onMove(i, i - 1)
                    dragDelta += aboveHeight
                    i--
                    moved = true
                }
            }
        )
    }
}

@Composable
internal fun rememberDragReorder(): DragReorderController = remember { DragReorderController() }

/** دستگیرهٔ درگِ ردیف: ناحیهٔ لمسِ ۲۸×۴۸ با آیکنِ منو. */
@Composable
internal fun ReorderGripHandle(modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    Box(modifier.size(width = 28.dp, height = 40.dp), contentAlignment = Alignment.Center) {
        RoundedAppIcon(
            icon = AppIcon.Menu,
            contentDescription = stringResource(R.string.cd_drag_reorder),
            tint = theme.mutedColor,
            size = 18.dp
        )
    }
}
