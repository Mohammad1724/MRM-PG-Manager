package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * Expanded filter content under the compact search row. The toggle itself
 * is the badged filter icon in [InfraSearchRow] (its badge/description
 * carry the active count while collapsed); this panel only renders when
 * [expanded], with the summary + clear action on top.
 */
@Composable
internal fun InventoryFilterPanel(
    activeCount: Int,
    onClear: () -> Unit,
    tag: String,
    expanded: Boolean,
    content: @Composable () -> Unit
) {
    if (!expanded) return
    val theme = LocalThemeState.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(
                text = if (activeCount == 0) stringResource(R.string.infra_filters_none)
                    else stringResource(R.string.infra_filters_summary, activeCount),
                fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor,
                modifier = Modifier.weight(1f)
            )
            if (activeCount > 0) PGTextButton(
                stringResource(R.string.clear_filter), onClick = onClear,
                modifier = Modifier.heightIn(min = 48.dp).testTag("${tag}_clear")
            )
        }
        // Bounded expanded height: a long filter stack scrolls inside the
        // panel instead of pushing the whole list off-screen.
        Box(
            Modifier.fillMaxWidth().heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
        ) { content() }
    }
}
