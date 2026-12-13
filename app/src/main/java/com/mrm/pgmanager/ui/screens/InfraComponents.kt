package com.mrm.pgmanager.ui.screens
import androidx.compose.ui.draw.shadow
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

import androidx.compose.ui.graphics.toArgb

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.verticalScroll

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.mrm.pgmanager.ui.designsystem.DsFont
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGCloseButton
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGStartAlign
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.PGBadge
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsTransition
import com.mrm.pgmanager.ui.designsystem.DsPullRefreshIndicator
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * اجزای مشترکِ سه بخشِ «زیرساختِ پنل» (هاست/کور/قالبِ کلاینت).
 *
 * چرا یک فایلِ جدا: هر سه بخش سربرگ و نوارِ پیامِ یکسان دارند و اگر هر کدام
 * نسخهٔ خودش را می‌داشت، بعد از اولین تغییرِ سبک، سه ظاهرِ کمی متفاوت می‌شد.
 * این‌ها `internal` هستند و بیرون از این پکیج استفاده نمی‌شوند.
 */


/**
 * Refresh action of the currently open Manage Panel section, registered by
 * the section and rendered by the shell header beside the settings gear
 * (the same place refresh lives on other app screens). Sections no longer
 * carry their own title row, so this is how their refresh stays reachable
 * next to pull-to-refresh. A token guards disposal: during the hub
 * transition the leaving section must not clear the entering one's action.
 */
internal class SectionRefreshRegistry {
    var action by mutableStateOf<SectionRefresh?>(null)
}

internal data class SectionRefresh(
    val token: Any,
    val refreshing: Boolean,
    val enabled: Boolean,
    val run: () -> Unit
)

internal val LocalSectionRefresh = compositionLocalOf<SectionRefreshRegistry?> { null }

/** Register this section's refresh with the shell header; no-op standalone. */
@Composable
internal fun RegisterSectionRefresh(
    refreshing: Boolean,
    enabled: Boolean = true,
    onRefresh: (() -> Unit)?
) {
    val registry = LocalSectionRefresh.current ?: return
    val token = remember { Any() }
    // Latest lambda without re-registering on every recomposition: writing
    // a fresh action each pass would recompose the shell header, which
    // recomposes the section, which would register again.
    val currentRefresh by rememberUpdatedState(onRefresh)
    val hasRefresh = onRefresh != null
    DisposableEffect(registry, token, refreshing, enabled, hasRefresh) {
        registry.action = if (hasRefresh) {
            SectionRefresh(token, refreshing, enabled) { currentRefresh?.invoke() }
        } else null
        onDispose {
            if (registry.action?.token === token) registry.action = null
        }
    }
}

/** A single scroll viewport for tabs, section controls and lazy rows.
 * Pull-to-refresh mirrors Dashboard/Users; [onRefresh] null disables it
 * (e.g. no read permission), [refreshing] drives both the pull indicator
 * and the header refresh button's busy state. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfraScrollableContent(
    listTag: String,
    header: @Composable () -> Unit,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = DsSpacing.Xl,
    content: LazyListScope.() -> Unit
) {
    val theme = LocalThemeState.current
    Box(modifier.fillMaxSize()) {
        val list: @Composable () -> Unit = {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(listTag),
                contentPadding = PaddingValues(
                    start = DsSpacing.Screen, end = DsSpacing.Screen,
                    top = DsSpacing.Xs, bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
            ) {
                item(key = "infra_header") {
                    Box(Modifier.fillMaxWidth().padding(bottom = DsSpacing.Xs)) { header() }
                }
                content()
            }
        }
        if (onRefresh != null) {
            val pullState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = refreshing, onRefresh = onRefresh, state = pullState,
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    DsPullRefreshIndicator(
                        isRefreshing = refreshing, state = pullState,
                        modifier = Modifier.align(Alignment.TopCenter),
                        containerColor = theme.cardSurfaceColor, color = theme.accentIconColor
                    )
                }
            ) { list() }
        } else {
            list()
        }
        overlay()
    }
}

/** A labeled icon action with an explicit minimum touch target. */
@Composable
internal fun InfraIconButton(
    icon: AppIcon,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
    badgeCount: Int = 0,
    tag: String? = null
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
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button) { onClick() }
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
            if (busy) {
                MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
            } else {
                RoundedAppIcon(
                    icon, tint = iconTint, size = 16.dp,
                    modifier = if (iconTag != null) Modifier.testTag(iconTag) else Modifier
                )
            }
        }
        if (badgeCount > 0) {
            // Active-filter count on the icon corner; the button's own
            // description already speaks the count, so hide this node.
            val badgeTextColor = theme.onPrimary
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = DsSpacing.Xxs, end = DsSpacing.Xxs)
                    .heightIn(min = 16.dp).clip(DsRadius.Full).background(theme.accentPrimary)
                    .padding(horizontal = DsSpacing.Xs)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "$badgeCount", fontSize = DsFont.Small, fontWeight = FontWeight.Bold,
                    color = badgeTextColor, maxLines = 1
                )
            }
        }
    }
}

/** Header ⋮ overflow for section tools; [busy] spins in place of the icon
 * while a tool (e.g. Reconnect All Nodes) is running. */
@Composable
internal fun InfraOverflowButton(actions: List<InfraRowAction>, busy: Boolean = false, tag: String = "infra_section_overflow") {
    val theme = LocalThemeState.current
    val menuOpen = remember { mutableStateOf(false) }
    Box {
        InfraIconButton(
            icon = AppIcon.More,
            description = stringResource(R.string.act_more),
            tint = theme.inkColor,
            onClick = { menuOpen.value = true },
            busy = busy,
            tag = tag
        )
        AppDropdownMenu(expanded = menuOpen.value, onDismissRequest = { menuOpen.value = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(action.labelRes),
                            fontSize = DsFont.Body,
                            color = when {
                                !action.enabled -> theme.mutedColor.copy(alpha = 0.5f)
                                action.danger -> theme.dangerTextColor
                                else -> theme.inkColor
                            }
                        )
                    },
                    enabled = action.enabled,
                    onClick = { menuOpen.value = false; action.run() },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

/**
 * The one compact controls row of a section: search field,
 * filter icon (badged with the active count) and add icon. The expanded
 * filter panel itself renders below this row, owned by the caller.
 * [filterActiveCount] null means the section has no filters; [showSearch]
 * false keeps only the trailing icons (e.g. create-only access).
 */
@Composable
internal fun InfraSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    showSearch: Boolean = true,
    filterActiveCount: Int? = null,
    filterTag: String? = null,
    onToggleFilters: (() -> Unit)? = null,
    onAdd: (() -> Unit)? = null,
    addLabel: String = "",
    // Section tools (Reconnect All Nodes, Reality Scan) live in this row's
    // overflow; there is no section title row to host them any more.
    overflowActions: List<InfraRowAction> = emptyList(),
    overflowBusy: Boolean = false,
    overflowTag: String = "infra_section_overflow"
) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        if (showSearch) {
            PGSearchBar(
                query = query, onQueryChange = onQueryChange, placeholder = placeholder,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (filterActiveCount != null && onToggleFilters != null) {
            InfraIconButton(
                icon = AppIcon.Filter,
                description = if (filterActiveCount > 0) {
                    stringResource(R.string.infra_filters_summary, filterActiveCount)
                } else {
                    stringResource(R.string.infra_filters_none)
                },
                tint = if (filterActiveCount > 0) theme.accentTextColor else theme.mutedColor,
                onClick = onToggleFilters,
                badgeCount = filterActiveCount,
                tag = filterTag?.let { "${it}_toggle" }
            )
        }
        if (onAdd != null) InfraIconButton(
            icon = AppIcon.Add,
            description = addLabel,
            tint = theme.accentTextColor,
            onClick = onAdd
        )
        if (overflowActions.isNotEmpty()) InfraOverflowButton(
            actions = overflowActions, busy = overflowBusy, tag = overflowTag
        )
    }
}

/** یک اکشنِ نوارِ گروهی: برچسبِ کامل برای منو/صفحه‌خوان، کپشنِ کوتاه زیر آیکون. */
internal data class InfraBulkAction(
    val label: String,
    val icon: AppIcon,
    val caption: String,
    val danger: Boolean = false,
    val onClick: () -> Unit
)

/** پیش‌نمایشِ آیتم‌های اثرپذیر در تأییدِ گروهی — هم‌الگوی bulk preview کاربران:
 * چند نامِ اول + «… و N مورد دیگر»، تا تأیید کور نباشد. */
@Composable
internal fun infraBulkPreview(names: List<String>): String {
    if (names.isEmpty()) return ""
    val shown = names.take(5).joinToString("، ")
    val more = if (names.size > 5) stringResource(R.string.infra_bulk_more_fmt, names.size - 5) else ""
    return "\n\n" + stringResource(R.string.infra_bulk_affected_fmt, shown + more)
}

/**
 * نوارِ عملیاتِ گروهی — هم‌الگوی BulkActionsBar کاربران (یکدست‌سازی ۳ب):
 * کپسولِ شناور با شمارش، توگلِ همه/هیچ‌کدام، اکشن‌های آیکون+کپشن و سرریزِ
 * «بیشتر» برای بقیه؛ جای قبلیِ چیپ‌های متنیِ ۳۶dpیِ اسکرولی که سربرگ را
 * می‌پوشاند و انتخابِ همه نداشت. صدا‌کننده آن را مثل کاربران با فاصلهٔ
 * بالای صفحه می‌نشاند، نه چسبیده به سربرگ.
 */
@Composable
internal fun InfraBulkBar(
    count: Int,
    actions: List<InfraBulkAction>,
    busy: Boolean,
    allSelected: Boolean,
    onSelectAllToggle: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeState.current
    com.mrm.pgmanager.ui.components.SelectionActionsBar(
        count = count, busy = busy, allSelected = allSelected,
        onSelectAll = onSelectAllToggle, onClear = onClose, modifier = modifier,
        actions = actions.map { action ->
            com.mrm.pgmanager.ui.components.SelectionAction(
                label = action.label, icon = action.icon, caption = action.caption,
                tint = if (action.danger) theme.dangerTextColor else theme.accentIconColor,
                onClick = action.onClick
            )
        }
    )
}

/** دکمهٔ ابزاریِ آرامِ سربرگ (Reconnect All / Reality Scan): ردیفِ متنیِ
 * هم‌عرضِ محتوا، نه دکمهٔ تمام‌عرضی که با اکشنِ اصلی رقابت کند. */
@Composable
internal fun InfraUtilityButton(
    label: String,
    icon: AppIcon,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        Modifier.heightIn(min = 48.dp).clip(DsRadius.Md)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = DsSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(
            icon, size = 16.dp,
            tint = if (enabled) theme.accentIconColor else theme.mutedColor.copy(alpha = 0.5f)
        )
        Text(
            label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
            color = if (enabled) theme.accentTextColor else theme.mutedColor.copy(alpha = 0.5f),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** سربرگِ استانداردِ ویرایشگرهای زیرساخت — هم‌قالبِ ویرایشگرِ کاربر:
 * کاشیِ آیکون + عنوان + زیرعنوان + PGCloseButton. */
@Composable
internal fun InfraEditorHeader(
    icon: AppIcon,
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    closeEnabled: Boolean = true,
    closeTag: String? = null,
    modifier: Modifier = Modifier,
    page: Boolean = false,
    onCloseSheet: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    Row(
        modifier.fillMaxWidth().background(theme.cardSurfaceColor)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        // برگشتِ صفحه در لبهٔ شروع است (عینِ PGPageHeader)؛ AppIcon.Prev
        // AutoMirrored است، پس شورون در RTL/LTR هر دو رو به بیرون/عقب است.
        // در لبهٔ پایانی شورون رو به داخل اشاره می‌کرد. بستنِ شیت (X) پایانی می‌ماند.
        if (page) {
            com.mrm.pgmanager.ui.components.PGBackButton(
                onClick = onClose, enabled = closeEnabled,
                modifier = if (closeTag != null) Modifier.testTag(closeTag) else Modifier
            )
        }
        Box(
            Modifier.size(28.dp).clip(DsRadius.Sm).background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(icon, tint = theme.mutedColor, size = 14.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
            Text(
                title, fontSize = DsFont.Base, fontWeight = FontWeight.Bold, color = theme.inkColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (subtitle.isNotBlank()) Text(
                subtitle, fontSize = DsFont.Caption, color = theme.mutedColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (!page || onCloseSheet != null) {
            PGCloseButton(
                onClick = onCloseSheet ?: onClose, enabled = closeEnabled,
                modifier = if (closeTag != null) Modifier.testTag(closeTag) else Modifier
            )
        }
    }
}

/** فوترِ استانداردِ ویرایشگر: لغوِ شبحی ۰٫۳۵ / ذخیرهٔ اصلی ۰٫۶۵. */
@Composable
internal fun InfraEditorFooter(
    cancelLabel: String,
    saveLabel: String,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean = true,
    saving: Boolean = false,
    busy: Boolean = saving,
    cancelTag: String? = null,
    saveTag: String? = null,
    modifier: Modifier = Modifier,
    userFormStyle: Boolean = false,
    saveIcon: AppIcon? = null,
    floating: Boolean = false
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = if (userFormStyle) DsSpacing.Card else DsSpacing.Xl, vertical = DsSpacing.Md),
        horizontalArrangement = Arrangement.spacedBy(if (userFormStyle) DsSpacing.Sm else DsSpacing.Md)
    ) {
        val cancelModifier = Modifier.weight(0.35f)
            .then(if (cancelTag != null) Modifier.testTag(cancelTag) else Modifier)
        if (userFormStyle) PGSecondaryButton(cancelLabel, onClick = onCancel, enabled = !busy, modifier = cancelModifier.then(
            if (floating) Modifier.background(LocalThemeState.current.dialogBgColor, DsRadius.Full) else Modifier
        ))
        else PGTextButton(
            cancelLabel, onClick = onCancel, enabled = !busy,
            modifier = cancelModifier
        )
        PGPrimaryButton(
            saveLabel, onClick = onSave, icon = saveIcon, adorned = !userFormStyle,
            enabled = saveEnabled && !busy, loading = saving,
            modifier = Modifier.weight(0.65f)
                .then(if (saveTag != null) Modifier.testTag(saveTag) else Modifier)
        )
    }
}

/**
 * برچسبِ بالای فیلدهای فرم — همان صدای HostEditorLabel (Body/SemiBold/ink)
 * تا همهٔ برچسب‌های فرمِ اپ یک لحن داشته باشند؛ قبلاً Caption/Medium/muted
 * بود و کنارِ فیلدها گم می‌شد.
 */
@Composable
internal fun InfraFieldLabel(text: String, color: Color? = null) {
    Text(
        text, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
        color = color ?: LocalThemeState.current.inkColor
    )
}

/** متنِ خطای زیرِ فیلد — جفتِ برچسبِ قرمز در اعتبارسنجیِ هر فیلد. */
@Composable
internal fun InfraFieldError(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold,
        color = LocalThemeState.current.dangerTextColor,
        modifier = modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }
    )
}

/**
 * Field error with animated arrival/departure: expand/fade in when
 * validation fails, shrink/fade out when it is fixed, instead of
 * the form jumping by one line in a single frame. The leaving text
 * is retained for the exit; semantics clear while leaving so
 * TalkBack does not re-announce a fixed error. Reduce-motion
 * collapses both to instant (DsTransition durations are zero).
 */
@Composable
internal fun AnimatedInfraFieldError(text: String?) {
    var retained by remember { mutableStateOf(text) }
    SideEffect { if (text != null) retained = text }
    DsBannerSlot(
        visible = text != null,
        enter = DsTransition.expandEnter,
        exit = DsTransition.expandExit
    ) {
        InfraFieldError(
            text ?: retained.orEmpty(),
            modifier = if (text == null) Modifier.clearAndSetSemantics {} else Modifier
        )
    }
}

/**
 * نوارِ پیامِ درون‌خطی (موفقیت/خطا) برای بخش‌هایی که Scaffold و pull-to-refresh
 * ندارند. `onClose` فقط برای خطا معنا دارد تا کاربر بتواند ببنددش.
 */
@Composable
internal fun InfraBanner(
    text: String,
    success: Boolean,
    modifier: Modifier = Modifier,
    closeEnabled: Boolean = true,
    onClose: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    // برچسب باید بیرون از `semantics {}` خوانده شود؛ آن لامبدا @Composable نیست.
    val closeLabel = stringResource(R.string.cd_close)
    val color = if (success) DsSemantic.Success else DsSemantic.Danger
    // Banner text must clear AA on its own tinted surface in both themes:
    // raw Danger/Success on the 12% tint does not, so derive readable text.
    val bannerBg = color.copy(0.12f).compositeOver(theme.backgroundColor)
    val textColor = Color(WcagContrast.forTextOn(color.toArgb(), bannerBg.toArgb()))
    Row(
        modifier.fillMaxWidth().clip(DsRadius.Md).background(color.copy(0.12f))
            .border(BorderStroke(DsBorder.Hairline, color.copy(0.26f)), DsRadius.Md)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(
            if (success) AppIcon.CheckCircle else AppIcon.Warning,
            tint = textColor, size = 14.dp
        )
        Text(
            text, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
            // Announced when it arrives (toast/error), without merging
            // the close button into the text semantics.
            modifier = Modifier.weight(1f).semantics {
                liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
            }
        )
        if (onClose != null) Box(
            Modifier.size(48.dp).clip(DsRadius.Md)
                .clickable(enabled = closeEnabled, role = Role.Button) { onClose() }
                .semantics { contentDescription = closeLabel },
            contentAlignment = Alignment.Center
        ) { RoundedAppIcon(AppIcon.Close, tint = textColor, size = 16.dp) }
    }
}

/**
 * [InfraBanner] with animated arrival/departure for a nullable
 * message: expand/fade/slide in, shrink/fade out (instant under
 * reduce-motion), including the auto-dismissed toasts that used to
 * vanish in one frame after 2.2s. The leaving text/tone are
 * retained for the exit, the close button disables and semantics
 * clear while leaving, and the slot leaves composition after the
 * exit so no phantom spacing remains in the parent column.
 *
 * [topSpacing]/[bottomSpacing] ride inside the animated height for
 * headers whose column arrangement was removed so the gap itself
 * grows/shrinks with the banner instead of stepping.
 */
@Composable
internal fun AnimatedInfraBanner(
    text: String?,
    success: Boolean,
    modifier: Modifier = Modifier,
    topSpacing: Dp = 0.dp,
    bottomSpacing: Dp = 0.dp,
    onClose: (() -> Unit)? = null
) {
    var retainedText by remember { mutableStateOf(text) }
    var retainedSuccess by remember { mutableStateOf(success) }
    SideEffect {
        if (text != null) {
            retainedText = text
            retainedSuccess = success
        }
    }
    val currentOnClose by rememberUpdatedState(onClose)
    DsBannerSlot(visible = text != null, modifier = modifier) {
        Column {
            if (topSpacing > 0.dp) Spacer(Modifier.height(topSpacing))
            InfraBanner(
                text = text ?: retainedText.orEmpty(),
                success = if (text != null) success else retainedSuccess,
                modifier = if (text == null) Modifier.clearAndSetSemantics {} else Modifier,
                closeEnabled = text != null,
                onClose = if (onClose != null) ({ currentOnClose?.invoke() }) else null
            )
            if (bottomSpacing > 0.dp) Spacer(Modifier.height(bottomSpacing))
        }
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
internal class InfraRowAction(
    val labelRes: Int, val danger: Boolean = false, val enabled: Boolean = true,
    val run: () -> Unit
)

/**
 * پیکربندیِ خانه‌های ابتدای ردیف — سرتیتر و هر ردیف **همین** را می‌گیرند
 * تا ستون‌ها هم‌تراز بمانند. دستگیره فقط وقتی درگ واقعاً فعال است خانه
 * می‌گیرد (بیش از یک آیتم، بدونِ جست‌وجو/فیلتر/انتخاب)؛ خانهٔ خالیِ ۴۸dp
 * وقتی جابه‌جایی ممکن نیست حفرهٔ مرده است. [dot] برای بخش‌هایی که وضعیتِ
 * زنده ندارند (کور/قالب) خاموش است تا نقطهٔ خیالی جا نگیرد.
 */
internal data class InfraSlots(
    val grip: Boolean = false, val selection: Boolean = false, val dot: Boolean = true
)

private val InfraGripSlot = 48.dp
private val InfraDotSlot = 12.dp
private val InfraActionSlot = 48.dp

/** عرضِ خانهٔ آغازین: مربعِ تیک (۳۰) و/یا نقطهٔ وضعیت (۱۲) با فاصلهٔ بینشان. */
private fun infraLeadingWidth(slots: InfraSlots): Dp = when {
    slots.selection && slots.dot -> 30.dp + DsSpacing.Sm + InfraDotSlot
    slots.selection -> 30.dp
    slots.dot -> InfraDotSlot
    else -> 0.dp
}

/** Footer/details indent aligning under the name column; zero when no
 * leading slot exists, so no phantom gutter remains. */
private fun infraFooterIndent(slots: InfraSlots): Dp {
    var indent = 0.dp
    if (slots.grip) indent += InfraGripSlot + DsSpacing.Sm
    if (slots.selection || slots.dot) indent += infraLeadingWidth(slots) + DsSpacing.Sm
    return indent
}

/** Column headings reserve exactly the row slots, so columns never shift. */
@Composable
internal fun InfraTableHeader(columns: List<InfraColumn>, slots: InfraSlots = InfraSlots()) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth()
            .padding(start = DsSpacing.Card, end = DsSpacing.Card, bottom = DsSpacing.Xxs),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
        verticalAlignment = Alignment.Bottom
    ) {
        if (slots.grip) Box(Modifier.width(InfraGripSlot))
        if (slots.selection || slots.dot) Box(Modifier.width(infraLeadingWidth(slots)))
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

/** خانهٔ آغازینِ ردیف: دستگیره (اگر در این لحظه فعال است) در خانهٔ رزروشده،
 * بعد مربعِ تیک و نقطهٔ وضعیت کنارِ هم. */
@Composable
private fun InfraLeadingCells(
    slots: InfraSlots,
    dot: Color?,
    dotDescription: String?,
    selected: Boolean?,
    onToggleSelect: (() -> Unit)?,
    dragHandle: (@Composable () -> Unit)?,
    selectionEnabled: Boolean = true,
    itemName: String? = null
) {
    if (slots.grip) {
        Box(Modifier.width(InfraGripSlot), contentAlignment = Alignment.Center) {
            dragHandle?.invoke()
        }
    }
    if (!slots.selection && !slots.dot) return
    Row(
        Modifier.width(infraLeadingWidth(slots)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        if (slots.selection) {
            if (onToggleSelect != null) {
                com.mrm.pgmanager.ui.dialogs.CheckboxIcon(
                    selected = selected == true,
                    onToggle = onToggleSelect,
                    enabled = selectionEnabled,
                    itemName = itemName
                )
            } else {
                Box(Modifier.width(30.dp))
            }
        }
        if (slots.dot) Box(
            Modifier.size(InfraDotSlot).then(
                if (dot != null && dotDescription != null) {
                    Modifier.semantics { contentDescription = dotDescription }
                } else Modifier
            ),
            contentAlignment = Alignment.Center
        ) {
            if (dot != null) Box(Modifier.size(7.dp).clip(DsRadius.Full).background(dsAnimateColor(dot, "infraStatusDot")))
        }
    }
}

/**
 * اسکلتِ بارگذاریِ لیست‌های زیرساخت — با همان هندسهٔ InfraTableRow
 * (پدینگِ کارت، خانهٔ نقطه، ارتفاعِ ردیف، کاشیِ اکشن) تا رسیدنِ داده
 * چیدمان را نپراند؛ با «کاهشِ حرکت» ساکن می‌ماند.
 */
@Composable
internal fun InfraSkeletonRows(count: Int = 5, slots: InfraSlots = InfraSlots(), readable: Boolean = false, detailLines: Int = 3, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    // The infinite transition is only built when the shimmer will
    // actually run; under reduce-motion no clock is left running.
    val shimmerAlpha = if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "infraSkeleton").animateFloat(
            initialValue = 0.35f, targetValue = 0.65f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(com.mrm.pgmanager.ui.designsystem.DsDuration.Shimmer),
                androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "alpha"
        )
    }
    val barColor = theme.searchBgColor
    @Composable
    fun Bar(modifier: Modifier, height: androidx.compose.ui.unit.Dp) {
        Box(modifier.height(height).clip(DsRadius.Xs)
            .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) })
    }
    // Leading cells mirror InfraLeadingCells exactly (grip slot, checkbox
    // square, dot) so the name column does not jump when data lands.
    @Composable
    fun Leading() {
        if (slots.grip) Box(Modifier.width(InfraGripSlot))
        if (!slots.selection && !slots.dot) return
        Row(
            Modifier.width(infraLeadingWidth(slots)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            if (slots.selection) Box(
                Modifier.size(30.dp).clip(DsRadius.Sm)
                    .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) }
            )
            if (slots.dot) Box(Modifier.size(InfraDotSlot), contentAlignment = Alignment.Center) {
                Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) })
            }
        }
    }
    val loadingDesc = stringResource(R.string.state_loading)
    Column(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = loadingDesc
            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
    ) {
        repeat(count) {
            if (readable) {
                // InfraReadableRow(fullWidthDetails) geometry: Xs/Sm card
                // padding, name row, then the 2-column detail grid.
                Column(
                    Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                        .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                        .padding(start = DsSpacing.Card, end = DsSpacing.Card,
                            top = DsSpacing.Xs, bottom = DsSpacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                ) {
                    Row(
                        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        Leading()
                        Bar(Modifier.weight(1f).fillMaxWidth(0.55f), 14.dp)
                        Box(Modifier.size(InfraActionSlot), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(36.dp).clip(DsRadius.Sm)
                                .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) })
                        }
                    }
                    repeat(detailLines) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            repeat(2) {
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)
                                ) {
                                    Bar(Modifier.fillMaxWidth(0.5f), 10.dp)
                                    Bar(Modifier.fillMaxWidth(0.8f), 12.dp)
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                        .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                        .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Xxs)
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    Leading()
                    Bar(Modifier.weight(1f).fillMaxWidth(0.45f), 12.dp)
                    Bar(Modifier.weight(0.78f), 10.dp)
                    Box(Modifier.size(InfraActionSlot), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(36.dp).clip(DsRadius.Sm)
                            .drawBehind { drawRect(barColor.copy(alpha = shimmerAlpha.value)) })
                    }
                }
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
    dotDescription: String? = null,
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
    selectionEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    // دستگیرهٔ درگ برای جابه‌جاییِ ردیف در فهرست (جایگزینِ دیالوگِ ترتیب).
    dragHandle: (@Composable () -> Unit)? = null,
    slots: InfraSlots? = null
) {
    val theme = LocalThemeState.current
    val effectiveSlots = slots ?: InfraSlots(
        grip = dragHandle != null, selection = onToggleSelect != null
    )
    Column(
        modifier.fillMaxWidth().clip(DsRadius.Lg)
            .background(dsAnimateColor(if (selected == true) theme.accentPrimary.copy(alpha = 0.12f) else theme.cardSurfaceColor, "infraSelectionBackground"))
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(if (onEdit != null) Modifier.clickable(role = Role.Button) { onEdit() } else Modifier)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Xxs)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            InfraLeadingCells(effectiveSlots, dot, dotDescription, selected, onToggleSelect, dragHandle, selectionEnabled, itemName = name)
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
            val indent = infraFooterIndent(effectiveSlots)
            Box(Modifier.fillMaxWidth().padding(start = indent, bottom = DsSpacing.Xs)) {
                footer()
            }
        }
    }
}

/** یک خطِ برچسب‌دار در ردیفِ خوانای باریک. */
internal data class InfraInfoLine(
    val label: String,
    val value: String,
    val tag: String? = null,
    val technical: Boolean = true
)

/**
 * ردیفِ خوانای صفحهٔ باریک (<۵۶۰dp) — همان درمانی که هاست‌ها داشتند، حالا
 * برای نود/کور/قالب هم: نام در سر، هر مقدار با برچسبِ خودش زیرش، به‌جای
 * فشردنِ ستون‌های جدول در عرضِ گوشی.
 */
@Composable
internal fun InfraReadableRow(
    name: String,
    lines: List<InfraInfoLine>,
    dot: Color? = null,
    dotDescription: String? = null,
    muted: Boolean = false,
    busy: Boolean = false,
    actions: List<InfraRowAction> = emptyList(),
    onEdit: (() -> Unit)? = null,
    selected: Boolean? = null,
    onToggleSelect: (() -> Unit)? = null,
    selectionEnabled: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = null,
    slots: InfraSlots? = null,
    nameTag: String? = null,
    rowTag: String? = null,
    fullWidthDetails: Boolean = false,
    // Status chip beside the name (e.g. Connected) instead of a duplicate
    // Status detail row under it.
    statusChip: String? = null,
    statusChipColor: Color? = null,
    // Detail lines as a uniform 2-column grid instead of stacked rows.
    detailsGrid: Boolean = false,
    footer: (@Composable () -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val effectiveSlots = slots ?: InfraSlots(
        grip = dragHandle != null, selection = onToggleSelect != null
    )
    Column(
        Modifier.fillMaxWidth()
            .then(if (rowTag != null) Modifier.testTag(rowTag) else Modifier)
            .clip(DsRadius.Lg)
            .background(dsAnimateColor(if (selected == true) theme.accentPrimary.copy(alpha = 0.12f) else theme.cardSurfaceColor, "infraSelectionBackground"))
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(if (onEdit != null) Modifier.clickable(role = Role.Button) { onEdit() } else Modifier)
            .padding(start = DsSpacing.Card, end = DsSpacing.Card, top = if (fullWidthDetails) DsSpacing.Xs else DsSpacing.Xxs,
                bottom = if (fullWidthDetails) DsSpacing.Sm else DsSpacing.Sm),
        // The 48dp menu slot already leaves air under the name, so the
        // full-width card needs no extra header-to-details gap.
        verticalArrangement = Arrangement.spacedBy(if (fullWidthDetails) 0.dp else DsSpacing.Xxs)
    ) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            // Leading slots come from [slots]: the grip slot exists only
            // while drag-reorder is actually active, never as a dead hole.
            InfraLeadingCells(effectiveSlots, dot, dotDescription, selected, onToggleSelect, dragHandle, selectionEnabled, itemName = name)
            Text(
                name,
                modifier = Modifier.weight(1f)
                    .then(if (nameTag != null) Modifier.testTag(nameTag) else Modifier),
                fontSize = if (fullWidthDetails) DsFont.Base else DsFont.BodyLg,
                lineHeight = if (fullWidthDetails) 20.sp else 18.sp, fontWeight = FontWeight.SemiBold,
                color = if (muted) theme.mutedColor else theme.inkColor,
                textAlign = PGStartAlign()
            )
            if (statusChip != null) PGBadge(
                statusChip,
                color = statusChipColor ?: theme.accentPrimary
            )
            if (!fullWidthDetails || busy || actions.isNotEmpty()) InfraRowActions(busy = busy, actions = actions)
        }
        val indent = infraFooterIndent(effectiveSlots)
        Column(
            Modifier.fillMaxWidth().padding(start = if (fullWidthDetails) 0.dp else indent, end = DsSpacing.Xs),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            if (detailsGrid) InfraInfoGrid(lines)
            else lines.forEach { line -> InfraInfoLineRow(line, readable = fullWidthDetails) }
            footer?.invoke()
        }
    }
}

/**
 * Uniform 2-column detail grid: every label Caption/muted, every value
 * BodyLg/ink — no detail (Upload/Download included) renders in a smaller
 * font than its neighbours. An odd last cell keeps its half width.
 */
@Composable
internal fun InfraInfoGrid(lines: List<InfraInfoLine>) {
    val theme = LocalThemeState.current
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        lines.chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                pair.forEach { line ->
                    // No label-to-value gap: the line heights below
                    // already carry the leading between the two texts.
                    Column(Modifier.weight(1f)) {
                        // Both texts fill the cell width: a wrap-content
                        // label's paragraph is still measured at the full
                        // cell width, so its layout size (glyph width)
                        // disagrees with the paragraph width and reports
                        // visual overflow for a fully visible label.
                        // Filling also keeps label/value start edges on
                        // the cell edge in both directions.
                        Text(
                            line.label, fontSize = DsFont.Caption, lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold, color = theme.mutedColor,
                            textAlign = PGStartAlign(),
                            modifier = Modifier.fillMaxWidth().then(
                                if (line.tag != null) {
                                    Modifier.testTag("${line.tag}_label")
                                } else Modifier
                            )
                        )
                        Text(
                            line.value, fontSize = DsFont.BodyLg, lineHeight = 16.sp,
                            color = theme.inkColor, textAlign = PGStartAlign(),
                            style = if (line.technical) {
                                androidx.compose.ui.text.TextStyle(
                                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                )
                            } else {
                                androidx.compose.ui.text.TextStyle()
                            },
                            modifier = Modifier.fillMaxWidth().then(
                                if (line.tag != null) Modifier.testTag(line.tag) else Modifier
                            )
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun InfraInfoLineRow(line: InfraInfoLine, readable: Boolean = false) {
    val theme = LocalThemeState.current
    // Match the paragraph and layout widths, while preserving value space at normal text sizes.
    val baseLabelWidth = if (readable) 84f else 54f
    val labelWidth = (baseLabelWidth * androidx.compose.ui.platform.LocalDensity.current.fontScale)
        .coerceIn(baseLabelWidth, if (readable) 132f else 96f).dp
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Text(
            "${line.label}:", fontSize = if (readable) DsFont.Body else DsFont.Small, lineHeight = if (readable) 20.sp else 16.sp, color = theme.mutedColor,
            modifier = Modifier.width(labelWidth).alignByBaseline()
                .then(if (line.tag != null) Modifier.testTag("${line.tag}_label") else Modifier),
            textAlign = PGStartAlign()
        )
        Text(
            line.value,
            modifier = Modifier.weight(1f).alignByBaseline()
                .then(if (line.tag != null) Modifier.testTag(line.tag) else Modifier),
            fontSize = if (readable) DsFont.BodyLg else DsFont.Caption, lineHeight = if (readable) 20.sp else 16.sp, color = theme.inkColor,
            style = if (line.technical) {
                androidx.compose.ui.text.TextStyle(
                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                )
            } else {
                androidx.compose.ui.text.TextStyle()
            },
            textAlign = PGStartAlign()
        )
    }
}

/** Preserve the same menu and busy slot in both table and narrow-screen rows. */
@Composable
internal fun InfraRowActions(busy: Boolean, actions: List<InfraRowAction>) {
    val theme = LocalThemeState.current
    val menuOpen = remember { mutableStateOf(false) }
    Box(Modifier.size(InfraActionSlot), contentAlignment = Alignment.Center) {
        if (busy) {
            MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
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
                                    color = if (action.danger) theme.dangerTextColor else theme.inkColor
                                )
                            },
                            enabled = action.enabled,
                            onClick = { menuOpen.value = false; action.run() },
                            modifier = Modifier.heightIn(min = 48.dp)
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
    private var preDragOrder: List<Any> = emptyList()

    private var indexOfKey: (Any) -> Int = { -1 }
    private var keyAt: (Int) -> Any = { }
    private var count: () -> Int = { 0 }
    private var onMove: (Int, Int) -> Unit = { _, _ -> }
    private var onDrop: () -> Unit = {}
    /** True while the drop-save request is in flight; grips stop accepting drags/moves. */
    var locked by mutableStateOf(false)
        private set

    /** هر بار با لامبداهای تازه صدا زده می‌شود تا فهرستِ جاری خوانده شود. */
    fun bind(
        indexOfKey: (Any) -> Int,
        keyAt: (Int) -> Any,
        count: () -> Int,
        onMove: (Int, Int) -> Unit,
        onDrop: () -> Unit,
        locked: Boolean = false
    ) {
        this.indexOfKey = indexOfKey
        this.keyAt = keyAt
        this.count = count
        this.onMove = onMove
        this.onDrop = onDrop
        this.locked = locked
    }

    fun canMove(key: Any, delta: Int): Boolean {
        if (locked) return false
        val from = indexOfKey(key)
        return from >= 0 && from + delta in 0 until count()
    }

    /** جابه‌جاییِ یک‌پله‌ای برای کنش‌های دسترس‌پذیریِ دستگیره (بالا/پایین). */
    fun moveBy(key: Any, delta: Int) {
        if (locked) return
        val from = indexOfKey(key)
        val to = from + delta
        if (from < 0 || to !in 0 until count()) return
        onMove(from, to)
        onDrop()
    }

    fun itemModifier(key: Any): Modifier = Modifier
        .onSizeChanged { heights[key] = it.height }
        .then(
            if (draggingKey == key) Modifier.zIndex(2f)
                .offset { IntOffset(0, dragDelta.roundToInt()) }
            else Modifier
        )

    fun handleModifier(key: Any): Modifier = if (locked) Modifier else Modifier.pointerInput(key) {
        // فقط عمودی: جابه‌جاییِ ردیف ذاتاً عمودی است و کشیدنِ افقی باید به
        // پیجرِ تب‌ها برسد، نه اینکه دستگیره آن را ببلعد.
        detectVerticalDragGestures(
            onDragStart = {
                draggingKey = key
                dragDelta = 0f
                moved = false
                preDragOrder = (0 until count()).map { keyAt(it) }
            },
            onDragEnd = {
                draggingKey = null
                dragDelta = 0f
                if (moved) onDrop()
                moved = false
                preDragOrder = emptyList()
            },
            onDragCancel = {
                // A cancelled drag never reached onDrop, so the live
                // reorder must revert to the pre-drag order instead of
                // silently keeping an unsaved arrangement.
                if (moved) restoreDragOrder(preDragOrder, indexOfKey, count, onMove)
                draggingKey = null
                dragDelta = 0f
                moved = false
                preDragOrder = emptyList()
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

/**
 * Reverts a live reorder to [snapshot] via remove/insert moves. No-op when
 * the list changed size or lost a key mid-drag (a refresh owns it then).
 */
internal fun restoreDragOrder(
    snapshot: List<Any>,
    indexOfKey: (Any) -> Int,
    count: () -> Int,
    onMove: (Int, Int) -> Unit
) {
    if (snapshot.size != count()) return
    if (snapshot.any { indexOfKey(it) < 0 }) return
    snapshot.forEachIndexed { target, key ->
        val current = indexOfKey(key)
        if (current != target) onMove(current, target)
    }
}

@Composable
internal fun rememberDragReorder(): DragReorderController = remember { DragReorderController() }

/** دستگیرهٔ درگِ ردیف: هدفِ لمسیِ کاملِ ۴۸dp با آیکنِ باریکِ بصری؛
 * کنش‌های «جابه‌جایی به بالا/پایین» برای صفحه‌خوان هم دارد. */
@Composable
internal fun ReorderGripHandle(
    modifier: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    canMoveUp: Boolean = true,
    canMoveDown: Boolean = true,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    val moveUpLabel = stringResource(R.string.st_node_move_up)
    val moveDownLabel = stringResource(R.string.st_node_move_down)
    Box(
        modifier.size(48.dp)
            // A tap on the grip is inert: consume it so it cannot fall
            // through to the row's click and open the editor. Drags past
            // touch slop cancel this tap detector and reorder as before.
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .semantics {
                if (enabled && (onMoveUp != null || onMoveDown != null)) {
                    customActions = buildList {
                        if (canMoveUp) onMoveUp?.let { add(CustomAccessibilityAction(moveUpLabel) { it(); true }) }
                        if (canMoveDown) onMoveDown?.let { add(CustomAccessibilityAction(moveDownLabel) { it(); true }) }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        RoundedAppIcon(
            icon = AppIcon.Menu,
            contentDescription = stringResource(R.string.cd_drag_reorder),
            tint = if (enabled) theme.mutedColor else theme.mutedColor.copy(alpha = 0.4f),
            size = 18.dp
        )
    }
}

/** Long server errors must not push the editor's actions out of a short IME viewport. */
@Composable
internal fun InfraEditorError(
    message: String,
    modifier: Modifier = Modifier,
    maxHeight: androidx.compose.ui.unit.Dp = 80.dp
) {
    val theme = LocalThemeState.current
    Text(message, modifier = modifier.fillMaxWidth().heightIn(max = maxHeight)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Xs)
        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
        color = androidx.compose.ui.graphics.Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.forTextOn(
            DsSemantic.Danger.toArgb(), theme.dialogBgColor.toArgb())))
}
