package com.mrm.pgmanager.ui.screens

import android.content.Context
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
import androidx.compose.foundation.indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.roundToInt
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
import com.mrm.pgmanager.utils.NotificationHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.temporal.ChronoUnit

import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsDuration
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.rememberSlidingPill
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsElevation
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsTileRadius
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.animatedCount

/* ──────────────────────────────────────────────────────────────────────────
 *  نوارهای بالای صفحهٔ کاربران
 *
 *  سربرگ، کارت‌های آمار، جست‌وجو و نوارِ فیلتر/مرتب‌سازی/نمای فهرست — یعنی هر
 *  چیزی که *بالای* فهرست می‌نشیند. جدا شد تا تغییرِ ظاهرِ کنترل‌ها به منطقِ
 *  بارگذاری و انتخابِ گروهیِ صفحه دست نزند.
 * ────────────────────────────────────────────────────────────────────────── */


@Composable
internal fun StatGlassCard(icon: AppIcon, label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    val shape = DsRadius.Lg
    Box(
        modifier = modifier
            // کارتِ آماری: ۶۴dp حداقل است؛ با فونتِ بزرگ‌شده دو سطر متن جا می‌شود.
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), shape)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md)
    ) {
        // فاز ۹ (رفعِ رگرسیونِ فاز ۷.۴): این‌جا قبلاً `fillMaxSize()` + `SpaceBetween`
        // بود. تا وقتی کارت ارتفاعِ *قطعی* داشت (`height(72.dp)`) مشکلی نبود، ولی با
        // `heightIn(min = 72.dp)` کارت سقفِ ارتفاعِ والد را می‌گرفت؛ در سربرگِ
        // جمع‌شوندهٔ صفحهٔ کاربران والد فضای زیادی پیشنهاد می‌دهد، پس کارت تا ته صفحه
        // کش می‌آمد و عدد — به‌خاطرِ SpaceBetween — زیرِ نوارِ ناوبری گم می‌شد.
        // حالا ارتفاع را *محتوا* تعیین می‌کند و کفِ ۷۲dp سرِ جایش است.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                val isGold = accent == theme.accentPrimary
                val iconBg = if (isGold) { if (theme.isDark) theme.accentPrimary.copy(0.15f) else theme.accentPrimary.copy(alpha = 0.12f) } else accent.copy(0.10f)
                val iconBorder = if (isGold) { if (theme.isDark) theme.accentPrimary.copy(0.22f) else theme.accentPrimary.copy(alpha = 0.24f) } else accent.copy(0.18f)
                // Raw accent on its tinted tile fails non-text AA in
                // light theme (gold 1.44); guard like PGStatCard.
                val iconTint = Color(
                    WcagContrast.forBorderOn(
                        accent.toArgb(),
                        iconBg.compositeOver(theme.cardSurfaceColor).toArgb()
                    )
                )
                Box(Modifier.size(24.dp).clip(DsRadius.Sm).background(iconBg).border(BorderStroke(DsBorder.Hairline, iconBorder), DsRadius.Sm), contentAlignment = Alignment.Center) {
                    RoundedAppIcon(icon, tint = iconTint, size = 13.dp)
                }
                Text(label, fontSize = DsFont.Body, color = theme.mutedColor, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            TechnicalContainer {
                Text(text = value, fontSize = DsFont.Headline, fontWeight = FontWeight.Bold, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun SkeletonCard(modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    // سوسوی اسکلت فقط وقتی معنا دارد که حرکت مجاز باشد؛ با «کاهشِ انیمیشن»
    // (فاز ۷.۳) کارت ساکن می‌ماند — همان اطلاعات، بدونِ حرکتِ دائمی.
    // No infinite transition under reduce-motion: the static card
    // carries the same information without a running clock. The card
    // itself is decorative for TalkBack; the loading container
    // announces state_loading once.
    val shimmerAlpha = if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer").animateFloat(initialValue = 0.35f, targetValue = 0.65f, animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(DsDuration.Shimmer), androidx.compose.animation.core.RepeatMode.Reverse), label = "alpha")
    }
    val alpha = shimmerAlpha
    // خواندنِ مقدارِ انیمیشن داخلِ drawBehind: هر فریمِ سوسو فقط دوباره *رسم*
    // می‌شود، نه اینکه شش‌هفت کارتِ اسکلت هر ۱۶ میلی‌ثانیه recompose شوند.
    val shape = DsRadius.Lg
    val cardColor = theme.cardBgColor
    Box(modifier = modifier.clearAndSetSemantics {}.clip(shape).drawBehind { drawRect(cardColor.copy(alpha = alpha.value)) }.border(BorderStroke(DsBorder.Hairline, theme.borderColor), shape).height(84.dp))
}

@Composable
internal fun SkeletonRow(height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    // No infinite transition under reduce-motion: the static card
    // carries the same information without a running clock. The card
    // itself is decorative for TalkBack; the loading container
    // announces state_loading once.
    val shimmerAlpha = if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmerRow").animateFloat(initialValue = 0.35f, targetValue = 0.65f, animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(DsDuration.Shimmer), androidx.compose.animation.core.RepeatMode.Reverse), label = "alphaRow")
    }
    val alpha = shimmerAlpha
    val shape = DsRadius.Lg
    val cardColor = theme.cardBgColor
    Box(modifier = modifier.clearAndSetSemantics {}.fillMaxWidth().clip(shape).drawBehind { drawRect(cardColor.copy(alpha = alpha.value)) }.border(BorderStroke(DsBorder.Hairline, theme.borderColor), shape).height(height))
}

@Composable
internal fun GlassSearchBar(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    PGSearchBar(query = query, onQueryChange = onQueryChange, placeholder = stringResource(R.string.search), modifier = modifier)
}

@Composable
internal fun TopBarHeader(
    onRefresh: () -> Unit,
    loading: Boolean,
    onOpenSettings: () -> Unit = {}
) {
    // این سربرگ تنها سربرگی بود که با بقیهٔ صفحه‌ها فرق داشت: نه کارت داشت نه
    // حاشیه، دکمه‌هایش ۳۲dp بود به‌جای ۳۴dp، رفرشش به‌جای چرخیدن با یک اسپینر
    // عوض می‌شد، و عنوانش رشتهٔ انگلیسیِ هاردکد بود. حالا همان PGScreenHeaderِ
    // مشترک است.
    //
    // ساختِ کاربر از دکمهٔ شناورِ پایین انجام می‌شود؛ کال‌بکش اینجا گرفته می‌شد
    // ولی هیچ دکمه‌ای در سربرگ صدایش نمی‌زد.
    PGScreenHeader(
        compact = true,
        title = stringResource(R.string.users),
        subtitle = stringResource(R.string.control_users_desc),
        refreshing = loading,
        onRefresh = onRefresh,
        onOpenSettings = onOpenSettings,
        settingsLabel = stringResource(R.string.app_settings),
        refreshLabel = stringResource(R.string.refresh)
    )
}

@Composable
internal fun StatsCardsRow(
    // Null = unknown (panel stats unavailable and the local list is only a
    // page): rendered as a dash, never as the downloaded page size.
    totalUsers: Int?,
    activeUsers: Int?,
    onlineUsers: Int?,
    debtorCount: Int = 0
) {
    val theme = LocalThemeState.current
    val isFa = com.mrm.pgmanager.utils.rememberIsFa()
    val animatedOnline = animatedCount(onlineUsers ?: 0)
    val animatedActive = animatedCount(activeUsers ?: 0)
    val animatedTotal = animatedCount(totalUsers ?: 0)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        // همان hierarchy پنل: شاخص‌های زنده در بالا و شمار کل در یک سطح جداگانه.
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
            StatGlassCard(icon = AppIcon.Wifi, label = stringResource(R.string.online_users), value = if (onlineUsers == null) "—" else com.mrm.pgmanager.utils.localizedCount(animatedOnline, isFa), accent = GlassGreen, modifier = Modifier.weight(1f))
            StatGlassCard(icon = AppIcon.Check, label = stringResource(R.string.active_users), value = if (activeUsers == null) "—" else com.mrm.pgmanager.utils.localizedCount(animatedActive, isFa), accent = theme.accentPrimary, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), modifier = Modifier.fillMaxWidth()) {
            StatGlassCard(icon = AppIcon.Users, label = stringResource(R.string.users_section), value = if (totalUsers == null) "—" else com.mrm.pgmanager.utils.localizedCount(animatedTotal, isFa), accent = theme.accentPrimary, modifier = Modifier.weight(1f))
            // کارتِ بدهکار همیشه هست (در صفر با رنگِ خنثی) تا هندسهٔ شبکهٔ ۲×۲ با
            // صفر/ناصفر شدنِ شمارِ بدهکارها جابه‌جا نشود.
            StatGlassCard(icon = AppIcon.Warning, label = stringResource(R.string.debtor), value = com.mrm.pgmanager.utils.localizedCount(animatedCount(debtorCount), isFa), accent = if (debtorCount > 0) GlassRed else theme.mutedColor, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun FilterAndControlBar(
    currentFilter: UserFilter,
    onFilterChange: (UserFilter) -> Unit,
    currentSort: UserSort,
    onSortChange: (UserSort) -> Unit,
    viewMode: ViewMode,
    onViewModeChange: (ViewMode) -> Unit,
    debtorCount: Int = 0,
    groups: List<com.mrm.pgmanager.data.model.Group> = emptyList(),
    groupFilterId: Int? = null,
    onGroupFilterChange: (Int?) -> Unit = {},
    admins: List<com.mrm.pgmanager.data.model.PanelAdmin> = emptyList(),
    ownerFilter: String? = null,
    onOwnerFilterChange: (String?) -> Unit = {},
    expiringWindowDays: Int = com.mrm.pgmanager.data.model.UserQuery.MIN_EXPIRING_WINDOW_DAYS
) {
    val theme = LocalThemeState.current
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    // همان نگاشتِ برچسبِ مرتب‌سازی که قبلاً داخلِ دکمه بود؛ حالا در contentDescription.
    val sortLabel = when (currentSort) {
        UserSort.NAME -> stringResource(R.string.name)
        UserSort.USAGE -> stringResource(R.string.usage_sort)
        UserSort.EXPIRY -> stringResource(R.string.expiry)
        UserSort.CREATED -> stringResource(R.string.created)
        UserSort.LAST_ONLINE -> stringResource(R.string.us_sort_last_online)
    }
    Column(Modifier.fillMaxWidth()) {
    PGWrapRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalGap = DsSpacing.Xxs,
        verticalGap = DsSpacing.Sm,
        distributeHorizontally = true
    ) {
        // فیلتر و مرتب‌سازی فقط آیکون‌اند (درخواستِ کاربر): برچسبِ دوسطری در عرضِ کم
        // بریده می‌شد («Filte»، «مرتبس…»). اطلاعات حذف نشده:
        //   • مقدارِ فعلی در contentDescription می‌ماند (TalkBack آن را می‌خواند)،
        //   • و «روی پیش‌فرض نبودن» با رنگِ لهجه دیده می‌شود — همان زبانِ بصریِ دکمهٔ گروه.
        BarIconButton(
            icon = AppIcon.Filter,
            contentDescription = stringResource(R.string.filter) + ": " + filterLabel(currentFilter, expiringWindowDays),
            active = currentFilter != UserFilter.ALL,
            onClick = { showFilterSheet = true }
        )
        BarIconButton(
            icon = AppIcon.Sort,
            contentDescription = stringResource(R.string.sort) + ": " + sortLabel,
            active = currentSort != UserSort.CREATED,
            onClick = { showSortSheet = true }
        )
        // فیلترِ گروه — پنل خودش اعمالش می‌کند (`?group=`)
        if (groups.isNotEmpty()) {
            var groupMenu by remember { mutableStateOf(false) }
            val interaction = remember { MutableInteractionSource() }
            val selectedName = groups.firstOrNull { it.id == groupFilterId }?.name
            Box {
                Box(
                    Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                        .clickable(interactionSource = interaction, indication = null) { groupMenu = true }
                        .pressScale(0.97f),
                    contentAlignment = Alignment.Center
                ) {
                    // Visual stays compact (36dp, like BarIconButton/ViewModeIcon);
                    // the outer Box already provides the 48dp touch target and
                    // the indication is clipped to this visual surface.
                    Row(
                        Modifier.heightIn(min = 36.dp).testTag("users_group_visual")
                            .clip(DsRadius.Sm)
                            .background(if (groupFilterId != null) theme.accentPrimary.copy(0.16f) else theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, if (groupFilterId != null) theme.accentPrimary.copy(0.34f) else theme.borderColor), DsRadius.Sm)
                            .indication(interaction, LocalIndication.current)
                            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                    ) {
                        RoundedAppIcon(AppIcon.Folder, tint = if (groupFilterId != null) theme.accentTextColor else theme.mutedColor, size = 14.dp, modifier = Modifier.testTag("users_group_icon"))
                        Text(
                            selectedName ?: stringResource(R.string.us_group_filter),
                            fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                            color = if (groupFilterId != null) theme.accentTextColor else theme.mutedColor,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 84.dp)
                        )
                    }
                }
                // انتخابِ گروه هم همان دیالوگِ انتخابِ فیلتر/مرتب‌سازی است
                // (یکدست‌سازیِ ۲۰۲۶-۱۲-۰۶)؛ قبلاً منوی Material جدا بود و
                // ظاهرش با آن دو تا فرق داشت.
                if (groupMenu) {
                    OptionPickerDialog(title = stringResource(R.string.us_group_filter), onDismiss = { groupMenu = false }, compact = true) {
                        PickerOptionRow(label = stringResource(R.string.us_group_all), selected = groupFilterId == null, compact = true) { onGroupFilterChange(null); groupMenu = false }
                        groups.forEach { g ->
                            PickerOptionRow(label = g.name, selected = groupFilterId == g.id, compact = true) { onGroupFilterChange(g.id); groupMenu = false }
                        }
                    }
                }
            }
        }
        // View modes wrap to a second line when the group filter needs the available width.
        Box {
            Box(
                Modifier.matchParentSize().padding(DsSpacing.Sm).testTag("users_view_modes_background")
                    .clip(DsRadius.Sm).background(theme.searchBgColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
            )
            val (viewPill, viewPillFraction) = rememberSlidingPill(viewMode.ordinal, ViewMode.entries.size)
            Row(
                Modifier
                    .then(viewPill.containerModifier(theme.primaryFill, theme.primaryEdge, 8.dp, viewPillFraction))
                    .selectableGroup()
            ) {
                ViewModeIcon(AppIcon.GridView, stringResource(R.string.us_view_grid), viewMode == ViewMode.GRID, viewPill.itemModifier(0)) { onViewModeChange(ViewMode.GRID) }
                ViewModeIcon(AppIcon.ListRows, stringResource(R.string.us_view_compact), viewMode == ViewMode.COMPACT_LIST, viewPill.itemModifier(1)) { onViewModeChange(ViewMode.COMPACT_LIST) }
                ViewModeIcon(AppIcon.DenseList, stringResource(R.string.us_view_micro), viewMode == ViewMode.MICRO_LIST, viewPill.itemModifier(2)) { onViewModeChange(ViewMode.MICRO_LIST) }
            }
        }
    }
    // ردیفِ چیپ‌های فعال: مقدارِ فیلتر/مرتب‌سازی/گروه/مالک روی صفحه دیده می‌شود
    // (نه فقط در contentDescription دکمه‌های آیکونی) و هر چیپ با یک لمس همان
    // بُعد را به پیش‌فرض برمی‌گرداند.
    val activeGroupName = groups.firstOrNull { it.id == groupFilterId }?.name
    if (currentFilter != UserFilter.ALL || currentSort != UserSort.CREATED || groupFilterId != null || ownerFilter != null) {
        PGWrapRow(modifier = Modifier.fillMaxWidth().padding(top = DsSpacing.Sm), horizontalGap = DsSpacing.Sm, verticalGap = DsSpacing.Sm) {
            if (currentFilter != UserFilter.ALL) {
                ActiveFilterChip(label = stringResource(R.string.filter) + ": " + filterLabel(currentFilter, expiringWindowDays)) { onFilterChange(UserFilter.ALL) }
            }
            if (currentSort != UserSort.CREATED) {
                ActiveFilterChip(label = stringResource(R.string.sort) + ": " + sortLabel) { onSortChange(UserSort.CREATED) }
            }
            if (groupFilterId != null) {
                ActiveFilterChip(label = stringResource(R.string.us_group_filter) + ": " + (activeGroupName ?: "")) { onGroupFilterChange(null) }
            }
            if (ownerFilter != null) {
                ActiveFilterChip(label = stringResource(R.string.us_owner_filter) + ": " + ownerFilter) { onOwnerFilterChange(null) }
            }
        }
    }
    }
    if (showFilterSheet) {
        // فهرست بلند است (فیلترهای سمتِ سرور + مالک)؛ روی صفحه‌های کوتاه اسکرول می‌شود.
        OptionPickerDialog(title = stringResource(R.string.filter), onDismiss = { showFilterSheet = false }, compact = true) {
                val filters = listOf(
                    stringResource(R.string.all) to UserFilter.ALL,
                    stringResource(R.string.active) to UserFilter.ACTIVE,
                    stringResource(R.string.online) to UserFilter.ONLINE,
                    stringResource(R.string.expired) to UserFilter.EXPIRED,
                    stringResource(R.string.limited) to UserFilter.LIMITED,
                    stringResource(R.string.on_hold) to UserFilter.ON_HOLD,
                    stringResource(R.string.disabled) to UserFilter.DISABLED,
                    stringResource(R.string.us_filter_expiring_soon, com.mrm.pgmanager.utils.localizedCount(expiringWindowDays, com.mrm.pgmanager.utils.rememberIsFa())) to UserFilter.EXPIRING_SOON,
                    stringResource(R.string.us_filter_no_limit) to UserFilter.NO_LIMIT,
                    stringResource(R.string.us_filter_no_expire) to UserFilter.NO_EXPIRE,
                    stringResource(R.string.us_filter_no_group) to UserFilter.NO_GROUP,
                    stringResource(R.string.near_limit) to UserFilter.NEAR_LIMIT,
                    (if (debtorCount > 0) stringResource(R.string.debtor) + " (" + com.mrm.pgmanager.utils.localizedCount(debtorCount, com.mrm.pgmanager.utils.rememberIsFa()) + ")" else stringResource(R.string.debtor)) to UserFilter.DEBTOR
                )
                val filterRow: @Composable (Pair<String, UserFilter>, Modifier) -> Unit = { (label, filter), modifier ->
                    PickerOptionRow(label = label, selected = currentFilter == filter, modifier = modifier, compact = true) {
                        onFilterChange(filter)
                        showFilterSheet = false
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val twoColumns = maxWidth >= 264.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.2f
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                        if (!twoColumns) {
                            filters.forEach { filterRow(it, Modifier) }
                        } else {
                            val disabled = filters.first { it.second == UserFilter.DISABLED }
                            val debtor = filters.first { it.second == UserFilter.DEBTOR }
                            val expiry = filters.first { it.second == UserFilter.EXPIRING_SOON }
                            val rows = filters.takeWhile { it != disabled }.chunked(2) +
                                listOf(listOf(disabled, debtor), listOf(expiry)) +
                                filters.dropWhile { it != expiry }.drop(1).filterNot { it == debtor }.chunked(2)
                            rows.forEach { row ->
                                if (row.size == 1) filterRow(row.single(), Modifier)
                                else Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                                    row.forEach { filterRow(it, Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                // مالک (`admin=`) — فقط وقتی پنل بیش از یک ادمین دارد.
                if (admins.size > 1) {
                    Text(stringResource(R.string.us_owner_filter), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.padding(top = DsSpacing.Xs))
                    // ردیفِ ادمین‌ها کران‌دار نیست (هر ادمین یک چیپ)؛ با اسکرولِ افقی
                    // فقط دو-سه چیپ دیده می‌شد و هیچ نوارِ اسکرولی هم خبر نمی‌داد.
                    PGWrapRow(modifier = Modifier.fillMaxWidth().selectableGroup(), horizontalGap = DsSpacing.Sm, verticalGap = 0.dp) {
                        FilterChipItem(stringResource(R.string.us_owner_all), ownerFilter == null) { onOwnerFilterChange(null) }
                        admins.forEach { a ->
                            FilterChipItem(a.username, ownerFilter == a.username) { onOwnerFilterChange(a.username) }
                        }
                    }
                }
        }
    }
    if (showSortSheet) {
        OptionPickerDialog(title = stringResource(R.string.sort), onDismiss = { showSortSheet = false }, compact = true) {
            listOf(stringResource(R.string.name) to UserSort.NAME, stringResource(R.string.usage_sort) to UserSort.USAGE, stringResource(R.string.expiry) to UserSort.EXPIRY, stringResource(R.string.created) to UserSort.CREATED, stringResource(R.string.us_sort_last_online) to UserSort.LAST_ONLINE).forEach { (label, s) ->
                PickerOptionRow(label = label, selected = currentSort == s, compact = true) { onSortChange(s); showSortSheet = false }
            }
        }
    }
}

@Composable
internal fun FilterChipItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val shape = DsRadius.Sm
    Box(modifier = Modifier.heightIn(min = 48.dp)
        .clip(shape)
        .background(dsAnimateColor(if (selected) theme.primaryFill else theme.searchBgColor, "filterChipBackground"))
        .border(BorderStroke(if (selected) 1.dp else DsBorder.Hairline, dsAnimateColor(if (selected) theme.primaryEdge else theme.borderColor, "filterChipBorder")), shape)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Xs),
        contentAlignment = Alignment.Center
    ) {
        // Always SemiBold: selection must not widen the chip.
        Text(label, color = dsAnimateColor(if (selected) theme.onPrimary else theme.mutedColor, "filterChipContent"), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun ActiveFilterChip(label: String, onClear: () -> Unit) {
    val theme = LocalThemeState.current
    Row(
        Modifier.heightIn(min = 48.dp).clip(DsRadius.Full)
            .background(theme.accentPrimary.copy(0.16f))
            .border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.34f)), DsRadius.Full)
            .clickable(onClick = onClear)
            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
    ) {
        Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.accentTextColor, maxLines = 1)
        RoundedAppIcon(AppIcon.Close, tint = theme.accentTextColor, size = 12.dp)
    }
}

@Composable
internal fun SortPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val shape = DsRadius.Sm
    Box(modifier = Modifier.heightIn(min = 48.dp).clip(shape)
        .background(dsAnimateColor(if (selected) theme.primaryFill else Color.Transparent, "sortPillBackground"))
        .border(BorderStroke(if (selected) 1.dp else DsBorder.Hairline, dsAnimateColor(if (selected) theme.primaryEdge else Color.Transparent, "sortPillBorder")), shape)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm), contentAlignment = Alignment.Center) {
        Text(label, color = dsAnimateColor(if (selected) theme.onPrimary else theme.mutedColor, "sortPillContent"), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * دکمهٔ آیکون‌محورِ نوارِ فیلتر/مرتب‌سازی.
 *
 * چرا متن ندارد: در عرضِ کم، برچسبِ «فیلتر/مرتب‌سازی» + مقدارِ زیرش بریده می‌شد
 * («Filte»، «مرتبس…») و کاربرْ متنِ نصفه می‌دید. پس:
 *   • `contentDescription` = «برچسب: مقدارِ فعلی» → با TalkBack کامل خوانده می‌شود؛
 *   • `active` (ناهم‌پیش‌فرض) با رنگِ لهجه و پس‌زمینهٔ ملایم نشان داده می‌شود.
 * The layout reserves a 48dp target so neighboring controls do not overlap.
 */
@Composable
private fun BarIconButton(icon: AppIcon, contentDescription: String, active: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(48.dp)
            .semantics { this.contentDescription = contentDescription }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pressScale(0.97f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(36.dp).testTag("users_bar_visual_${icon.name}")
                .clip(DsRadius.Sm)
                .background(if (active) theme.accentPrimary.copy(0.16f) else theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, if (active) theme.accentPrimary.copy(0.34f) else theme.borderColor), DsRadius.Sm)
                .indication(interaction, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(icon, tint = if (active) theme.accentTextColor else theme.mutedColor, size = 16.dp, modifier = Modifier.testTag("users_bar_icon_${icon.name}"))
        }
    }
}

@Composable
internal fun ViewModeIcon(icon: AppIcon, contentDescription: String, selected: Boolean, pillItem: Modifier = Modifier, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    val shape = DsRadius.Sm
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier.size(48.dp).selectable(
            selected = selected, interactionSource = interaction, indication = null,
            role = Role.RadioButton, onClick = onClick
        ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(36.dp).testTag("users_view_visual_${icon.name}")
                .then(pillItem)
                .clip(shape)
                .indication(interaction, LocalIndication.current),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(icon, contentDescription = contentDescription, tint = dsAnimateColor(if (selected) theme.onPrimary else theme.mutedColor, "viewModeContent"), size = 16.dp, modifier = Modifier.testTag("users_view_icon_${icon.name}"))
        }
    }
}

/** برچسبِ فارسی/انگلیسیِ هر فیلتر — یک‌جا تا با اضافه‌شدنِ فیلتر جا نماند. */
@Composable
private fun filterLabel(f: UserFilter, expiringWindowDays: Int = com.mrm.pgmanager.data.model.UserQuery.MIN_EXPIRING_WINDOW_DAYS): String = when (f) {
    UserFilter.ALL -> stringResource(R.string.all)
    UserFilter.ACTIVE -> stringResource(R.string.active)
    UserFilter.ONLINE -> stringResource(R.string.online)
    UserFilter.EXPIRED -> stringResource(R.string.expired)
    UserFilter.LIMITED -> stringResource(R.string.limited)
    UserFilter.ON_HOLD -> stringResource(R.string.on_hold)
    UserFilter.DISABLED -> stringResource(R.string.disabled)
    UserFilter.EXPIRING_SOON -> stringResource(R.string.us_filter_expiring_soon, com.mrm.pgmanager.utils.localizedCount(expiringWindowDays, com.mrm.pgmanager.utils.rememberIsFa()))
    UserFilter.NO_LIMIT -> stringResource(R.string.us_filter_no_limit)
    UserFilter.NO_EXPIRE -> stringResource(R.string.us_filter_no_expire)
    UserFilter.NO_GROUP -> stringResource(R.string.us_filter_no_group)
    UserFilter.NEAR_LIMIT -> stringResource(R.string.near_limit)
    UserFilter.DEBTOR -> stringResource(R.string.debtor)
}
