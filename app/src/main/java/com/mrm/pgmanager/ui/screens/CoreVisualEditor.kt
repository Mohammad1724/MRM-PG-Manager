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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.GlassRed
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
private val NETWORKS = listOf("tcp", "ws", "grpc", "httpupgrade", "xhttp", "splithttp", "kcp", "quic", "http", "xdrive")
private val XHTTP_MODES = listOf("auto", "packet-up", "stream-up", "stream-one")
private val SECURITIES = listOf("none", "tls", "reality")

/**
 * روش‌های شدوساکسِ پنل: فهرستِ کیت (SHADOWSOCKS_ENCRYPTION_METHODS) با حذفِ
 * روش‌های ممنوعِ ویرایشگرِ کورِ پنل (هرچه با x شروع شود + 2022-blake3-chacha20-poly1305)
 * — دقیقاً ۸ روش، به همان ترتیبِ کیت.
 */
private val SS_METHODS = listOf(
    "chacha20-poly1305", "chacha20-ietf-poly1305",
    "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm",
    "aes-128-gcm", "aes-256-gcm", "none", "plain"
)
private val SS_NETWORKS = listOf("tcp", "udp", "tcp,udp")

/** فقط این دو روشِ ۲۰۲۲ فیلدِ رمز و دکمهٔ تولیدِ رمز دارند (عینِ پنل). */
private val SS_PASSWORD_METHODS = listOf("2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm")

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

private data class VisualPicker(
    val id: String,
    val title: String,
    val options: List<String>,
    val selected: String,
    val onSelect: (String) -> Unit
)



@Composable
private fun VText(
    labelRes: Int,
    value: String,
    enabled: Boolean,
    tag: String,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    hintRes: Int = 0,
    onChange: (String) -> Unit
) {
    HostEditorTextField(
        label = stringResource(labelRes), value = value, onChange = onChange,
        enabled = enabled, hint = if (hintRes != 0) stringResource(hintRes) else "",
        singleLine = singleLine, keyboardType = keyboardType,
        tag = tag, technical = true, modifier = modifier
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
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    val label = stringResource(labelRes)
    val pickerId = "picker-$tag"
    HostEditorPickerField(
        label = label, value = value.ifBlank { "—" }, enabled = enabled,
        tag = tag, expanded = picker?.id == pickerId, modifier = modifier, onClick = {
            openPicker(VisualPicker(pickerId, label, (options + value).distinct(), value, onSelect))
        }
    )
}

/** تیترِ بخش عینِ پنل (Transport / Security / …) — درشت و پررنگ، بدونِ کارت. */
@Composable
private fun VSectionHeader(titleRes: Int) {
    val theme = LocalThemeState.current
    Text(stringResource(titleRes), fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor)
}

/** زیرتیترِ بخش عینِ پنل (Transport details / Security details). */
@Composable
private fun VSubHeader(titleRes: Int) {
    val theme = LocalThemeState.current
    Text(stringResource(titleRes), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.mutedColor)
}

/** ردیفِ دوفیلدیِ عینِ پنل (Tag|Protocol، Listen|Port، Host|Path). */
@Composable
private fun VPair(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) { content() }
}

/** شبکه‌هایی که بلوکِ جزئیاتِ حمل دارند (عینِ پنل) — فقط برای این‌ها زیرتیترِ «جزئیات حمل» می‌آید. */
private val NETWORKS_WITH_DETAILS = listOf("ws", "grpc", "httpupgrade", "xhttp", "splithttp", "xdrive")

/**
 * فیلدهای مشترکِ streamSettings برای اینباند و اوتباند، با چیدمانِ عینِ پنل:
 * اینباند = بخشِ حمل + جزئیاتِ حمل، بعد بخشِ امنیت + جزئیاتِ امنیت؛ اوتباند =
 * یک بخشِ «استریم و امنیت» بدونِ زیرتیتر. برچسبِ انتخاب‌گرِ شبکه/امنیت هم
 * بینِ اینباند و اوتباند فرق می‌کند (نوع حمل/پروتکل حمل، نوع امنیت).
 */
@Composable
private fun StreamFields(
    stream: JSONObject?,
    enabled: Boolean,
    realityMode: RealityMode,
    outbound: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    tagPrefix: String,
    protocol: String = "",
    flow: String = "",
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val network = stream?.str("network")?.ifBlank { "tcp" } ?: "tcp"
    val security = stream?.str("security")?.ifBlank { "none" } ?: "none"
    if (outbound) {
        VSectionHeader(R.string.core_visual_sec_stream_security)
    } else {
        VSectionHeader(R.string.core_visual_sec_transport)
    }
    VChoice(
        if (outbound) R.string.core_visual_transport_protocol else R.string.core_visual_transport_type,
        network, NETWORKS, enabled, "${tagPrefix}_network", picker, openPicker
    ) { value ->
        onEdit { item ->
            val s = item.ensureObj("streamSettings")
            s.put("network", value)
        }
    }
    if (!outbound && network in NETWORKS_WITH_DETAILS) {
        VSubHeader(R.string.core_visual_sec_transport_details)
    }
    when (network) {
        "ws" -> {
            val ws = stream?.obj("wsSettings")
            if (outbound) {
                VText(
                    R.string.core_visual_path, ws?.str("path") ?: "", enabled, "${tagPrefix}_wspath",
                    hintRes = R.string.core_visual_ph_out_ws_path
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").put("path", value) }
                }
                VText(
                    R.string.core_visual_host, ws?.obj("headers")?.str("Host") ?: "", enabled, "${tagPrefix}_wshost",
                    hintRes = R.string.core_visual_ph_address
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").ensureObj("headers").put("Host", value) }
                }
            } else {
                // ترتیبِ پنل: Host|Path کنارِ هم.
                VPair {
                    VText(
                        R.string.core_visual_host, ws?.obj("headers")?.str("Host") ?: "", enabled, "${tagPrefix}_wshost",
                        modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_ws_host
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").ensureObj("headers").put("Host", value) }
                    }
                    VText(
                        R.string.core_visual_path, ws?.str("path") ?: "", enabled, "${tagPrefix}_wspath",
                        modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_ws_path
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").put("path", value) }
                    }
                }
            }
        }
        "grpc" -> {
            val grpc = stream?.obj("grpcSettings")
            VText(
                R.string.core_visual_service_name, grpc?.str("serviceName") ?: "", enabled, "${tagPrefix}_grpcsvc",
                hintRes = if (outbound) R.string.core_visual_ph_grpc_service else 0
            ) { value ->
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
            if (outbound) {
                VText(
                    R.string.core_visual_path, transport?.str("path") ?: "", enabled, "${tagPrefix}_tpath",
                    hintRes = if (network == "xhttp") R.string.core_visual_ph_xhttp_path else 0
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("path", value) }
                }
                VText(R.string.core_visual_host, transport?.str("host") ?: "", enabled, "${tagPrefix}_thost") { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("host", value) }
                }
            } else {
                // ترتیبِ پنل: Host|Path کنارِ هم.
                VPair {
                    VText(
                        R.string.core_visual_host, transport?.str("host") ?: "", enabled, "${tagPrefix}_thost",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("host", value) }
                    }
                    VText(
                        R.string.core_visual_path, transport?.str("path") ?: "", enabled, "${tagPrefix}_tpath",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("path", value) }
                    }
                }
            }
            if (network == "xhttp") {
                VChoice(R.string.core_visual_mode, transport?.str("mode")?.ifBlank { "auto" } ?: "auto", XHTTP_MODES, enabled, "${tagPrefix}_tmode", picker, openPicker) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("mode", value) }
                }
            }
        }
        "xdrive" -> {
            val xdrive = stream?.obj("xdriveSettings")
            VText(R.string.core_visual_xdrive_service, xdrive?.str("service") ?: "", enabled, "${tagPrefix}_xdservice") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("xdriveSettings").put("service", value) }
            }
            VText(R.string.core_visual_xdrive_remote_folder, xdrive?.str("remoteFolder") ?: "", enabled, "${tagPrefix}_xdfolder") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("xdriveSettings").put("remoteFolder", value) }
            }
        }
    }
    if (!outbound) {
        VSectionHeader(R.string.core_visual_sec_security)
    }
    VChoice(R.string.core_visual_security_type, security, SECURITIES, enabled, "${tagPrefix}_security", picker, openPicker) { value ->
        onEdit { item ->
            val s = item.ensureObj("streamSettings")
            s.put("security", value)
            if (value == "reality" && s.obj("realitySettings") == null) s.put("realitySettings", JSONObject())
            if (value == "tls" && s.obj("tlsSettings") == null) s.put("tlsSettings", JSONObject())
        }
    }
    // Flowِ اینباند فقط برای vless، درست زیرِ انتخاب‌گرِ امنیت (عینِ پنل؛ مقدار در settings.flow).
    if (!outbound && protocol == "vless") {
        VChoice(R.string.core_visual_flow, flow, listOf("", "xtls-rprx-vision"), enabled, "${tagPrefix}_flow", picker, openPicker) { value ->
            onEdit { item ->
                val settings = item.ensureObj("settings")
                if (value.isBlank()) settings.remove("flow") else settings.put("flow", value)
            }
        }
    }
    if (!outbound && security != "none") {
        VSubHeader(R.string.core_visual_sec_security_details)
    }
    if (security == "reality") {
        val reality = stream?.obj("realitySettings")
        if (realityMode == RealityMode.SERVER) {
            VText(
                R.string.core_visual_dest, reality?.str("dest") ?: "", enabled, "${tagPrefix}_dest",
                hintRes = R.string.core_visual_ph_reality_target
            ) { value ->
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
            VText(
                R.string.core_visual_server_public_key, reality?.str("publicKey") ?: "", enabled, "${tagPrefix}_pubkey",
                hintRes = R.string.core_visual_ph_public_key
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("publicKey", value) }
            }
            VText(
                R.string.core_visual_short_id, reality?.str("shortId") ?: "", enabled, "${tagPrefix}_shortid",
                hintRes = R.string.core_visual_ph_short_id
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("shortId", value) }
            }
            VText(
                R.string.core_visual_server_name, reality?.str("serverName") ?: "", enabled, "${tagPrefix}_rsni",
                hintRes = R.string.core_visual_ph_out_sni
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("serverName", value) }
            }
            VText(
                R.string.core_visual_fingerprint, reality?.str("fingerprint") ?: "", enabled, "${tagPrefix}_rfp",
                hintRes = R.string.core_visual_ph_fingerprint
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("fingerprint", value) }
            }
        }
    }
    if (security == "tls") {
        val tls = stream?.obj("tlsSettings")
        VText(
            R.string.core_visual_server_name, tls?.str("serverName") ?: "", enabled, "${tagPrefix}_sni",
            hintRes = if (outbound) R.string.core_visual_ph_out_sni else R.string.core_visual_ph_tls_sni
        ) { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("serverName", value) }
        }
        VText(
            R.string.core_visual_fingerprint, tls?.str("fingerprint") ?: "", enabled, "${tagPrefix}_fp",
            hintRes = R.string.core_visual_ph_fingerprint
        ) { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("fingerprint", value) }
        }
    }
    FinalMaskField(stream, enabled, tagPrefix, onEdit)
}

/**
 * FinalMask استریم (PasarGuard 5.6) — همان الگوی ویرایشگرِ خامِ آیتم: متنِ JSON
 * محلی نگه داشته می‌شود و فقط با دکمهٔ اعمال و JSONِ معتبر روی آیتم می‌نشیند؛
 * خالی‌گذاشتن = حذفِ کلید. برچسب و راهنما با ویرایشگرِ هاست مشترک است
 * (یک قابلیت، یک wording).
 */
@Composable
private fun FinalMaskField(
    stream: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val theme = LocalThemeState.current
    var text by remember(stream) { mutableStateOf(stream?.obj("finalMask")?.toString(2) ?: "") }
    val trimmed = text.trim()
    val parsed = remember(text) { if (trimmed.isEmpty()) null else runCatching { JSONObject(trimmed) }.getOrNull() }
    val invalid = trimmed.isNotEmpty() && parsed == null
    VText(R.string.host_editor_final_mask, text, enabled, "${tagPrefix}_finalmask", singleLine = false) { text = it }
    Text(stringResource(R.string.host_editor_final_mask_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
    if (invalid) {
        Text(stringResource(R.string.host_editor_final_mask_invalid), fontSize = DsFont.Caption, color = GlassRed)
    }
    // «اعمال» است نه «تمام» — این دکمه JSONِ همین فیلد را روی آیتم می‌نشاند؛
    // «تمام»ِ صفحه در فوتر است و قبلاً هر دو یکی دیده می‌شدند.
    PGSecondaryButton(
        stringResource(R.string.action_apply),
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            onEdit { item ->
                val s = item.ensureObj("streamSettings")
                if (trimmed.isEmpty()) s.remove("finalMask") else parsed?.let { s.put("finalMask", it) }
            }
        },
        enabled = enabled && !invalid
    )
}

private enum class RealityMode { SERVER, CLIENT }

@Composable
private fun RawItemEditor(item: JSONObject, enabled: Boolean, tagPrefix: String, onEdit: ((JSONObject) -> Unit) -> Unit) {
    var showRaw by remember(item) { mutableStateOf(false) }
    var rawText by remember(item) { mutableStateOf(item.toString(2)) }
    // JSONِ خام راهِ فرار است، نه فیلدِ اصلیِ فرم — دکمهٔ متنیِ جمع‌وجور،
    // نه دکمهٔ تمام‌عرضِ هم‌وزنِ بقیهٔ فرم (بازبینیِ مرحلهٔ ۱).
    PGTextButton(
        stringResource(R.string.core_visual_raw_item),
        onClick = { showRaw = !showRaw },
        enabled = enabled
    )
    if (showRaw) {
        HostEditorTextField(
            label = stringResource(R.string.core_visual_raw_item), value = rawText,
            onChange = { rawText = it }, enabled = enabled, singleLine = false,
            tag = "${tagPrefix}_raw", technical = true
        )
        val parsed = remember(rawText) { runCatching { JSONObject(rawText) }.getOrNull() }
        PGSecondaryButton(
            stringResource(R.string.action_apply),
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

/** بازسازیِ settings.portMap از ردیف‌ها؛ ردیفِ ناقص جا می‌افتد و نقشهٔ خالی کلید را حذف می‌کند (عینِ پنل). */
private fun rebuildPortMap(rows: List<Pair<String, String>>, onEdit: ((JSONObject) -> Unit) -> Unit) {
    onEdit { item ->
        val settings = item.ensureObj("settings")
        val map = JSONObject()
        rows.forEach { (listen, target) ->
            val lp = listen.trim()
            val tg = target.trim()
            if (lp.isNotEmpty() && tg.isNotEmpty()) map.put(lp, tg)
        }
        if (map.length() == 0) settings.remove("portMap") else settings.put("portMap", map)
    }
}

/**
 * ویرایشگرِ portMap تونل: آبجکتِ {"<listenPort>": "<target>"} در settings.
 * ردیف‌های ثبت‌شده از خودِ JSON می‌آیند؛ ردیفِ خالیِ تازه محلی نگه داشته
 * می‌شود و وقتی هر دو خانه پر شد ثبت می‌شود (عینِ الگوی پنل).
 */
@Composable
private fun TunnelPortMapEditor(
    settings: JSONObject?,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    var draftRows by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val portMap = settings?.obj("portMap")
    val rows = mutableListOf<Pair<String, String>>()
    portMap?.keys()?.forEach { key -> rows.add(key to (portMap.opt(key)?.toString() ?: "")) }
    VSubHeader(R.string.core_visual_tunnel_port_mapping)
    rows.forEachIndexed { index, row ->
        VPair {
            VText(
                R.string.core_visual_port, row.first, enabled, "in_pm_listen_$index",
                keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f)
            ) { value ->
                val next = rows.toMutableList()
                next[index] = value to row.second
                rebuildPortMap(next, onEdit)
            }
            VText(
                R.string.core_visual_tunnel_remote_target, row.second, enabled, "in_pm_target_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val next = rows.toMutableList()
                next[index] = row.first to value
                rebuildPortMap(next, onEdit)
            }
        }
        PGTextButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = {
                val next = rows.toMutableList()
                next.removeAt(index)
                rebuildPortMap(next, onEdit)
            },
            enabled = enabled, danger = true
        )
    }
    draftRows.forEachIndexed { index, row ->
        VPair {
            VText(
                R.string.core_visual_port, row.first, enabled, "in_pmd_listen_$index",
                keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f)
            ) { value ->
                val updated = value to row.second
                if (updated.first.isNotBlank() && updated.second.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    rebuildPortMap(rows + updated, onEdit)
                } else {
                    draftRows = draftRows.mapIndexed { i, r -> if (i == index) updated else r }
                }
            }
            VText(
                R.string.core_visual_tunnel_remote_target, row.second, enabled, "in_pmd_target_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val updated = row.first to value
                if (updated.first.isNotBlank() && updated.second.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    rebuildPortMap(rows + updated, onEdit)
                } else {
                    draftRows = draftRows.mapIndexed { i, r -> if (i == index) updated else r }
                }
            }
        }
        PGTextButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = { draftRows = draftRows.filterIndexed { i, _ -> i != index } },
            enabled = enabled, danger = true
        )
    }
    PGTextButton(
        stringResource(R.string.core_visual_add),
        onClick = { draftRows = draftRows + ("" to "") },
        enabled = enabled
    )
}

/**
 * فرمِ شاخهٔ تونل (tunnel / dokodemo-door) به‌جای بلوکِ استریم، به ترتیبِ پنل:
 * آدرسِ مقصد | پورتِ مقصد، نگاشتِ پورت، شبکهٔ مجاز، دنبال‌کردنِ تغییرمسیر.
 * مقادیر در settings می‌نشینند (rewriteAddress / rewritePort / portMap /
 * allowedNetwork / followRedirect) — شکلِ خامِ Xray که sanitizeِ پنل هم می‌خواند.
 */
@Composable
private fun TunnelItemEditor(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    VPair {
        VText(
            R.string.core_visual_rewrite_address, settings?.str("rewriteAddress") ?: "", enabled, "in_rwaddress",
            modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_rewrite_address
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (value.isBlank()) s.remove("rewriteAddress") else s.put("rewriteAddress", value)
            }
        }
        VText(
            R.string.core_visual_rewrite_port,
            when (val raw = settings?.opt("rewritePort")) {
                is Number -> raw.toString()
                is String -> raw
                else -> ""
            },
            enabled, "in_rwport",
            keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                val trimmed = value.trim()
                val port = trimmed.toIntOrNull()
                when {
                    port != null -> s.put("rewritePort", port)
                    trimmed.isBlank() -> s.remove("rewritePort")
                }
            }
        }
    }
    TunnelPortMapEditor(settings, enabled, onEdit)
    VChoice(
        R.string.core_visual_allowed_network, settings?.str("allowedNetwork") ?: "",
        listOf("", "tcp", "udp", "tcp,udp"), enabled, "in_allownet", picker, openPicker
    ) { value ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (value.isBlank()) s.remove("allowedNetwork") else s.put("allowedNetwork", value)
        }
    }
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_follow_redirect),
        checked = settings?.optBoolean("followRedirect", false) ?: false,
        enabled = enabled
    ) { checked ->
        onEdit { it.ensureObj("settings").put("followRedirect", checked) }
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
    // جفت‌های عینِ پنل: Tag|Protocol و Listen|Port.
    VPair {
        VText(R.string.core_visual_tag, item.str("tag"), enabled, "in_tag", modifier = Modifier.weight(1f)) { value ->
            onEdit { it.put("tag", value) }
        }
        VChoice(
            R.string.core_visual_protocol, protocol, INBOUND_PROTOCOLS, enabled, "in_protocol", picker, openPicker,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.put("protocol", value) }
        }
    }
    VPair {
        VText(
            R.string.core_visual_listen, item.str("listen"), enabled, "in_listen",
            modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_listen
        ) { value ->
            onEdit { target -> if (value.isBlank()) target.remove("listen") else target.put("listen", value) }
        }
        // پورت می‌تواند رشتهٔ چندپورتی هم باشد («443,2097,2098» عینِ پنل)؛ عددِ
        // ساده عدد می‌ماند، رشته دست‌نخورده برمی‌گردد.
        VText(
            R.string.core_visual_port,
            when (val raw = item.opt("port")) {
                is String -> raw
                is Number -> raw.toString()
                else -> ""
            },
            enabled, "in_port",
            modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_port
        ) { value ->
            onEdit { target ->
                val trimmed = value.trim()
                val port = trimmed.toIntOrNull()
                when {
                    port != null -> target.put("port", port)
                    trimmed.isBlank() -> target.remove("port")
                    else -> target.put("port", trimmed)
                }
            }
        }
    }
    if (protocol == "vless") {
        // ترتیبِ پنل: اول encryption (خالی = «none»)، بعد decryption.
        val encryption = item.obj("settings")?.str("encryption") ?: ""
        VText(
            R.string.core_visual_encryption, encryption, enabled, "in_encryption",
            hintRes = R.string.core_visual_ph_encryption
        ) { value ->
            onEdit { it.ensureObj("settings").put("encryption", if (value.isBlank()) "none" else value) }
        }
        // «حذف رمزنگاری» پنل: encryption برمی‌گردد به none و decryption پاک می‌شود.
        if (encryption.isNotBlank() && encryption != "none") {
            PGTextButton(
                stringResource(R.string.core_visual_remove_encryption),
                onClick = {
                    onEdit { target ->
                        val settings = target.ensureObj("settings")
                        settings.put("encryption", "none")
                        settings.remove("decryption")
                    }
                },
                enabled = enabled, danger = true
            )
        }
        VText(
            R.string.core_visual_decryption, item.obj("settings")?.str("decryption") ?: "", enabled, "in_decryption",
            hintRes = R.string.core_visual_ph_decryption
        ) { value ->
            onEdit { it.ensureObj("settings").put("decryption", value) }
        }
    }
    if (protocol == "shadowsocks") {
        val ssSettings = item.obj("settings")
        val ssMethod = ssSettings?.str("method")?.ifBlank { SS_METHODS.first() } ?: SS_METHODS.first()
        // جفتِ پنل: Method|Network.
        VPair {
            VChoice(
                R.string.core_visual_ss_method, ssMethod, SS_METHODS, enabled, "in_ssmethod", picker, openPicker,
                modifier = Modifier.weight(1f)
            ) { value ->
                onEdit { target ->
                    val s = target.ensureObj("settings")
                    s.put("method", value)
                    // عینِ پنل: روشِ غیر۲۰۲۲ رمزِ ذخیره‌شده را پاک می‌کند.
                    if (value !in SS_PASSWORD_METHODS) s.remove("password")
                }
            }
            VChoice(
                R.string.core_visual_network, ssSettings?.str("network")?.ifBlank { "tcp,udp" } ?: "tcp,udp",
                SS_NETWORKS, enabled, "in_ssnetwork", picker, openPicker,
                modifier = Modifier.weight(1f)
            ) { value ->
                onEdit { it.ensureObj("settings").put("network", value) }
            }
        }
        if (ssMethod in SS_PASSWORD_METHODS) {
            VText(R.string.core_visual_ss_password, ssSettings?.str("password") ?: "", enabled, "in_sspassword") { value ->
                onEdit { it.ensureObj("settings").put("password", value) }
            }
            // تولیدِ رمز عینِ کیتِ پنل: بایتِ تصادفیِ امن (۱۶ برای aes-128 و ۳۲ برای aes-256) با Base64ِ استاندارد.
            PGTextButton(
                stringResource(R.string.core_visual_generate_password),
                onClick = {
                    val bytes = ByteArray(if (ssMethod == "2022-blake3-aes-128-gcm") 16 else 32)
                    java.security.SecureRandom().nextBytes(bytes)
                    val generated = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    onEdit { it.ensureObj("settings").put("password", generated) }
                },
                enabled = enabled
            )
        }
    }
    // شاخه‌بندیِ پنل: B تونل فرمِ خودش را دارد؛ C (tun/wireguard/http/mixed/socks)
    // بلوکِ استریم ندارد؛ بقیه (شاخهٔ A و پروتکل‌های ناشناخته) بلوکِ استریم می‌گیرند.
    when (protocol) {
        "tunnel", "dokodemo-door" -> TunnelItemEditor(item, enabled, picker, openPicker, onEdit)
        "tun", "wireguard", "http", "mixed", "socks" -> Unit
        else -> StreamFields(
            stream = item.obj("streamSettings"), enabled = enabled, realityMode = RealityMode.SERVER,
            outbound = false, picker = picker, openPicker = openPicker, tagPrefix = "in",
            protocol = protocol, flow = item.obj("settings")?.str("flow") ?: "", onEdit = onEdit
        )
    }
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
    // جفتِ عینِ پنل: Tag|Protocol.
    VPair {
        VText(R.string.core_visual_tag, item.str("tag"), enabled, "out_tag", modifier = Modifier.weight(1f)) { value ->
            onEdit { it.put("tag", value) }
        }
        VChoice(
            R.string.core_visual_protocol, protocol, OUTBOUND_PROTOCOLS, enabled, "out_protocol", picker, openPicker,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.put("protocol", value) }
        }
    }
    if (protocol in listOf("vless", "vmess", "trojan")) {
        val vnext = item.obj("settings")?.arr("vnext")?.objAt(0)
        val user = vnext?.arr("users")?.objAt(0)
        VSectionHeader(R.string.core_visual_sec_remote_server)
        VText(
            R.string.core_visual_address, vnext?.str("address") ?: "", enabled, "out_address",
            hintRes = R.string.core_visual_ph_address
        ) { value ->
            onEdit { it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0).put("address", value) }
        }
        VText(
            R.string.core_visual_port, vnext?.let { if (it.isNull("port")) "" else it.optInt("port").toString() } ?: "",
            enabled, "out_port", keyboardType = KeyboardType.Number, hintRes = R.string.core_visual_ph_out_port
        ) { value ->
            onEdit { target ->
                val port = value.toIntOrNull()
                if (port != null) target.ensureObj("settings").ensureArr("vnext").ensureObjAt(0).put("port", port)
            }
        }
        VText(
            R.string.core_visual_uuid, user?.str("id") ?: "", enabled, "out_uuid",
            hintRes = R.string.core_visual_ph_uuid
        ) { value ->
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
            VText(
                R.string.core_visual_encryption, user?.str("encryption") ?: "", enabled, "out_encryption",
                hintRes = R.string.core_visual_ph_vless_encryption
            ) { value ->
                onEdit {
                    it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                        .ensureArr("users").ensureObjAt(0).put("encryption", value)
                }
            }
        }
        StreamFields(
            stream = item.obj("streamSettings"), enabled = enabled, realityMode = RealityMode.CLIENT,
            outbound = true, picker = picker, openPicker = openPicker, tagPrefix = "out", onEdit = onEdit
        )
    }
    if (protocol == "shadowsocks") {
        val server = item.obj("settings")?.arr("servers")?.objAt(0)
        VSectionHeader(R.string.core_visual_sec_remote_server)
        VText(
            R.string.core_visual_address, server?.str("address") ?: "", enabled, "out_ss_address",
            hintRes = R.string.core_visual_ph_address
        ) { value ->
            onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("address", value) }
        }
        VText(
            R.string.core_visual_port, server?.let { if (it.isNull("port")) "" else it.optInt("port").toString() } ?: "",
            enabled, "out_ss_port", keyboardType = KeyboardType.Number, hintRes = R.string.core_visual_ph_out_port
        ) { value ->
            onEdit { target ->
                val port = value.toIntOrNull()
                if (port != null) target.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("port", port)
            }
        }
        VText(R.string.core_visual_password, server?.str("password") ?: "", enabled, "out_ss_password") { value ->
            onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("password", value) }
        }
        VText(R.string.core_visual_method, server?.str("method") ?: "", enabled, "out_ss_method") { value ->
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

// ---------------------------------------------------------------------------
// بازطراحیِ ویرایشگرِ کور عینِ پنل (۲۰۲۶-۱۱-۳۰): تب‌های Inbounds/Outbounds/
// Routing/Balancers/DNS/API با فهرستِ جدولی و صفحهٔ ویرایشِ جدا برای هر آیتم.
// ویرایشِ آیتم‌ها در صفحهٔ اصلیِ ویرایشگر (CoreEditorDialog) رندر می‌شود تا
// تمام‌صفحه باشد؛ این‌جا فقط فهرست‌ها و خودِ صفحه‌های آیتم‌اند.
// ---------------------------------------------------------------------------

/** آیتمی که صفحهٔ ویرایشش باز است: بخش (۰ اینباند، ۱ اوتباند، ۲ قانون، ۳ بالانسر، ۴ سرورِ DNS) + ایندکس. */
internal data class CoreEditingItem(val section: Int, val index: Int)

private fun parseRoot(configJson: String): JSONObject? =
    runCatching { JSONObject(configJson) }.getOrNull()

private fun sectionArray(root: JSONObject, section: Int): JSONArray? = when (section) {
    0 -> root.arr("inbounds")
    1 -> root.arr("outbounds")
    2 -> root.obj("routing")?.arr("rules")
    3 -> root.obj("routing")?.arr("balancers")
    else -> null
}

private fun ensureSectionArray(root: JSONObject, section: Int): JSONArray = when (section) {
    0 -> root.ensureArr("inbounds")
    1 -> root.ensureArr("outbounds")
    2 -> root.ensureObj("routing").ensureArr("rules")
    3 -> root.ensureObj("routing").ensureArr("balancers")
    else -> JSONArray()
}

internal fun configEditItem(configJson: String, section: Int, index: Int, edit: (JSONObject) -> Unit): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    sectionArray(copy, section)?.objAt(index)?.let(edit)
    return copy.toString(2)
}

internal fun configRemoveItem(configJson: String, section: Int, index: Int): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    sectionArray(copy, section)?.remove(index)
    return copy.toString(2)
}

internal fun configAddItem(configJson: String, section: Int, item: JSONObject): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    ensureSectionArray(copy, section).put(item)
    return copy.toString(2)
}

internal fun configDuplicateItem(configJson: String, section: Int, index: Int): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    val arr = sectionArray(copy, section) ?: return configJson
    val item = arr.objAt(index) ?: return configJson
    val dup = JSONObject(item.toString())
    val tag = dup.str("tag")
    if (tag.isNotBlank()) dup.put("tag", "$tag-copy")
    arr.put(dup)
    return copy.toString(2)
}

internal fun configMoveRule(configJson: String, index: Int, delta: Int): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    val arr = copy.obj("routing")?.arr("rules") ?: return configJson
    val target = index + delta
    if (target !in 0 until arr.length()) return configJson
    val item = arr.get(index)
    arr.remove(index)
    val items = (0 until arr.length()).map { arr.get(it) }.toMutableList()
    items.add(target, item)
    val rebuilt = JSONArray().apply { items.forEach { put(it) } }
    copy.obj("routing")?.put("rules", rebuilt)
    return copy.toString(2)
}

internal fun inboundIndexOf(configJson: String, tag: String): Int {
    val root = parseRoot(configJson) ?: return -1
    val arr = root.arr("inbounds") ?: return -1
    for (i in 0 until arr.length()) {
        if (arr.objAt(i)?.str("tag") == tag) return i
    }
    return -1
}

internal fun outboundTagsOf(configJson: String): List<String> {
    val root = parseRoot(configJson) ?: return emptyList()
    val arr = root.arr("outbounds") ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            arr.objAt(i)?.str("tag")?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }
}

/** ردیفِ جدولیِ شبیهِ پنل: عنوان + زیرنویس + مقدارِ سمتِ راست + منوی ⋮ (ویرایش/تکثیر/حذف). */
@Composable
private fun CoreItemRow(
    title: String,
    subtitle: String,
    trailing: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    onDuplicate: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    val theme = LocalThemeState.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .clickable(enabled = enabled) { onClick() }
            .heightIn(min = 44.dp)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        if (!trailing.isNullOrBlank()) {
            Text(trailing, fontSize = DsFont.Body, color = theme.inkColor)
        }
        if (onMoveUp != null || onMoveDown != null) {
            HostEditorSmallIconButton(AppIcon.ChevronUp, stringResource(R.string.st_node_move_up), enabled && onMoveUp != null, "") { onMoveUp?.invoke() }
            HostEditorSmallIconButton(AppIcon.ChevronDown, stringResource(R.string.st_node_move_down), enabled && onMoveDown != null, "") { onMoveDown?.invoke() }
        }
        Box {
            HostEditorSmallIconButton(AppIcon.More, stringResource(R.string.act_more), enabled, "") { menuOpen = true }
            com.mrm.pgmanager.ui.designsystem.AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.ce_edit), fontSize = DsFont.Body, color = theme.inkColor) },
                    onClick = { menuOpen = false; onClick() },
                    modifier = Modifier.heightIn(min = 40.dp)
                )
                if (onDuplicate != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.ce_duplicate), fontSize = DsFont.Body, color = theme.inkColor) },
                        onClick = { menuOpen = false; onDuplicate() },
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
                if (onDelete != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.core_visual_delete_item), fontSize = DsFont.Body, color = com.mrm.pgmanager.ui.designsystem.DsSemantic.Danger) },
                        onClick = { menuOpen = false; onDelete() },
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
            }
        }
    }
}

/** قابِ صفحهٔ ویرایشِ یک آیتم: فرمِ ساخت‌یافته + حذف (با تأیید) در فوتر + «تمام». */
@Composable
private fun CoreItemEditorPage(
    title: String,
    subtitle: String?,
    windowTag: String,
    closeTag: String,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    var deleteConfirm by remember { mutableStateOf(false) }
    CoreConfigPageFrame(
        title = title,
        subtitle = subtitle,
        windowTag = windowTag,
        closeTag = closeTag,
        onClose = onClose,
        footer = {
            com.mrm.pgmanager.ui.components.PGTextButton(
                stringResource(R.string.core_visual_delete_item), onClick = { deleteConfirm = true },
                modifier = Modifier.weight(1f), danger = true
            )
            com.mrm.pgmanager.ui.components.PGPrimaryButton(
                stringResource(R.string.action_done), onClick = onClose,
                modifier = Modifier.weight(1f), icon = null, adorned = false
            )
        }
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) { content() }
    }
    if (deleteConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.core_visual_delete_confirm_title),
            message = stringResource(R.string.core_visual_delete_confirm_message),
            confirmLabel = stringResource(R.string.core_visual_delete_item),
            danger = true,
            onDismiss = { deleteConfirm = false },
            onConfirm = { deleteConfirm = false; onDelete() }
        )
    }
}

@Composable
internal fun CoreInboundEditorPage(
    item: JSONObject,
    coreName: String,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_inbound),
        subtitle = coreName,
        windowTag = "core_inbound_window",
        closeTag = "core_inbound_close",
        onClose = onClose,
        onDelete = onDelete
    ) {
        InboundItemEditor(item = item, enabled = enabled, onEdit = onEdit, openPicker = { picker = it }, picker = picker)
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

@Composable
internal fun CoreOutboundEditorPage(
    item: JSONObject,
    coreName: String,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_outbound),
        subtitle = coreName,
        windowTag = "core_outbound_window",
        closeTag = "core_outbound_close",
        onClose = onClose,
        onDelete = onDelete
    ) {
        OutboundItemEditor(item = item, enabled = enabled, onEdit = onEdit, openPicker = { picker = it }, picker = picker)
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

@Composable
internal fun CoreRoutingRuleEditorPage(
    item: JSONObject,
    coreName: String,
    enabled: Boolean,
    outboundTags: List<String>,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_rule),
        subtitle = coreName,
        windowTag = "core_rule_window",
        closeTag = "core_rule_close",
        onClose = onClose,
        onDelete = onDelete
    ) {
        RoutingRuleEditor(item = item, enabled = enabled, outboundTags = outboundTags, onEdit = onEdit, openPicker = { picker = it }, picker = picker)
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

private val BALANCER_STRATEGIES = listOf("random", "roundRobin", "leastPing", "leastLoad")

@Composable
internal fun CoreBalancerEditorPage(
    item: JSONObject,
    coreName: String,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_balancer),
        subtitle = coreName,
        windowTag = "core_balancer_window",
        closeTag = "core_balancer_close",
        onClose = onClose,
        onDelete = onDelete
    ) {
        VText(R.string.core_visual_tag, item.str("tag"), enabled, "bal_tag") { value ->
            onEdit { it.put("tag", value) }
        }
        VChoice(
            R.string.ce_strategy, item.obj("strategy")?.str("type")?.ifBlank { "random" } ?: "random",
            BALANCER_STRATEGIES, enabled, "bal_strategy", picker, { picker = it }
        ) { value ->
            onEdit { it.ensureObj("strategy").put("type", value) }
        }
        VText(R.string.ce_selector, arrayToLines(item.arr("selector")), enabled, "bal_selector", singleLine = false) { value ->
            onEdit { target ->
                val array = linesToArray(value)
                if (array.length() == 0) target.remove("selector") else target.put("selector", array)
            }
        }
        RawItemEditor(item, enabled, "bal", onEdit)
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

@Composable
internal fun CoreDnsObjectEditorPage(
    item: JSONObject,
    coreName: String,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    CoreItemEditorPage(
        title = stringResource(R.string.ce_dns_obj),
        subtitle = coreName,
        windowTag = "core_dns_window",
        closeTag = "core_dns_close",
        onClose = onClose,
        onDelete = onDelete
    ) {
        RawItemEditor(item, enabled, "dns", onEdit)
    }
}

@Composable
internal fun CoreInboundsTab(
    configJson: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onEditItem: (Int) -> Unit,
    onOpenScan: () -> Unit
) {
    val theme = LocalThemeState.current
    val root = remember(configJson) { parseRoot(configJson) }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = DsFont.Body, color = theme.mutedColor)
        return
    }
    val inbounds = root.arr("inbounds")
    var query by remember { mutableStateOf("") }
    val visible = remember(inbounds, query) {
        buildList {
            if (inbounds != null) for (i in 0 until inbounds.length()) {
                val item = inbounds.objAt(i) ?: continue
                val hay = item.str("tag") + " " + item.str("protocol")
                if (query.isBlank() || hay.contains(query.trim(), ignoreCase = true)) add(i to item)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        com.mrm.pgmanager.ui.components.PGSearchBar(query, { query = it })
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            com.mrm.pgmanager.ui.components.PGSecondaryButton(
                stringResource(R.string.ce_add_inbound),
                onClick = {
                    val count = inbounds?.length() ?: 0
                    onChange(
                        configAddItem(
                            configJson, 0,
                            JSONObject()
                                .put("tag", "in-${count + 1}")
                                .put("protocol", "vless")
                                .put("port", 443)
                                .put("settings", JSONObject().put("clients", JSONArray()).put("decryption", "none"))
                                .put("streamSettings", JSONObject().put("network", "tcp").put("security", "none"))
                        )
                    )
                    onEditItem(count)
                },
                modifier = Modifier.weight(1f), enabled = enabled
            )
            PGSecondaryButton(
                stringResource(R.string.core_reality_scan),
                onClick = onOpenScan,
                modifier = Modifier.weight(1f), enabled = enabled
            )
        }
        visible.forEach { (i, item) ->
            CoreItemRow(
                title = item.str("tag").ifBlank { item.str("protocol").ifBlank { "—" } },
                subtitle = listOfNotNull(
                    item.str("protocol").takeIf { it.isNotBlank() },
                    item.obj("streamSettings")?.str("network")?.takeIf { it.isNotBlank() },
                    item.obj("streamSettings")?.str("security")?.takeIf { it.isNotBlank() && it != "none" }
                ).joinToString(" · "),
                trailing = item.opt("port")?.toString(),
                enabled = enabled,
                onClick = { onEditItem(i) },
                onDuplicate = { onChange(configDuplicateItem(configJson, 0, i)) },
                onDelete = { onChange(configRemoveItem(configJson, 0, i)) }
            )
        }
    }
}

@Composable
internal fun CoreOutboundsTab(
    configJson: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onEditItem: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    val root = remember(configJson) { parseRoot(configJson) }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = DsFont.Body, color = theme.mutedColor)
        return
    }
    val outbounds = root.arr("outbounds")
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        com.mrm.pgmanager.ui.components.PGSecondaryButton(
            stringResource(R.string.ce_add_outbound),
            onClick = {
                val count = outbounds?.length() ?: 0
                onChange(
                    configAddItem(
                        configJson, 1,
                        JSONObject().put("tag", "out-${count + 1}").put("protocol", "freedom")
                    )
                )
                onEditItem(count)
            },
            modifier = Modifier.fillMaxWidth(), enabled = enabled
        )
        if (outbounds != null) for (i in 0 until outbounds.length()) {
            val item = outbounds.objAt(i) ?: continue
            val vnext = item.obj("settings")?.arr("vnext")?.objAt(0)
            CoreItemRow(
                title = item.str("tag").ifBlank { item.str("protocol").ifBlank { "—" } },
                subtitle = listOfNotNull(
                    item.str("protocol").takeIf { it.isNotBlank() },
                    vnext?.let { "${it.str("address")}:${it.optInt("port")}".takeIf { s -> s.length > 1 } }
                ).joinToString(" · "),
                trailing = null,
                enabled = enabled,
                onClick = { onEditItem(i) },
                onDuplicate = { onChange(configDuplicateItem(configJson, 1, i)) },
                onDelete = { onChange(configRemoveItem(configJson, 1, i)) }
            )
        }
    }
}

@Composable
internal fun CoreRoutingTab(
    configJson: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onEditItem: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    val root = remember(configJson) { parseRoot(configJson) }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = DsFont.Body, color = theme.mutedColor)
        return
    }
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    val routing = root.obj("routing")
    val rules = routing?.arr("rules")
    val outboundTags = remember(root) { outboundTagsOf(configJson) }
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        VChoice(
            R.string.ce_domain_strategy, routing?.str("domainStrategy")?.ifBlank { "AsIs" } ?: "AsIs",
            listOf("AsIs", "IPIfNonMatch", "IPOnDemand"), enabled, "routing_strategy", picker, { picker = it }
        ) { value ->
            val copy = JSONObject(root.toString())
            copy.ensureObj("routing").put("domainStrategy", value)
            onChange(copy.toString(2))
        }
        com.mrm.pgmanager.ui.components.PGSecondaryButton(
            stringResource(R.string.ce_add_rule),
            onClick = {
                val count = rules?.length() ?: 0
                onChange(
                    configAddItem(
                        configJson, 2,
                        JSONObject().put("type", "field").put("outboundTag", outboundTags.firstOrNull() ?: "direct")
                    )
                )
                onEditItem(count)
            },
            modifier = Modifier.fillMaxWidth(), enabled = enabled
        )
        if (rules != null) for (i in 0 until rules.length()) {
            val item = rules.objAt(i) ?: continue
            CoreItemRow(
                title = item.str("outboundTag").ifBlank { item.str("balancerTag") }.ifBlank { "—" },
                subtitle = listOfNotNull(
                    item.arr("domain")?.length()?.let { "domain ×$it" },
                    item.arr("ip")?.length()?.let { "ip ×$it" },
                    item.arr("inboundTag")?.length()?.let { "inbound ×$it" },
                    item.str("port").takeIf { it.isNotBlank() }?.let { "port $it" }
                ).joinToString(" · "),
                trailing = null,
                enabled = enabled,
                onClick = { onEditItem(i) },
                onDuplicate = { onChange(configDuplicateItem(configJson, 2, i)) },
                onDelete = { onChange(configRemoveItem(configJson, 2, i)) },
                onMoveUp = if (i > 0) ({ onChange(configMoveRule(configJson, i, -1)) }) else null,
                onMoveDown = if (i < rules.length() - 1) ({ onChange(configMoveRule(configJson, i, 1)) }) else null
            )
        }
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

@Composable
internal fun CoreBalancersTab(
    configJson: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onEditItem: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    val root = remember(configJson) { parseRoot(configJson) }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = DsFont.Body, color = theme.mutedColor)
        return
    }
    val balancers = root.obj("routing")?.arr("balancers")
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        com.mrm.pgmanager.ui.components.PGSecondaryButton(
            stringResource(R.string.ce_add_balancer),
            onClick = {
                val count = balancers?.length() ?: 0
                onChange(
                    configAddItem(
                        configJson, 3,
                        JSONObject().put("tag", "balancer-${count + 1}")
                            .put("selector", JSONArray())
                            .put("strategy", JSONObject().put("type", "random"))
                    )
                )
                onEditItem(count)
            },
            modifier = Modifier.fillMaxWidth(), enabled = enabled
        )
        if (balancers != null) for (i in 0 until balancers.length()) {
            val item = balancers.objAt(i) ?: continue
            CoreItemRow(
                title = item.str("tag").ifBlank { "—" },
                subtitle = listOfNotNull(
                    item.obj("strategy")?.str("type")?.takeIf { it.isNotBlank() },
                    item.arr("selector")?.length()?.let { "selector ×$it" }
                ).joinToString(" · "),
                trailing = null,
                enabled = enabled,
                onClick = { onEditItem(i) },
                onDuplicate = { onChange(configDuplicateItem(configJson, 3, i)) },
                onDelete = { onChange(configRemoveItem(configJson, 3, i)) }
            )
        }
    }
}

@Composable
internal fun CoreDnsTab(
    configJson: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onEditObject: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    val root = remember(configJson) { parseRoot(configJson) }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = DsFont.Body, color = theme.mutedColor)
        return
    }
    val servers = root.obj("dns")?.arr("servers")
    var newServer by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        Text(stringResource(R.string.ce_dns_servers), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
        if (servers != null) for (i in 0 until servers.length()) {
            val entry = servers.opt(i)
            val obj = entry as? JSONObject
            CoreItemRow(
                title = when {
                    entry is String -> entry
                    obj != null -> obj.str("address").ifBlank { stringResource(R.string.ce_dns_obj) }
                    else -> entry?.toString() ?: "—"
                },
                subtitle = if (obj != null) stringResource(R.string.ce_dns_obj) else "",
                trailing = null,
                enabled = enabled,
                onClick = { if (obj != null) onEditObject(i) },
                onDuplicate = null,
                onDelete = {
                    val copy = JSONObject(root.toString())
                    copy.obj("dns")?.arr("servers")?.remove(i)
                    onChange(copy.toString(2))
                }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                HostEditorTextField(
                    label = stringResource(R.string.ce_dns_add), value = newServer,
                    onChange = { newServer = it }, enabled = enabled, tag = "dns_new_server"
                )
            }
            PGSecondaryButton(
                stringResource(R.string.core_visual_add),
                onClick = {
                    val value = newServer.trim()
                    if (value.isNotBlank()) {
                        val copy = JSONObject(root.toString())
                        copy.ensureObj("dns").ensureArr("servers").put(value)
                        onChange(copy.toString(2))
                        newServer = ""
                    }
                },
                enabled = enabled && newServer.isNotBlank()
            )
        }
        Text(stringResource(R.string.ce_dns_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
    }
}

private val API_SERVICES_KNOWN = listOf("HandlerService", "LoggerService", "StatsService", "RoutingService", "DNSService", "ReflectionService")
private val API_SERVICES_REQUIRED = setOf("HandlerService", "LoggerService")

@Composable
internal fun CoreApiTab(
    configJson: String,
    enabled: Boolean,
    onChange: (String) -> Unit
) {
    val theme = LocalThemeState.current
    val root = remember(configJson) { parseRoot(configJson) }
    if (root == null) {
        Text(stringResource(R.string.core_visual_invalid), fontSize = DsFont.Body, color = theme.mutedColor)
        return
    }
    val api = root.obj("api")
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        Text(stringResource(R.string.ce_api_title), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
        Text(stringResource(R.string.ce_api_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
        if (api == null) {
            Text(stringResource(R.string.ce_api_off), fontSize = DsFont.Body, color = theme.mutedColor)
            com.mrm.pgmanager.ui.components.PGSecondaryButton(
                stringResource(R.string.ce_api_enable),
                onClick = {
                    val copy = JSONObject(root.toString())
                    copy.put(
                        "api",
                        JSONObject().put("tag", "api")
                            .put("services", JSONArray().put("HandlerService").put("LoggerService"))
                    )
                    onChange(copy.toString(2))
                },
                modifier = Modifier.fillMaxWidth(), enabled = enabled
            )
            return@Column
        }
        val current = remember(api) {
            buildList {
                val arr = api.arr("services")
                if (arr != null) for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val unknown = current.filter { it !in API_SERVICES_KNOWN }
        VText(R.string.core_visual_tag, api.str("tag"), enabled, "api_tag") { value ->
            val copy = JSONObject(root.toString())
            copy.ensureObj("api").put("tag", value)
            onChange(copy.toString(2))
        }
        API_SERVICES_KNOWN.forEach { service ->
            val required = service in API_SERVICES_REQUIRED
            val checked = required || service in current
            com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow(
                title = service,
                subtitle = if (required) stringResource(R.string.ce_api_always) else null,
                checked = checked,
                enabled = enabled && !required,
                onChange = { on ->
                    val copy = JSONObject(root.toString())
                    val next = (current.filter { it in API_SERVICES_KNOWN } + unknown).toMutableSet()
                    if (on) next.add(service) else next.remove(service)
                    API_SERVICES_REQUIRED.forEach { next.add(it) }
                    val ordered = API_SERVICES_KNOWN.filter { it in next } + unknown
                    val arr = JSONArray().apply { ordered.forEach { put(it) } }
                    copy.ensureObj("api").put("services", arr)
                    onChange(copy.toString(2))
                }
            )
        }
        if (unknown.isNotEmpty()) {
            Text(
                stringResource(R.string.ce_api_unknown, unknown.joinToString(", ")),
                fontSize = DsFont.Caption, color = com.mrm.pgmanager.ui.designsystem.DsSemantic.Warning
            )
        }
    }
}

internal fun configItemAt(configJson: String, section: Int, index: Int): JSONObject? {
    val root = parseRoot(configJson) ?: return null
    return if (section == 4) root.obj("dns")?.arr("servers")?.opt(index) as? JSONObject
    else sectionArray(root, section)?.objAt(index)
}

internal fun configEditDnsServer(configJson: String, index: Int, edit: (JSONObject) -> Unit): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    (copy.obj("dns")?.arr("servers")?.opt(index) as? JSONObject)?.let(edit)
    return copy.toString(2)
}

internal fun configRemoveDnsServer(configJson: String, index: Int): String {
    val root = parseRoot(configJson) ?: return configJson
    val copy = JSONObject(root.toString())
    copy.obj("dns")?.arr("servers")?.remove(index)
    return copy.toString(2)
}
