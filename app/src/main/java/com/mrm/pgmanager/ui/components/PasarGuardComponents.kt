package com.mrm.pgmanager.ui.components
import androidx.compose.ui.unit.sp

import androidx.compose.ui.res.stringResource

import com.mrm.pgmanager.R

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.rememberSlidingPill
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.designsystem.pgFieldSurface
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.spinWhile
import com.mrm.pgmanager.ui.theme.LocalThemeState
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics

// ─────────────────────────────────────────────────────────────
// ─────────────────────────────────────────────────────────────
//  PGStatCard — compact stat card (CPU, RAM, etc.)
// ─────────────────────────────────────────────────────────────
@Composable
fun PGStatCard(
    label: String,
    value: String,
    icon: AppIcon,
    modifier: Modifier = Modifier,
    valueSub: String? = null,
    accent: Color = Color.Unspecified,
    trailing: @Composable (() -> Unit)? = null
) {
    val t = LocalThemeState.current
    val resolvedAccent = if (accent == Color.Unspecified) t.accentPrimary else accent
    val shape = DsRadius.Lg
    val isGold = resolvedAccent == DsAccent.Gold || resolvedAccent == t.accentPrimary
    val iconBg = if (isGold) { if (t.isDark) t.accentPrimary.copy(0.15f) else t.accentPrimary.copy(0.10f) } else resolvedAccent.copy(0.10f)
    val iconBorder = if (isGold) { if (t.isDark) t.accentPrimary.copy(0.25f) else t.accentPrimary.copy(0.22f) } else resolvedAccent.copy(0.18f)
    // Icon on its own tinted tile: raw accent fails non-text AA on the
    // light tile (gold 1.44, turquoise 2.54), so guard to >= 3:1.
    val iconTint = Color(
        WcagContrast.forBorderOn(
            resolvedAccent.toArgb(),
            iconBg.compositeOver(t.cardSurfaceColor).toArgb()
        )
    )
    Column(
        modifier
            .heightIn(min = 92.dp)
            .clip(shape)
            .background(t.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, t.borderColor), shape)
            .padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(28.dp).clip(DsRadius.Sm)
                    .background(iconBg)
                    .border(BorderStroke(DsBorder.Hairline, iconBorder), DsRadius.Sm),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(icon, tint = iconTint, size = 15.dp)
            }
            Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.Medium, color = t.mutedColor, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (trailing != null) trailing()
        }
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
            TechnicalContainer {
                Text(value, fontSize = DsFont.BaseLg, fontWeight = FontWeight.Bold, color = t.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (valueSub != null) {
                Text(valueSub, fontSize = DsFont.Caption, color = t.tertiaryColor, maxLines = 1)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  PGScreenHeader — سربرگِ مشترکِ صفحه‌های اصلی
//
//  چرا مشترک شد: پنج صفحه هرکدام سربرگِ خودشان را داشتند و با هر تغییر، یکی
//  عقب می‌ماند. صفحهٔ کاربران کاملاً از بقیه جدا افتاده بود — بدون کارت و
//  حاشیه، دکمه‌های ۳۲dp به‌جای ۳۴dp، اسپینرِ پرشی به‌جای آیکونِ چرخان، و عنوانِ
//  «Users» که اصلاً ترجمه نمی‌شد. حالا یک تعریف داریم و پنج مصرف.
// ─────────────────────────────────────────────────────────────
@Composable
fun PGScreenHeader(
    title: String,
    subtitle: String,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    settingsLabel: String,
    refreshLabel: String,
    badge: @Composable (() -> Unit)? = null,
    showRefresh: Boolean = true,
    refreshEnabled: Boolean = true,
    compact: Boolean = false,
    // چرخ‌دنده هم مثل بقیهٔ ناوبری قفل می‌شود (پیش‌نویسِ کثیفِ پنل): غیرفعال و کم‌رنگ.
    settingsEnabled: Boolean = true,
    // Optional back chevron merged into the header row itself (Manage
    // Panel sections) instead of a separate back row under it.
    onBack: (() -> Unit)? = null,
    backEnabled: Boolean = true,
    backLabel: String? = null
) {
    val t = LocalThemeState.current
    Row(
        modifier.fillMaxWidth()
            .then(if (compact) Modifier else Modifier.clip(DsRadius.Lg).background(t.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, t.borderColor), DsRadius.Lg))
            .padding(horizontal = if (compact) 0.dp else DsSpacing.Card,
                vertical = if (compact) 0.dp else DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        if (onBack != null) PGBackButton(
            onClick = onBack, enabled = backEnabled, label = backLabel
        )
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Text(
                    title, fontSize = DsFont.BaseLg, fontWeight = FontWeight.Bold, color = t.inkColor,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() }
                )
                if (badge != null) badge()
            }
            if (subtitle.isNotBlank()) Text(
                subtitle, fontSize = DsFont.Body, color = t.mutedColor,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        Row {
            if (showRefresh) PGHeaderAction(AppIcon.Refresh, refreshLabel, onRefresh, spinning = refreshing, compact = true, enabled = refreshEnabled && !refreshing)
            PGHeaderAction(AppIcon.Settings, settingsLabel, onOpenSettings, compact = true, enabled = settingsEnabled)
        }
    }
}

/** A shared detail-page header with a directional back action and optional trailing actions. */
@Composable
fun PGPageHeader(
    title: String,
    subtitle: String,
    // null یعنی صفحه داخلِ شلِ Manage Panel است و شورونِ برگشت ندارد؛
    // عنوان/توضیح/اکشن‌ها می‌مانند.
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalThemeState.current
    Row(
        modifier.fillMaxWidth()
            .then(if (compact) Modifier else Modifier.clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg))
            .padding(horizontal = if (compact) 0.dp else DsSpacing.Card,
                vertical = if (compact) 0.dp else DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        // دکمهٔ برگشت همیشه با همان چهرهٔ فشردهٔ بقیهٔ دکمه‌های هدر (کاشیِ ۳۶dp در
        // هدفِ لمسیِ ۴۸dp) — نسخهٔ تمام‌اندازه کنارِ کاشی‌های ورودی‌ها «بزرگ و
        // ناهماهنگ» دیده می‌شد (بازخوردِ کاربر).
        if (onBack != null) PGHeaderAction(AppIcon.Prev, stringResource(R.string.cd_back), onBack, compact = true)
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = DsFont.BaseLg, fontWeight = FontWeight.Bold, color = theme.inkColor,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = DsFont.Body, color = theme.mutedColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

/** Tabs wrap, expose their selected state and can scroll independently or with their parent. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PGTabBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    scrollWithParent: Boolean = false,
    singleRow: Boolean = false,
    // آیکونِ اختیاریِ هر تب (شلِ Manage Panel همان آیکونِ کارت‌های ورودی را
    // نشان می‌دهد)؛ null یعنی فقط برچسب، مثلِ همهٔ مصرف‌کننده‌های قبلی.
    icons: List<AppIcon>? = null,
    // Tabs with unsaved changes: the visual dot alone is invisible to
    // TalkBack, so these get an explicit spoken suffix.
    dirtyIndices: Set<Int> = emptySet(),
    // Fractional pager position (currentPage + offsetFraction) when
    // the tabs drive a pager: the pill then tracks the swipe/animated
    // scroll 1:1 instead of detaching until the page settles. Null
    // for tap-only bars, where the pill animates between indices.
    pagerFraction: (() -> Float)? = null
) {
    val theme = LocalThemeState.current
    val unsavedLabel = stringResource(R.string.tab_unsaved_changes)
    // 12sp SemiBold is not WCAG "large text", so the selected label needs
    // the 4.5:1 readable-content logic, not onPrimary's 3:1 button rule.
    val selectedContent = remember(theme.primaryFill) {
        Color(WcagContrast.contentOnAccent(
            theme.primaryFill.toArgb(), DsAccent.OnAccentInk.toArgb()))
    }
    // One sliding pill behind the tabs (measured geometry, RTL-safe);
    // items no longer paint their own selected surface.
    val (pill, pillFraction) = rememberSlidingPill(selectedIndex, labels.size, pagerFraction)
    val pillModifier = pill.containerModifier(
        theme.primaryFill, theme.primaryEdge, 12.dp - DsSpacing.Xs, pillFraction
    )
    fun dirtyDescription(index: Int, label: String): String? =
        if (index in dirtyIndices) {
            label.removeSuffix(" \u2022") + ", " + unsavedLabel
        } else null
    val pageActive = LocalPageActive.current
    // تک‌ردیفه: تب‌ها در یک ردیفِ افقیِ اسکرول‌خور می‌مانند و به ردیفِ دوم
    // نمی‌شکنند (زیرساخت ۶ تب دارد و شکستنِ ۵+۱ هم زشت بود هم جای عمودی می‌گرفت).
    if (singleRow) {
        val rowScroll = rememberScrollState()
        val tabLayoutDirection = LocalLayoutDirection.current
        val tabDensity = androidx.compose.ui.platform.LocalDensity.current.density
        val tabTrackColor = theme.searchBgColor
        Row(
            modifier.fillMaxWidth()
                .clip(DsRadius.Lg)
                // Edge fade where more tabs hide off-screen: a label cut
                // mid-word at the container edge read as a layout defect,
                // not as scrollability. Draw-phase scroll reads only.
                .drawWithContent {
                    drawContent()
                    val fadeWidth = 28.dp.toPx()
                    val forwardAtRight = tabLayoutDirection == LayoutDirection.Ltr
                    fun fade(atRight: Boolean) {
                        val startX = if (atRight) size.width - fadeWidth else 0f
                        val endX = if (atRight) size.width else fadeWidth
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(tabTrackColor.copy(alpha = 0f), tabTrackColor),
                                startX = if (atRight) startX else endX,
                                endX = if (atRight) endX else startX
                            ),
                            topLeft = Offset(startX, 0f),
                            size = Size(fadeWidth, size.height)
                        )
                    }
                    if (rowScroll.canScrollForward) fade(atRight = forwardAtRight)
                    if (rowScroll.canScrollBackward) fade(atRight = !forwardAtRight)
                }
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                .then(pillModifier)
                .horizontalScroll(rowScroll)
                .padding(horizontal = DsSpacing.Xs)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val bringIntoView = remember { BringIntoViewRequester() }
                var itemWidthPx by remember { mutableIntStateOf(0) }
                var itemHeightPx by remember { mutableIntStateOf(0) }
                // Precomposed pager neighbours must not ask ancestor pagers
                // to reveal them. Only the visible page may reveal its tabs.
                // Reveal WITH margin: bare bringIntoView() parks the tab
                // flush against the container edge, pill touching the
                // border and the neighbour cut mid-word.
                LaunchedEffect(selected, labels, pageActive, itemWidthPx) {
                    if (selected && pageActive && itemWidthPx > 0) {
                        val marginPx = 28f * tabDensity
                        bringIntoView.bringIntoView(
                            Rect(
                                left = -marginPx,
                                top = 0f,
                                right = itemWidthPx + marginPx,
                                bottom = itemHeightPx.toFloat()
                            )
                        )
                    }
                }
                Box(
                    Modifier.bringIntoViewRequester(bringIntoView)
                        .onSizeChanged { itemWidthPx = it.width; itemHeightPx = it.height }
                        .heightIn(min = DsComponent.MinTouchTarget).widthIn(min = DsComponent.MinTouchTarget)
                        .selectable(selected = selected, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = { onSelect(index) })
                        .then(dirtyDescription(index, label)?.let { desc ->
                            Modifier.semantics { contentDescription = desc }
                        } ?: Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.padding(vertical = DsSpacing.Xs).heightIn(min = if (compact) 36.dp else 40.dp)
                            // هم‌مرکز با کانتینر: شعاعِ کانتینر Lg (۱۲) منهای پدینگِ Xs (۴) = ۸
                            .then(pill.itemModifier(index))
                            .clip(DsRadius.concentric(12.dp, DsSpacing.Xs))
                            .indication(interaction, LocalIndication.current).testTag("pg_tab_visual_$index")
                            .padding(horizontal = if (compact) DsSpacing.Md else DsSpacing.Lg,
                                vertical = if (compact) DsSpacing.Sm else DsSpacing.Md),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            val contentColor = dsAnimateColor(
                                if (selected) selectedContent else theme.tertiaryColor, "pgTabContent"
                            )
                            icons?.getOrNull(index)?.let { icon ->
                                RoundedAppIcon(icon, tint = contentColor, size = 16.dp)
                            }
                            Text(
                                label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                                color = contentColor,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        return
    }
    val scrollState = rememberScrollState()
    PGWrapRow(
        // An outer list should move the tabs as one item, including at large font scales.
        modifier = modifier.fillMaxWidth()
            .then(if (scrollWithParent) Modifier else Modifier.heightIn(max = 176.dp))
            // Clip the drawing, not pointer hit testing: every corner of a 48 dp tab remains tappable.
            .drawWithCache {
                val outline = DsRadius.Lg.createOutline(size, layoutDirection, this)
                val path = Path().apply { addOutline(outline) }
                onDrawWithContent { clipPath(path) { this@onDrawWithContent.drawContent() } }
            }
            .background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(pillModifier)
            .then(if (scrollWithParent) Modifier else Modifier.verticalScroll(scrollState))
            .padding(horizontal = DsSpacing.Xs)
            .selectableGroup(),
        horizontalGap = DsSpacing.Xs,
        verticalGap = DsSpacing.Xs
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bringIntoView = remember { BringIntoViewRequester() }
            // Do not relocate an enclosing list whenever its lazy header re-enters composition.
            LaunchedEffect(selected, scrollWithParent, pageActive) {
                if (selected && pageActive && !scrollWithParent) bringIntoView.bringIntoView()
            }
            val labelContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    val contentColor = dsAnimateColor(
                        if (selected) selectedContent else theme.tertiaryColor, "pgTabContent"
                    )
                    icons?.getOrNull(index)?.let { icon ->
                        RoundedAppIcon(icon, tint = contentColor, size = 16.dp)
                    }
                    Text(
                        label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (compact) {
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier.bringIntoViewRequester(bringIntoView)
                        .heightIn(min = DsComponent.MinTouchTarget).widthIn(min = DsComponent.MinTouchTarget)
                        .selectable(selected = selected, interactionSource = interaction, indication = null, role = Role.Tab, onClick = { onSelect(index) })
                        .then(dirtyDescription(index, label)?.let { desc ->
                            Modifier.semantics { contentDescription = desc }
                        } ?: Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
                            .then(pill.itemModifier(index))
                            .clip(DsRadius.concentric(12.dp, DsSpacing.Xs))
                            .indication(interaction, LocalIndication.current).testTag("pg_tab_visual_$index")
                            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
                        contentAlignment = Alignment.Center
                    ) { labelContent() }
                }
            } else {
                Box(
                    Modifier.bringIntoViewRequester(bringIntoView).heightIn(min = DsComponent.MinTouchTarget)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                        .then(dirtyDescription(index, label)?.let { desc ->
                            Modifier.semantics { contentDescription = desc }
                        } ?: Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
                            .then(pill.itemModifier(index))
                            .clip(DsRadius.concentric(12.dp, DsSpacing.Xs))
                            .testTag("pg_tab_visual_$index")
                            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md),
                        contentAlignment = Alignment.Center
                    ) { labelContent() }
                }
            }
        }
    }
}

@Composable
private fun PGHeaderAction(
    icon: AppIcon,
    label: String,
    onClick: () -> Unit,
    spinning: Boolean = false,
    compact: Boolean = false,
    subtle: Boolean = false,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    if (compact) {
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier.size(DsComponent.MinTouchTarget)
                .alpha(if (enabled) 1f else 0.45f)
                .semantics { contentDescription = label }
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .pressScale(0.92f),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(36.dp).testTag("header_action_visual_${icon.name}")
                    .clip(DsRadius.Md)
                    .then(if (subtle) Modifier else Modifier.background(theme.searchBgColor)
                        .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md))
                    .indication(interaction, LocalIndication.current),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(
                    icon, tint = if (spinning) theme.accentTextColor else theme.mutedColor,
                    size = 16.dp, modifier = Modifier.testTag("header_action_icon_${icon.name}").spinWhile(spinning)
                )
            }
        }
    } else {
        Box(
            Modifier.size(DsComponent.MinTouchTarget).clip(DsRadius.Md)
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md)
                .semantics { contentDescription = label }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .pressScale(0.92f),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(
                icon, tint = if (spinning) theme.accentTextColor else theme.mutedColor,
                size = 18.dp, modifier = Modifier.spinWhile(spinning)
            )
        }
    }
}

/**
 * برچسبِ کوچکِ وضعیت/دسته — خطِ واحد، همیشه.
 *
 * دو محدودیت که قبلاً نبود و «چینشِ هاست‌ها» را به‌هم ریخت:
 *  • `maxLines = 1` + سقفِ عرض: برخی پنل‌ها مقدارِ `inbound_tag` را با خط‌شکستن
 *    (و گاهی چندخطیِ واقعی) می‌فرستند؛ یک برچسبِ سه‌خطی قدِ کلِ کارتِ هاست را
 *    می‌ترکاند و آیکون/دکمه‌ها وسطِ فضای خالی معلق می‌ماندند. متنِ کامل در
 *    گرهٔ semantics می‌ماند، پس TalkBack و تست‌ها همان را می‌خوانند.
 *  • تبدیلِ شکستِ خط به « · »: مقدارِ خامِ پنل مستقیمِ چیدمان نمی‌شود.
 */
@Composable
fun PGBadge(text: String, color: Color = Color.Unspecified, prominent: Boolean = false) {
    val t = LocalThemeState.current
    // Status colour blends when it changes (active -> expired etc.)
    // instead of snapping; background/border/text derive from the
    // animated colour so they stay in step.
    val resolvedColor = dsAnimateColor(
        if (color == Color.Unspecified) t.accentPrimary else color, "pgBadgeColor"
    )
    val badgeBackground = resolvedColor.copy(alpha = 0.12f).compositeOver(t.cardSurfaceColor)
    val textColor = Color(WcagContrast.forTextOn(resolvedColor.toArgb(), badgeBackground.toArgb()))
    Box(
        Modifier.clip(if (prominent) DsRadius.Full else DsRadius.Xs).background(badgeBackground)
            .then(if (prominent) Modifier else Modifier.border(BorderStroke(0.5.dp, resolvedColor.copy(0.18f)), DsRadius.Xs))
            .padding(horizontal = DsSpacing.Sm, vertical = DsSpacing.Xxs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            badgeLabel(text),
            fontSize = if (prominent) DsFont.BaseLg else DsFont.Caption,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = PGStartAlign(),
            modifier = Modifier.widthIn(max = 140.dp)
        )
    }
}

/**
 * سگمنت‌کنترلِ واقعی (مرحلهٔ ۲ پولیش): کانتینرِ واحد با کپسولِ انتخابِ هم‌مرکز —
 * جایگزینِ الگوی «دو دکمه که فعالش غیرفعال می‌شود» (تاگلِ Visual/JSON و مانندش)
 * که در آن انتخاب عملاً دیده نمی‌شد.
 */
@Composable
fun PGSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    // Same form-wide gate the other controls honour: while a form saves,
    // segments must not accept edits that the in-flight save would lose.
    val active = enabled && LocalFormEnabled.current
    // 12sp label: readable 4.5:1 content on the accent, like PGTabBar.
    val selectedContent = remember(theme.primaryFill) {
        Color(WcagContrast.contentOnAccent(
            theme.primaryFill.toArgb(), DsAccent.OnAccentInk.toArgb()))
    }
    val segmentShape = DsRadius.concentric(12.dp, DsSpacing.Xs)
    val (pill, pillFraction) = rememberSlidingPill(selectedIndex, labels.size)
    Row(
        modifier.fillMaxWidth().alpha(if (active) 1f else 0.55f).clip(DsRadius.Lg).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(pill.containerModifier(theme.primaryFill, theme.primaryEdge, 12.dp - DsSpacing.Xs, pillFraction))
            // Horizontal only: 48dp total, 40dp pill visual (was 56dp).
            .padding(horizontal = DsSpacing.Xs).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .selectable(selected = selected, enabled = active, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
                        .then(pill.itemModifier(index))
                        .clip(segmentShape)
                        .indication(interaction, LocalIndication.current)
                        .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Sm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                        color = dsAnimateColor(
                            if (selected) selectedContent else theme.tertiaryColor, "pgSegmentContent"
                        ),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * چیپِ فیلترِ واحدِ اپ (مرحلهٔ ۲ پولیش): کپسول، انتخابِ توپر با رنگِ چراغ و متنِ
 * رویِ آن، حالتِ عادی سطحِ جستجو با بوردرِ مویی. پیش‌تر سه پیاده‌سازیِ جدا در
 * Nodes و Hosts و قالب‌ها بود با پدینگ و فونت و ارتفاعِ متفاوت.
 */
@Composable
fun PGFilterChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    // Multi-select chips announce as checkboxes; a single-select group
    // (inside Modifier.selectableGroup()) passes Role.RadioButton.
    role: Role = Role.Checkbox,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val interaction = remember { MutableInteractionSource() }
    // Multi-select chips have no track for a pill to travel on, so the
    // surface/border/label colours crossfade instead of snapping.
    val chipBackground = dsAnimateColor(
        if (selected) theme.primaryFill else theme.searchBgColor, "pgChipBackground"
    )
    val chipBorder = dsAnimateColor(
        when {
            selected -> theme.primaryFill
            danger -> DsSemantic.Danger.copy(alpha = 0.55f)
            else -> theme.borderColor
        }, "pgChipBorder"
    )
    val chipContent = dsAnimateColor(
        when {
            selected -> theme.onPrimary
            danger -> theme.dangerTextColor
            else -> theme.mutedColor
        }, "pgChipContent"
    )
    // هدفِ لمسی ۴۸dp می‌ماند، ولی کپسولِ دیده‌شده ۳۶dp است؛ چیپِ تمام‌قد
    // کنارِ متنِ کوچک «حجیم» دیده می‌شد.
    Box(
        modifier.heightIn(min = 48.dp)
            .selectable(selected = selected, interactionSource = interaction, indication = null,
                role = role, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.heightIn(min = 36.dp).clip(DsRadius.Full)
                .background(chipBackground)
                .border(BorderStroke(DsBorder.Hairline, chipBorder), DsRadius.Full)
                .indication(interaction, LocalIndication.current)
                .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Sm),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label, fontSize = DsFont.Body,
                // Always SemiBold: Normal->SemiBold on selection widened
                // the chip and pushed its neighbours in the wrap row.
                fontWeight = FontWeight.SemiBold,
                color = chipContent,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * دکمهٔ بستنِ واحدِ شیت‌ها و دیالوگ‌ها (مرحلهٔ ۲ پولیش): همان کاشیِ ۳۶dp دکمه‌های
 * هدر در هدفِ لمسیِ ۴۸dp — جایگزینِ دایرهٔ ۴۸تاییِ جزئیاتِ کاربر و مربع‌های پراکنده.
 */
@Composable
fun PGCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val theme = LocalThemeState.current
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.cd_close)
    Box(
        modifier.size(DsComponent.MinTouchTarget)
            // Same starvation-proof tap as PGBackButton: sheet headers now sit
            // under the top-frame drag overlay, and a standard clickable there
            // can lose its tap to the overlay's hit path (the discard dialog
            // never opened in tests). robustTap observes the Initial pass and
            // ignores consumption by others; the explicit semantics onClick
            // keeps TalkBack and semantics performClick working directly.
            .semantics {
                contentDescription = label
                role = Role.Button
                if (!enabled) disabled()
                onClick { if (enabled) { onClick(); true } else false }
            }
            .robustTap(enabled = enabled, interaction = interaction, onClick = onClick)
            .pressScale(0.92f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(36.dp).clip(DsRadius.Md).background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md)
                .indication(interaction, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(
                AppIcon.Close,
                tint = if (enabled) theme.mutedColor else theme.mutedColor.copy(alpha = 0.5f),
                size = 16.dp
            )
        }
    }
}

/**
 * Tap detector for editor header back buttons that cannot be starved by
 * other layers. Standard `clickable` cancels when any other detector in
 * the hit path consumes the up event; inside EditorPageHost the covered
 * pager tree and parent layers sit in that path, and on device the back
 * button needed 7-8 taps to close an editor. This detector observes the
 * Initial pass and ignores consumption by others: a press that starts
 * and ends inside the button without travelling past touch slop is a tap,
 * whoever else consumed the events. Scroll/drag starting on the button
 * still cancels via the movement check. Semantics onClick is provided by
 * the caller so TalkBack and tests keep working.
 */
@Composable
internal fun Modifier.robustTap(
    enabled: Boolean,
    interaction: MutableInteractionSource? = null,
    onClick: () -> Unit
): Modifier {
    val currentOnClick by rememberUpdatedState(onClick)
    return this.then(
        Modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                )
                val press = PressInteraction.Press(down.position)
                interaction?.tryEmit(press)
                var tapped = false
                var cancelled = false
                while (!cancelled) {
                    val event = awaitPointerEvent(
                        androidx.compose.ui.input.pointer.PointerEventPass.Initial
                    )
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val travelled = (change.position - down.position).getDistance()
                    if (travelled > viewConfiguration.touchSlop) {
                        cancelled = true
                    } else if (!change.pressed) {
                        tapped = change.position.x in 0f..size.width.toFloat() &&
                            change.position.y in 0f..size.height.toFloat()
                        break
                    }
                }
                if (tapped) {
                    interaction?.tryEmit(PressInteraction.Release(press))
                    currentOnClick()
                } else {
                    interaction?.tryEmit(PressInteraction.Cancel(press))
                }
            }
        }
    )
}

@Composable
internal fun PGBackButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    label: String? = null
) {
    val theme = LocalThemeState.current
    val interaction = remember { MutableInteractionSource() }
    val resolvedLabel = label ?: stringResource(R.string.cd_back)
    Box(
        modifier.size(DsComponent.MinTouchTarget)
            .semantics {
                contentDescription = resolvedLabel
                role = Role.Button
                if (!enabled) disabled()
                onClick { if (enabled) { onClick(); true } else false }
            }
            .robustTap(enabled = enabled, interaction = interaction, onClick = onClick)
            .pressScale(0.92f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(36.dp).clip(DsRadius.Md).background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md)
                .indication(interaction, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(
                AppIcon.Prev,
                tint = if (enabled) theme.mutedColor else theme.mutedColor.copy(alpha = 0.5f),
                size = 16.dp
            )
        }
    }
}

/** شکستِ خط (با فاصله‌های دور آن) که پنل وسطِ مقدارِ برچسب می‌فرستد. */
private val BADGE_LINE_BREAK = Regex("[ \\t]*\\R[ \\t]*")

/** خط‌هایِ ارزشِ پنل به « · »؛ رشته‌های کوتاه دست‌نخورده می‌مانند. */
internal fun badgeLabel(text: String): String = text.trim().replace(BADGE_LINE_BREAK, " · ")

/**
 * ترازِ خطوط بر اساسِ **جهتِ چیدمان**، نه جهتِ خودِ متن.
 *
 * چرا لازم است: `TextAlign.Unspecified` تراز را از *پاراگراف* می‌گیرد و پاراگرافِ
 * فارسی راست‌به‌چپ است؛ پس remarkِ فارسیِ یک هاست در رابطِ انگلیسی به لبهٔ راستِ
 * ستون می‌چسبید در حالی‌که سطرِ آدرسِ زیرش چپ بود (همان «چینش‌نبودن»ِ گزارش‌شده).
 * چپ/راستِ مطلق اینسو/آنسو را قفل می‌کند و ترتیبِ حروفِ داخلِ خط — که کارِ
 * bidi است — دست‌نخورده می‌ماند.
 */
@Composable
fun PGStartAlign(): TextAlign =
    if (LocalLayoutDirection.current == LayoutDirection.Ltr) TextAlign.Left else TextAlign.Right

/**
 * ردیفِ جریان‌دارِ چیپ: هر چه در عرضِ موجود جا می‌شود در یک خط، باقی‌اش به خطِ بعد
 * — بدونِ اسکرولِ افقی و بدونِ چیپِ نصفه‌در‌نیمه.
 *
 * چرا دستی ساخته شد: `FlowRow` در همین نسخهٔ foundation نیست (نمایۀ
 * `tools/compose-api-index.txt` آن را ندارد) و `ContextualFlowRow` آزمایشی است؛
 * `Layout`ِ پایه همان کار را با APIِ پایدار می‌دهد. `placeRelative` مختصات را در
 * RTL آینه می‌کند، پس در فارسی جریان از راست شروع می‌شود و خودِ جهتِ هیچ عنصری جابه‌جا نمی‌شود.
 * When requested, distribute spare width across each line and center a lone item.
 */
@Composable
fun PGWrapRow(
    modifier: Modifier = Modifier,
    horizontalGap: Dp = DsSpacing.Sm,
    verticalGap: Dp = DsSpacing.Xs,
    distributeHorizontally: Boolean = false,
    content: @Composable () -> Unit
) {
    // فاصله‌ها همین‌جا به px تبدیل می‌شوند: لامبدای اندازه‌گیری هیچ Densityای ندارد؛
    // `roundToPx()` گیرندهٔ Density می‌خواهد، پس با چگالیِ محلیِ همین composable حساب
    // می‌شود (LocalDensity را کامل می‌نویسم، همان کاری که UsersScreen.kt:144 می‌کند).
    val density = androidx.compose.ui.platform.LocalDensity.current
    val hGap = with(density) { horizontalGap.roundToPx() }
    val vGap = with(density) { verticalGap.roundToPx() }
    Layout(modifier = modifier, content = content) { measurables, constraints ->
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val placeables = measurables.map {
            it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = available))
        }
        val lineOf = IntArray(placeables.size)
        val xOf = IntArray(placeables.size)
        val heights = mutableListOf<Int>()
        val widths = mutableListOf<Int>()
        var line = 0
        var lineEnd = 0
        var lineHasItem = false
        placeables.forEachIndexed { i, pl ->
            // `lineEnd` پایانِ *واقعِ* خط است؛ فاصله فقط وقتی حساب می‌شود که عنصری
            // قبلش نشسته باشد (خطِ تازه از صفر شروع می‌شود، نه با فاصلهٔ شبح‌وار).
            val xStart = if (lineHasItem) lineEnd + hGap else 0
            if (lineHasItem && xStart + pl.width > available) {
                line++
                lineHasItem = false
            }
            val x = if (lineHasItem) lineEnd + hGap else 0
            if (heights.size <= line) {
                heights.add(0)
                widths.add(0)
            }
            lineOf[i] = line
            xOf[i] = x
            heights[line] = maxOf(heights[line], pl.height)
            lineEnd = x + pl.width
            lineHasItem = true
            widths[line] = maxOf(widths[line], lineEnd)
        }
        val tops = IntArray(heights.size)
        var y = 0
        for (l in tops.indices) {
            tops[l] = y
            y += heights[l] + vGap
        }
        val totalHeight = if (heights.isEmpty()) 0 else y - vGap
        val maxLineWidth = if (widths.isEmpty()) 0 else widths.max()
        val width = if (constraints.hasBoundedWidth) available else maxLineWidth
        val itemCounts = IntArray(heights.size)
        val itemIndices = IntArray(placeables.size) { i -> itemCounts[lineOf[i]]++ }
        // شکلِ بدون‌صفت: همین را UsersScreen.kt:331 هم داخلِ بلوکِ `Modifier.layout`
        // صدا می‌زند و در 1.7.6 تنها شکلِ حل‌شدنی است (`this.layout(...)` روی نوع
        // MeasureScope «Overload resolution ambiguity» می‌دهد).
        layout(width.coerceAtLeast(constraints.minWidth), totalHeight.coerceAtLeast(constraints.minHeight)) {
            placeables.forEachIndexed { i, p ->
                val l = lineOf[i]
                val extraOffset = if (distributeHorizontally && constraints.hasBoundedWidth) {
                    val spare = (width - widths[l]).coerceAtLeast(0)
                    if (itemCounts[l] == 1) spare / 2
                    else (spare.toLong() * itemIndices[i] / (itemCounts[l] - 1)).toInt()
                } else 0
                p.placeRelative(xOf[i] + extraOffset, tops[l] + (heights[l] - p.height) / 2)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  PGSectionHeader — small title row
// ─────────────────────────────────────────────────────────────
@Composable
fun PGSectionHeader(title: String, icon: AppIcon? = null, action: @Composable (() -> Unit)? = null) {
    val t = LocalThemeState.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            if (icon != null) {
                RoundedAppIcon(icon, tint = t.accentTextColor, size = 14.dp)
            }
            Text(title, fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = t.inkColor)
        }
        if (action != null) action()
    }
}

// ─────────────────────────────────────────────────────────────
//  PGPrimaryButton / PGSecondaryButton / PGDangerButton — «تنها» دکمه‌های صفحه‌ها.
//  پیش‌فرض فشرده (۴۰dp)؛ دکمهٔ تمام‌اندازهٔ CTA ← `compact = false` (۴۲dp).
//  MrmButton/MrmFab فقط «موتورِ» این‌ها هستند و بیرون از ui/components صدا زده نمی‌شوند
//  (tools/kt-family.py در CI اجبار می‌کند).
// ─────────────────────────────────────────────────────────────
@Composable
fun PGPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: AppIcon? = AppIcon.Check, enabled: Boolean = true, loading: Boolean = false, compact: Boolean = true, adorned: Boolean = true, interactive: Boolean = true) {
    MrmButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, loading = loading, icon = icon, style = MrmButtonStyle.Primary, compact = compact, adorned = adorned, interactive = interactive)
}

@Composable
fun PGSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: AppIcon? = null, enabled: Boolean = true, loading: Boolean = false, compact: Boolean = true, interactive: Boolean = true) {
    MrmButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, loading = loading, icon = icon, style = MrmButtonStyle.Secondary, compact = compact, interactive = interactive)
}

@Composable
fun PGDangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false, icon: AppIcon? = null, compact: Boolean = true) {
    MrmButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, loading = loading, icon = icon, style = MrmButtonStyle.Danger, compact = compact)
}

/**
 * دکمهٔ متنیِ خنثی (بازبینیِ کاربر، ۲۰۲۶-۱۱-۳۰) — برای «لغو»ی فوترِ ویرایشگرها:
 * بدونِ پس‌زمینه و حاشیه، تا کنارِ Saveِ غیرفعال (که سطحِ خنثیِ پُر دارد) اشتباه
 * گرفته نشود؛ قبلاً هر دو خاکستریِ پُر بودند و معلوم نبود کدام اصلی است.
 */
@Composable
fun PGTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) {
    val theme = LocalThemeState.current
    Box(
        modifier.heightIn(min = DsComponent.ButtonCompact)
            .clip(DsRadius.Full)
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = DsSpacing.Xl),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold,
            color = if (danger) theme.dangerTextColor
                else if (enabled) theme.mutedColor else theme.mutedColor.copy(alpha = 0.5f),
            maxLines = 1
        )
    }
}

/** دکمهٔ شناورِ ساخت — همان پیاده‌سازی `MrmFab` با نامِ خانوادهٔ PG. */
@Composable
fun PGFAB(icon: AppIcon, contentDescription: String, modifier: Modifier = Modifier, visible: Boolean = true, compact: Boolean = false, onClick: () -> Unit) =
    MrmFab(icon = icon, contentDescription = contentDescription, modifier = modifier, visible = visible, compact = compact, onClick = onClick)

// ─────────────────────────────────────────────────────────────
//  PGSearchBar — light gray bg, subtle border, rounded
// ─────────────────────────────────────────────────────────────
@Composable
fun PGSearchBar(query: String, onQueryChange: (String) -> Unit, placeholder: String = stringResource(R.string.search_cd), modifier: Modifier = Modifier) {
    val t = LocalThemeState.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    Box(
        modifier.fillMaxWidth().heightIn(min = DsComponent.SearchBar)
            .pgFieldSurface(t, focused)
            .padding(start = DsSpacing.FieldHorizontal, end = DsSpacing.Xs),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
            RoundedAppIcon(AppIcon.Search, tint = t.mutedColor, size = 16.dp)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = DsFont.BodyLg, color = t.inkColor),
                modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(placeholder, fontSize = DsFont.BodyLg, color = t.tertiaryColor)
                        inner()
                    }
                }
            )
            if (query.isNotEmpty()) {
                val clearLabel = stringResource(R.string.clear_search)
                Box(
                    Modifier.size(DsComponent.MinTouchTarget).clip(DsRadius.Sm)
                        .semantics { contentDescription = clearLabel }
                        .clickable(role = Role.Button) { onQueryChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("×", fontSize = DsFont.Display, fontWeight = FontWeight.SemiBold, color = t.mutedColor)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  PGProgressBar — thin rounded track, green fill
// ─────────────────────────────────────────────────────────────
/**
 * First-appearance claims for usage bars. A lazy row leaves composition
 * when scrolled away, so plain `remember` would replay the fill-in on
 * every return; claiming the row's stable identity once per process
 * makes the intro happen exactly once per user/entity. Bounded so a
 * long session browsing thousands of rows cannot grow it without limit
 * (evicting the oldest claim only risks one replay for that row).
 */
internal object UsageProgressIntroRegistry {
    private const val MAX_CLAIMS = 1024
    private val seen = LinkedHashSet<String>()

    /** True only the first time [key] is claimed. */
    @Synchronized
    fun claim(key: String): Boolean {
        if (!seen.add(key)) return false
        if (seen.size > MAX_CLAIMS) {
            val oldest = seen.iterator()
            oldest.next()
            oldest.remove()
        }
        return true
    }

    /** Diagnostic seam: whether [key]'s intro was already claimed. */
    @Synchronized
    fun isClaimed(key: String): Boolean = key in seen

    @Synchronized
    fun clearForTest() = seen.clear()
}

/**
 * Animated usage fraction shared by a bar and its percent label so the
 * two count in sync. On the first appearance of [introKey] it fills
 * from zero; later recompositions, scroll recycling and view-mode
 * switches start at the value. Value changes after that (renewal,
 * reset, refresh) slide from the previous value. Reduce motion is
 * instant and does not consume the claim, so turning it off later
 * still gets the intro. The returned holder is meant to be read in
 * the draw phase (bar) or in a leaf percent composable only.
 */
/** Animated fraction plus whether this composition claimed the intro. */
class AnimatedUsageFraction internal constructor(
    private val state: State<Float>,
    val animateIntro: Boolean
) : State<Float> by state

@Composable
fun rememberAnimatedUsageFraction(progress: Float, introKey: String? = null): AnimatedUsageFraction {
    val target = progress.coerceIn(0f, 1f)
    val reduceMotion = MotionPrefs.reduceMotion
    // The intro decision must react to reduce motion, not just to the
    // row identity: a row first composed under reduce motion keeps its
    // claim, and turning reduce motion off while the row is still
    // composed (settings toggle over a live list) must still play the
    // fill-in. The claim itself is taken in the effect below, never
    // during composition: a composition can be discarded/restarted
    // after its remember calculations ran, and a claim consumed by a
    // discarded composition left the applied one believing the intro
    // was already taken (value presented at target, no fill). Reading
    // isClaimed here is side-effect free; the reduce-motion toggle
    // recomposes this row, so the gate below sees the fresh claim
    // state exactly when it matters.
    val claimedIntroState = remember(introKey) { mutableStateOf(false) }
    val introRunningState = remember(introKey) { mutableStateOf(false) }
    val introDoneState = remember(introKey) { mutableStateOf(false) }
    val animateIntro = claimedIntroState.value ||
        (!reduceMotion && !introDoneState.value &&
            (introKey == null || !UsageProgressIntroRegistry.isClaimed(introKey)))
    val animatable = remember(introKey) { Animatable(target) }
    LaunchedEffect(introKey, reduceMotion, target) {
        when {
            reduceMotion -> {
                introRunningState.value = false
                animatable.snapTo(target)
            }
            !introDoneState.value -> {
                // Claim exactly once, from applied composition only.
                // A recycled row whose claim was already taken (by an
                // earlier composition of the same identity) just
                // slides from its current value.
                val claimed = claimedIntroState.value || introKey == null ||
                    UsageProgressIntroRegistry.claim(introKey)
                if (claimed) {
                    claimedIntroState.value = true
                    if (!introRunningState.value) {
                        animatable.snapTo(0f)
                        introRunningState.value = true
                    }
                    animatable.animateTo(target, DsAnim.counter())
                    introDoneState.value = true
                    introRunningState.value = false
                } else {
                    animatable.animateTo(target, DsAnim.counter())
                }
            }
            else -> animatable.animateTo(target, DsAnim.counter())
        }
    }
    // introRunning flips only after the value has actually snapped to
    // zero, so the presented fraction can gate on it synchronously:
    // from the composition that may claim the intro until the snap
    // lands, readers see 0, never the pre-intro value.
    val presented = remember(animatable, claimedIntroState, introKey) {
        derivedStateOf {
            val mayClaim = claimedIntroState.value ||
                (introKey == null || !UsageProgressIntroRegistry.isClaimed(introKey))
            if (mayClaim && !introRunningState.value &&
                !introDoneState.value && !MotionPrefs.reduceMotion
            ) {
                0f
            } else {
                animatable.value
            }
        }
    }
    return remember(presented, animateIntro) { AnimatedUsageFraction(presented, animateIntro) }
}

/**
 * نوارِ مصرفِ نازک. در اولین نمایش از صفر پُر می‌شود و تغییرِ مقدار بعد
 * از تمدید/ریست هم سُر می‌خورد؛ چون فقط در فازِ draw کشیده می‌شود، هر
 * فریمِ انیمیشن نه recomposition دارد نه relayout — برای صدها ردیفِ
 * لیست مهم است. از راست‌چین پیروی می‌کند (در RTL از راست پُر می‌شود).
 *
 * [introKey] هویتِ پایدارِ ردیف است تا پرشدن فقط بارِ اول پخش شود و
 * با اسکرول/بازیافتِ ردیف تکرار نشود. [introFill] رنگِ شروعِ پرشدن
 * است (معمولاً سبزِ باندِ اول) تا رنگ هم‌زمان با عبور از آستانه‌های
 * باند نرم عوض شود، نه اینکه از همان فریمِ اول رنگِ نهایی باشد.
 */
@Composable
fun PGProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    track: Color? = null,
    fill: Color = DsSemantic.Success,
    introKey: String? = null,
    introFill: Color? = null
) {
    val animated = rememberAnimatedUsageFraction(progress, introKey)
    PGProgressBar(progress, animated, modifier, height, track, fill, introKey, introFill)
}

/** Variant sharing an already-animated fraction with a percent label. */
@Composable
fun PGProgressBar(
    progress: Float,
    animatedProgress: AnimatedUsageFraction,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    track: Color? = null,
    fill: Color = DsSemantic.Success,
    introKey: String? = null,
    introFill: Color? = null
) {
    val t = LocalThemeState.current
    val resolvedTrack = track ?: if (t.isDark) Color.White.copy(0.10f) else DsNeutral.BackgroundAlt
    val target = progress.coerceIn(0f, 1f)
    // Colour starts at introFill on the claimed first appearance and
    // blends to the band colour over the same counter duration; after
    // that, band changes keep blending from the previous colour.
    // Keyed on animateIntro too: an intro claimed late (reduce motion
    // turned off over a live row) must still start from introFill.
    // Snap while not started so the colour jumps to introFill instead
    // of blending backwards to it, then blends to the band colour.
    var colorStarted by remember(introKey, animatedProgress.animateIntro) {
        mutableStateOf(introFill == null || !animatedProgress.animateIntro)
    }
    LaunchedEffect(introKey, animatedProgress.animateIntro) { colorStarted = true }
    val animatedFill = androidx.compose.animation.animateColorAsState(
        targetValue = if (colorStarted) fill else introFill ?: fill,
        animationSpec = if (colorStarted) DsAnim.counter() else snap(),
        label = "usageBarColor"
    )
    Box(
        modifier
            .height(height)
            // درصدِ مصرف برای صفحه‌خوان قابلِ اعلام شود (فاز ۷.۲).
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) }
            .drawBehind {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = resolvedTrack, cornerRadius = r)
                val w = size.width * animatedProgress.value
                if (w > 0.5f) {
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
                    drawRoundRect(color = animatedFill.value, topLeft = Offset(left, 0f), size = Size(w, size.height), cornerRadius = r)
                }
            }
    )
}

@Composable
fun PGStatusChip(text: String, dot: Color = DsSemantic.Success) {
    Row(
        Modifier.clip(DsRadius.Full).background(DsSemantic.SuccessBg).border(BorderStroke(0.5.dp, DsSemantic.SuccessBorder), DsRadius.Full).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
    ) {
        Box(Modifier.size(6.dp).clip(DsRadius.Full).background(dsAnimateColor(dot, "pgStatusDot")))
        Text(text, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = DsSemantic.OnSuccess)
    }
}

@Composable
fun PGDivider() {
    val t = LocalThemeState.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(t.borderSubtle))
}
