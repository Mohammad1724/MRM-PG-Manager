package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import com.mrm.pgmanager.ui.components.DsStateTextSlot
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.RealityScanResult
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.PGCloseButton
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.SheetRubberOvershootMaxDp
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.dsLeavingBlock
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private sealed interface ScanRow {
    data class Done(val result: RealityScanResult) : ScanRow
    data class Failed(val target: String) : ScanRow
}

/**
 * اسکنِ هدفِ Reality پنل (`POST /api/core/reality-scan`): هر خط یک هدف؛
 * نتیجه برای هر هدف کارتِ جدا با چک‌های TLS 1.3 / H2 / X25519 / گواهی.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RealityScanDialog(session: Session, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var targetsText by remember { mutableStateOf("") }
    var timeoutText by remember { mutableStateOf("10") }
    var scanning by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<ScanRow>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    fun scan() {
        val targets = targetsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (targets.isEmpty() || scanning) return
        scanning = true; error = null; rows = emptyList()
        val timeout = timeoutText.toIntOrNull()?.coerceIn(1, 20)
        scope.launch {
            val out = mutableListOf<ScanRow>()
            try {
                for (target in targets) {
                    try {
                        out += ScanRow.Done(PanelApi.realityScan(session, target, timeout))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        out += ScanRow.Failed(target)
                    }
                    rows = out.toList()
                    currentCoroutineContext().ensureActive()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                error = ApiErrorMapper.friendly(context, e)
            } finally {
                scanning = false
            }
        }
    }

    val sheetState = rememberAppSheetState()
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor,
        tonalElevation = 0.dp, shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } },
        paneTitle = stringResource(R.string.rs_title)
    ) {
        Column(
            Modifier.fillMaxWidth().sheetBottomClearance().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp + SheetRubberOvershootMaxDp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.rs_title), fontSize = DsFont.Headline, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                PGCloseButton(onClick = { sheetState.requestClose() })
            }
            Text(stringResource(R.string.rs_description), fontSize = DsFont.Body, color = theme.mutedColor)
            PGFormInput(
                value = targetsText, onValueChange = { targetsText = it },
                label = stringResource(R.string.rs_targets), placeholder = stringResource(R.string.rs_target_hint),
                enabled = !scanning, singleLine = false
            )
            PGFormInput(
                value = timeoutText, onValueChange = { timeoutText = it.filter { c -> c.isDigit() }.take(2) },
                label = stringResource(R.string.rs_timeout), placeholder = "",
                enabled = !scanning, singleLine = true
            )
            PGPrimaryButton(
                stringResource(R.string.rs_scan), onClick = { scan() },
                enabled = targetsText.isNotBlank() && !scanning, loading = scanning, icon = null
            )
            DsStateTextSlot(
                visible = error != null,
                text = error.orEmpty(),
                color = theme.dangerTextColor,
                fontSize = DsFont.Body
            )
            DsBannerSlot(visible = scanning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.dsLeavingBlock(!scanning)
                        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }
                ) {
                    MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
                    Text(stringResource(R.string.rs_scanning), fontSize = DsFont.Body, color = theme.mutedColor)
                }
            }
            DsStateTextSlot(
                visible = !scanning && rows.isEmpty(),
                text = stringResource(R.string.rs_empty),
                color = theme.mutedColor,
                fontSize = DsFont.Body
            )
            DsStateCrossfade(
                state = rows.isNotEmpty(),
                label = "realityScanResults"
            ) { hasRows ->
            if (hasRows) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val feasibleCount = rows.count { it is ScanRow.Done && it.result.feasible }
                Text(
                    stringResource(R.string.rs_summary_fmt, feasibleCount, rows.size),
                    fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                )
                rows.forEach { row ->
                    when (row) {
                        is ScanRow.Failed -> RealityScanCardShell(target = row.target, feasible = false) {
                            Text(stringResource(R.string.rs_failed), fontSize = DsFont.Body, color = theme.dangerTextColor)
                        }
                        is ScanRow.Done -> RealityScanResultCard(row.result)
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun RealityScanCardShell(target: String, feasible: Boolean, content: @Composable () -> Unit) {
    val theme = LocalThemeState.current
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.padding(0.dp).clip(DsRadius.Full)
                    .background(if (feasible) DsSemantic.Success else DsSemantic.Danger)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    stringResource(if (feasible) R.string.rs_feasible else R.string.rs_not_feasible),
                    fontSize = DsFont.Small, color = theme.onAccent
                )
            }
            Text(target, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor, modifier = Modifier.weight(1f))
        }
        content()
    }
}

@Composable
private fun RealityScanResultCard(result: RealityScanResult) {
    val theme = LocalThemeState.current
    RealityScanCardShell(target = result.target, feasible = result.feasible) {
        RealityCheckRow(stringResource(R.string.rs_tls13), result.tls13)
        RealityCheckRow(stringResource(R.string.rs_h2), result.h2)
        result.x25519?.let { RealityCheckRow(stringResource(R.string.rs_key_exchange), it) }
        result.postQuantum?.let { RealityCheckRow(stringResource(R.string.rs_post_quantum), it) }
        RealityCheckRow(stringResource(R.string.rs_h3), result.h3)
        RealityCheckRow(stringResource(R.string.rs_certificate), result.certValid)
        result.certSubject?.let {
            Text(stringResource(R.string.rs_subject) + ": " + it, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        result.notAfter?.let {
            Text(stringResource(R.string.rs_expires) + ": " + it, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        result.sni?.let {
            Text("SNI: " + it + (result.tlsVersion?.let { v -> "  ·  $v" } ?: ""), fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        if (result.serverNames.isNotEmpty()) {
            Text(stringResource(R.string.rs_server_names), fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
            result.serverNames.forEach { name ->
                Text(name, fontSize = DsFont.Caption, color = theme.mutedColor)
            }
        }
        result.reason?.let {
            Text(it, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        result.latencyMs?.let {
            Text("$it ms", fontSize = DsFont.Caption, color = theme.mutedColor)
        }
    }
}

@Composable
private fun RealityCheckRow(label: String, ok: Boolean) {
    val theme = LocalThemeState.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = DsFont.Caption, color = theme.inkColor)
        Text(
            if (ok) "✓" else "✗", fontSize = DsFont.Caption,
            color = if (ok) theme.successTextColor else theme.dangerTextColor
        )
    }
}
