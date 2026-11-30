package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState
import org.json.JSONArray
import org.json.JSONObject

/**
 * ویرایشگرِ بصریِ کانفیگِ کور (Xray): اینباندها، اوتباندها و قانون‌های روتینگ
 * به‌صورتِ فهرست و فرم، روی همان JSONِ درفت. هر ویرایش روی یک کپیِ عمیق از
 * درختِ JSON انجام می‌شود و کلیدهای ناشناخته دست‌نخورده می‌مانند؛ برای هر
 * آیتم هم «JSON خامِ همین آیتم» راهِ فرار است. حالتِ JSONِ خامِ ویرایشگرِ کور
 * همچنان راهِ کامل است — این نما پوششِ بصریِ بخش‌های اصلی است.
 */

private val INBOUND_PROTOCOLS = listOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http", "wireguard", "tun", "dokodemo-door")
private val OUTBOUND_PROTOCOLS = listOf("freedom", "blackhole", "vless", "vmess", "trojan", "shadowsocks", "socks", "http", "wireguard", "dns", "loopback")
private val NETWORKS = listOf("tcp", "ws", "grpc", "httpupgrade", "xhttp", "splithttp", "kcp", "quic", "http")
private val SECURITIES = listOf("none", "tls", "reality")

private fun JSONObject.obj(key: String): JSONObject? = if (isNull(key)) null else optJSONObject(key)
private fun JSONObject.ensureObj(key: String): JSONObject =
    obj(key) ?: JSONObject().also { put(key, it) }
private fun JSONObject.arr(key: String): JSONArray? = if (isNull(key)) null else optJSONArray(key)
private fun JSONObject.ensureArr(key: String): JSONArray =
    arr(key) ?: JSONArray().also { put(key, it) }
private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")
private fun JSONArray.objAt(index: Int): JSONObject? = optJSONObject(index)

private fun linesToArray(text: String): JSONArray =
    JSONArray().apply { text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) } }

private fun arrayToLines(array: JSONArray?): String {
    if (array == null) return ""
    return (0 until array.length()).joinToString("\n") { array.optString(it) }
}

private fun csvToArray(text: String): JSONArray =
    JSONArray().apply { text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) } }

private fun arrayToCsv(array: JSONArray?): String {
    if (array == null) return ""
    return (0 until array.length()).joinToString(", ") { array.optString(it) }
}

@Composable
internal fun CoreVisualEditor(
    configJson: String,
    isWireGuard: Boolean,
    enabled: Boolean,
    onChange: (String) -> Unit
) {
    val theme = LocalThemeState.current
    if (isWireGuard) {
        Text(stringResource(R.string.core_visual_wg_hint), fontSize = 12.sp, color = theme.mutedColor)
        return
    }
    val root = remember(configJson) { runCatching { JSONObject(configJson) }.getOrNull() }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = 12.sp, color = theme.mutedColor)
        return
    }
    var section by remember { mutableStateOf(0) }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<VisualPicker?>(null) }

    fun mutate(block: (JSONObject) -> Unit) {
        val copy = JSONObject(root.toString())
        block(copy)
        onChange(copy.toString(2))
    }

    val inbounds = root.arr("inbounds")
    val outbounds = root.arr("outbounds")
    val rules = root.obj("routing")?.arr("rules")
    val outboundTags = remember(outbounds) {
        buildList {
            if (outbounds != null) for (i in 0 until outbounds.length()) {
                outbounds.objAt(i)?.str("tag")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        VisualSectionChip(stringResource(R.string.core_visual_inbounds) + " (${inbounds?.length() ?: 0})", section == 0) { section = 0 }
        VisualSectionChip(stringResource(R.string.core_visual_outbounds) + " (${outbounds?.length() ?: 0})", section == 1) { section = 1 }
        VisualSectionChip(stringResource(R.string.core_visual_routing) + " (${rules?.length() ?: 0})", section == 2) { section = 2 }
    }

    when (section) {
        0 -> VisualItemList(
            count = inbounds?.length() ?: 0,
            enabled = enabled,
            expandedKey = expandedKey,
            keyPrefix = "in",
            title = { i ->
                val item = inbounds?.objAt(i)
                (item?.str("tag")?.takeIf { it.isNotBlank() } ?: item?.str("protocol") ?: "—") +
                    (item?.let { if (it.has("port")) " · ${it.optInt("port")}" else "" } ?: "")
            },
            subtitle = { i ->
                val item = inbounds?.objAt(i)
                listOfNotNull(
                    item?.str("protocol")?.takeIf { it.isNotBlank() },
                    item?.obj("streamSettings")?.str("network")?.takeIf { it.isNotBlank() },
                    item?.obj("streamSettings")?.str("security")?.takeIf { it.isNotBlank() && it != "none" }
                ).joinToString(" · ")
            },
            onToggle = { expandedKey = if (expandedKey == it) null else it },
            onDelete = { i ->
                mutate { copy ->
                    copy.arr("inbounds")?.remove(i)
                }
                expandedKey = null
            },
            onAdd = {
                mutate { copy ->
                    copy.ensureArr("inbounds").put(
                        JSONObject()
                            .put("tag", "in-${(inbounds?.length() ?: 0) + 1}")
                            .put("protocol", "vless")
                            .put("port", 443)
                            .put("settings", JSONObject().put("clients", JSONArray()).put("decryption", "none"))
                            .put("streamSettings", JSONObject().put("network", "tcp").put("security", "none"))
                    )
                }
            },
            editor = { i ->
                val item = inbounds?.objAt(i)
                if (item != null) InboundItemEditor(
                    item = item, enabled = enabled,
                    onEdit = { edit -> mutate { copy -> copy.arr("inbounds")?.objAt(i)?.let(edit) } },
                    openPicker = { picker = it }, picker = picker
                )
            }
        )
        1 -> VisualItemList(
            count = outbounds?.length() ?: 0,
            enabled = enabled,
            expandedKey = expandedKey,
            keyPrefix = "out",
            title = { i ->
                val item = outbounds?.objAt(i)
                item?.str("tag")?.takeIf { it.isNotBlank() } ?: item?.str("protocol") ?: "—"
            },
            subtitle = { i ->
                val item = outbounds?.objAt(i)
                val vnext = item?.obj("settings")?.arr("vnext")?.objAt(0)
                listOfNotNull(
                    item?.str("protocol")?.takeIf { it.isNotBlank() },
                    vnext?.let { "${it.str("address")}:${it.optInt("port")}".takeIf { s -> s.length > 1 } }
                ).joinToString(" · ")
            },
            onToggle = { expandedKey = if (expandedKey == it) null else it },
            onDelete = { i ->
                mutate { copy -> copy.arr("outbounds")?.remove(i) }
                expandedKey = null
            },
            onAdd = {
                mutate { copy ->
                    copy.ensureArr("outbounds").put(
                        JSONObject().put("tag", "out-${(outbounds?.length() ?: 0) + 1}").put("protocol", "freedom")
                    )
                }
            },
            editor = { i ->
                val item = outbounds?.objAt(i)
                if (item != null) OutboundItemEditor(
                    item = item, enabled = enabled,
                    onEdit = { edit -> mutate { copy -> copy.arr("outbounds")?.objAt(i)?.let(edit) } },
                    openPicker = { picker = it }, picker = picker
                )
            }
        )
        else -> VisualItemList(
            count = rules?.length() ?: 0,
            enabled = enabled,
            expandedKey = expandedKey,
            keyPrefix = "rule",
            title = { i ->
                val item = rules?.objAt(i)
                "→ " + (item?.str("outboundTag")?.takeIf { it.isNotBlank() } ?: "—")
            },
            subtitle = { i ->
                val item = rules?.objAt(i)
                listOfNotNull(
                    item?.arr("domain")?.length()?.let { "domain ×$it" },
                    item?.arr("ip")?.length()?.let { "ip ×$it" },
                    item?.arr("inboundTag")?.length()?.let { "inbound ×$it" },
                    item?.str("port")?.takeIf { it.isNotBlank() }?.let { "port $it" }
                ).joinToString(" · ")
            },
            onToggle = { expandedKey = if (expandedKey == it) null else it },
            onDelete = { i ->
                mutate { copy -> copy.obj("routing")?.arr("rules")?.remove(i) }
                expandedKey = null
            },
            onMove = { i, delta ->
                mutate { copy ->
                    val arr = copy.obj("routing")?.arr("rules") ?: return@mutate
                    val target = i + delta
                    if (target in 0 until arr.length()) {
                        val item = arr.get(i)
                        arr.remove(i)
                        // JSONArray has no insert; rebuild in the new order.
                        val items = (0 until arr.length()).map { arr.get(it) }.toMutableList()
                        items.add(target, item)
                        val rebuilt = JSONArray().apply { items.forEach { put(it) } }
                        copy.obj("routing")?.put("rules", rebuilt)
                    }
                }
            },
            onAdd = {
                mutate { copy ->
                    copy.ensureObj("routing").ensureArr("rules").put(
                        JSONObject().put("type", "field").put("outboundTag", outboundTags.firstOrNull() ?: "direct")
                    )
                }
            },
            editor = { i ->
                val item = rules?.objAt(i)
                if (item != null) RoutingRuleEditor(
                    item = item, enabled = enabled, outboundTags = outboundTags,
                    onEdit = { edit -> mutate { copy -> copy.obj("routing")?.arr("rules")?.objAt(i)?.let(edit) } },
                    openPicker = { picker = it }, picker = picker
                )
            }
        )
    }

    picker?.let { active ->
        HostEditorOptionsDialog(
            title = active.title,
            searchLabel = stringResource(R.string.search),
            choices = active.options.map { HostEditorChoice(it, it) },
            selected = active.selected,
            onDismiss = { picker = null },
            onSelect = { active.onSelect(it); picker = null }
        )
    }
}

private data class VisualPicker(
    val id: String,
    val title: String,
    val options: List<String>,
    val selected: String,
    val onSelect: (String) -> Unit
)

@Composable
private fun VisualSectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeState.current
    Box(
        Modifier.clip(DsRadius.Full)
            .background(if (selected) theme.accentPrimary else theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, if (selected) theme.accentPrimary else theme.borderColor), DsRadius.Full)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.sp, color = if (selected) theme.onAccent else theme.mutedColor)
    }
}

@Composable
private fun VisualItemList(
    count: Int,
    enabled: Boolean,
    expandedKey: String?,
    keyPrefix: String,
    title: (Int) -> String,
    subtitle: (Int) -> String,
    onToggle: (String) -> Unit,
    onDelete: (Int) -> Unit,
    onAdd: () -> Unit,
    onMove: ((Int, Int) -> Unit)? = null,
    editor: @Composable (Int) -> Unit
) {
    val theme = LocalThemeState.current
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        for (i in 0 until count) {
            val key = "$keyPrefix-$i"
            Column(
                Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                    .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = enabled) { onToggle(key) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title(i), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                        val sub = subtitle(i)
                        if (sub.isNotBlank()) Text(sub, fontSize = 11.sp, color = theme.mutedColor)
                    }
                    if (onMove != null) {
                        HostEditorSmallIconButton(AppIcon.Prev, stringResource(R.string.st_node_move_up), enabled && i > 0, "visual_up_$key") { onMove(i, -1) }
                        HostEditorSmallIconButton(AppIcon.Next, stringResource(R.string.st_node_move_down), enabled && i < count - 1, "visual_down_$key") { onMove(i, 1) }
                    }
                }
                if (expandedKey == key) {
                    editor(i)
                    PGSecondaryButton(
                        stringResource(R.string.core_visual_delete_item),
                        onClick = { onDelete(i) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        PGSecondaryButton(
            stringResource(R.string.core_visual_add), onClick = onAdd, enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun VText(
    labelRes: Int,
    value: String,
    enabled: Boolean,
    tag: String,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit
) {
    HostEditorTextField(
        label = stringResource(labelRes), value = value, onChange = onChange,
        enabled = enabled, singleLine = singleLine, keyboardType = keyboardType,
        tag = tag, technical = true
    )
}

@Composable
private fun VChoice(
    labelRes: Int,
    value: String,
    options: List<String>,
    enabled: Boolean,
    tag: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onSelect: (String) -> Unit
) {
    val label = stringResource(labelRes)
    val pickerId = "picker-$tag"
    HostEditorPickerField(
        label = label, value = value.ifBlank { "—" }, enabled = enabled,
        tag = tag, expanded = picker?.id == pickerId, onClick = {
            openPicker(VisualPicker(pickerId, label, (options + value).distinct(), value, onSelect))
        }
    )
}

/** فیلدهای مشترکِ streamSettings برای اینباند و اوتباند (شبکه/امنیت + زیرتنظیم‌ها). */
@Composable
private fun StreamFields(
    stream: JSONObject?,
    enabled: Boolean,
    realityMode: RealityMode,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    tagPrefix: String,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val network = stream?.str("network")?.ifBlank { "tcp" } ?: "tcp"
    val security = stream?.str("security")?.ifBlank { "none" } ?: "none"
    VChoice(R.string.core_visual_network, network, NETWORKS, enabled, "${tagPrefix}_network", picker, openPicker) { value ->
        onEdit { item ->
            val s = item.ensureObj("streamSettings")
            s.put("network", value)
        }
    }
    VChoice(R.string.core_visual_security, security, SECURITIES, enabled, "${tagPrefix}_security", picker, openPicker) { value ->
        onEdit { item ->
            val s = item.ensureObj("streamSettings")
            s.put("security", value)
            if (value == "reality" && s.obj("realitySettings") == null) s.put("realitySettings", JSONObject())
            if (value == "tls" && s.obj("tlsSettings") == null) s.put("tlsSettings", JSONObject())
        }
    }
    if (security == "reality") {
        val reality = stream?.obj("realitySettings")
        if (realityMode == RealityMode.SERVER) {
            VText(R.string.core_visual_dest, reality?.str("dest") ?: "", enabled, "${tagPrefix}_dest") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("dest", value) }
            }
            VText(R.string.core_visual_server_names, arrayToCsv(reality?.arr("serverNames")), enabled, "${tagPrefix}_servernames") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("serverNames", csvToArray(value)) }
            }
            VText(R.string.core_visual_private_key, reality?.str("privateKey") ?: "", enabled, "${tagPrefix}_privkey") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("privateKey", value) }
            }
            VText(R.string.core_visual_short_ids, arrayToCsv(reality?.arr("shortIds")), enabled, "${tagPrefix}_shortids") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("shortIds", csvToArray(value)) }
            }
        } else {
            VText(R.string.core_visual_public_key, reality?.str("publicKey") ?: "", enabled, "${tagPrefix}_pubkey") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("publicKey", value) }
            }
            VText(R.string.core_visual_short_ids, reality?.str("shortId") ?: "", enabled, "${tagPrefix}_shortid") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("shortId", value) }
            }
            VText(R.string.core_visual_server_name, reality?.str("serverName") ?: "", enabled, "${tagPrefix}_rsni") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("serverName", value) }
            }
            VText(R.string.core_visual_fingerprint, reality?.str("fingerprint") ?: "", enabled, "${tagPrefix}_rfp") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("fingerprint", value) }
            }
        }
    }
    if (security == "tls") {
        val tls = stream?.obj("tlsSettings")
        VText(R.string.core_visual_server_name, tls?.str("serverName") ?: "", enabled, "${tagPrefix}_sni") { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("serverName", value) }
        }
        VText(R.string.core_visual_fingerprint, tls?.str("fingerprint") ?: "", enabled, "${tagPrefix}_fp") { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("fingerprint", value) }
        }
    }
    when (network) {
        "ws" -> {
            val ws = stream?.obj("wsSettings")
            VText(R.string.core_visual_path, ws?.str("path") ?: "", enabled, "${tagPrefix}_wspath") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").put("path", value) }
            }
            VText(R.string.core_visual_host, ws?.obj("headers")?.str("Host") ?: "", enabled, "${tagPrefix}_wshost") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").ensureObj("headers").put("Host", value) }
            }
        }
        "grpc" -> {
            val grpc = stream?.obj("grpcSettings")
            VText(R.string.core_visual_service_name, grpc?.str("serviceName") ?: "", enabled, "${tagPrefix}_grpcsvc") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").put("serviceName", value) }
            }
        }
        "httpupgrade", "xhttp", "splithttp" -> {
            val settingsKey = when (network) {
                "httpupgrade" -> "httpupgradeSettings"
                "xhttp" -> "xhttpSettings"
                else -> "splithttpSettings"
            }
            val transport = stream?.obj(settingsKey)
            VText(R.string.core_visual_path, transport?.str("path") ?: "", enabled, "${tagPrefix}_tpath") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("path", value) }
            }
            VText(R.string.core_visual_host, transport?.str("host") ?: "", enabled, "${tagPrefix}_thost") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("host", value) }
            }
        }
    }
}

private enum class RealityMode { SERVER, CLIENT }

@Composable
private fun RawItemEditor(item: JSONObject, enabled: Boolean, tagPrefix: String, onEdit: ((JSONObject) -> Unit) -> Unit) {
    var showRaw by remember(item) { mutableStateOf(false) }
    var rawText by remember(item) { mutableStateOf(item.toString(2)) }
    PGSecondaryButton(
        stringResource(R.string.core_visual_raw_item),
        onClick = { showRaw = !showRaw },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    )
    if (showRaw) {
        HostEditorTextField(
            label = stringResource(R.string.core_visual_raw_item), value = rawText,
            onChange = { rawText = it }, enabled = enabled, singleLine = false,
            tag = "${tagPrefix}_raw", technical = true
        )
        val parsed = remember(rawText) { runCatching { JSONObject(rawText) }.getOrNull() }
        PGSecondaryButton(
            stringResource(R.string.action_done),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (parsed != null) onEdit { target ->
                    // جایگزینیِ کاملِ محتوای آیتم با متنِ خامِ ویرایش‌شده.
                    val keys = target.keys().asSequence().toList()
                    keys.forEach { target.remove(it) }
                    parsed.keys().forEach { key -> target.put(key, parsed.get(key)) }
                }
            },
            enabled = enabled && parsed != null
        )
    }
}

@Composable
private fun InboundItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    openPicker: (VisualPicker) -> Unit,
    picker: VisualPicker?
) {
    val protocol = item.str("protocol")
    VText(R.string.core_visual_tag, item.str("tag"), enabled, "in_tag") { value ->
        onEdit { it.put("tag", value) }
    }
    VChoice(R.string.core_visual_protocol, protocol, INBOUND_PROTOCOLS, enabled, "in_protocol", picker, openPicker) { value ->
        onEdit { it.put("protocol", value) }
    }
    VText(
        R.string.core_visual_port, if (item.isNull("port")) "" else item.optInt("port").toString(),
        enabled, "in_port", keyboardType = KeyboardType.Number
    ) { value ->
        onEdit { target ->
            val port = value.toIntOrNull()
            if (port != null) target.put("port", port) else if (value.isBlank()) target.remove("port")
        }
    }
    VText(R.string.core_visual_listen, item.str("listen"), enabled, "in_listen") { value ->
        onEdit { target -> if (value.isBlank()) target.remove("listen") else target.put("listen", value) }
    }
    if (protocol == "vless") {
        VText(R.string.core_visual_decryption, item.obj("settings")?.str("decryption") ?: "", enabled, "in_decryption") { value ->
            onEdit { it.ensureObj("settings").put("decryption", value) }
        }
    }
    StreamFields(
        stream = item.obj("streamSettings"), enabled = enabled, realityMode = RealityMode.SERVER,
        picker = picker, openPicker = openPicker, tagPrefix = "in", onEdit = onEdit
    )
    RawItemEditor(item, enabled, "in", onEdit)
}

@Composable
private fun OutboundItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    openPicker: (VisualPicker) -> Unit,
    picker: VisualPicker?
) {
    val protocol = item.str("protocol")
    VText(R.string.core_visual_tag, item.str("tag"), enabled, "out_tag") { value ->
        onEdit { it.put("tag", value) }
    }
    VChoice(R.string.core_visual_protocol, protocol, OUTBOUND_PROTOCOLS, enabled, "out_protocol", picker, openPicker) { value ->
        onEdit { it.put("protocol", value) }
    }
    if (protocol in listOf("vless", "vmess", "trojan")) {
        val vnext = item.obj("settings")?.arr("vnext")?.objAt(0)
        val user = vnext?.arr("users")?.objAt(0)
        VText(R.string.core_visual_address, vnext?.str("address") ?: "", enabled, "out_address") { value ->
            onEdit { it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0).put("address", value) }
        }
        VText(
            R.string.core_visual_port, vnext?.let { if (it.isNull("port")) "" else it.optInt("port").toString() } ?: "",
            enabled, "out_port", keyboardType = KeyboardType.Number
        ) { value ->
            onEdit { target ->
                val port = value.toIntOrNull()
                if (port != null) target.ensureObj("settings").ensureArr("vnext").ensureObjAt(0).put("port", port)
            }
        }
        VText(R.string.core_visual_uuid, user?.str("id") ?: "", enabled, "out_uuid") { value ->
            onEdit {
                it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                    .ensureArr("users").ensureObjAt(0).put("id", value)
            }
        }
        if (protocol == "vless") {
            VText(R.string.core_visual_flow, user?.str("flow") ?: "", enabled, "out_flow") { value ->
                onEdit {
                    it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                        .ensureArr("users").ensureObjAt(0).put("flow", value)
                }
            }
            VText(R.string.core_visual_encryption, user?.str("encryption") ?: "", enabled, "out_encryption") { value ->
                onEdit {
                    it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                        .ensureArr("users").ensureObjAt(0).put("encryption", value)
                }
            }
        }
        StreamFields(
            stream = item.obj("streamSettings"), enabled = enabled, realityMode = RealityMode.CLIENT,
            picker = picker, openPicker = openPicker, tagPrefix = "out", onEdit = onEdit
        )
    }
    if (protocol == "shadowsocks") {
        val server = item.obj("settings")?.arr("servers")?.objAt(0)
        VText(R.string.core_visual_address, server?.str("address") ?: "", enabled, "out_ss_address") { value ->
            onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("address", value) }
        }
        VText(
            R.string.core_visual_port, server?.let { if (it.isNull("port")) "" else it.optInt("port").toString() } ?: "",
            enabled, "out_ss_port", keyboardType = KeyboardType.Number
        ) { value ->
            onEdit { target ->
                val port = value.toIntOrNull()
                if (port != null) target.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("port", port)
            }
        }
        VText(R.string.core_visual_uuid, server?.str("password") ?: "", enabled, "out_ss_password") { value ->
            onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("password", value) }
        }
        VText(R.string.core_visual_encryption, server?.str("method") ?: "", enabled, "out_ss_method") { value ->
            onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("method", value) }
        }
    }
    RawItemEditor(item, enabled, "out", onEdit)
}

@Composable
private fun RoutingRuleEditor(
    item: JSONObject,
    enabled: Boolean,
    outboundTags: List<String>,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    openPicker: (VisualPicker) -> Unit,
    picker: VisualPicker?
) {
    VChoice(
        R.string.core_visual_outbound_tag, item.str("outboundTag"), outboundTags, enabled,
        "rule_outbound", picker, openPicker
    ) { value ->
        onEdit { it.put("outboundTag", value) }
    }
    VText(R.string.core_visual_domains, arrayToLines(item.arr("domain")), enabled, "rule_domain", singleLine = false) { value ->
        onEdit { target ->
            val array = linesToArray(value)
            if (array.length() == 0) target.remove("domain") else target.put("domain", array)
        }
    }
    VText(R.string.core_visual_ips, arrayToLines(item.arr("ip")), enabled, "rule_ip", singleLine = false) { value ->
        onEdit { target ->
            val array = linesToArray(value)
            if (array.length() == 0) target.remove("ip") else target.put("ip", array)
        }
    }
    VText(R.string.core_visual_inbound_tags, arrayToLines(item.arr("inboundTag")), enabled, "rule_inbound", singleLine = false) { value ->
        onEdit { target ->
            val array = linesToArray(value)
            if (array.length() == 0) target.remove("inboundTag") else target.put("inboundTag", array)
        }
    }
    VText(R.string.core_visual_port, item.str("port"), enabled, "rule_port") { value ->
        onEdit { target -> if (value.isBlank()) target.remove("port") else target.put("port", value) }
    }
    VText(R.string.core_visual_network, item.str("network"), enabled, "rule_network") { value ->
        onEdit { target -> if (value.isBlank()) target.remove("network") else target.put("network", value) }
    }
    VText(R.string.core_visual_protocols, arrayToLines(item.arr("protocol")), enabled, "rule_protocol", singleLine = false) { value ->
        onEdit { target ->
            val array = linesToArray(value)
            if (array.length() == 0) target.remove("protocol") else target.put("protocol", array)
        }
    }
    RawItemEditor(item, enabled, "rule", onEdit)
}

private fun JSONArray.ensureObjAt(index: Int): JSONObject {
    while (length() <= index) put(JSONObject())
    return getJSONObject(index)
}
