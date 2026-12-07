package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.designsystem.DsSpacing

/** A collapsed advanced-filter area never hides the active count or reset action. */
@Composable
internal fun InventoryFilterPanel(
    activeCount: Int,
    onClear: () -> Unit,
    tag: String,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            PGSecondaryButton(
                text = when {
                    expanded -> stringResource(R.string.infra_filters_expanded, activeCount)
                    activeCount == 0 -> stringResource(R.string.infra_filters_none)
                    else -> stringResource(R.string.infra_filters_summary, activeCount)
                },
                onClick = { expanded = !expanded }, icon = AppIcon.Tune,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("${tag}_toggle")
            )
            if (activeCount > 0) PGTextButton(stringResource(R.string.clear_filter), onClick = onClear,
                modifier = Modifier.heightIn(min = 48.dp).testTag("${tag}_clear"))
        }
        // Bounded expanded height: a long filter stack scrolls inside the
        // panel instead of pushing the whole list off-screen.
        if (expanded) Box(
            Modifier.fillMaxWidth().heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
        ) { content() }
    }
}
