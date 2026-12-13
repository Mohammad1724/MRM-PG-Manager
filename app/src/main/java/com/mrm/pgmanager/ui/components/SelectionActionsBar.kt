package com.mrm.pgmanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsTransition
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState

/** The Users selection capsule is the single presentation contract for bulk actions. */
internal data class SelectionAction(
    val label: String,
    val icon: AppIcon,
    val tint: Color,
    val caption: String = label,
    /** More-menu group; a divider is drawn between consecutive groups. */
    val group: Int = 0,
    val onClick: () -> Unit
)

@Composable
internal fun BoxScope.SelectionBarOverlay(visible: Boolean, inHeader: Boolean = false, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.TopCenter)
            .then(if (inHeader) Modifier.padding(top = DsSpacing.Lg)
                else Modifier.padding(horizontal = DsSpacing.Md, vertical = 64.dp)),
        enter = DsTransition.bannerEnter, exit = DsTransition.bannerExit
    ) { content() }
}

/** Same count/dividers/select-all/actions/More/clear in every inventory, including Users.
 *
 * Geometry: every column is a full 48dp touch target and columns never shrink
 * or overlap — actions overflow into More instead. That fits a 360dp phone
 * (344dp inside the overlay padding) with four inline actions only because the
 * chrome gave up its width: the count is a floating badge on the capsule's
 * top edge instead of a row column, capsule padding is 4dp, gaps are zero and
 * the dividers are hairlines drawn inside the All/Clear columns rather than
 * layout boxes. 7 columns x 48dp + 2 x 4dp padding = 344dp exactly.
 * Large fonts widen the minimum column so captions overflow into More rather
 * than truncating; captions may wrap to two lines (e.g. غیرفعال‌سازی breaks at
 * its ZWNJ) before any ellipsis.
 *
 * Busy disables the mutating actions and More, but never All/None or Clear:
 * the captured ids of an in-flight (possibly offline-queued) action are
 * unaffected by changing the selection, so freezing those two would only trap
 * the user behind a queue they cannot see the end of.
 */
@Composable
internal fun SelectionActionsBar(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    actions: List<SelectionAction>,
    menuActions: List<SelectionAction> = emptyList(),
    busy: Boolean = false,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeState.current
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { if (busy) expanded = false }
    BoxWithConstraints(modifier.testTag("selection_bar")) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        // 48dp floor at fs1.0, growing with font scale so large text moves
        // actions into More (wider columns) instead of crushing captions.
        val minColumn = 48.dp * (1f + 0.35f * (fontScale - 1f))
        var capacity = 0
        var columnWidth = 48.dp
        for (n in actions.size downTo 0) {
            val more = n < actions.size || menuActions.isNotEmpty()
            val columns = n + 2 + if (more) 1 else 0
            val available = (maxWidth - DsSpacing.Xs * 2) / columns
            if (available >= minColumn || n == 0) {
                capacity = n
                columnWidth = available.coerceAtLeast(48.dp)
                break
            }
        }
        val inline = actions.take(capacity)
        // Overflowed inline actions form their own first menu group (-1), so a
        // divider separates them from the caller's grouped menu actions.
        val overflow = actions.drop(capacity).map { it.copy(group = -1) } + menuActions
        val barMaxWidth = maxWidth
        Box {
            Row(
                Modifier.widthIn(max = barMaxWidth).animateContentSize(DsAnim.normal())
                    .shadow(8.dp, DsRadius.Full)
                    .clip(DsRadius.Full)
                    .background(theme.cardSurfaceColor)
                    .border(BorderStroke(1.dp, theme.borderColor), DsRadius.Full)
                    // Participate in hit testing so blank chrome blocks siblings behind it,
                    // but never consume the events the child click detectors are tracking.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent()
                        }
                    }
                    .padding(horizontal = DsSpacing.Xs, vertical = DsSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionBarAction(AppIcon.Users, theme.inkColor,
                    stringResource(if (allSelected) R.string.cc_unselect_shown else R.string.all),
                    stringResource(if (allSelected) R.string.cc_unselect_shown else R.string.cc_select_shown),
                    enabled = true, width = columnWidth, dividerAfter = true, action = onSelectAll)
                inline.forEach { action ->
                    SelectionBarAction(action.icon, action.tint, action.caption, action.label,
                        enabled = !busy, width = columnWidth, action = action.onClick)
                }
                if (overflow.isNotEmpty()) Box {
                    SelectionBarAction(AppIcon.More, theme.inkColor, stringResource(R.string.cc_more),
                        stringResource(R.string.cc_more), enabled = !busy, width = columnWidth,
                        action = { expanded = true })
                    AppDropdownMenu(expanded = expanded && !busy, onDismissRequest = { expanded = false }) {
                        overflow.forEachIndexed { index, action ->
                            if (index > 0 && action.group != overflow[index - 1].group) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
                                    color = theme.borderColor
                                )
                            }
                            DropdownMenuItem(
                                // Ink text; the tint lives on the icon tile only.
                                text = { Text(action.label, fontSize = DsFont.BodyLg, color = theme.inkColor) },
                                leadingIcon = {
                                    Box(
                                        Modifier.size(32.dp).clip(DsRadius.Sm)
                                            .background(action.tint.copy(alpha = 0.12f))
                                            .border(BorderStroke(1.dp, action.tint.copy(alpha = 0.26f)), DsRadius.Sm),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        RoundedAppIcon(action.icon, tint = Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.forBorderOn(action.tint.toArgb(), action.tint.copy(alpha = 0.12f).compositeOver(theme.cardSurfaceColor).toArgb())), size = 16.dp)
                                    }
                                },
                                enabled = !busy,
                                onClick = { expanded = false; if (!busy) action.onClick() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                SelectionBarAction(AppIcon.Close, theme.inkColor,
                    stringResource(R.string.cd_clear_selection),
                    stringResource(R.string.cd_clear_selection),
                    enabled = true, width = columnWidth, dividerBefore = true, action = onClear)
            }
            // Count badge: floating on the capsule's top edge so it costs no
            // column width. The full localized label (existing string, digits
            // localized by the resource formatter) wraps its content — no
            // fixed reserve, no ellipsis at large counts. The busy spinner
            // lives here too, so the row geometry never shifts while busy.
            val countDescription = stringResource(R.string.selected_count, com.mrm.pgmanager.utils.localizedCount(count, com.mrm.pgmanager.utils.rememberIsFa()))
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Row(
                Modifier.align(if (rtl) Alignment.TopEnd else Alignment.TopStart)
                    .offset(x = if (rtl) (-DsSpacing.Lg) else DsSpacing.Lg, y = (-12).dp)
                    .zIndex(1f)
                    .shadow(4.dp, DsRadius.Full)
                    .clip(DsRadius.Full)
                    // primaryFill, not the raw accent: onAccent is only
                    // guaranteed AA on the (possibly darkened) fill.
                    .background(theme.primaryFill)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xxs)
                    // Plain semantics, not clearAndSetSemantics: clearing
                    // the badge would erase the busy spinner's semantics
                    // (and its testTag) along with the raw label text,
                    // which is cleared on the Text itself below instead.
                    .semantics {
                        contentDescription = countDescription
                        liveRegion = LiveRegionMode.Polite
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
            ) {
                if (busy) MrmBusyIndicator(
                    color = theme.onAccent, size = 12.dp, strokeWidth = 2.dp,
                    modifier = Modifier.testTag("selection_busy")
                )
                Text(countDescription,
                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.onAccent,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                    modifier = Modifier.clearAndSetSemantics { })
            }
        }
    }
}

@Composable
private fun SelectionBarAction(
    icon: AppIcon, tint: Color, caption: String, label: String, enabled: Boolean,
    width: androidx.compose.ui.unit.Dp,
    dividerBefore: Boolean = false, dividerAfter: Boolean = false,
    action: () -> Unit
) {
    val dividerColor = LocalThemeState.current.borderColor
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(Modifier.width(width).heightIn(min = 48.dp).clip(DsRadius.Lg)
        .drawBehind {
            // Hairline dividers drawn inside the column edge: zero layout
            // width, so they never shrink or shift a touch target.
            val inset = 10.dp.toPx()
            // Before/after are start/end relative: in RTL the trailing edge
            // of the All column is its physical left edge.
            val beforeX = if (rtl) size.width else 0f
            val afterX = if (rtl) 0f else size.width
            if (dividerBefore) drawLine(dividerColor, Offset(beforeX, inset),
                Offset(beforeX, size.height - inset), strokeWidth = 1.dp.toPx())
            if (dividerAfter) drawLine(dividerColor, Offset(afterX, inset),
                Offset(afterX, size.height - inset), strokeWidth = 1.dp.toPx())
        }
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .semantics { contentDescription = label }.padding(vertical = DsSpacing.Xs, horizontal = DsSpacing.Xxs),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        // Caption is 10sp text: raw tints (red/green/amber) fall below AA
        // on the capsule, so derive readable content like PGBadge does.
        val theme = LocalThemeState.current
        val readable = Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.forTextOn(tint.toArgb(), theme.cardSurfaceColor.toArgb()))
        val color = if (enabled) readable else readable.copy(alpha = 0.5f)
        RoundedAppIcon(icon, tint = color, size = 16.dp)
        if (caption.isNotEmpty()) Text(caption, fontSize = DsFont.Micro, lineHeight = 11.sp,
            fontWeight = FontWeight.Medium,
            color = color, maxLines = 2, softWrap = true, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = DsSpacing.Xxs))
    }
}
