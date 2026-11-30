package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.InboundDetail
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.WireGuardSubnet
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSearchBar
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

// وزن‌ها با محتوای واقعیِ ستون‌ها تنظیم شده‌اند (مرحلهٔ ۳): پروتکل‌هایی مثلِ
// dokodemo-door بریده می‌شدند در حالی که ستونِ تگ فضای خالی داشت.
private val INBOUND_COLUMNS = listOf(
    InfraColumn(R.string.inbound_tag, 1.05f),
    InfraColumn(R.string.inbound_protocol, 0.85f),
    InfraColumn(R.string.inbound_network, 0.55f),
    InfraColumn(R.string.inbound_security, 0.55f),
    InfraColumn(R.string.inbound_port, 0.45f)
)

@Composable
internal fun InboundsSection(
    session: Session,
    sectionTabs: @Composable () -> Unit,
    onOpenCore: (Int) -> Unit = {}
) {
    var selected by remember(session) { mutableStateOf<InboundDetail?>(null) }
    InfraReadSection(
        session = session, sectionTabs = sectionTabs, listTag = "infra_inbounds_list",
        title = stringResource(R.string.inbounds_title), subtitle = stringResource(R.string.inbounds_subtitle),
        searchLabel = stringResource(R.string.inbounds_search), emptyTitle = stringResource(R.string.inbounds_empty),
        permission = "system.read", allowed = AdminAccess.can("system", "read"),
        fetch = { PanelApi.inboundInventory(session) },
        matches = { item: InboundDetail, query ->
            item.tag.contains(query, true) || item.protocol.contains(query, true) ||
                item.network.orEmpty().contains(query, true) || item.port?.toString() == query ||
                item.security.orEmpty().contains(query, true) ||
                item.fingerprint.orEmpty().contains(query, true)
        },
        tableHeader = { InfraTableHeader(INBOUND_COLUMNS) }
    ) { item, _ ->
        val fingerprint = item.fingerprint?.takeIf { it.isNotBlank() }
        InfraTableRow(columns = INBOUND_COLUMNS, name = item.tag,
            cells = listOf(
                item.protocol,
                item.network?.takeIf { it.isNotBlank() } ?: "—",
                item.security?.takeIf { it.isNotBlank() } ?: "—",
                item.port?.toString() ?: "—"
            ),
            // فوتر همیشه رندر می‌شود تا قدِ ردیف‌ها یکدست بماند؛ بدونِ فینگرپرینت
            // یک جای خالیِ هم‌قد می‌نشیند (مرحلهٔ ۳).
            footer = {
                if (fingerprint != null) {
                    val theme = LocalThemeState.current
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.inbound_fingerprint) + ": ",
                            fontSize = 10.sp, color = theme.mutedColor
                        )
                        Text(
                            fingerprint,
                            fontSize = 10.sp, color = theme.inkColor,
                            style = TextStyle(textDirection = TextDirection.Ltr)
                        )
                    }
                } else {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(14.dp))
                }
            },
            onEdit = { selected = item })
    }
    selected?.let { item ->
        InboundDetailSheet(
            item = item,
            onDismiss = { selected = null },
            onOpenCore = item.coreId?.let { coreId ->
                {
                    selected = null
                    onOpenCore(coreId)
                }
            }
        )
    }
}

/** جزئیاتِ یک اینباند؛ ویرایش از داخلِ ویرایشگرِ همان کور انجام می‌شود. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun InboundDetailSheet(
    item: InboundDetail,
    onDismiss: () -> Unit,
    onOpenCore: (() -> Unit)?
) {
    val theme = LocalThemeState.current
    com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor,
        tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = null
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(
                item.tag, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = theme.inkColor,
                style = TextStyle(textDirection = TextDirection.Ltr)
            )
            val detailLines = buildList {
                add(stringResource(R.string.inbound_protocol) to item.protocol)
                add(stringResource(R.string.inbound_network) to (item.network?.takeIf { it.isNotBlank() } ?: "—"))
                add(stringResource(R.string.inbound_security) to (item.security?.takeIf { it.isNotBlank() } ?: "—"))
                add(stringResource(R.string.inbound_fingerprint) to (item.fingerprint?.takeIf { it.isNotBlank() } ?: "—"))
                add(stringResource(R.string.inbound_port) to (item.port?.toString() ?: "—"))
                item.coreName?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.infra_tab_cores) to it) }
            }
            Column(Modifier.fillMaxWidth()) {
                detailLines.forEachIndexed { index, (label, value) ->
                    InboundDetailLine(label, value)
                    if (index < detailLines.lastIndex) {
                        Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
                    }
                }
            }
            Text(stringResource(R.string.inbound_details_hint), fontSize = 11.sp, color = theme.mutedColor)
            if (onOpenCore != null) {
                PGPrimaryButton(
                    stringResource(R.string.inbound_open_in_core),
                    onClick = onOpenCore,
                    modifier = Modifier.fillMaxWidth(),
                    icon = null, adorned = false
                )
            }
            PGSecondaryButton(
                stringResource(R.string.cd_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun InboundDetailLine(label: String, value: String) {
    val theme = LocalThemeState.current
    // ستونِ لیبلِ ثابت (۱۰۴dp) + مقدار در بقیهٔ عرض: پیش‌تر تقسیمِ ۴۰/۶۰ وسطِ شیت
    // یک خلأ بزرگ می‌ساخت و مقدارها شناور دیده می‌شدند (ممیزیِ مرحلهٔ ۳).
    Row(
        Modifier.fillMaxWidth().padding(vertical = DsSpacing.Md),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = theme.mutedColor, modifier = Modifier.width(104.dp))
        Text(
            value, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = theme.inkColor,
            modifier = Modifier.weight(1f),
            style = TextStyle(textDirection = TextDirection.Ltr)
        )
    }
}

@Composable
internal fun WireGuardSection(session: Session, sectionTabs: @Composable () -> Unit) {
    InfraReadSection(
        session = session, sectionTabs = sectionTabs, listTag = "infra_wireguard_list",
        title = stringResource(R.string.wireguard_title), subtitle = stringResource(R.string.wireguard_subtitle),
        searchLabel = stringResource(R.string.wireguard_search), emptyTitle = stringResource(R.string.wireguard_empty),
        permission = "cores.read", allowed = AdminAccess.can("cores", "read"),
        fetch = { PanelApi.wireGuardSubnets(session) },
        matches = { item: WireGuardSubnet, query ->
            item.subnet.contains(query, true) || item.interfaceTags.any { it.contains(query, true) } ||
                item.freeIps.any { it.contains(query, true) }
        }
    ) { item, query -> WireGuardSubnetCard(item, query) }
}

/** A failed response remains an error, never a fabricated empty data set. */
@Composable
private fun <T> InfraReadSection(
    session: Session,
    sectionTabs: @Composable () -> Unit,
    listTag: String,
    title: String,
    subtitle: String,
    searchLabel: String,
    emptyTitle: String,
    permission: String,
    allowed: Boolean,
    fetch: suspend () -> List<T>,
    matches: (T, String) -> Boolean,
    tableHeader: (@Composable () -> Unit)? = null,
    row: @Composable (T, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()
    var items by remember(session) { mutableStateOf(emptyList<T>()) }
    var loading by remember(session) { mutableStateOf(true) }
    var error by remember(session) { mutableStateOf<String?>(null) }
    var query by remember(session) { mutableStateOf("") }
    var request by remember(session) { mutableStateOf(0L) }

    suspend fun load() {
        val id = ++request
        if (!allowed) {
            items = emptyList(); error = null; loading = false
            return
        }
        try {
            val result = fetch()
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (id == request) { items = result; error = null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (id == request) {
                val kind = ApiErrorMapper.kindOf(e)
                if (kind == ApiErrorKind.FORBIDDEN || kind == ApiErrorKind.UNAUTHORIZED) items = emptyList()
                error = ApiErrorMapper.friendly(context, e)
            }
        } finally {
            if (id == request) loading = false
        }
    }
    LaunchedEffect(session, allowed) { loading = allowed; load() }
    val filtered = remember(items, query) {
        val q = query.trim()
        if (q.isEmpty()) items else items.filter { matches(it, q) }
    }
    InfraScrollableContent(listTag = listTag, header = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            sectionTabs()
            InfraSectionHeader(title, subtitle, if (allowed) items.size else null,
                onRefresh = { if (allowed) scope.launch { loading = items.isEmpty(); load() } },
                onAdd = null, addLabel = "")
            if (items.isNotEmpty()) error?.let { InfraBanner(it, success = false) { error = null } }
            if (items.isNotEmpty()) PGSearchBar(query, onQueryChange = { query = it }, placeholder = searchLabel)
            if (filtered.isNotEmpty()) tableHeader?.invoke()
        }
    }) {
        when {
            !allowed -> item(key = "permission") {
                MrmEmptyState(title = stringResource(R.string.infra_read_permission),
                    subtitle = stringResource(R.string.infra_read_permission_hint, permission), icon = AppIcon.Lock)
            }
            loading && items.isEmpty() -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    MrmBusyIndicator(color = theme.accentPrimary, size = 40.dp, strokeWidth = 2.5.dp)
                }
            }
            error != null && items.isEmpty() -> item(key = "error") {
                MrmErrorState(onRetry = { scope.launch { loading = true; load() } }, message = error)
            }
            items.isEmpty() -> item(key = "empty") {
                MrmEmptyState(title = emptyTitle, subtitle = stringResource(R.string.infra_read_only_empty_hint), icon = AppIcon.Storage)
            }
            filtered.isEmpty() -> item(key = "no_results") {
                MrmEmptyState(title = stringResource(R.string.no_results), subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                    PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" })
                }
            }
            else -> itemsIndexed(filtered) { _, item -> row(item, query.trim()) }
        }
    }
}

@Composable
internal fun WireGuardSubnetCard(item: WireGuardSubnet, query: String = "") {
    val theme = LocalThemeState.current
    var showFree by remember(item.subnet) { mutableStateOf(false) }
    val percent = if (item.capacity.signum() > 0) {
        (item.used.toDouble() / item.capacity.toDouble() * 100).coerceIn(0.0, 100.0)
    } else 0.0
    val percentLabel = when {
        percent > 0 && percent < 1 -> "<1%"
        else -> "${percent.toInt()}%"
    }
    val barColor = when {
        percent >= 90 -> com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger
        percent >= 70 -> com.mrm.pgmanager.ui.designsystem.DsSemantic.Warning
        else -> theme.accentPrimary
    }
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(item.subnet, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = theme.inkColor,
                style = TextStyle(textDirection = TextDirection.Ltr), modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(DsRadius.Full)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(percentLabel, fontSize = 11.sp, color = theme.inkColor,
                    style = TextStyle(textDirection = TextDirection.Ltr))
            }
        }
        if (item.interfaceTags.isEmpty()) {
            Text(stringResource(R.string.wg_no_tags), fontSize = 12.sp, color = theme.mutedColor)
        } else {
            com.mrm.pgmanager.ui.components.PGWrapRow {
                item.interfaceTags.take(4).forEach { tag ->
                    WireGuardChip(text = tag)
                }
                if (item.interfaceTags.size > 4) {
                    WireGuardChip(text = "+${item.interfaceTags.size - 4}")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            WireGuardMetricTile(stringResource(R.string.wg_used), item.used, Modifier.weight(1f))
            WireGuardMetricTile(stringResource(R.string.wg_free), item.free, Modifier.weight(1f))
            WireGuardMetricTile(stringResource(R.string.wg_capacity), item.capacity, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.wg_usage), fontSize = 12.sp, color = theme.mutedColor, modifier = Modifier.weight(1f))
            Text(percentLabel, fontSize = 12.sp, color = theme.inkColor, style = TextStyle(textDirection = TextDirection.Ltr))
            Text(" / ", fontSize = 12.sp, color = theme.mutedColor)
            Text(stringResource(R.string.wg_used_count, item.used.toString()), fontSize = 12.sp, color = theme.mutedColor)
        }
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(DsRadius.Full).background(theme.searchBgColor)
        ) {
            Box(
                Modifier.fillMaxWidth(percent.toFloat() / 100f).height(8.dp).clip(DsRadius.Full).background(barColor)
            )
        }
        if (item.freeIps.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().clip(DsRadius.Lg)
                    .background(com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger.copy(alpha = 0.10f))
                    .border(BorderStroke(DsBorder.Hairline, com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger.copy(alpha = 0.35f)), DsRadius.Lg)
                    .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Sm)
            ) {
                Text(stringResource(R.string.wg_no_free), fontSize = 12.sp,
                    color = com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger)
            }
        } else {
            Column(
                Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.searchBgColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                    .padding(DsSpacing.Card),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.wg_free_ips_title, item.free.toString()),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                        Text(stringResource(R.string.wg_free_preview, minOf(10, item.freeIps.size)),
                            fontSize = 11.sp, color = theme.mutedColor)
                    }
                    PGSecondaryButton(
                        stringResource(if (showFree) R.string.wg_hide_preview else R.string.wg_show_preview),
                        onClick = { showFree = !showFree }
                    )
                }
                if (showFree) {
                    com.mrm.pgmanager.ui.components.PGWrapRow {
                        item.freeIps.take(10).forEach { ip ->
                            WireGuardChip(text = ip)
                        }
                        if (item.freeIps.size > 10) {
                            WireGuardChip(text = stringResource(R.string.wg_more_fmt, item.freeIps.size - 10))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WireGuardChip(text: String) {
    val theme = LocalThemeState.current
    Box(
        Modifier.clip(DsRadius.Sm).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 11.sp, color = theme.inkColor, style = TextStyle(textDirection = TextDirection.Ltr))
    }
}

@Composable
private fun WireGuardMetricTile(label: String, value: java.math.BigInteger, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    Column(
        modifier.clip(DsRadius.Sm).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm)
    ) {
        Text(label, fontSize = 10.sp, color = theme.mutedColor)
        Text(value.toString(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = theme.inkColor,
            style = TextStyle(textDirection = TextDirection.Ltr))
    }
}
