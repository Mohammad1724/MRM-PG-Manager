package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.mrm.pgmanager.ui.designsystem.DsFont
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
    filters: HostListFilters,
    allTags: List<String>,
    onChange: (HostListFilters) -> Unit
) {
    var inboundsExpanded by rememberSaveable { mutableStateOf(false) }
    InventoryFilterPanel(activeCount = filters.activeCount, onClear = { onChange(HostListFilters()) }, tag = "host_filters") {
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
            HostFilterGroup(stringResource(R.string.host_security)) {
                FilterOption(stringResource(R.string.infra_filter_any), filters.security == null) {
                    onChange(filters.copy(security = null))
                }
                HostSecurity.ALL.forEach { value ->
                    FilterOption(securityLabel(value), filters.security == value) {
                        onChange(filters.copy(security = value.takeUnless { filters.security == it }))
                    }
                }
            }
            HostFilterGroup(stringResource(R.string.infra_filter_host_state)) {
                FilterOption(stringResource(R.string.infra_filter_any), filters.disabled == null) {
                    onChange(filters.copy(disabled = null))
                }
                FilterOption(stringResource(R.string.active), filters.disabled == false) {
                    onChange(filters.copy(disabled = if (filters.disabled == false) null else false))
                }
                FilterOption(stringResource(R.string.host_disabled_badge), filters.disabled == true) {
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
                    PGTextButton(stringResource(R.string.infra_filter_any),
                        onClick = { onChange(filters.copy(inbounds = emptySet())) },
                        modifier = Modifier.heightIn(min = 48.dp))
                    options.take(limit).forEach { tag ->
                        PGFilterChip(tag, tag in filters.inbounds,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("host_inbound_option")) {
                            onChange(filters.copy(inbounds = if (tag in filters.inbounds)
                                filters.inbounds - tag else filters.inbounds + tag))
                        }
                    }
                    if (options.isEmpty()) Text(stringResource(R.string.no_results),
                        fontSize = DsFont.Body, color = LocalThemeState.current.mutedColor)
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
private fun FilterOption(label: String, selected: Boolean, onClick: () -> Unit) {
    PGFilterChip(label, selected, modifier = Modifier.heightIn(min = 48.dp), onClick = onClick)
}

@Composable
private fun HostFilterGroup(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("host_filter_group_$label"),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
            color = LocalThemeState.current.inkColor)
        PGWrapRow(modifier = Modifier.fillMaxWidth(), horizontalGap = DsSpacing.Sm,
            verticalGap = DsSpacing.Xs) { content() }
    }
}
