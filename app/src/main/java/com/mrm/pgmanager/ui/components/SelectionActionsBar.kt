package com.mrm.pgmanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsTransition
import com.mrm.pgmanager.ui.theme.LocalThemeState

/** The Users selection capsule is the single presentation contract for bulk actions. */
internal data class SelectionAction(
    val label: String,
    val icon: AppIcon,
    val tint: Color,
    val caption: String = label,
    val onClick: () -> Unit
)

@Composable
internal fun BoxScope.SelectionBarOverlay(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.TopCenter)
            .padding(horizontal = DsSpacing.Screen, vertical = 64.dp),
        enter = DsTransition.bannerEnter, exit = DsTransition.bannerExit
    ) { content() }
}

/** Same count/dividers/select-all/actions/More/clear in every inventory, including Users.
 * Narrow windows and large fonts move actions into More rather than clipping targets.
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
        val targetWidth = (48.dp * fontScale).coerceAtMost(72.dp)
        // Reserve count, padding, dividers, Select All, More and Clear before actions.
        val capacity = ((maxWidth.value - 112.dp.value * fontScale - 3 * targetWidth.value)
            / (targetWidth.value + 6.dp.value))
            .toInt().coerceIn(0, actions.size)
        val inline = actions.take(capacity)
        val overflow = actions.drop(capacity) + menuActions
        Row(
            Modifier.widthIn(max = maxWidth).clip(DsRadius.Full)
                .background(theme.cardSurfaceColor)
                .border(BorderStroke(1.dp, theme.borderColor), DsRadius.Full)
                .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            Text(stringResource(R.string.selected_count, count),
                modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.width(1.dp).height(16.dp).background(theme.borderColor))
            SelectionBarAction(AppIcon.Users, theme.inkColor,
                stringResource(if (allSelected) R.string.cc_select_none else R.string.cc_select_all),
                stringResource(if (allSelected) R.string.cc_deselect_all else R.string.cc_select_all),
                !busy, targetWidth, onSelectAll)
            inline.forEach { action ->
                SelectionBarAction(action.icon, action.tint, action.caption, action.label, !busy, targetWidth, action.onClick)
            }
            if (overflow.isNotEmpty()) Box {
                SelectionBarAction(AppIcon.More, theme.inkColor, stringResource(R.string.cc_more),
                    stringResource(R.string.cc_more), !busy, targetWidth, { expanded = true })
                AppDropdownMenu(expanded = expanded && !busy, onDismissRequest = { expanded = false }) {
                    overflow.forEach { action ->
                        DropdownMenuItem(
                            text = { Text(action.label, fontSize = DsFont.BodyLg, color = action.tint) },
                            leadingIcon = { RoundedAppIcon(action.icon, tint = action.tint, size = 18.dp) },
                            enabled = !busy,
                            onClick = { expanded = false; if (!busy) action.onClick() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            Box(Modifier.width(1.dp).height(16.dp).background(theme.borderColor))
            SelectionBarAction(AppIcon.Close, theme.inkColor, "", stringResource(R.string.cd_clear_selection),
                !busy, 48.dp, onClear)
        }
    }
}

@Composable
private fun SelectionBarAction(
    icon: AppIcon, tint: Color, caption: String, label: String, enabled: Boolean,
    width: androidx.compose.ui.unit.Dp, action: () -> Unit
) {
    Column(Modifier.width(width).heightIn(min = 48.dp).clip(DsRadius.Lg)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .semantics { contentDescription = label }.padding(vertical = DsSpacing.Xs),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val color = if (enabled) tint else tint.copy(alpha = 0.5f)
        RoundedAppIcon(icon, tint = color, size = 16.dp)
        if (caption.isNotEmpty()) Text(caption, fontSize = DsFont.Micro, fontWeight = FontWeight.Medium,
            color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = DsSpacing.Xxs))
    }
}
