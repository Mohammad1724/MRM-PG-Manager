package com.mrm.pgmanager.ui.screens
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.components.PGProgressBar
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.data.api.InboundDetail
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.width

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.WireGuardSubnet
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

// وزن‌ها با محتوای واقعیِ ستون‌ها تنظیم شده‌اند (مرحلهٔ ۳): پروتکل‌هایی مثلِ
// dokodemo-door بریده می‌شدند در حالی که ستونِ تگ فضای خالی داشت.
@Composable
internal fun WireGuardSection(session: Session) {
    InfraReadSection(
        session = session, listTag = "infra_wireguard_list",
        searchLabel = stringResource(R.string.wireguard_search), emptyTitle = stringResource(R.string.wireguard_empty),
        permission = "cores.read", allowed = AdminAccess.can("cores", "read"),
        fetch = { PanelApi.wireGuardSubnets(session) },
        // کلیدِ پایدار: زیرشبکه به‌همراهِ تگ‌های اینترفیسش (زیرشبکهٔ یکسان
        // روی دو اینترفیس نباید کلیدِ تکراری بسازد و لیست را بترکاند).
        itemKey = { item: WireGuardSubnet ->
            item.subnet + "|" + item.interfaceTags.joinToString(",")
        },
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
    listTag: String,
    searchLabel: String,
    emptyTitle: String,
    permission: String,
    allowed: Boolean,
    fetch: suspend () -> List<T>,
    itemKey: (T) -> Any,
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
    // Search text survives leaving the section, per list.
    var query by androidx.lifecycle.viewmodel.compose.viewModel<SessionMemory>()
        .bucket("infraRead").retain("query-$listTag") { mutableStateOf("") }
    var request by remember(session) { mutableStateOf(0L) }
    var refreshing by remember(session) { mutableStateOf(false) }

    val liveAllowed by rememberUpdatedState(allowed)
    suspend fun load() {
        val id = ++request
        if (!liveAllowed) {
            items = emptyList(); error = null; loading = false; refreshing = false
            return
        }
        refreshing = true
        try {
            val result = fetch()
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (id == request && liveAllowed && com.mrm.pgmanager.data.AdminAccess.canFor(session, permission.substringBefore("."), "read")) {
                items = result; error = null
            }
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
            if (id == request) { loading = false; refreshing = false }
        }
    }
    // این فهرست کش ندارد؛ صفحهٔ همسایهٔ پیجر نباید برایش درخواست بزند.
    // بارگذاری وقتی شروع می‌شود که صفحه واقعاً صفحهٔ جاری شده باشد.
    val pageActive = com.mrm.pgmanager.ui.components.LocalPageActive.current
    LaunchedEffect(session, allowed, pageActive) {
        if (!allowed || pageActive) { loading = allowed; load() }
    }
    val filtered = remember(items, query) {
        val q = query.trim()
        if (q.isEmpty()) items else items.filter { matches(it, q) }
    }
    val initialLoading = loading && items.isEmpty()
    val showControls = allowed && (items.isNotEmpty() || query.isNotBlank())
    val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
    RegisterSectionRefresh(
        refreshing = refreshing && items.isNotEmpty(),
        onRefresh = if (allowed) ({ scope.launch { loading = items.isEmpty(); load() } }) else null
    )
    InfraScrollableContent(listTag = listTag, refreshing = refreshing && !initialLoading,
        onRefresh = if (allowed) ({ scope.launch { load() } }) else null, header = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            AnimatedInfraBanner(text = if (allowed && items.isNotEmpty()) error else null, success = false) { error = null }
            if (showControls) InfraSearchRow(
                query = query, onQueryChange = { query = it }, placeholder = searchLabel
            )
            if (allowed && filtered.isNotEmpty()) tableHeader?.invoke()
        }
    }) {
        when {
            !allowed -> item(key = "permission") {
                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.infra_read_permission),
                    subtitle = stringResource(R.string.infra_read_permission_hint, permission), icon = AppIcon.Lock)
            }
            loading && items.isEmpty() -> item(key = "loading") {
                InfraSkeletonRows(readable = true, modifier = dsStateItem())
            }
            error != null && items.isEmpty() -> item(key = "error") {
                MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { loading = true; load() } }, message = error)
            }
            filtered.isEmpty() && query.isNotBlank() -> item(key = "no_results") {
                MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results), subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                    PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { query = "" })
                }
            }
            items.isEmpty() -> item(key = "empty") {
                MrmEmptyState(modifier = dsStateItem(), title = emptyTitle, subtitle = stringResource(R.string.infra_read_only_empty_hint), icon = AppIcon.Storage)
            }
            else -> itemsIndexed(filtered, key = { _, item -> itemKey(item) }) { index, item ->
                Box(dsAnimateItem().listIntro(requireNotNull(intro), index)) {
                    row(item, query.trim())
                }
            }
        }
    }
}

@Composable
internal fun WireGuardSubnetCard(item: WireGuardSubnet, query: String = "") {
    val theme = LocalThemeState.current
    var showFree by remember(item.subnet) { mutableStateOf(false) }
    var ipPageRequest by remember(item.subnet) { mutableIntStateOf(0) }
    // Search matches must be visible: matched tags render first (all of
    // them, not just the first four) and a matched free IP auto-expands
    // the paged IP list, which shows the matches via pageWireGuardIps.
    val matchedTags = if (query.isBlank()) emptyList()
        else item.interfaceTags.filter { it.contains(query, ignoreCase = true) }
    val displayedTags = if (matchedTags.isEmpty()) item.interfaceTags.take(4)
        else (matchedTags + item.interfaceTags.filter { it !in matchedTags })
            .take(maxOf(4, matchedTags.size))
    val hasIpMatch = query.isNotBlank() &&
        item.freeIps.any { it.contains(query, ignoreCase = true) }
    val ipPage = pageWireGuardIps(item.freeIps, query, ipPageRequest)
    LaunchedEffect(query, item.subnet) {
        ipPageRequest = 0
        if (hasIpMatch) showFree = true
    }
    val percent = if (item.capacity.signum() > 0) {
        (item.used.toDouble() / item.capacity.toDouble() * 100).coerceIn(0.0, 100.0)
    } else 0.0
    val percentLabel = when {
        percent > 0 && percent < 1 -> "<1%"
        else -> "${kotlin.math.round(percent).toInt()}%"
    }
    // همان قانونِ یکدستِ باندِ مصرف: ۵۰ نارنجی، ۸۰ نارنجی تیره، ۱۰۰ قرمز.
    val barColor = when {
        percent >= 100 -> UsageBand.RED
        percent >= 80 -> UsageBand.DEEP_ORANGE
        percent >= 50 -> UsageBand.ORANGE
        else -> UsageBand.GREEN
    }.colorOn(theme.cardSurfaceColor)
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(item.subnet, fontSize = DsFont.Base, fontWeight = FontWeight.Bold, color = theme.inkColor,
                style = TextStyle(textDirection = TextDirection.Ltr), modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(DsRadius.Full)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(percentLabel, fontSize = DsFont.Caption, color = theme.inkColor,
                    style = TextStyle(textDirection = TextDirection.Ltr))
            }
        }
        if (item.interfaceTags.isEmpty()) {
            Text(stringResource(R.string.wg_no_tags), fontSize = DsFont.Body, color = theme.mutedColor)
        } else {
            com.mrm.pgmanager.ui.components.PGWrapRow {
                displayedTags.forEach { tag ->
                    WireGuardChip(text = tag)
                }
                if (item.interfaceTags.size > displayedTags.size) {
                    WireGuardChip(text = "+${item.interfaceTags.size - displayedTags.size}")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            WireGuardMetricTile(stringResource(R.string.wg_used), item.used, Modifier.weight(1f))
            WireGuardMetricTile(stringResource(R.string.wg_free), item.free, Modifier.weight(1f))
            WireGuardMetricTile(stringResource(R.string.wg_capacity), item.capacity, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.wg_usage), fontSize = DsFont.Body, color = theme.mutedColor, modifier = Modifier.weight(1f))
            Text(percentLabel, fontSize = DsFont.Body, color = theme.inkColor, style = TextStyle(textDirection = TextDirection.Ltr))
            Text(" / ", fontSize = DsFont.Body, color = theme.mutedColor)
            Text(stringResource(R.string.wg_used_count, item.used.toString()), fontSize = DsFont.Body, color = theme.mutedColor)
        }
        PGProgressBar(
            progress = percent.toFloat() / 100f,
            modifier = Modifier.fillMaxWidth(),
            height = 8.dp,
            track = theme.searchBgColor,
            fill = barColor,
            introKey = "wireguard:${item.subnet}",
            introFill = if (percent < 50) null else UsageBand.GREEN.colorOn(theme.cardSurfaceColor)
        )
        if (item.freeIps.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().clip(DsRadius.Lg)
                    .background(com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger.copy(alpha = 0.10f))
                    .border(BorderStroke(DsBorder.Hairline, com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger.copy(alpha = 0.35f)), DsRadius.Lg)
                    .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Sm)
            ) {
                Text(stringResource(R.string.wg_no_free), fontSize = DsFont.Body,
                    color = theme.dangerTextColor)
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
                            fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                        Text(stringResource(R.string.wg_free_preview, minOf(20, ipPage.total)),
                            fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                    PGSecondaryButton(
                        stringResource(if (showFree) R.string.wg_hide_preview else R.string.wg_show_preview),
                        onClick = { showFree = !showFree }
                    )
                }
                if (showFree) {
                    com.mrm.pgmanager.ui.components.PGWrapRow {
                        ipPage.ips.forEach { ip ->
                            WireGuardChip(text = ip)
                        }
                    }
                    if (ipPage.total > ipPage.ips.size) {
                        Text(
                            stringResource(
                                R.string.wireguard_ip_page,
                                ipPage.start + 1, ipPage.end, ipPage.total
                            ),
                            fontSize = DsFont.Caption, color = theme.mutedColor
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            PGSecondaryButton(
                                stringResource(R.string.wireguard_previous_ips),
                                onClick = { ipPageRequest = ipPage.page - 1 },
                                enabled = ipPage.page > 0
                            )
                            PGSecondaryButton(
                                stringResource(R.string.wireguard_next_ips),
                                onClick = { ipPageRequest = ipPage.page + 1 },
                                enabled = ipPage.page < ipPage.lastPage
                            )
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
            .padding(horizontal = 8.dp, vertical = DsSpacing.Xxs)
    ) {
        Text(text, fontSize = DsFont.Caption, color = theme.inkColor, style = TextStyle(textDirection = TextDirection.Ltr))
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
        Text(label, fontSize = DsFont.Small, color = theme.mutedColor)
        Text(value.toString(), fontSize = DsFont.Base, fontWeight = FontWeight.SemiBold, color = theme.inkColor,
            style = TextStyle(textDirection = TextDirection.Ltr))
    }
}
