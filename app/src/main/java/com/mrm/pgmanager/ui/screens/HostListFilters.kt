package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.components.DsStateTextSlot
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.HostSecurity
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGFilterChip
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/** Local list filters only; independent from the host editor or server writes. */
internal data class HostListFilters(
    val statuses: Set<String> = emptySet(),
    val inbounds: Set<String> = emptySet(),
    val security: String? = null,
    val disabled: Boolean? = null
) {
    val activeCount: Int get() = statuses.size + inbounds.size +
        (if (security != null) 1 else 0) + (if (disabled != null) 1 else 0)
}

/** Hide advanced controls by default, never their active count/reset action. */
@Composable
internal fun HostFilterRow(
    expanded: Boolean,
    filters: HostListFilters,
    allTags: List<String>,
    onChange: (HostListFilters) -> Unit
) {
    var inboundsExpanded by rememberSaveable { mutableStateOf(false) }
    InventoryFilterPanel(activeCount = filters.activeCount, onClear = { onChange(HostListFilters()) }, tag = "host_filters", expanded = expanded) {
        Column(Modifier.fillMaxWidth().testTag("host_filter_groups"),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
            HostFilterGroup(stringResource(R.string.host_editor_user_status)) {
                FilterOption(stringResource(R.string.infra_filter_any), filters.statuses.isEmpty()) {
                    onChange(filters.copy(statuses = emptySet()))
                }
                listOf("active" to R.string.active, "disabled" to R.string.disabled,
                    "limited" to R.string.limited, "expired" to R.string.expired,
                    "on_hold" to R.string.on_hold).forEach { (value, label) ->
                    FilterOption(stringResource(label), value in filters.statuses) {
                        onChange(filters.copy(statuses = if (value in filters.statuses)
                            filters.statuses - value else filters.statuses + value))
                    }
                }
            }
            HostFilterGroup(stringResource(R.string.host_security), singleSelect = true) {
                FilterOption(stringResource(R.string.infra_filter_any), filters.security == null, singleSelect = true) {
                    onChange(filters.copy(security = null))
                }
                HostSecurity.ALL.forEach { value ->
                    FilterOption(securityLabel(value), filters.security == value, singleSelect = true) {
                        onChange(filters.copy(security = value.takeUnless { filters.security == it }))
                    }
                }
            }
            HostFilterGroup(stringResource(R.string.infra_filter_host_state), singleSelect = true) {
                FilterOption(stringResource(R.string.infra_filter_any), filters.disabled == null, singleSelect = true) {
                    onChange(filters.copy(disabled = null))
                }
                FilterOption(stringResource(R.string.host_enabled_badge), filters.disabled == false, singleSelect = true) {
                    onChange(filters.copy(disabled = if (filters.disabled == false) null else false))
                }
                FilterOption(stringResource(R.string.host_disabled_badge), filters.disabled == true, singleSelect = true) {
                    onChange(filters.copy(disabled = if (filters.disabled == true) null else true))
                }
            }
            if (allTags.isNotEmpty() || filters.inbounds.isNotEmpty()) {
                PGSecondaryButton(
                    text = stringResource(R.string.infra_inbound_selection, filters.inbounds.size),
                    onClick = { inboundsExpanded = !inboundsExpanded }, icon = AppIcon.Filter,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("host_inbounds_toggle")
                )
                if (inboundsExpanded) {
                    var query by remember { mutableStateOf("") }
                    var limit by remember(query) { mutableStateOf(6) }
                    val options = remember(allTags, filters.inbounds, query) {
                        (allTags + filters.inbounds).distinct().sorted()
                            .filter { it.contains(query.trim(), ignoreCase = true) }
                    }
                    PGSearchBar(query, onQueryChange = { query = it },
                        placeholder = stringResource(R.string.infra_search_inbounds))
                    PGTextButton(stringResource(R.string.infra_clear_inbounds),
                        onClick = { onChange(filters.copy(inbounds = emptySet())) },
                        modifier = Modifier.heightIn(min = 48.dp))
                    PGWrapRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalGap = DsSpacing.Sm, verticalGap = DsSpacing.Xs
                    ) {
                        options.take(limit).forEach { tag ->
                            PGFilterChip(tag, tag in filters.inbounds,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("host_inbound_option")) {
                                onChange(filters.copy(inbounds = if (tag in filters.inbounds)
                                    filters.inbounds - tag else filters.inbounds + tag))
                            }
                        }
                    }
                    DsStateTextSlot(
                        visible = options.isEmpty(),
                        text = stringResource(R.string.no_results),
                        color = LocalThemeState.current.mutedColor,
                        fontSize = DsFont.Body
                    )
                    if (options.size > limit) PGTextButton(
                        stringResource(R.string.infra_more_options, options.size - limit),
                        onClick = { limit += 6 }, modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterOption(
    label: String,
    selected: Boolean,
    singleSelect: Boolean = false,
    onClick: () -> Unit
) {
    if (!singleSelect) {
        PGFilterChip(label, selected, modifier = Modifier.heightIn(min = 48.dp), onClick = onClick)
        return
    }
    // Single-select groups announce as radio buttons (PGFilterChip is a
    // checkbox); same 36dp pill inside the 48dp touch target.
    val theme = LocalThemeState.current
    Box(
        Modifier.heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.heightIn(min = 36.dp).clip(DsRadius.Full)
                .background(dsAnimateColor(if (selected) theme.accentPrimary else theme.searchBgColor, "hostFilterBackground"))
                .border(
                    BorderStroke(
                        DsBorder.Hairline,
                        dsAnimateColor(if (selected) theme.accentPrimary else theme.borderColor, "hostFilterBorder")
                    ),
                    DsRadius.Full
                )
                .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Sm),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label, fontSize = DsFont.Body,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = dsAnimateColor(if (selected) theme.onPrimary else theme.mutedColor, "hostFilterContent"),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HostFilterGroup(
    label: String,
    singleSelect: Boolean = false,
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth().testTag("host_filter_group_$label"),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
            color = LocalThemeState.current.inkColor)
        PGWrapRow(
            modifier = Modifier.fillMaxWidth()
                .then(if (singleSelect) Modifier.selectableGroup() else Modifier),
            horizontalGap = DsSpacing.Sm, verticalGap = DsSpacing.Xs
        ) { content() }
    }
}
