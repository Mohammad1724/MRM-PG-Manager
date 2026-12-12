package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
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
import com.mrm.pgmanager.data.model.OnlineIp
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.PGCloseButton
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.dsLeavingBlock
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.SheetRubberOvershootMaxDp
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * «آمار آنلاین» پنل برای یک نود: جست‌وجوی نامِ کاربری ← تعداد اتصال‌هایش روی
 * این نود به‌تفکیک پروتکل + فهرست IPها. همان سه اندپوینتِ پنل
 * (`users/simple`، `node/{id}/online_stats/{uid}` و `.../ip`).
 */
/** Node online-stats body state for the shared crossfade. */
private sealed interface NodeOnlineStatsState {
    data object Busy : NodeOnlineStatsState
    data class Error(val message: String) : NodeOnlineStatsState
    data class NotFound(val name: String) : NodeOnlineStatsState
    data class Ips(val ips: List<OnlineIp>, val username: String) : NodeOnlineStatsState
    data class Stats(val stats: Map<String, Int>, val ipsError: String?) : NodeOnlineStatsState
    data object Idle : NodeOnlineStatsState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NodeOnlineStatsDialog(session: Session, node: PanelNode, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var username by remember(node.id) { mutableStateOf("") }
    var busy by remember(node.id) { mutableStateOf(false) }
    var error by remember(node.id) { mutableStateOf<String?>(null) }
    var notFound by remember(node.id) { mutableStateOf<String?>(null) }
    var foundUser by remember(node.id) { mutableStateOf<Pair<Long, String>?>(null) }
    var stats by remember(node.id) { mutableStateOf<Map<String, Int>?>(null) }
    var ips by remember(node.id) { mutableStateOf<List<OnlineIp>?>(null) }
    var ipsBusy by remember(node.id) { mutableStateOf(false) }
    var ipsError by remember(node.id) { mutableStateOf<String?>(null) }

    fun search() {
        val name = username.trim()
        if (name.isEmpty() || busy) return
        busy = true; error = null; notFound = null; stats = null; ips = null; foundUser = null
        scope.launch {
            try {
                val matches = PanelApi.usersSimple(session, search = name, limit = 5)
                currentCoroutineContext().ensureActive()
                val user = matches.firstOrNull { it.username.equals(name, ignoreCase = true) } ?: matches.firstOrNull()
                if (user == null) {
                    notFound = name
                } else {
                    foundUser = user.id to user.username
                    val result = PanelApi.nodeOnlineStats(session, node.id, user.id)
                    currentCoroutineContext().ensureActive()
                    stats = result
                }
            } catch (error: CancellationException) {
                throw error
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                error = ApiErrorMapper.friendly(context, e)
            } finally {
                busy = false
            }
        }
    }

    fun loadIps() {
        val user = foundUser ?: return
        if (ipsBusy) return
        ipsBusy = true; ipsError = null
        scope.launch {
            try {
                ips = PanelApi.nodeOnlineIps(session, node.id, user.first)
                currentCoroutineContext().ensureActive()
            } catch (error: CancellationException) {
                throw error
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                ipsError = context.getString(R.string.node_stats_ips_error)
            } finally {
                ipsBusy = false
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
        paneTitle = stringResource(R.string.node_stats_title)
    ) {
        Column(
            Modifier.fillMaxWidth().sheetBottomClearance().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp + SheetRubberOvershootMaxDp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.node_stats_title), fontSize = DsFont.Headline, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                PGCloseButton(onClick = { sheetState.requestClose() })
            }
            Text(stringResource(R.string.node_stats_node_fmt, node.name), fontSize = DsFont.Body, color = theme.mutedColor)
            DsBannerSlot(visible = ips == null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.dsLeavingBlock(ips != null)
            ) {
                PGFormInput(
                    value = username, onValueChange = { username = it },
                    label = stringResource(R.string.node_stats_search_hint), placeholder = "",
                    enabled = !busy, singleLine = true
                )
                PGPrimaryButton(
                    stringResource(R.string.search), onClick = { search() },
                    enabled = username.isNotBlank() && !busy, loading = busy, icon = null
                )
            }
            }
            val onlineStatsState: NodeOnlineStatsState = when {
                busy -> NodeOnlineStatsState.Busy
                error != null -> NodeOnlineStatsState.Error(error!!)
                notFound != null -> NodeOnlineStatsState.NotFound(notFound!!)
                ips != null -> NodeOnlineStatsState.Ips(ips!!, foundUser?.second ?: "")
                stats != null -> NodeOnlineStatsState.Stats(stats!!, ipsError)
                else -> NodeOnlineStatsState.Idle
            }
            val loadingDesc = stringResource(R.string.state_loading)
            DsStateCrossfade(
                state = onlineStatsState,
                label = "nodeOnlineStats",
                contentKey = { it::class }
            ) { currentState ->
            when (currentState) {
                NodeOnlineStatsState.Busy -> Box(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .clearAndSetSemantics {
                            contentDescription = loadingDesc
                            liveRegion = LiveRegionMode.Polite
                        },
                    contentAlignment = Alignment.Center
                ) {
                    MrmBusyIndicator(color = theme.accentIconColor, size = 28.dp, strokeWidth = 2.dp)
                }
                is NodeOnlineStatsState.Error -> Text(
                    currentState.message, fontSize = DsFont.Body, color = theme.dangerTextColor,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                is NodeOnlineStatsState.NotFound -> Text(
                    stringResource(R.string.node_stats_not_found, currentState.name),
                    fontSize = DsFont.Body, color = theme.mutedColor,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                is NodeOnlineStatsState.Ips -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.node_stats_ip_title, currentState.username), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    if (currentState.ips.isEmpty()) {
                        Text(stringResource(R.string.node_stats_not_online), fontSize = DsFont.Body, color = theme.mutedColor)
                    } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        currentState.ips.forEach { ip ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ip.ip, fontSize = DsFont.Body, color = theme.inkColor)
                                Text(stringResource(R.string.node_stats_connections, ip.connections), fontSize = DsFont.Body, color = theme.mutedColor)
                            }
                        }
                    }
                    PGSecondaryButton(stringResource(R.string.node_stats_back), onClick = { ips = null })
                }
                is NodeOnlineStatsState.Stats -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val total = currentState.stats.values.sum()
                    if (currentState.stats.isEmpty() || total == 0) {
                        Text(stringResource(R.string.node_stats_not_online), fontSize = DsFont.Body, color = theme.mutedColor)
                    } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.node_stats_connections, total),
                            fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor
                        )
                        currentState.stats.entries.sortedByDescending { it.value }.forEach { (protocol, count) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(protocol, fontSize = DsFont.Body, color = theme.inkColor)
                                Text(count.toString(), fontSize = DsFont.Body, color = theme.mutedColor)
                            }
                        }
                        currentState.ipsError?.let { Text(it, fontSize = DsFont.Body, color = theme.dangerTextColor, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        PGSecondaryButton(
                            stringResource(R.string.node_stats_view_ips),
                            onClick = { loadIps() }, enabled = !ipsBusy, loading = ipsBusy
                        )
                    }
                }
                NodeOnlineStatsState.Idle -> Text(stringResource(R.string.node_stats_search_user), fontSize = DsFont.Body, color = theme.mutedColor)
            }
            }
        }
    }
}
