package com.mrm.pgmanager.ui.screens

import androidx.compose.animation.AnimatedVisibility
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGFormInput
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.PGSwitch
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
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

/**
 * فهرستِ انتخاب‌گرِ پروتکلِ اینباند به ترتیبِ پنل (INBOUND_PROTOCOL_PREFERRED_ORDER
 * + wireguard در انتها). dokodemo-door دیگر پیشنهاد نمی‌شود — فقط ویرایشِ
 * قدیمی است: VChoice مقدارِ ذخیره‌شدهٔ فعلی را خودش به گزینه‌ها اضافه می‌کند،
 * پس آیتم‌های dokodemo-door موجود همچنان نمایش و ویرایش می‌شوند.
 */
private val INBOUND_PROTOCOLS = listOf(
    "vless", "vmess", "trojan", "shadowsocks", "hysteria", "masque",
    "mixed", "tunnel", "socks", "http", "tun", "wireguard"
)
/** فهرستِ انتخاب‌گرِ پروتکلِ اوتباند به ترتیبِ پنل (OUTBOUND picker پنل: freedom/blackhole/dns اول، بعد پروکسی‌ها). */
private val OUTBOUND_PROTOCOLS = listOf(
    "freedom", "blackhole", "dns", "vless", "vmess", "trojan", "shadowsocks",
    "socks", "http", "wireguard", "hysteria", "masque", "loopback"
)

/** گزینه‌های security کاربرِ vmess اوتباند عینِ VMESS_SECURITY_OPTIONS پنل. */
private val VMESS_SECURITY_OPTIONS = listOf("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero")

/** گزینه‌های flow اوتباندِ vless عینِ VLESS_VISION_FLOW_VALUES پنل (+ خالی = پیش‌فرض). */
private val VLESS_FLOW_OPTIONS = listOf("", "xtls-rprx-vision", "xtls-rprx-vision-udp443")

/** گزینه‌های flow اوتباندِ trojan (فقط vision در Xray برای trojan معنا دارد). */
private val TROJAN_FLOW_OPTIONS = listOf("", "xtls-rprx-vision")

/** فهرستِ انتخاب‌گرِ اثرانگشتِ uTLS پنل (FINGERPRINTS در xray-outbounds-section؛ خالی = Auto). */
private val UTLS_FINGERPRINT_OPTIONS = listOf(
    "", "chrome", "firefox", "safari", "ios", "android", "edge", "360", "qq", "random", "randomized"
)

/** نوع‌های نویزِ freedom عینِ پنل (rand/str/base64/hex). */
private val FREEDOM_NOISE_TYPES = listOf("rand", "str", "base64", "hex")

/** اکشن‌های قانونِ اوتباندِ dns عینِ DNS_ACTIONS پنل. */
private val DNS_RULE_ACTIONS = listOf("direct", "hijack", "drop", "reject")

/** پروتکل‌های اوتباند که پنل برایشان آکاردئونِ استریم نشان می‌دهد (freedom/blackhole/dns/loopback استریم ندارند). */
private val OUTBOUND_STREAM_PROTOCOLS = listOf(
    "vless", "vmess", "trojan", "shadowsocks", "socks", "http", "wireguard", "hysteria", "masque"
)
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

/** مقدارِ عددیِ یک کلید (عدد یا رشتهٔ عددی)؛ نبودن/ناخوانا = null. */
private fun JSONObject.intValue(key: String): Int? = when (val raw = opt(key)) {
    is Number -> raw.toInt()
    is String -> raw.toIntOrNull()
    else -> null
}

/** متنِ یک فیلدِ بازه‌ای (Int32Range ایکس‌ری: عدد یا رشتهٔ «a-b») برای نمایش. */
private fun JSONObject.rangeText(key: String): String = when (val raw = opt(key)) {
    is Number -> raw.toString()
    is String -> raw
    else -> ""
}

/** نوشتنِ عدد یا حذفِ کلید وقتی مقدار null است (الگوی پنل: خالی = تنظیم‌نشده). */
private fun JSONObject.putIntOrRemove(key: String, value: Int?) {
    if (value == null) remove(key) else put(key, value)
}

/** نوشتنِ متنِ تریم‌شده یا حذفِ کلید وقتی خالی است (الگوی پنل: خالی = تنظیم‌نشده). */
private fun JSONObject.putTextOrRemove(key: String, value: String) {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) remove(key) else put(key, trimmed)
}

/**
 * گزینه‌های انتخاب‌گرِ حملِ اینباند عینِ کیتِ پنل (transportsByProtocol):
 * vless ایکس‌درایو هم دارد؛ بقیه و پروتکل‌های ناشناخته فهرستِ پایه را می‌گیرند.
 * با امنیتِ reality روی vless/trojan فقط tcp/grpc/xhttp می‌ماند.
 */
private fun inboundTransportOptions(protocol: String, security: String): List<String> {
    var options = if (protocol == "vless") {
        listOf("tcp", "grpc", "xhttp", "ws", "httpupgrade", "kcp", "xdrive")
    } else {
        listOf("tcp", "grpc", "xhttp", "ws", "httpupgrade", "kcp")
    }
    if (security == "reality" && (protocol == "vless" || protocol == "trojan")) {
        options = options.filter { it in listOf("tcp", "grpc", "xhttp") }
    }
    return options
}

/**
 * گزینه‌های امنیتِ اینباند عینِ کیتِ پنل (inboundSecuritiesForProtocol):
 * vless/trojan هر سه، vmess/shadowsocks بدونِ reality، hysteria/masque فقط
 * tls و بقیه/ناشناخته‌ها فهرستِ کامل. VChoice مقدارِ ذخیره‌شدهٔ خارج از
 * فهرست را هم به گزینه‌ها اضافه می‌کند، پس مقادیرِ قدیمی گم نمی‌شوند.
 */
private fun inboundSecurityOptions(protocol: String): List<String> = when (protocol) {
    "vless", "trojan" -> listOf("none", "tls", "reality")
    "vmess", "shadowsocks" -> listOf("none", "tls")
    "hysteria", "masque" -> listOf("tls")
    else -> listOf("none", "tls", "reality")
}

private val TLS_VERSION_OPTIONS = listOf("", "1.0", "1.1", "1.2", "1.3")
private val ECH_FORCE_QUERY_OPTIONS = listOf("", "none", "half", "full")

/** فهرستِ رشته‌ایِ یک آرایهٔ JSON (برای serverNames/shortIds/alpn و مانندِ آن‌ها). */
private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
}

private val TCP_HTTP_VERSIONS = listOf("1.0", "1.1", "2", "3")
private val TCP_HTTP_METHODS = listOf("GET", "POST", "PUT", "DELETE", "HEAD", "OPTIONS", "PATCH", "CONNECT")
private val UPLINK_HTTP_METHODS = listOf("", "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")
private val PLACEMENT_OPTIONS = listOf("", "path", "query", "header", "cookie")
private val SESSION_PLACEMENT_OPTIONS = listOf("", "path", "header", "cookie", "query")
private val XPADDING_PLACEMENT_OPTIONS = listOf("", "queryInHeader", "query", "header", "cookie")
private val XPADDING_METHOD_OPTIONS = listOf("", "repeat-x", "tokenish")

/** هدرِ پیش‌فرضِ مبهم‌سازیِ HTTP پنل وقتی سوییچ روشن می‌شود (tcp-header-obfuscation-form). */
private fun defaultTcpHttpHeader(): JSONObject = JSONObject().apply {
    put("type", "http")
    put("request", JSONObject().apply {
        put("version", "1.1")
        put("method", "GET")
        put("path", JSONArray().apply { put("/") })
        put("headers", JSONObject())
    })
    put("response", JSONObject().apply {
        put("version", "1.1")
        put("status", "200")
        put("reason", "OK")
        put("headers", JSONObject())
    })
}

/**
 * نمای متنیِ هدرهای مبهم‌سازیِ TCP برای ویرایشگرِ نقشه: مقدارِ هر هدر در
 * JSON آرایهٔ رشته‌هاست؛ پنل هم آن‌ها را با «, » به هم می‌چسباند و موقعِ
 * ویرایش با ویرگول جدا می‌کند.
 */
private fun headersJoinedView(headers: JSONObject?): JSONObject {
    val view = JSONObject()
    headers?.keys()?.forEach { key ->
        val raw = headers.opt(key)
        view.put(
            key, when (raw) {
                is JSONArray -> (0 until raw.length()).joinToString(", ") { raw.optString(it) }
                else -> raw?.toString() ?: ""
            }
        )
    }
    return view
}

/** برعکسِ headersJoinedView: متنِ هر هدر به آرایهٔ مقادیر (جداشده با ویرگول) برمی‌گردد. */
private fun headersSplitObject(joined: JSONObject): JSONObject {
    val rebuilt = JSONObject()
    joined.keys().forEach { key ->
        val parts = joined.str(key).split(",").map { it.trim() }.filter { it.isNotEmpty() }
        rebuilt.put(key, JSONArray().apply { parts.forEach { put(it) } })
    }
    return rebuilt
}

private data class VisualPicker(
    val id: String,
    val title: String,
    val options: List<String>,
    val selected: String,
    val onSelect: (String) -> Unit,
    /** برچسبِ نمایشیِ هر مقدار (مثل برچسب‌های دوستانهٔ انتخاب‌گرِ پروتکلِ اوتباندِ پنل)؛ نبودن = خودِ مقدار. */
    val labels: Map<String, String> = emptyMap()
)


@Composable
private fun VText(
    labelRes: Int?,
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
        label = if (labelRes != null) stringResource(labelRes) else "", value = value, onChange = onChange,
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
    labels: Map<String, String> = emptyMap(),
    onSelect: (String) -> Unit
) {
    val label = stringResource(labelRes)
    val pickerId = "picker-$tag"
    HostEditorPickerField(
        label = label, value = labels[value] ?: value.ifBlank { "—" }, enabled = enabled,
        tag = tag, expanded = picker?.id == pickerId, modifier = modifier, onClick = {
            openPicker(VisualPicker(pickerId, label, (options + value).distinct(), value, onSelect, labels))
        }
    )
}

/**
 * فیلدِ عددی روی VText: متن از مقدار خوانده می‌شود، ورودیِ غیرعددی نادیده
 * گرفته می‌شود و خالی‌کردن null برمی‌گرداند (حذفِ کلید با صدازننده است).
 */
@Composable
private fun VIntField(
    labelRes: Int,
    value: Int?,
    enabled: Boolean,
    tag: String,
    hintRes: Int = 0,
    modifier: Modifier = Modifier,
    onChange: (Int?) -> Unit
) {
    VText(
        labelRes, value?.toString() ?: "", enabled, tag,
        keyboardType = KeyboardType.Number, modifier = modifier, hintRes = hintRes
    ) { text ->
        val trimmed = text.trim()
        when {
            trimmed.isBlank() -> onChange(null)
            else -> trimmed.toIntOrNull()?.let { onChange(it) }
        }
    }
}

/**
 * ویرایشگرِ نقشهٔ هدرها (آبجکتِ کلید/مقدار) عینِ ویرایشگرِ رشته‌ایِ پنل:
 * ردیف‌های ثبت‌شده از خودِ JSON می‌آیند؛ ردیفِ خالیِ تازه محلی نگه داشته
 * می‌شود و وقتی هر دو خانه پر شد ثبت می‌شود (همان الگوی TunnelPortMapEditor).
 * excludeKey از نقشه کنار گذاشته می‌شود (مثلاً Host که فیلدِ جدا دارد) و
 * صدازننده مسؤولِ برگرداندنِ آن است. headerRes=0 یعنی بدونِ زیرتیتر.
 */
@Composable
private fun HeadersMapEditor(
    obj: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    excludeKey: String?,
    headerRes: Int = R.string.core_visual_headers,
    onReplace: (JSONObject) -> Unit
) {
    var draftRows by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val rows = mutableListOf<Pair<String, String>>()
    obj?.keys()?.forEach { key ->
        if (key != excludeKey) rows.add(key to (obj.opt(key)?.toString() ?: ""))
    }
    fun commit(next: List<Pair<String, String>>) {
        val rebuilt = JSONObject()
        next.forEach { (key, value) ->
            val trimmedKey = key.trim()
            if (trimmedKey.isNotEmpty()) rebuilt.put(trimmedKey, value)
        }
        onReplace(rebuilt)
    }
    if (headerRes != 0) VSubHeader(headerRes)
    rows.forEachIndexed { index, row ->
        VPair {
            VText(
                R.string.core_visual_header_name, row.first, enabled, "${tagPrefix}_hk_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val next = rows.toMutableList()
                next[index] = value to row.second
                commit(next)
            }
            VText(
                R.string.core_visual_header_value, row.second, enabled, "${tagPrefix}_hv_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val next = rows.toMutableList()
                next[index] = row.first to value
                commit(next)
            }
        }
        VOutlinedButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = {
                val next = rows.toMutableList()
                next.removeAt(index)
                commit(next)
            },
            enabled = enabled, danger = true
        )
    }
    draftRows.forEachIndexed { index, row ->
        VPair {
            VText(
                R.string.core_visual_header_name, row.first, enabled, "${tagPrefix}_dhk_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val updated = value to row.second
                if (updated.first.isNotBlank() && updated.second.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    commit(rows + updated)
                } else {
                    draftRows = draftRows.mapIndexed { i, r -> if (i == index) updated else r }
                }
            }
            VText(
                R.string.core_visual_header_value, row.second, enabled, "${tagPrefix}_dhv_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val updated = row.first to value
                if (updated.first.isNotBlank() && updated.second.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    commit(rows + updated)
                } else {
                    draftRows = draftRows.mapIndexed { i, r -> if (i == index) updated else r }
                }
            }
        }
        VOutlinedButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = { draftRows = draftRows.filterIndexed { i, _ -> i != index } },
            enabled = enabled, danger = true
        )
    }
    VOutlinedButton(
        stringResource(R.string.core_visual_add),
        onClick = { draftRows = draftRows + ("" to "") },
        enabled = enabled, icon = AppIcon.Add
    )
}

/**
 * ویرایشگرِ فهرستِ رشته‌ای ردیفی (serverNames/shortIds/alpn/curvePreferences):
 * هر مقدارِ ثبت‌شده یک ردیفِ بدونِ برچسب است (PGFormInput با برچسبِ خالی،
 * عینِ ردیف‌های ویرایشگرهای دیگر) با دکمهٔ حذفِ خطرناک؛ «افزودن» یک ردیفِ
 * پیش‌نویسِ محلی می‌سازد که با غیرخالی‌شدن ثبت می‌شود (الگوی مرحلهٔ ۲/۳).
 * onChange با فهرستِ ثبت‌شده بعد از هر ویرایشِ ثبت‌شده صدا زده می‌شود.
 */
@Composable
private fun StringListEditor(
    values: List<String>,
    enabled: Boolean,
    tagPrefix: String,
    onChange: (List<String>) -> Unit
) {
    var draftRows by remember { mutableStateOf(listOf<String>()) }
    // حذفِ ردیفِ آخر کنارِ «افزودن» در یک ردیف می‌نشیند: PGTextButton قدِ
    // ثابتِ ۴۸dp دارد و جدا نشستنش با فاصلهٔ بخش انباشته می‌شد و نوارِ خالیِ
    // بزرگ دورِ متن می‌ساخت (بازبینیِ زومیِ ۲۰۲۶-۱۲-۰۶).
    val totalRows = values.size + draftRows.size
    values.forEachIndexed { index, value ->
        PGFormInput(
            value = value,
            onValueChange = { next ->
                val updated = values.toMutableList()
                updated[index] = next
                onChange(updated)
            },
            label = "",
            placeholder = "",
            enabled = enabled
        )
        if (index != totalRows - 1) {
            PGTextButton(
                stringResource(R.string.core_visual_tunnel_remove_mapping),
                onClick = {
                    val updated = values.toMutableList()
                    updated.removeAt(index)
                    onChange(updated)
                },
                enabled = enabled, danger = true
            )
        }
    }
    draftRows.forEachIndexed { index, draft ->
        PGFormInput(
            value = draft,
            onValueChange = { next ->
                if (next.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    onChange(values + next)
                } else {
                    draftRows = draftRows.mapIndexed { i, row -> if (i == index) next else row }
                }
            },
            label = "",
            placeholder = "",
            enabled = enabled
        )
        if (values.size + index != totalRows - 1) {
            PGTextButton(
                stringResource(R.string.core_visual_tunnel_remove_mapping),
                onClick = { draftRows = draftRows.filterIndexed { i, _ -> i != index } },
                enabled = enabled, danger = true
            )
        }
    }
    if (totalRows == 0) {
        VOutlinedButton(
            stringResource(R.string.core_visual_add),
            onClick = { draftRows = draftRows + "" },
            enabled = enabled, icon = AppIcon.Add
        )
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PGTextButton(
                stringResource(R.string.core_visual_tunnel_remove_mapping),
                onClick = {
                    if (draftRows.isNotEmpty()) {
                        draftRows = draftRows.dropLast(1)
                    } else {
                        onChange(values.dropLast(1))
                    }
                },
                enabled = enabled, danger = true
            )
            Spacer(Modifier.weight(1f))
            VOutlinedButton(
                stringResource(R.string.core_visual_add),
                onClick = { draftRows = draftRows + "" },
                enabled = enabled, icon = AppIcon.Add
            )
        }
    }
}

/**
 * ویرایشگرِ حساب‌های کاربر/رمز (settings.accounts پروتکل‌های http/mixed/socks)
 * با همان الگوی ردیفِ پیش‌نویسِ ویرایشگرهای دیگر: ردیف‌های ثبت‌شده از خودِ
 * JSON می‌آیند (جفتِ user|pass + حذف) و ردیفِ خالیِ تازه وقتی هر دو خانه پر
 * شد ثبت می‌شود. onReplace با null صدا زده می‌شود وقتی حسابی نمانده تا
 * صدازننده کلیدِ accounts را حذف کند (رفتارِ پنل موقعِ خالی‌شدنِ فهرست).
 */
@Composable
private fun AccountsEditor(
    accounts: JSONArray?,
    enabled: Boolean,
    tagPrefix: String,
    onReplace: (JSONArray?) -> Unit
) {
    var draftRows by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val rows = mutableListOf<Pair<String, String>>()
    if (accounts != null) {
        for (index in 0 until accounts.length()) {
            val account = accounts.objAt(index) ?: continue
            rows.add(account.str("user") to account.str("pass"))
        }
    }
    fun commit(next: List<Pair<String, String>>) {
        if (next.isEmpty()) {
            onReplace(null)
        } else {
            onReplace(JSONArray().apply {
                next.forEach { (user, pass) ->
                    put(JSONObject().apply {
                        put("user", user)
                        put("pass", pass)
                    })
                }
            })
        }
    }
    rows.forEachIndexed { index, row ->
        VPair {
            VText(
                R.string.core_visual_account_user, row.first, enabled, "${tagPrefix}_accu_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val next = rows.toMutableList()
                next[index] = value to row.second
                commit(next)
            }
            VText(
                R.string.core_visual_account_pass, row.second, enabled, "${tagPrefix}_accp_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val next = rows.toMutableList()
                next[index] = row.first to value
                commit(next)
            }
        }
        PGTextButton(
            stringResource(R.string.core_visual_account_remove),
            onClick = {
                val next = rows.toMutableList()
                next.removeAt(index)
                commit(next)
            },
            enabled = enabled, danger = true
        )
    }
    draftRows.forEachIndexed { index, row ->
        VPair {
            VText(
                R.string.core_visual_account_user, row.first, enabled, "${tagPrefix}_daccu_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val updated = value to row.second
                if (updated.first.isNotBlank() && updated.second.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    commit(rows + updated)
                } else {
                    draftRows = draftRows.mapIndexed { i, r -> if (i == index) updated else r }
                }
            }
            VText(
                R.string.core_visual_account_pass, row.second, enabled, "${tagPrefix}_daccp_$index",
                modifier = Modifier.weight(1f)
            ) { value ->
                val updated = row.first to value
                if (updated.first.isNotBlank() && updated.second.isNotBlank()) {
                    draftRows = draftRows.filterIndexed { i, _ -> i != index }
                    commit(rows + updated)
                } else {
                    draftRows = draftRows.mapIndexed { i, r -> if (i == index) updated else r }
                }
            }
        }
        PGTextButton(
            stringResource(R.string.core_visual_account_remove),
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

/** یک گواهیِ TLS در مدلِ فرمیِ پنل: حالتِ مسیر/محتوا + فایل‌ها یا محتواها + OCSP + سرو روی نود. */
private data class TlsCertUi(
    val mode: String,
    val certificateFile: String,
    val keyFile: String,
    val certificate: String,
    val key: String,
    val ocspStapling: String,
    val serveOnNode: Boolean
)

/** خواندنِ certificates ذخیره‌شده به مدلِ فرمیِ پنل (محتوای آرایه‌ای با خطِ تازه به هم می‌چسبد). */
private fun tlsCertsForUi(certs: JSONArray?): List<TlsCertUi> {
    if (certs == null) return emptyList()
    return (0 until certs.length()).mapNotNull { index ->
        val cert = certs.objAt(index) ?: return@mapNotNull null
        fun contentOf(key: String): String = when (val raw = cert.opt(key)) {
            is JSONArray -> (0 until raw.length()).joinToString("\n") { raw.optString(it) }
            is String -> raw
            else -> ""
        }
        val certificate = contentOf("certificate")
        val keyContent = contentOf("key")
        val hasContent = cert.has("certificate") || cert.has("key") || certificate.isNotEmpty() || keyContent.isNotEmpty()
        TlsCertUi(
            mode = if (hasContent) "content" else "path",
            certificateFile = cert.str("certificateFile"),
            keyFile = cert.str("keyFile"),
            certificate = certificate,
            key = keyContent,
            ocspStapling = if (cert.isNull("ocspStapling")) "" else cert.opt("ocspStapling")?.toString() ?: "",
            serveOnNode = cert.optBoolean("serveOnNode", false)
        )
    }
}

/**
 * برگرداندنِ مدلِ فرمیِ گواهی‌ها به JSON عینِ setTlsCertificates پنل: در حالتِ
 * محتوا، certificate/key آرایهٔ خط‌های تریم‌شده‌اند؛ در حالتِ مسیر،
 * certificateFile/keyFile؛ ocspStapling فقط وقتی عدد است می‌نشیند و
 * serveOnNode همیشه صریح نوشته می‌شود.
 */
private fun tlsCertsToJson(certs: List<TlsCertUi>): JSONArray {
    val rebuilt = JSONArray()
    certs.forEach { cert ->
        val obj = JSONObject()
        cert.ocspStapling.trim().toIntOrNull()?.let { obj.put("ocspStapling", it) }
        obj.put("serveOnNode", cert.serveOnNode)
        if (cert.mode == "content") {
            obj.put("certificate", JSONArray().apply {
                cert.certificate.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
            })
            obj.put("key", JSONArray().apply {
                cert.key.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
            })
        } else {
            obj.put("certificateFile", cert.certificateFile.trim())
            obj.put("keyFile", cert.keyFile.trim())
        }
        rebuilt.put(obj)
    }
    return rebuilt
}

/**
 * ویرایشگرِ فهرستِ گواهی‌های TLS عینِ پنل: هر گواهی یک کارتِ تاشوی جدا
 * (پیش‌فرض بسته) با تیترِ «گواهی شمارهٔ n» و خلاصهٔ نامِ فایل؛ داخلش
 * انتخاب‌گرِ حالتِ مسیر فایل/محتوای فایل، سوییچِ «سرو روی نود»، فیلدهای
 * همان حالت و OCSP؛ حذفِ هر گواهی و «افزودن گواهی» هم دارد.
 * وضعیتِ محلی ندارد — هر ویرایش مستقیم روی JSON می‌نشیند (onReplace).
 */
@Composable
private fun CertificatesEditor(
    certs: JSONArray?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    showHeader: Boolean = true,
    onReplace: (JSONArray) -> Unit
) {
    val items = tlsCertsForUi(certs)
    fun commit(next: List<TlsCertUi>) = onReplace(tlsCertsToJson(next))
    if (showHeader) VSubHeader(R.string.core_visual_tls_certificates)
    items.forEachIndexed { index, cert ->
        // هر گواهی کارتِ تاشوی خودش است (پیش‌فرض بسته؛ خلاصه = دمِ نامِ
        // فایلِ گواهی) تا فهرستِ چندگواهی‌ای کلِ فرم را نکشد (بازبینیِ
        // ۲۰۲۶-۱۲-۰۶)؛ بدنه همان فیلدهای قبلی است، بدونِ هیچ تغییرِ رفتاری.
        VSectionCard(
            title = stringResource(R.string.core_visual_tls_cert_index, index + 1),
            summary = if (cert.mode == "path") {
                cert.certificateFile.substringAfterLast('/').ifBlank { cert.keyFile.substringAfterLast('/') }
                    .takeIf { it.isNotBlank() }
            } else {
                null
            },
            collapsible = true, initiallyExpanded = false, enabled = enabled
        ) {
        VChoice(
            if (cert.mode == "content") R.string.core_visual_tls_cert_file_content else R.string.core_visual_tls_cert_file_path,
            cert.mode, listOf("path", "content"), enabled, "${tagPrefix}_certmode_$index", picker, openPicker
        ) { value ->
            val next = items.toMutableList()
            next[index] = cert.copy(mode = value)
            commit(next)
        }
        SettingsSwitchRow(
            title = stringResource(R.string.core_visual_tls_serve_on_node),
            checked = cert.serveOnNode,
            enabled = enabled
        ) { checked ->
            val next = items.toMutableList()
            next[index] = cert.copy(serveOnNode = checked)
            commit(next)
        }
        if (cert.mode == "content") {
            VText(
                R.string.core_visual_tls_certificate_content, cert.certificate, enabled, "${tagPrefix}_certcontent_$index",
                singleLine = false, hintRes = R.string.core_visual_ph_cert_content
            ) { value ->
                val next = items.toMutableList()
                next[index] = cert.copy(certificate = value)
                commit(next)
            }
            VText(
                R.string.core_visual_tls_key_content, cert.key, enabled, "${tagPrefix}_certkey_$index",
                singleLine = false, hintRes = R.string.core_visual_ph_key_content
            ) { value ->
                val next = items.toMutableList()
                next[index] = cert.copy(key = value)
                commit(next)
            }
        } else {
            VText(
                R.string.core_visual_tls_certificate_file, cert.certificateFile, enabled, "${tagPrefix}_certfile_$index",
                hintRes = R.string.core_visual_ph_cert_file
            ) { value ->
                val next = items.toMutableList()
                next[index] = cert.copy(certificateFile = value)
                commit(next)
            }
            VText(
                R.string.core_visual_tls_key_file, cert.keyFile, enabled, "${tagPrefix}_certkeyfile_$index",
                hintRes = R.string.core_visual_ph_key_file
            ) { value ->
                val next = items.toMutableList()
                next[index] = cert.copy(keyFile = value)
                commit(next)
            }
        }
        VText(
            R.string.core_visual_tls_ocsp_stapling, cert.ocspStapling, enabled, "${tagPrefix}_certocsp_$index",
            keyboardType = KeyboardType.Number, hintRes = R.string.core_visual_ph_ocsp_stapling
        ) { value ->
            val next = items.toMutableList()
            next[index] = cert.copy(ocspStapling = value)
            commit(next)
        }
        VOutlinedButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = {
                val next = items.toMutableList()
                next.removeAt(index)
                commit(next)
            },
            enabled = enabled, danger = true
        )
        }
    }
    VOutlinedButton(
        stringResource(R.string.core_visual_tls_add_certificate),
        onClick = { commit(items + TlsCertUi("path", "", "", "", "", "", false)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
}

/**
 * فیلدِ آبجکتِ JSON با دکمهٔ اعمال، همان الگوی FinalMaskField: متن محلی
 * نگه داشته می‌شود و فقط با JSONِ معتبر روی آیتم می‌نشیند؛ خالی = حذفِ
 * کلید (onReplace با null صدا زده می‌شود).
 */
@Composable
private fun JsonObjectField(
    labelRes: Int,
    obj: JSONObject?,
    enabled: Boolean,
    tag: String,
    hintRes: Int = 0,
    invalidRes: Int = R.string.core_visual_json_invalid,
    onReplace: (JSONObject?) -> Unit
) {
    val theme = LocalThemeState.current
    var text by remember(obj) { mutableStateOf(obj?.toString(2) ?: "") }
    val trimmed = text.trim()
    val parsed = remember(text) { if (trimmed.isEmpty()) null else runCatching { JSONObject(trimmed) }.getOrNull() }
    val invalid = trimmed.isNotEmpty() && parsed == null
    VText(labelRes, text, enabled, tag, singleLine = false) { text = it }
    if (hintRes != 0) {
        Text(stringResource(hintRes), fontSize = DsFont.Caption, color = theme.mutedColor)
    }
    if (invalid) {
        Text(stringResource(invalidRes), fontSize = DsFont.Caption, color = theme.dangerTextColor)
    }
    PGSecondaryButton(
        stringResource(R.string.action_apply),
        modifier = Modifier.fillMaxWidth(),
        onClick = { onReplace(if (trimmed.isEmpty()) null else parsed) },
        enabled = enabled && !invalid
    )
}

/** تیترِ بخش عینِ پنل (Transport / Security / …) — درشت و پررنگ، بدونِ کارت. */
@Composable
private fun VSectionHeader(titleRes: Int) {
    val theme = LocalThemeState.current
    Text(stringResource(titleRes), fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor)
}

/**
 * زیرتیترِ بخش عینِ پنل (Transport details / Security details) — همان صدای
 * برچسبِ فیلدها (HostEditorLabel: Body/SemiBold/ink) تا همهٔ برچسب‌های فرم
 * یک لحن داشته باشند (بازبینیِ زومیِ ۲۰۲۶-۱۲-۰۶؛ قبلاً خاکستری بود).
 */
@Composable
private fun VSubHeader(titleRes: Int) {
    val theme = LocalThemeState.current
    Text(stringResource(titleRes), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
}

/**
 * کارتِ بخشِ ویرایشگرِ اینباند — همان سطح و حاشیهٔ SettingsCard اپ
 * (سطحِ کارت + بوردرِ مویی + شعاعِ استانداردِ DsRadius.Lg) با پدینگ و فاصله‌های فشرده‌تر
 * (۱۴/۶dp؛ پاسِ تراکمِ بازبینیِ ۲۰۲۶-۱۲-۰۶، چون فرمِ اینباند بلند است)، تا
 * فرمِ اینباند با بقیهٔ پنجره‌های اپ یک زبان داشته باشد و رودخانهٔ تختِ
 * جعبه‌ها نباشد. در حالتِ تاشو،
 * سربرگ کلیک‌خور است و خلاصهٔ وضعیت کنارِ تیتر می‌نشیند (الگوی آکاردئونِ
 * کارت‌های تنظیمات)؛ محتوا فقط ارائه است و هیچ منطقِ ویرایشی ندارد.
 */
@Composable
private fun VSectionCard(
    title: String,
    summary: String? = null,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .padding(DsSpacing.Screen),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Row(
            Modifier.then(
                if (collapsible) Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button) { expanded = !expanded }
                else Modifier
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
        ) {
            Text(title, fontSize = DsFont.Base, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
            if (summary != null || collapsible) {
                Spacer(Modifier.weight(1f))
                if (summary != null) {
                    Text(
                        summary, fontSize = DsFont.Caption, color = theme.mutedColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (collapsible) {
                    RoundedAppIcon(
                        AppIcon.ChevronDown,
                        tint = theme.mutedColor, size = 18.dp,
                        modifier = Modifier.dsChevronRotation(expanded)
                    )
                }
            }
        }
        if (collapsible) {
            DsAccordionContent(expanded = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) { content() }
            }
        } else {
            content()
        }
    }
}

/** ردیفِ دوفیلدیِ عینِ پنل (Tag|Protocol، Listen|Port، Host|Path). */
@Composable
private fun VPair(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) { content() }
}

/**
 * دکمهٔ کادردارِ جمع‌وجور برای اکشن‌های درون‌فهرستیِ ویرایشگرِ آیتم
 * (حذفِ گواهی، افزودنِ هدر/گواهی، حذفِ آیتم): PGTextButtonِ بی‌کادر کنارِ
 * فیلدها دکمه دیده نمی‌شد (بازبینیِ کاربر، ۲۰۲۶-۱۲-۰۶) و دکمه‌های PG*
 * قرصیِ ۴۸dp برای اکشنِ درون‌ردیفی سنگین‌اند؛ این یکی بوردرِ مویی + سطحِ
 * خفیف + قدِ لمسیِ ۴۰dp دارد و نوعِ خطرناکش ته‌رنگِ قرمز می‌گیرد.
 */
@Composable
private fun VOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    icon: AppIcon? = null
) {
    val theme = LocalThemeState.current
    val contentColor = if (danger) theme.dangerTextColor else theme.inkColor
    Box(
        modifier.heightIn(min = 48.dp)
            .clip(DsRadius.Lg)
            .background(if (danger) DsSemantic.Danger.copy(alpha = 0.08f) else theme.searchBgColor)
            .border(
                BorderStroke(
                    DsBorder.Hairline,
                    if (danger) DsSemantic.Danger.copy(alpha = 0.45f) else theme.controlBorderColor
                ),
                DsRadius.Lg
            )
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Sm),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                RoundedAppIcon(
                    icon,
                    tint = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
                    size = 16.dp
                )
            }
            Text(
                text, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                color = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * دکمهٔ حذفِ فوترِ ویرایشگرِ آیتم: قرصِ کاملِ ۴۸dp با بوردر و متنِ خطر،
 * هم‌هندسه با PGPrimaryButtonِ کنارش تا فوتر دو زبانِ بصری نداشته باشد
 * (بازبینیِ ۲۰۲۶-۱۲-۰۶)؛ پس‌زمینه شفاف است تا دکمهٔ اصلی تنها سطحِ پر باشد.
 */
@Composable
private fun VFooterDeleteButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    Box(
        modifier.heightIn(min = 48.dp)
            .clip(DsRadius.Full)
            .border(BorderStroke(DsBorder.Hairline, DsSemantic.Danger.copy(alpha = 0.45f)), DsRadius.Full)
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Sm),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = DsFont.Base, fontWeight = FontWeight.SemiBold,
            color = if (enabled) theme.dangerTextColor else theme.dangerTextColor.copy(alpha = 0.5f),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * سلولِ سوییچ برای شبکه‌های دوستونهٔ فرم (شبکهٔ سوییچ‌های TLS): برچسب
 * بالا با قدِ رزروشدهٔ دولاین و سوییچ زیرش، تا در هر دو ستون سوییچ‌ها
 * هم‌تراز بنشینند و برچسب از سوییچش جدا نیفتد (بازبینیِ ۲۰۲۶-۱۲-۰۶؛ قبلاً
 * SettingsSwitchRowِ تمام‌عرض توی خانهٔ نیم‌عرض می‌نشست و شبکه پراکنده
 * دیده می‌شد). کلِ سلول تاگل است و همان هپتیک و معنای دسترس‌پذیریِ
 * SettingsSwitchRow را دارد.
 */
@Composable
private fun VSwitchCell(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val stateText = stringResource(if (checked) R.string.a11y_switch_on else R.string.a11y_switch_off)
    Column(
        modifier.heightIn(min = 64.dp).clip(DsRadius.Lg)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) {
                com.mrm.pgmanager.utils.Haptics.tick(context)
                onChange(it)
            }
            .semantics { stateDescription = stateText },
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Text(
            title, Modifier.heightIn(min = 30.dp),
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            color = if (enabled) theme.inkColor else theme.mutedColor
        )
        PGSwitch(checked = checked, enabled = enabled)
    }
}

/** شبکه‌هایی که بلوکِ جزئیاتِ حمل دارند (عینِ پنل) — فقط برای این‌ها زیرتیترِ «جزئیات حمل» می‌آید. */
private val NETWORKS_WITH_DETAILS = listOf("tcp", "ws", "grpc", "httpupgrade", "xhttp", "splithttp", "kcp", "xdrive")

/** گزینه‌های destOverride اسنیفینگ عینِ پنل (SNIFFING_DEST_OVERRIDE_OPTIONS). */
private val SNIFFING_DEST_OVERRIDE_OPTIONS = listOf("http", "tls", "quic", "fakedns")

private val SOCKOPT_DOMAIN_STRATEGIES = listOf(
    "AsIs", "UseIP", "UseIPv6v4", "UseIPv6", "UseIPv4v6", "UseIPv4",
    "ForceIP", "ForceIPv6v4", "ForceIPv6", "ForceIPv4v6", "ForceIPv4"
)
private val SOCKOPT_TPROXY_VALUES = listOf("off", "redirect", "tproxy")
private val SOCKOPT_ADDRESS_PORT_STRATEGIES = listOf(
    "none", "SrvPortOnly", "SrvAddressOnly", "SrvPortAndAddress",
    "TxtPortOnly", "TxtAddressOnly", "TxtPortAndAddress"
)
private val SOCKOPT_CUSTOM_SYSTEMS = listOf("any", "linux", "windows", "darwin")
private val SOCKOPT_CUSTOM_TYPES = listOf("int", "str")

/** پروتکل‌هایی که حملشان ثابت است و پنل برایشان انتخاب‌گرِ حمل نشان نمی‌دهد (FIXED_TRANSPORT_PROTOCOLS). */
private val FIXED_TRANSPORT_PROTOCOLS = listOf("hysteria", "masque")

/** کلیدهای مخصوصِ کلاینتِ حملِ masque که فرمِ سرور فقط دکمهٔ حذفشان را دارد (MASQUE_CLIENT_ONLY_KEYS). */
private val MASQUE_CLIENT_ONLY_KEYS = listOf("user", "pass", "warp", "xmux")

/**
 * حالتِ HTTP مسک از روی ALPN ذخیره‌شده، عینِ masqueHttpMode پنل برای سمتِ
 * سرور: h2 وقتی ALPN ‏h2 دارد؛ h3 وقتی h3 دارد یا h2 ندارد؛ هر دو = both.
 */
private fun masqueHttpModeOf(alpn: JSONArray?): String {
    val list = alpn.toStringList()
    val h2 = "h2" in list
    val h3 = "h3" in list || !h2
    return when {
        h2 && h3 -> "both"
        h2 -> "h2"
        else -> "h3"
    }
}

/** ALPN متناظر با حالتِ HTTP مسک، عینِ masqueAlpnForMode پنل. */
private fun masqueAlpnForMode(mode: String): List<String> = when (mode) {
    "both" -> listOf("h3", "h2")
    "h2" -> listOf("h2")
    else -> listOf("h3")
}

/** آیا حملِ masque تنظیمِ مخصوصِ کلاینت دارد؟ عینِ hasMasqueClientOnlySettings پنل (xmux خالی {} حساب نیست). */
private fun masqueHasClientOnlySettings(transport: JSONObject?): Boolean {
    if (transport == null) return false
    return MASQUE_CLIENT_ONLY_KEYS.any { key ->
        if (transport.isNull(key)) return@any false
        val raw = transport.opt(key)
        when {
            raw is String -> raw.isNotEmpty()
            key == "xmux" && raw is JSONObject -> raw.length() > 0
            else -> true
        }
    }
}

/**
 * تجزیهٔ متنِ Reserved وایروگارد عینِ parseWireguardReservedInput پنل:
 * «1, 2, 3» یا «[1, 2, 3]» — دقیقاً سه بایتِ ۰ تا ۲۵۵؛ متنِ خالی یعنی حذفِ
 * کلید (فهرستِ خالی) و متنِ نامعتبر null است (نوشته نمی‌شود).
 */
private fun parseWgReservedInput(text: String): List<Int>? {
    var trimmed = text.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.startsWith("[")) {
        if (!trimmed.endsWith("]")) return null
        trimmed = trimmed.substring(1, trimmed.length - 1)
    }
    val parts = trimmed.split(",").map { it.trim() }
    if (parts.size != 3) return null
    val bytes = mutableListOf<Int>()
    for (part in parts) {
        if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return null
        val byte = part.toInt()
        if (byte > 255) return null
        bytes.add(byte)
    }
    return bytes
}

/**
 * متنِ نمایشیِ Reserved ذخیره‌شده عینِ formatWireguardReserved پنل: سه بایت
 * (آرایهٔ عددی یا رشتهٔ Base64 چهارنویسه‌ای) با «, »؛ مقدارِ ناخوانا همان‌طور
 * که ذخیره شده نشان داده می‌شود.
 */
private fun formatWgReserved(raw: Any?): String = when (raw) {
    is JSONArray -> {
        val bytes = (0 until raw.length()).map { raw.opt(it) }
        if (bytes.size == 3 && bytes.all { it is Number && it.toInt() in 0..255 }) {
            bytes.joinToString(", ") { (it as Number).toInt().toString() }
        } else if (bytes.isEmpty()) {
            ""
        } else {
            raw.toString()
        }
    }
    is String -> {
        val decoded = if (raw.length == 4 && raw.all { it.isLetterOrDigit() || it == '+' || it == '/' }) {
            runCatching { android.util.Base64.decode(raw, android.util.Base64.DEFAULT) }.getOrNull()
        } else {
            null
        }
        if (decoded != null && decoded.size == 3) {
            decoded.joinToString(", ") { (it.toInt() and 0xFF).toString() }
        } else {
            raw
        }
    }
    else -> ""
}

/**
 * ساختِ حسابِ تصادفی عینِ generateMixedAccountCredentials پنل: نامِ کاربریِ
 * ۱۰ نویسه‌ایِ حرف/عدد و رمزِ ۱۰ نویسه‌ایِ generatePassword پنل (با _ شروع
 * می‌شود، بقیه ۷۰٪ حرف و ۳۰٪ عدد) — برای کاشتنِ حساب وقتی سوییچِ رمزِ
 * http/mixed/socks روشن می‌شود و حسابی نیست.
 */
private fun generateAccountCredentials(): Pair<String, String> {
    val random = java.security.SecureRandom()
    val alnum = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    val user = buildString { repeat(10) { append(alnum[random.nextInt(alnum.length)]) } }
    val letters = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
    val numbers = "0123456789"
    val pass = buildString {
        append('_')
        repeat(9) {
            val charset = if (random.nextInt(10) < 7) letters else numbers
            append(charset[random.nextInt(charset.length)])
        }
    }
    return user to pass
}

private enum class SockoptKind { INT, TEXT, BOOL, CHOICE, FAST_OPEN }

/**
 * توصیفِ یک فیلدِ ساک‌اپت برای رندرِ توصیف‌محور: kind رفتارِ کنترل و
 * سریال‌سازی را تعیین می‌کند (عینِ prune/patch پنل: INT/TEXT خالی = حذفِ
 * کلید، BOOL فقط true می‌نشیند و false کلید را حذف می‌کند، CHOICE مقدارِ
 * انتخاب‌شده همیشه صریح نوشته می‌شود). legacyKey کلیدِ قدیمیِ همان فیلد
 * است که موقعِ خواندن fallback است و موقعِ نوشتن پاک می‌شود
 * (tcpCongestion → tcpcongestion و v6only → V6Only عینِ پنل).
 */
private data class SockoptFieldSpec(
    val key: String,
    val labelRes: Int,
    val kind: SockoptKind,
    val options: List<String> = emptyList(),
    val defaultOption: String = "",
    val hintRes: Int = 0,
    val zeroRemoves: Boolean = false,
    val legacyKey: String = ""
)

/** فیلدهای ساک‌اپتِ نوعِ اینباند، دقیقاً به ترتیبِ xray-stream-sockopt-editor پنل. */
private val SOCKOPT_FIELDS = listOf(
    SockoptFieldSpec("domainStrategy", R.string.core_visual_sockopt_domain_strategy, SockoptKind.CHOICE, SOCKOPT_DOMAIN_STRATEGIES, "AsIs"),
    SockoptFieldSpec("tproxy", R.string.core_visual_sockopt_tproxy, SockoptKind.CHOICE, SOCKOPT_TPROXY_VALUES, "off"),
    SockoptFieldSpec("addressPortStrategy", R.string.core_visual_sockopt_address_port_strategy, SockoptKind.CHOICE, SOCKOPT_ADDRESS_PORT_STRATEGIES, "none"),
    SockoptFieldSpec("acceptProxyProtocol", R.string.core_visual_sockopt_accept_proxy, SockoptKind.BOOL),
    SockoptFieldSpec("mark", R.string.core_visual_sockopt_mark, SockoptKind.INT, hintRes = R.string.core_visual_ph_sockopt_mark, zeroRemoves = true),
    SockoptFieldSpec("interface", R.string.core_visual_sockopt_interface, SockoptKind.TEXT, hintRes = R.string.core_visual_ph_sockopt_interface),
    SockoptFieldSpec("tcpFastOpen", R.string.core_visual_sockopt_tcp_fast_open, SockoptKind.FAST_OPEN),
    SockoptFieldSpec("tcpcongestion", R.string.core_visual_sockopt_tcp_congestion, SockoptKind.TEXT, hintRes = R.string.core_visual_ph_sockopt_congestion, legacyKey = "tcpCongestion"),
    SockoptFieldSpec("tcpMaxSeg", R.string.core_visual_sockopt_tcp_max_seg, SockoptKind.INT, hintRes = R.string.core_visual_ph_sockopt_max_seg),
    SockoptFieldSpec("tcpUserTimeout", R.string.core_visual_sockopt_tcp_user_timeout, SockoptKind.INT, hintRes = R.string.core_visual_ph_sockopt_user_timeout),
    SockoptFieldSpec("tcpKeepAliveIdle", R.string.core_visual_sockopt_tcp_keep_alive_idle, SockoptKind.INT, hintRes = R.string.core_visual_ph_sockopt_keep_alive_idle),
    SockoptFieldSpec("tcpKeepAliveInterval", R.string.core_visual_sockopt_tcp_keep_alive_interval, SockoptKind.INT, hintRes = R.string.core_visual_ph_sockopt_keep_alive_interval),
    SockoptFieldSpec("tcpWindowClamp", R.string.core_visual_sockopt_tcp_window_clamp, SockoptKind.INT, hintRes = R.string.core_visual_ph_sockopt_window_clamp),
    SockoptFieldSpec("tcpMptcp", R.string.core_visual_sockopt_tcp_mptcp, SockoptKind.BOOL),
    SockoptFieldSpec("V6Only", R.string.core_visual_sockopt_v6only, SockoptKind.BOOL, legacyKey = "v6only")
)

/** فیلدِ dialerProxy فقط در نوعِ اوتباندِ ساک‌اپتِ پنل هست (متنِ برچسبِ اوتباند؛ پنل وقتی برچسب هست انتخاب‌گر می‌دهد). */
private val SOCKOPT_DIALER_PROXY_SPEC = SockoptFieldSpec(
    "dialerProxy", R.string.core_visual_sockopt_dialer_proxy, SockoptKind.TEXT,
    hintRes = R.string.core_visual_ph_sockopt_dialer_proxy
)

/**
 * فهرستِ فیلدهای ساک‌اپت برحسبِ نوع: اوتباند acceptProxyProtocol (مخصوصِ
 * اینباند) را ندارد و dialerProxy را درست بعد از addressPortStrategy دارد —
 * عینِ گروهِ مخصوصِ اوتباندِ xray-stream-sockopt-editor پنل.
 */
private fun sockoptSpecs(outbound: Boolean): List<SockoptFieldSpec> {
    if (!outbound) return SOCKOPT_FIELDS
    return SOCKOPT_FIELDS.flatMap { spec ->
        when (spec.key) {
            "acceptProxyProtocol" -> emptyList()
            "addressPortStrategy" -> listOf(spec, SOCKOPT_DIALER_PROXY_SPEC)
            else -> listOf(spec)
        }
    }
}

/** هرسِ happyEyeballs عینِ pruneHappyEyeballs پنل: فقط چهار کلیدِ شناخته‌شده با نوعِ درست می‌مانند. */
private fun prunedHappyEyeballs(hb: JSONObject): JSONObject? {
    val out = JSONObject()
    hb.intValue("tryDelayMs")?.let { out.put("tryDelayMs", it) }
    if (hb.opt("prioritizeIPv6") is Boolean) out.put("prioritizeIPv6", hb.optBoolean("prioritizeIPv6", false))
    hb.intValue("interleave")?.let { out.put("interleave", it) }
    hb.intValue("maxConcurrentTry")?.let { out.put("maxConcurrentTry", it) }
    return if (out.length() > 0) out else null
}

/**
 * هرسِ ساک‌اپت عینِ pruneSockoptObject پنل: مقدارهای null و رشتهٔ خالی
 * می‌افتند، happyEyeballs هرس می‌شود و customSockopt خالی حذف می‌شود؛
 * کلیدهای ناشناختهٔ سطحِ بالا دست‌نخورده می‌مانند.
 */
private fun pruneSockoptObject(sockopt: JSONObject) {
    val keys = sockopt.keys().asSequence().toList()
    keys.forEach { key ->
        val value = sockopt.opt(key)
        when {
            value == null || value == JSONObject.NULL || (value is String && value.isEmpty()) -> sockopt.remove(key)
            key == "happyEyeballs" && value is JSONObject -> {
                val pruned = prunedHappyEyeballs(value)
                if (pruned == null) sockopt.remove(key) else sockopt.put(key, pruned)
            }
            key == "customSockopt" && value is JSONArray -> if (value.length() == 0) sockopt.remove(key)
        }
    }
}

/** آیا ساک‌اپت بعد از هرس چیزی دارد؟ (مبنای سوییچِ «پیکربندی گزینه‌های سوکت» پنل.) */
private fun sockoptConfigured(sockopt: JSONObject?): Boolean {
    if (sockopt == null) return false
    val copy = JSONObject(sockopt.toString())
    pruneSockoptObject(copy)
    return copy.length() > 0
}

/** اعمالِ یک ویرایش روی streamSettings.sockopt + هرس؛ آبجکتِ خالی‌شده کلاً حذف می‌شود (عینِ پنل). */
private fun mutateSockopt(item: JSONObject, block: (JSONObject) -> Unit) {
    val stream = item.ensureObj("streamSettings")
    val sockopt = stream.ensureObj("sockopt")
    block(sockopt)
    pruneSockoptObject(sockopt)
    if (sockopt.length() == 0) stream.remove("sockopt")
}

/**
 * آکاردئونِ ساک‌اپتِ اینباند (streamSettings.sockopt) عینِ
 * XrayStreamSockoptFields پنل با variant=inbound: سوییچِ فعال‌سازی
 * (روشن = {domainStrategy: AsIs}، خاموش = حذفِ کلِ ساک‌اپت) و تا وقتی
 * چیزی پیکربندی نشده فقط همان سوییچ دیده می‌شود؛ بعد فیلدهای توصیفی به
 * ترتیبِ پنل، گروهِ happyEyeballs و ویرایشگرِ customSockopt.
 */
@Composable
private fun SockoptFields(
    stream: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    outbound: Boolean = false
) {
    val sockopt = stream?.obj("sockopt")
    val configured = sockoptConfigured(sockopt)
    HostEditorSection(
        title = stringResource(R.string.core_visual_sockopt_section),
        tag = "${tagPrefix}_sockopt", enabled = enabled,
        summary = if (configured) stringResource(R.string.core_visual_configured) else null
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.core_visual_sockopt_enable),
            checked = configured, enabled = enabled
        ) { checked ->
            onEdit { item ->
                val s = item.ensureObj("streamSettings")
                if (checked) s.put("sockopt", JSONObject().put("domainStrategy", "AsIs")) else s.remove("sockopt")
            }
        }
        if (configured && sockopt != null) {
            sockoptSpecs(outbound).forEach { spec ->
                SockoptFieldRow(spec, sockopt, enabled, tagPrefix, picker, openPicker, onEdit)
            }
            HappyEyeballsFields(sockopt, enabled, tagPrefix, onEdit)
            CustomSockoptEditor(sockopt, enabled, tagPrefix, picker, openPicker, onEdit)
        }
    }
}

/** یک فیلدِ ساک‌اپت از روی توصیفش؛ سریال‌سازیِ هر kind عینِ patch پنل است (به KDoc توصیف نگاه کنید). */
@Composable
private fun SockoptFieldRow(
    spec: SockoptFieldSpec,
    sockopt: JSONObject,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val tag = "${tagPrefix}_sock_${spec.key}"
    when (spec.kind) {
        SockoptKind.INT -> VIntField(
            spec.labelRes, sockopt.intValue(spec.key), enabled, tag, hintRes = spec.hintRes
        ) { value ->
            onEdit { item ->
                mutateSockopt(item) { so ->
                    if (spec.zeroRemoves && value == 0) so.remove(spec.key) else so.putIntOrRemove(spec.key, value)
                }
            }
        }
        SockoptKind.TEXT -> VText(
            spec.labelRes,
            sockopt.str(spec.key).ifBlank { if (spec.legacyKey.isNotEmpty()) sockopt.str(spec.legacyKey) else "" },
            enabled, tag, hintRes = spec.hintRes
        ) { value ->
            onEdit { item ->
                mutateSockopt(item) { so ->
                    so.putTextOrRemove(spec.key, value)
                    if (spec.legacyKey.isNotEmpty()) so.remove(spec.legacyKey)
                }
            }
        }
        SockoptKind.BOOL -> SettingsSwitchRow(
            title = stringResource(spec.labelRes),
            checked = sockopt.optBoolean(spec.key, false) ||
                (spec.legacyKey.isNotEmpty() && sockopt.optBoolean(spec.legacyKey, false)),
            enabled = enabled
        ) { checked ->
            onEdit { item ->
                mutateSockopt(item) { so ->
                    if (checked) so.put(spec.key, true) else so.remove(spec.key)
                    if (spec.legacyKey.isNotEmpty()) so.remove(spec.legacyKey)
                }
            }
        }
        SockoptKind.CHOICE -> {
            val stored = sockopt.str(spec.key)
            val current = if (stored in spec.options) stored else spec.defaultOption
            VChoice(spec.labelRes, current, spec.options, enabled, tag, picker, openPicker) { value ->
                onEdit { item -> mutateSockopt(item) { so -> so.put(spec.key, value) } }
            }
        }
        SockoptKind.FAST_OPEN -> TcpFastOpenField(sockopt, enabled, tag, picker, openPicker, onEdit)
    }
}

/**
 * tcpFastOpen عینِ پنل: انتخاب‌گرِ چهارحالته (پیش‌فرضِ سیستم = حذفِ کلید،
 * خاموشِ اجباری = false صریح، روشن = true، عددی = backlog) و در حالتِ
 * عددی یک فیلدِ عدد که خالی‌شدنش ۰ می‌نویسد (numOrUndef ?? 0 پنل).
 */
@Composable
private fun TcpFastOpenField(
    sockopt: JSONObject,
    enabled: Boolean,
    tag: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val modeOptions = listOf(
        stringResource(R.string.core_visual_sockopt_tfo_default),
        stringResource(R.string.core_visual_sockopt_tfo_off),
        stringResource(R.string.core_visual_sockopt_tfo_on),
        stringResource(R.string.core_visual_sockopt_tfo_number)
    )
    val raw = sockopt.opt("tcpFastOpen")
    val modeIndex = when {
        sockopt.isNull("tcpFastOpen") -> 0
        raw == false -> 1
        raw == true -> 2
        raw is Number -> 3
        else -> 0
    }
    VChoice(
        R.string.core_visual_sockopt_tcp_fast_open, modeOptions[modeIndex], modeOptions,
        enabled, tag, picker, openPicker
    ) { value ->
        val index = modeOptions.indexOf(value)
        onEdit { item ->
            mutateSockopt(item) { so ->
                when (index) {
                    0 -> so.remove("tcpFastOpen")
                    1 -> so.put("tcpFastOpen", false)
                    2 -> so.put("tcpFastOpen", true)
                    else -> so.put("tcpFastOpen", so.intValue("tcpFastOpen") ?: 0)
                }
            }
        }
    }
    if (modeIndex == 3) {
        VIntField(
            R.string.core_visual_sockopt_tfo_number, sockopt.intValue("tcpFastOpen"), enabled, "${tag}_num",
            hintRes = R.string.core_visual_ph_sockopt_tfo_number
        ) { value ->
            onEdit { item -> mutateSockopt(item) { so -> so.put("tcpFastOpen", value ?: 0) } }
        }
    }
}

/**
 * گروهِ happyEyeballs عینِ پنل: سوییچ با بذرِ پیش‌فرضِ پنل
 * (tryDelayMs=250 ،prioritizeIPv6=false ،interleave=1 ،maxConcurrentTry=4)
 * و زیرفیلدها که خالی‌شدنشان همان پیش‌فرض را برمی‌گرداند؛ prioritizeIPv6
 * داخلِ آبجکت صریح نوشته می‌شود، بقیهٔ کلیدهای ناشناخته با هرسِ پنل می‌افتند.
 */
@Composable
private fun HappyEyeballsFields(
    sockopt: JSONObject,
    enabled: Boolean,
    tagPrefix: String,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    fun writeHb(edit: (JSONObject) -> Unit) {
        onEdit { item ->
            mutateSockopt(item) { so ->
                val current = so.obj("happyEyeballs")?.let { prunedHappyEyeballs(it) } ?: JSONObject()
                edit(current)
                so.put("happyEyeballs", current)
            }
        }
    }
    val hb = sockopt.obj("happyEyeballs")?.let { prunedHappyEyeballs(it) }
    VSubHeader(R.string.core_visual_sockopt_happy_eyeballs)
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_sockopt_happy_eyeballs),
        checked = hb != null, enabled = enabled
    ) { checked ->
        onEdit { item ->
            mutateSockopt(item) { so ->
                if (checked) {
                    so.put(
                        "happyEyeballs", JSONObject()
                            .put("tryDelayMs", 250).put("prioritizeIPv6", false)
                            .put("interleave", 1).put("maxConcurrentTry", 4)
                    )
                } else {
                    so.remove("happyEyeballs")
                }
            }
        }
    }
    if (hb != null) {
        VIntField(
            R.string.core_visual_sockopt_hb_try_delay, hb.intValue("tryDelayMs") ?: 250, enabled, "${tagPrefix}_sock_hbdelay",
            hintRes = R.string.core_visual_ph_sockopt_hb_try_delay
        ) { value -> writeHb { it.put("tryDelayMs", value ?: 250) } }
        VIntField(
            R.string.core_visual_sockopt_hb_interleave, hb.intValue("interleave") ?: 1, enabled, "${tagPrefix}_sock_hbinterleave",
            hintRes = R.string.core_visual_ph_sockopt_hb_interleave
        ) { value -> writeHb { it.put("interleave", value ?: 1) } }
        VIntField(
            R.string.core_visual_sockopt_hb_max_concurrent, hb.intValue("maxConcurrentTry") ?: 4, enabled, "${tagPrefix}_sock_hbmax",
            hintRes = R.string.core_visual_ph_sockopt_hb_max_concurrent
        ) { value -> writeHb { it.put("maxConcurrentTry", value ?: 4) } }
        SettingsSwitchRow(
            title = stringResource(R.string.core_visual_sockopt_hb_prioritize_ipv6),
            checked = hb.optBoolean("prioritizeIPv6", false), enabled = enabled
        ) { checked -> writeHb { it.put("prioritizeIPv6", checked) } }
    }
}

/** یک ردیفِ customSockopt در مدلِ فرمیِ پنل (مقادیرِ level/opt/value رشته‌اند). */
private data class CustomSockoptRow(
    val system: String,
    val type: String,
    val level: String,
    val opt: String,
    val value: String
)

private fun customSockoptRows(sockopt: JSONObject?): List<CustomSockoptRow> {
    val arr = sockopt?.arr("customSockopt") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { index ->
        val row = arr.objAt(index) ?: return@mapNotNull null
        fun textOf(key: String): String = if (row.isNull(key)) "" else row.opt(key)?.toString() ?: ""
        CustomSockoptRow(
            system = row.str("system").takeIf { it in SOCKOPT_CUSTOM_SYSTEMS } ?: "any",
            type = row.str("type").takeIf { it in SOCKOPT_CUSTOM_TYPES } ?: "int",
            level = textOf("level"),
            opt = textOf("opt"),
            value = textOf("value")
        )
    }
}

/**
 * پاک‌سازی و ثبتِ ردیف‌های customSockopt عینِ patchCustomSockopt پنل:
 * system=any حذف می‌شود، خانه‌های خالی نمی‌نشینند، ردیفِ کاملاً خالی
 * می‌افتد و فهرستِ خالی کلید را حذف می‌کند.
 */
private fun commitCustomSockopt(rows: List<CustomSockoptRow>, onEdit: ((JSONObject) -> Unit) -> Unit) {
    onEdit { item ->
        mutateSockopt(item) { so ->
            val rebuilt = JSONArray()
            rows.forEach { row ->
                val obj = JSONObject()
                if (row.system != "any" && row.system.isNotBlank()) obj.put("system", row.system.trim())
                if (row.type.isNotBlank()) obj.put("type", row.type.trim())
                row.level.trim().takeIf { it.isNotEmpty() }?.let { obj.put("level", it) }
                row.opt.trim().takeIf { it.isNotEmpty() }?.let { obj.put("opt", it) }
                row.value.trim().takeIf { it.isNotEmpty() }?.let { obj.put("value", it) }
                if (obj.length() > 0) rebuilt.put(obj)
            }
            if (rebuilt.length() == 0) so.remove("customSockopt") else so.put("customSockopt", rebuilt)
        }
    }
}

/**
 * ویرایشگرِ customSockopt عینِ پنل: ردیف‌های system|type ،level|opt و
 * value با دکمهٔ حذف، و «افزودن گزینه» که ردیفِ پیش‌فرضِ پنل
 * (any/int/6) را اضافه می‌کند. پنل برای این ورودی‌ها برچسب ندارد؛
 * برچسب‌های System/Type/Level/Opt/Value نامِ خودِ فیلدهای Xray‌اند.
 */
@Composable
private fun CustomSockoptEditor(
    sockopt: JSONObject,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val rows = customSockoptRows(sockopt)
    VSubHeader(R.string.core_visual_sockopt_custom)
    rows.forEachIndexed { index, row ->
        VPair {
            VChoice(
                R.string.core_visual_sockopt_custom_system, row.system, SOCKOPT_CUSTOM_SYSTEMS,
                enabled, "${tagPrefix}_sock_cs${index}_system", picker, openPicker, modifier = Modifier.weight(1f)
            ) { value ->
                commitCustomSockopt(rows.mapIndexed { i, r -> if (i == index) r.copy(system = value) else r }, onEdit)
            }
            VChoice(
                R.string.core_visual_sockopt_custom_type, row.type, SOCKOPT_CUSTOM_TYPES,
                enabled, "${tagPrefix}_sock_cs${index}_type", picker, openPicker, modifier = Modifier.weight(1f)
            ) { value ->
                commitCustomSockopt(rows.mapIndexed { i, r -> if (i == index) r.copy(type = value) else r }, onEdit)
            }
        }
        VPair {
            VText(
                R.string.core_visual_sockopt_custom_level, row.level, enabled, "${tagPrefix}_sock_cs${index}_level",
                modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_sockopt_custom_level
            ) { value ->
                commitCustomSockopt(rows.mapIndexed { i, r -> if (i == index) r.copy(level = value) else r }, onEdit)
            }
            VText(
                R.string.core_visual_sockopt_custom_opt, row.opt, enabled, "${tagPrefix}_sock_cs${index}_opt",
                modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_sockopt_custom_opt
            ) { value ->
                commitCustomSockopt(rows.mapIndexed { i, r -> if (i == index) r.copy(opt = value) else r }, onEdit)
            }
        }
        VText(
            R.string.core_visual_sockopt_custom_value, row.value, enabled, "${tagPrefix}_sock_cs${index}_value",
            hintRes = R.string.core_visual_ph_sockopt_custom_value
        ) { value ->
            commitCustomSockopt(rows.mapIndexed { i, r -> if (i == index) r.copy(value = value) else r }, onEdit)
        }
        PGTextButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = { commitCustomSockopt(rows.filterIndexed { i, _ -> i != index }, onEdit) },
            enabled = enabled, danger = true
        )
    }
    PGTextButton(
        stringResource(R.string.core_visual_sockopt_add_custom),
        onClick = { commitCustomSockopt(rows + CustomSockoptRow("any", "int", "6", "", ""), onEdit) },
        enabled = enabled
    )
}

/** یک قانونِ فال‌بک در مدلِ فرمیِ پنل (FallbackEditorRow بدونِ id). */
private data class FallbackRow(
    val name: String = "",
    val alpn: String = "",
    val path: String = "",
    val dest: String = "",
    val xver: Int = 0
)

/** خواندنِ settings.fallbacks به ردیف‌های فرمی عینِ fallbacksToEditorRows پنل؛ نبودن/خالی = یک ردیفِ خالی. */
private fun fallbackRowsOf(arr: JSONArray?): List<FallbackRow> {
    if (arr == null || arr.length() == 0) return listOf(FallbackRow())
    return (0 until arr.length()).mapNotNull { index ->
        val fb = arr.objAt(index) ?: return@mapNotNull null
        FallbackRow(
            name = fb.str("name"),
            alpn = fb.str("alpn"),
            path = fb.str("path"),
            dest = when (val raw = fb.opt("dest")) {
                is Number -> raw.toString()
                is String -> raw
                else -> ""
            },
            xver = fb.intValue("xver")?.takeIf { it == 1 || it == 2 } ?: 0
        )
    }
}

/**
 * برگرداندنِ ردیف‌ها به JSON عینِ editorRowsToFallbacks پنل: ردیفِ بدونِ
 * dest جا می‌افتد؛ dest تمام‌رقمی عدد می‌شود و بقیه رشته؛ name/alpn فقط
 * وقتی پر باشند می‌نشینند؛ path فقط با شروعِ «/»؛ xver فقط ۱ و ۲.
 */
private fun fallbackRowsToJson(rows: List<FallbackRow>): JSONArray {
    val out = JSONArray()
    rows.forEach { row ->
        val dest = row.dest.trim()
        if (dest.isEmpty()) return@forEach
        val obj = JSONObject()
        obj.put("dest", if (dest.all { it.isDigit() }) dest.toIntOrNull() ?: dest else dest)
        row.name.trim().takeIf { it.isNotEmpty() }?.let { obj.put("name", it) }
        row.alpn.trim().takeIf { it.isNotEmpty() }?.let { obj.put("alpn", it) }
        row.path.trim().takeIf { it.isNotEmpty() && it.startsWith("/") }?.let { obj.put("path", it) }
        if (row.xver == 1 || row.xver == 2) obj.put("xver", row.xver)
        out.put(obj)
    }
    return out
}

/**
 * ویرایشگرِ فال‌بک‌های اینباند (settings.fallbacks) عینِ
 * InboundFallbacksEditor پنل: آکاردئون با راهنما، برای هر قانون تیترِ
 * «قانون n» و حذف، جفتِ SNI|ALPN، بعد path و dest و انتخاب‌گرِ
 * xver (Off (0)/v1/v2) و دکمهٔ «افزودن قانون فال‌بک». ردیف‌ها محلی نگه
 * داشته می‌شوند و با هر ویرایش نسخهٔ تبدیل‌شده روی settings می‌نشیند؛
 * فهرستِ تبدیل‌شدهٔ خالی کلیدِ fallbacks را حذف می‌کند.
 */
@Composable
private fun FallbacksEditor(
    settings: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val theme = LocalThemeState.current
    val fallbacksArr = settings?.arr("fallbacks")
    var rows by remember(fallbacksArr?.toString() ?: "") { mutableStateOf(fallbackRowsOf(fallbacksArr)) }
    fun commit(next: List<FallbackRow>) {
        rows = next
        onEdit { item ->
            val s = item.ensureObj("settings")
            val converted = fallbackRowsToJson(next)
            if (converted.length() == 0) s.remove("fallbacks") else s.put("fallbacks", converted)
        }
    }
    HostEditorSection(
        title = stringResource(R.string.core_visual_fallback_title),
        tag = "${tagPrefix}_fallbacks", enabled = enabled,
        summary = fallbacksArr?.length()?.takeIf { it > 0 }?.toString()
    ) {
        Text(stringResource(R.string.core_visual_fallback_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
        rows.forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.core_visual_fallback_rule, index + 1),
                    Modifier.weight(1f), fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.mutedColor
                )
                PGTextButton(
                    stringResource(R.string.core_visual_fallback_remove),
                    onClick = {
                        val next = rows.filterIndexed { i, _ -> i != index }
                        commit(if (next.isEmpty()) listOf(FallbackRow()) else next)
                    },
                    enabled = enabled, danger = true
                )
            }
            VPair {
                VText(
                    R.string.core_visual_fallback_name, row.name, enabled, "${tagPrefix}_fb${index}_name",
                    modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_fallback_name
                ) { value ->
                    commit(rows.mapIndexed { i, r -> if (i == index) r.copy(name = value) else r })
                }
                VText(
                    R.string.core_visual_fallback_alpn, row.alpn, enabled, "${tagPrefix}_fb${index}_alpn",
                    modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_fallback_alpn
                ) { value ->
                    commit(rows.mapIndexed { i, r -> if (i == index) r.copy(alpn = value) else r })
                }
            }
            VText(
                R.string.core_visual_fallback_path, row.path, enabled, "${tagPrefix}_fb${index}_path",
                hintRes = R.string.core_visual_ph_fallback_path
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(path = value) else r })
            }
            if (row.path.isNotBlank() && !row.path.trim().startsWith("/")) {
                Text(stringResource(R.string.core_visual_fallback_path_invalid), fontSize = DsFont.Caption, color = theme.dangerTextColor)
            }
            VText(
                R.string.core_visual_fallback_dest, row.dest, enabled, "${tagPrefix}_fb${index}_dest",
                hintRes = R.string.core_visual_ph_fallback_dest
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(dest = value) else r })
            }
            val xverOptions = listOf(stringResource(R.string.core_visual_fallback_xver_off), "v1", "v2")
            VChoice(
                R.string.core_visual_fallback_xver, xverOptions[row.xver], xverOptions,
                enabled, "${tagPrefix}_fb${index}_xver", picker, openPicker
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(xver = xverOptions.indexOf(value).coerceAtLeast(0)) else r })
            }
        }
        PGSecondaryButton(
            stringResource(R.string.core_visual_fallback_add),
            onClick = { commit(rows + FallbackRow()) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled
        )
    }
}

/**
 * آکاردئونِ اسنیفینگ (کلیدِ سطح‌بالای sniffing) عینِ renderSniffingAccordion
 * پنل: روشن‌کردن سوییچ destOverride را با هر چهار گزینهٔ پنل می‌کارد و
 * metadataOnly/routeOnly فعلی را صریح می‌نویسد؛ خاموش‌کردن کلِ آبجکتِ
 * sniffing را حذف می‌کند (patchInbound پنل با undefined). تیک‌های
 * destOverride مربعِ خودِ اپ‌اند و ترتیبِ انتخاب حفظ می‌شود؛ خالی‌شدنِ
 * فهرست هم آرایهٔ خالی می‌نویسد، نه حذفِ کلید.
 */
@Composable
private fun SniffingFields(
    item: JSONObject,
    enabled: Boolean,
    tagPrefix: String,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val theme = LocalThemeState.current
    val sniffing = item.obj("sniffing")
    val sniffingEnabled = sniffing?.optBoolean("enabled", false) ?: false
    val selected = sniffing?.arr("destOverride").toStringList()
    fun toggleDestOverride(option: String, checked: Boolean) {
        val updated = if (checked) (selected + option).distinct() else selected.filter { it != option }
        onEdit { target ->
            target.ensureObj("sniffing").put("destOverride", JSONArray().apply { updated.forEach { put(it) } })
        }
    }
    HostEditorSection(
        title = stringResource(R.string.core_visual_sniffing_title),
        tag = "${tagPrefix}_sniffing", enabled = enabled,
        summary = if (sniffingEnabled && selected.isNotEmpty()) selected.joinToString(", ") else null
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.core_visual_sniffing_enabled),
            checked = sniffingEnabled, enabled = enabled
        ) { checked ->
            onEdit { target ->
                if (checked) {
                    val s = target.ensureObj("sniffing")
                    s.put("enabled", true)
                    s.put("destOverride", JSONArray().apply { SNIFFING_DEST_OVERRIDE_OPTIONS.forEach { put(it) } })
                    s.put("metadataOnly", s.optBoolean("metadataOnly", false))
                    s.put("routeOnly", s.optBoolean("routeOnly", false))
                } else {
                    target.remove("sniffing")
                }
            }
        }
        if (sniffingEnabled) {
            VSubHeader(R.string.core_visual_sniffing_dest_override)
            SNIFFING_DEST_OVERRIDE_OPTIONS.forEach { option ->
                val checkedOption = option in selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = checkedOption, enabled = enabled, role = Role.Checkbox) { toggleDestOverride(option, it) }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CheckboxIcon(selected = checkedOption, onToggle = { if (enabled) toggleDestOverride(option, !checkedOption) })
                    Text(option, fontSize = DsFont.Base, color = theme.inkColor)
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.core_visual_sniffing_metadata_only),
                checked = sniffing?.optBoolean("metadataOnly", false) ?: false,
                enabled = enabled
            ) { checked ->
                onEdit { it.ensureObj("sniffing").put("metadataOnly", checked) }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.core_visual_sniffing_route_only),
                checked = sniffing?.optBoolean("routeOnly", false) ?: false,
                enabled = enabled
            ) { checked ->
                onEdit { it.ensureObj("sniffing").put("routeOnly", checked) }
            }
        }
    }
}

/**
 * بلوکِ اختصاصیِ hysteria در جای پنل (درست بعد از انتخاب‌گرِ حملِ ثابت):
 * udpIdleTimeout در streamSettings.hysteriaSettings و ویرایشگرِ masquerade با
 * همان فیلدهای شرطیِ پنل — file: ‏dir؛ ‏proxy: ‏url + rewriteHost + insecure؛
 * ‏string: ‏content + headers (آبجکتِ JSON) + statusCode. عوض‌کردنِ نوع،
 * فیلدهای نوعِ قبلی را پاک می‌کند (ادغامِ patchHysteriaServerSettings پنل).
 * Salamander از مسیرِ FinalMask می‌ماند، عینِ تصمیمِ مرحلهٔ ۶.
 */
@Composable
private fun HysteriaInboundFields(
    stream: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val hysteria = stream?.obj("hysteriaSettings")
    VIntField(
        R.string.core_visual_hysteria_udp_idle_timeout, hysteria?.intValue("udpIdleTimeout"),
        enabled, "${tagPrefix}_hyudpidle"
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("hysteriaSettings").putIntOrRemove("udpIdleTimeout", value) }
    }
    val masquerade = hysteria?.obj("masquerade")
    val masqueradeType = masquerade?.str("type") ?: ""
    fun mutateMasquerade(edit: (JSONObject) -> Unit) {
        onEdit { item ->
            val h = item.ensureObj("streamSettings").ensureObj("hysteriaSettings")
            edit(h.ensureObj("masquerade"))
            if (h.obj("masquerade")?.length() == 0) h.remove("masquerade")
        }
    }
    VChoice(
        R.string.core_visual_hysteria_masquerade_type, masqueradeType, listOf("", "file", "proxy", "string"),
        enabled, "${tagPrefix}_hymasqtype", picker, openPicker
    ) { value ->
        onEdit { item ->
            val h = item.ensureObj("streamSettings").ensureObj("hysteriaSettings")
            if (value.isBlank()) {
                h.remove("masquerade")
            } else if (h.obj("masquerade")?.str("type") != value) {
                h.put("masquerade", JSONObject().put("type", value))
            }
        }
    }
    when (masqueradeType) {
        "file" -> {
            VText(
                R.string.core_visual_hysteria_masquerade_dir, masquerade?.str("dir") ?: "", enabled, "${tagPrefix}_hymasqdir"
            ) { value ->
                mutateMasquerade { m ->
                    m.put("type", "file")
                    m.putTextOrRemove("dir", value)
                }
            }
        }
        "proxy" -> {
            VText(
                R.string.core_visual_hysteria_masquerade_url, masquerade?.str("url") ?: "", enabled, "${tagPrefix}_hymasqurl"
            ) { value ->
                mutateMasquerade { m ->
                    m.put("type", "proxy")
                    m.putTextOrRemove("url", value)
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.core_visual_hysteria_masquerade_rewrite_host),
                checked = masquerade?.optBoolean("rewriteHost", false) ?: false,
                enabled = enabled
            ) { checked ->
                mutateMasquerade { m ->
                    m.put("type", "proxy")
                    m.put("rewriteHost", checked)
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.core_visual_hysteria_masquerade_insecure),
                checked = masquerade?.optBoolean("insecure", false) ?: false,
                enabled = enabled
            ) { checked ->
                mutateMasquerade { m ->
                    m.put("type", "proxy")
                    m.put("insecure", checked)
                }
            }
        }
        "string" -> {
            VText(
                R.string.core_visual_hysteria_masquerade_content, masquerade?.str("content") ?: "",
                enabled, "${tagPrefix}_hymasqcontent", singleLine = false
            ) { value ->
                mutateMasquerade { m ->
                    m.put("type", "string")
                    m.putTextOrRemove("content", value)
                }
            }
            JsonObjectField(
                R.string.core_visual_hysteria_masquerade_headers, masquerade?.obj("headers"),
                enabled, "${tagPrefix}_hymasqheaders"
            ) { parsed ->
                mutateMasquerade { m ->
                    m.put("type", "string")
                    if (parsed == null) m.remove("headers") else m.put("headers", parsed)
                }
            }
            VIntField(
                R.string.core_visual_hysteria_masquerade_status_code, masquerade?.intValue("statusCode"),
                enabled, "${tagPrefix}_hymasqstatus"
            ) { value ->
                mutateMasquerade { m ->
                    m.put("type", "string")
                    m.putIntOrRemove("statusCode", value)
                }
            }
        }
    }
}

/**
 * بلوکِ اختصاصیِ MASQUE اینباند (سمتِ سرورِ MasqueSettingsFields پنل) در جای
 * پنل، درست بعد از انتخاب‌گرِ حملِ ثابت: عنوان، مخزنِ آدرس (settings.address)،
 * جفتِ MTU (settings.mtu) و DNS کاربران (settings.remoteDNS)، نسخهٔ HTTP که
 * روی ALPN ‏TLS نوشته می‌شود (فقط با امنیتِ tls فعال است)، جفتِ Path|Host و
 * هدرهای JSON در streamSettings.masqueSettings و دکمهٔ حذفِ تنظیماتِ
 * مخصوصِ کلاینت وقتی user/pass/warp/xmux ذخیره شده باشد.
 */
@Composable
private fun MasqueInboundFields(
    stream: JSONObject?,
    settings: JSONObject?,
    security: String,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val transport = stream?.obj("masqueSettings")
    VSubHeader(R.string.core_visual_masque_title)
    VSubHeader(R.string.core_visual_masque_address_pool)
    Text(
        stringResource(R.string.core_visual_masque_address_pool_hint),
        fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
    )
    StringListEditor(settings?.arr("address").toStringList(), enabled, "${tagPrefix}_mqaddr") { values ->
        onEdit { target ->
            // عینِ پنل: address همیشه فهرست نوشته می‌شود، حتی خالی.
            target.ensureObj("settings").put("address", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VPair {
        VIntField(
            R.string.core_visual_masque_mtu, settings?.intValue("mtu"), enabled, "${tagPrefix}_mqmtu",
            hintRes = R.string.core_visual_masque_mtu_hint, modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("settings").putIntOrRemove("mtu", value) }
        }
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth()) {
                VSubHeader(R.string.core_visual_masque_client_dns)
                StringListEditor(settings?.arr("remoteDNS").toStringList(), enabled, "${tagPrefix}_mqdns") { values ->
                    onEdit { target ->
                        val s = target.ensureObj("settings")
                        if (values.isEmpty()) s.remove("remoteDNS") else s.put("remoteDNS", JSONArray().apply { values.forEach { put(it) } })
                    }
                }
            }
        }
    }
    val httpLabels = listOf(
        stringResource(R.string.core_visual_masque_http_both),
        stringResource(R.string.core_visual_masque_http_h3),
        stringResource(R.string.core_visual_masque_http_h2)
    )
    val httpModes = listOf("both", "h3", "h2")
    val currentMode = masqueHttpModeOf(stream?.obj("tlsSettings")?.arr("alpn"))
    VChoice(
        R.string.core_visual_masque_http_version, httpLabels[httpModes.indexOf(currentMode).coerceAtLeast(0)],
        httpLabels, enabled && security == "tls", "${tagPrefix}_mqhttp", picker, openPicker
    ) { label ->
        val mode = httpModes[httpLabels.indexOf(label).coerceAtLeast(0)]
        onEdit { item ->
            val tls = item.ensureObj("streamSettings").ensureObj("tlsSettings")
            tls.put("alpn", JSONArray().apply { masqueAlpnForMode(mode).forEach { put(it) } })
        }
    }
    VPair {
        VText(
            R.string.core_visual_path, transport?.str("path") ?: "", enabled, "${tagPrefix}_mqpath",
            modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_masque_path
        ) { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("masqueSettings").putTextOrRemove("path", value) }
        }
        VText(
            R.string.core_visual_masque_host, transport?.str("host") ?: "", enabled, "${tagPrefix}_mqhost",
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("masqueSettings").putTextOrRemove("host", value) }
        }
    }
    JsonObjectField(
        R.string.core_visual_masque_headers, transport?.obj("headers"), enabled, "${tagPrefix}_mqheaders",
        hintRes = R.string.core_visual_masque_headers_hint,
        invalidRes = R.string.core_visual_masque_headers_invalid
    ) { parsed ->
        onEdit { item ->
            val t = item.ensureObj("streamSettings").ensureObj("masqueSettings")
            if (parsed == null) t.remove("headers") else t.put("headers", parsed)
        }
    }
    if (masqueHasClientOnlySettings(transport)) {
        PGSecondaryButton(
            stringResource(R.string.core_visual_masque_remove_client_only),
            onClick = {
                onEdit { item ->
                    val t = item.ensureObj("streamSettings").ensureObj("masqueSettings")
                    MASQUE_CLIENT_ONLY_KEYS.forEach { key -> t.remove(key) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled
        )
    }
}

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
    itemSettings: JSONObject? = null,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onOpenScan: () -> Unit = {},
    grouped: Boolean = false
) {
    // حملِ hysteria/masque ثابت است (نامِ پروتکل = مقدارِ network) و پنل
    // برایشان انتخاب‌گر نشان نمی‌دهد؛ مقدارِ ذخیره‌شدهٔ دیگری هم اگر باشد،
    // فرمِ همین حملِ ثابت را نشان می‌دهیم. سمتِ اوتباند فقط masque ثابت است
    // (hysteria اوتباند انتخاب‌گرِ حمل دارد، عینِ outbound-stream-dynamic پنل).
    val fixedTransport = if (outbound) protocol == "masque" else protocol in FIXED_TRANSPORT_PROTOCOLS
    val network = if (fixedTransport) protocol else stream?.str("network")?.ifBlank { "tcp" } ?: "tcp"
    val security = stream?.str("security")?.ifBlank { "none" } ?: "none"
    if (grouped) {
        // حمل و امنیت در شیتِ اینباند پیش‌فرض بسته‌اند و خلاصه‌شان مقدارِ
        // فعلی است تا شیت کوتاه باز شود (بازبینیِ ۲۰۲۶-۱۲-۰۶)؛ فقط Base و
        // کارتِ پروتکل باز می‌مانند. مسیرِ اوتباند/غیرگروهی دست‌نخورده است.
        VSectionCard(
            title = stringResource(R.string.core_visual_sec_transport),
            summary = network, collapsible = true, initiallyExpanded = false, enabled = enabled
        ) {
            StreamTransportContent(stream, network, fixedTransport, security, outbound, protocol, itemSettings, enabled, tagPrefix, picker, openPicker, onEdit)
        }
        VSectionCard(
            title = stringResource(R.string.core_visual_sec_security),
            summary = security, collapsible = true, initiallyExpanded = false, enabled = enabled
        ) {
            StreamSecurityContent(stream, security, realityMode, outbound, protocol, flow, enabled, tagPrefix, picker, openPicker, onEdit, onOpenScan, grouped = true)
        }
    } else {
        if (outbound) {
            VSectionHeader(R.string.core_visual_sec_stream_security)
        } else {
            VSectionHeader(R.string.core_visual_sec_transport)
        }
        StreamTransportContent(stream, network, fixedTransport, security, outbound, protocol, itemSettings, enabled, tagPrefix, picker, openPicker, onEdit)
        if (!outbound) {
            VSectionHeader(R.string.core_visual_sec_security)
        }
        StreamSecurityContent(stream, security, realityMode, outbound, protocol, flow, enabled, tagPrefix, picker, openPicker, onEdit, onOpenScan, grouped = false)
    }
    // دمِ پنل: Sockopt درست قبل از FinalMask می‌آید — برای اوتباند هم با
    // نوعِ اوتباندِ ساک‌اپت (بدونِ acceptProxyProtocol، با dialerProxy).
    SockoptFields(stream, enabled, tagPrefix, picker, openPicker, onEdit, outbound = outbound)
    if (grouped) {
        VSectionCard(title = stringResource(R.string.host_editor_final_mask)) {
            FinalMaskField(stream, enabled, tagPrefix, onEdit, framed = true)
        }
    } else {
        FinalMaskField(stream, enabled, tagPrefix, onEdit)
    }
}

/** محتوای بخشِ حملِ StreamFields (از بدنهٔ قبلی بدونِ هیچ تغییرِ رفتاری جدا شده). */
@Composable
private fun StreamTransportContent(
    stream: JSONObject?,
    network: String,
    fixedTransport: Boolean,
    security: String,
    outbound: Boolean,
    protocol: String,
    itemSettings: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    if (!fixedTransport) {
        VChoice(
            if (outbound) R.string.core_visual_transport_protocol else R.string.core_visual_transport_type,
            network, if (outbound) NETWORKS else inboundTransportOptions(protocol, security),
            enabled, "${tagPrefix}_network", picker, openPicker
        ) { value ->
            onEdit { item ->
                val s = item.ensureObj("streamSettings")
                s.put("network", value)
            }
        }
    }
    if (!outbound && protocol == "hysteria") {
        HysteriaInboundFields(stream, enabled, tagPrefix, picker, openPicker, onEdit)
    }
    if (!outbound && protocol == "masque") {
        MasqueInboundFields(stream, itemSettings, security, enabled, tagPrefix, picker, openPicker, onEdit)
    }
    if (!outbound && network in NETWORKS_WITH_DETAILS) {
        VSubHeader(R.string.core_visual_sec_transport_details)
    }
    when (network) {
        "tcp" -> {
            // فرمِ مبهم‌سازیِ HTTP برای هر دو سمت است (مرحلهٔ ۷ برای اوتباند)؛
            // acceptProxyProtocol فقط اینباند است و اوتباند ندارد (عینِ پنل §۲.۲).
            val tcp = stream?.obj("tcpSettings")
            TcpObfuscationFields(
                tcp = tcp, enabled = enabled, tagPrefix = tagPrefix,
                picker = picker, openPicker = openPicker,
                onEditTcp = { edit -> onEdit { item -> edit(item.ensureObj("streamSettings").ensureObj("tcpSettings")) } }
            )
            if (!outbound) {
                SettingsSwitchRow(
                    title = stringResource(R.string.core_visual_accept_proxy),
                    checked = tcp?.optBoolean("acceptProxyProtocol", false) ?: false,
                    enabled = enabled
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tcpSettings").put("acceptProxyProtocol", checked) }
                }
            }
        }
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
                // ادامهٔ ترتیبِ پنل: نقشهٔ هدرها (بدونِ Host که فیلدِ جدا دارد و
                // موقعِ بازسازی حفظ می‌شود)، پذیرشِ PROXY و دورهٔ ضربان.
                HeadersMapEditor(ws?.obj("headers"), enabled, "${tagPrefix}_wsheaders", excludeKey = "Host") { rebuilt ->
                    onEdit { item ->
                        val w = item.ensureObj("streamSettings").ensureObj("wsSettings")
                        val merged = JSONObject()
                        val old = w.obj("headers")
                        if (old != null && !old.isNull("Host")) merged.put("Host", old.get("Host"))
                        rebuilt.keys().forEach { key -> merged.put(key, rebuilt.get(key)) }
                        if (merged.length() == 0) w.remove("headers") else w.put("headers", merged)
                    }
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.core_visual_accept_proxy),
                    checked = ws?.optBoolean("acceptProxyProtocol", false) ?: false,
                    enabled = enabled
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").put("acceptProxyProtocol", checked) }
                }
                VIntField(
                    R.string.core_visual_heartbeat, ws?.intValue("heartbeatPeriod"), enabled, "${tagPrefix}_wsheartbeat"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("wsSettings").putIntOrRemove("heartbeatPeriod", value) }
                }
                Text(
                    stringResource(R.string.core_visual_heartbeat_hint),
                    fontSize = DsFont.Caption, color = LocalThemeState.current.mutedColor
                )
            }
        }
        "grpc" -> {
            val grpc = stream?.obj("grpcSettings")
            if (outbound) {
                VText(
                    R.string.core_visual_service_name, grpc?.str("serviceName") ?: "", enabled, "${tagPrefix}_grpcsvc",
                    hintRes = R.string.core_visual_ph_grpc_service
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").put("serviceName", value) }
                }
            } else {
                // مجموعهٔ کاملِ اینباند عینِ ترتیبِ کیت: authority، serviceName،
                // multiMode، idle_timeout، health_check_timeout،
                // permit_without_stream، initial_windows_size، user_agent.
                VText(
                    R.string.core_visual_grpc_authority, grpc?.str("authority") ?: "", enabled, "${tagPrefix}_grpcauth",
                    hintRes = R.string.core_visual_ph_grpc_authority
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").putTextOrRemove("authority", value) }
                }
                VText(
                    R.string.core_visual_service_name, grpc?.str("serviceName") ?: "", enabled, "${tagPrefix}_grpcsvc"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").put("serviceName", value) }
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.core_visual_grpc_multi_mode),
                    checked = grpc?.optBoolean("multiMode", false) ?: false,
                    enabled = enabled
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").put("multiMode", checked) }
                }
                VIntField(
                    R.string.core_visual_grpc_idle_timeout, grpc?.intValue("idle_timeout"), enabled, "${tagPrefix}_grpcidle"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").putIntOrRemove("idle_timeout", value) }
                }
                VIntField(
                    R.string.core_visual_grpc_health_check_timeout, grpc?.intValue("health_check_timeout"), enabled, "${tagPrefix}_grpchealth"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").putIntOrRemove("health_check_timeout", value) }
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.core_visual_grpc_permit_without_stream),
                    checked = grpc?.optBoolean("permit_without_stream", false) ?: false,
                    enabled = enabled
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").put("permit_without_stream", checked) }
                }
                VIntField(
                    R.string.core_visual_grpc_initial_windows_size, grpc?.intValue("initial_windows_size"), enabled, "${tagPrefix}_grpcwindow"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").putIntOrRemove("initial_windows_size", value) }
                }
                VText(
                    R.string.core_visual_grpc_user_agent, grpc?.str("user_agent") ?: "", enabled, "${tagPrefix}_grpcua"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("grpcSettings").putTextOrRemove("user_agent", value) }
                }
            }
        }
        "kcp" -> {
            // پنل برای اوتباندِ kcp چیزی رندر نمی‌کند؛ فقط اینباند، عینِ ترتیبِ کیت.
            if (!outbound) {
                val kcp = stream?.obj("kcpSettings")
                VPair {
                    VIntField(
                        R.string.core_visual_kcp_mtu, kcp?.intValue("mtu"), enabled, "${tagPrefix}_kcpmtu",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putIntOrRemove("mtu", value) }
                    }
                    VIntField(
                        R.string.core_visual_kcp_tti, kcp?.intValue("tti"), enabled, "${tagPrefix}_kcptti",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putIntOrRemove("tti", value) }
                    }
                }
                VPair {
                    VIntField(
                        R.string.core_visual_kcp_uplink, kcp?.intValue("uplinkCapacity"), enabled, "${tagPrefix}_kcpup",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putIntOrRemove("uplinkCapacity", value) }
                    }
                    VIntField(
                        R.string.core_visual_kcp_downlink, kcp?.intValue("downlinkCapacity"), enabled, "${tagPrefix}_kcpdown",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putIntOrRemove("downlinkCapacity", value) }
                    }
                }
                VPair {
                    VIntField(
                        R.string.core_visual_kcp_cwnd, kcp?.intValue("cwndMultiplier"), enabled, "${tagPrefix}_kcpcwnd",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putIntOrRemove("cwndMultiplier", value) }
                    }
                    VIntField(
                        R.string.core_visual_kcp_max_sending_window, kcp?.intValue("maxSendingWindow"), enabled, "${tagPrefix}_kcpwindow",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putIntOrRemove("maxSendingWindow", value) }
                    }
                }
                JsonObjectField(
                    R.string.core_visual_kcp_header, kcp?.obj("header"), enabled, "${tagPrefix}_kcpheader"
                ) { parsed ->
                    onEdit { item ->
                        val k = item.ensureObj("streamSettings").ensureObj("kcpSettings")
                        if (parsed == null) k.remove("header") else k.put("header", parsed)
                    }
                }
                VText(
                    R.string.core_visual_kcp_seed, kcp?.str("seed") ?: "", enabled, "${tagPrefix}_kcpseed",
                    hintRes = R.string.core_visual_ph_kcp_seed
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("kcpSettings").putTextOrRemove("seed", value) }
                }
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
            if (!outbound && network == "httpupgrade") {
                // ادامهٔ ترتیبِ پنل: نقشهٔ هدرها و پذیرشِ PROXY.
                HeadersMapEditor(transport?.obj("headers"), enabled, "${tagPrefix}_huheaders", excludeKey = null) { rebuilt ->
                    onEdit { item ->
                        val s = item.ensureObj("streamSettings").ensureObj(settingsKey)
                        if (rebuilt.length() == 0) s.remove("headers") else s.put("headers", rebuilt)
                    }
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.core_visual_accept_proxy),
                    checked = transport?.optBoolean("acceptProxyProtocol", false) ?: false,
                    enabled = enabled
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj(settingsKey).put("acceptProxyProtocol", checked) }
                }
            }
            if (!outbound && network != "httpupgrade") {
                XhttpInboundFields(transport, settingsKey, enabled, tagPrefix, picker, openPicker, onEdit)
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
}

/** محتوای بخشِ امنیتِ StreamFields (از بدنهٔ قبلی بدونِ هیچ تغییرِ رفتاری جدا شده). */
@Composable
private fun StreamSecurityContent(
    stream: JSONObject?,
    security: String,
    realityMode: RealityMode,
    outbound: Boolean,
    protocol: String,
    flow: String,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onOpenScan: () -> Unit,
    grouped: Boolean
) {
    VChoice(
        R.string.core_visual_security_type, security,
        if (outbound) {
            // اوتباندِ masque فقط tls دارد (getOutboundStreamSecuritySelectValues پنل).
            if (protocol == "masque") listOf("tls") else SECURITIES
        } else {
            inboundSecurityOptions(protocol)
        },
        enabled, "${tagPrefix}_security", picker, openPicker
    ) { value ->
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
            if (grouped) {
                VSectionCard(
                    title = stringResource(R.string.core_visual_sec_reality),
                    summary = reality?.str("dest")?.takeIf { it.isNotBlank() },
                    collapsible = true, initiallyExpanded = false, enabled = enabled
                ) {
                    RealityServerFields(reality, enabled, tagPrefix, picker, openPicker, onEdit, onOpenScan)
                }
            } else {
                RealityServerFields(reality, enabled, tagPrefix, picker, openPicker, onEdit, onOpenScan)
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
            // اثرانگشتِ کلاینتِ REALITY هم همان انتخاب‌گرِ uTLS پنل است (برچسبِ TLS Fingerprint).
            VChoice(
                R.string.core_visual_tls_fingerprint, reality?.str("fingerprint") ?: "", UTLS_FINGERPRINT_OPTIONS,
                enabled, "${tagPrefix}_rfp", picker, openPicker
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("fingerprint", value) }
            }
            VText(
                R.string.core_visual_out_spider_x, reality?.str("spiderX") ?: "", enabled, "${tagPrefix}_spiderx",
                hintRes = R.string.core_visual_ph_reality_spider_x
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("spiderX", value) }
            }
            // password و mldsa65Verify در پنل فقط وقتی کلیدشان در JSON هست
            // می‌آیند (باقی‌ماندهٔ parity)؛ پس این‌جا هم به بودنشان گره خورده‌اند.
            if (reality != null && !reality.isNull("password")) {
                VText(
                    R.string.core_visual_password, reality.str("password"), enabled, "${tagPrefix}_rpassword"
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("password", value) }
                }
            }
            if (reality != null && !reality.isNull("mldsa65Verify")) {
                VText(
                    R.string.core_visual_reality_mldsa65_verify, reality.str("mldsa65Verify"), enabled, "${tagPrefix}_rmldsa65verify",
                    hintRes = R.string.core_visual_ph_reality_mldsa_verify
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("mldsa65Verify", value) }
                }
            }
        }
    }
    if (security == "tls") {
        val tls = stream?.obj("tlsSettings")
        if (!outbound) {
            // مجموعهٔ کاملِ TLS اینباند عینِ ترتیبِ کیتِ پنل: گواهی‌ها، نامِ
            // سرور، ALPN، اثرانگشت، نسخه‌های TLS، مجموعهٔ رمز و بقیه، بعد
            // شبکهٔ سوییچ‌ها و آکاردئونِ ECH. اوتباند در مرحلهٔ ۷ کامل می‌شود
            // و این‌جا رفتارش دست‌نخورده می‌ماند.
            if (grouped) {
                val certCount = tls?.arr("certificates")?.length() ?: 0
                VSectionCard(
                    title = stringResource(R.string.core_visual_tls_certificates),
                    summary = if (certCount > 0) certCount.toString() else null,
                    collapsible = true, initiallyExpanded = false, enabled = enabled
                ) {
                    CertificatesEditor(tls?.arr("certificates"), enabled, tagPrefix, picker, openPicker, showHeader = false) { rebuilt ->
                        onEdit { item ->
                            val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                            if (rebuilt.length() == 0) t.remove("certificates") else t.put("certificates", rebuilt)
                        }
                    }
                }
            } else {
                CertificatesEditor(tls?.arr("certificates"), enabled, tagPrefix, picker, openPicker) { rebuilt ->
                    onEdit { item ->
                        val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                        if (rebuilt.length() == 0) t.remove("certificates") else t.put("certificates", rebuilt)
                    }
                }
            }
        }
        VText(
            R.string.core_visual_server_name, tls?.str("serverName") ?: "", enabled, "${tagPrefix}_sni",
            hintRes = if (outbound) R.string.core_visual_ph_out_sni else R.string.core_visual_ph_tls_sni
        ) { value ->
            onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("serverName", value) }
        }
        if (!outbound && protocol != "masque") {
            // مسک ALPN را از انتخاب‌گرِ نسخهٔ HTTP خودش می‌گیرد؛ پنل فیلدِ
            // ALPN را برای masque رندر نمی‌کند.
            VSubHeader(R.string.core_visual_tls_alpn)
            StringListEditor(tls?.arr("alpn").toStringList(), enabled, "${tagPrefix}_alpn") { values ->
                onEdit { item ->
                    val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                    if (values.isEmpty()) t.remove("alpn") else t.put("alpn", JSONArray().apply { values.forEach { put(it) } })
                }
            }
        }
        if (outbound) {
            // TLS اوتباند عینِ پنل: اثرانگشت انتخاب‌گرِ uTLS است (خالی = Auto)،
            // بعد ALPN (جز برای masque که نسخهٔ HTTP خودش ALPN را دارد)،
            // سوییچِ allowInsecure (خاموش = حذفِ کلید، عینِ patchTls پنل) و
            // آکاردئونِ ECH فقط وقتی echSockopt در JSON هست.
            VChoice(
                R.string.core_visual_tls_fingerprint, tls?.str("fingerprint") ?: "", UTLS_FINGERPRINT_OPTIONS,
                enabled, "${tagPrefix}_fp", picker, openPicker
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("fingerprint", value) }
            }
            if (protocol != "masque") {
                VSubHeader(R.string.core_visual_tls_alpn)
                StringListEditor(tls?.arr("alpn").toStringList(), enabled, "${tagPrefix}_alpn") { values ->
                    onEdit { item ->
                        val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                        if (values.isEmpty()) t.remove("alpn") else t.put("alpn", JSONArray().apply { values.forEach { put(it) } })
                    }
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.core_visual_tls_allow_insecure),
                checked = tls?.optBoolean("allowInsecure", false) ?: false,
                enabled = enabled
            ) { checked ->
                onEdit { item ->
                    val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                    if (checked) t.put("allowInsecure", true) else t.remove("allowInsecure")
                }
            }
            val ech = tls?.obj("echSockopt")
            if (ech != null) {
                HostEditorSection(
                    title = stringResource(R.string.core_visual_ech_title), tag = "${tagPrefix}_ech", enabled = enabled,
                    summary = stringResource(R.string.core_visual_configured)
                ) {
                    VText(
                        R.string.core_visual_ech_config, ech.str("configList"), enabled, "${tagPrefix}_echconfig",
                        singleLine = false, hintRes = R.string.core_visual_ph_ech_config_list
                    ) { value ->
                        onEdit { item ->
                            val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                            val sockopt = t.ensureObj("echSockopt")
                            sockopt.putTextOrRemove("configList", value)
                            if (sockopt.length() == 0) t.remove("echSockopt")
                        }
                    }
                    VChoice(
                        R.string.core_visual_ech_force_query, ech.str("forceQuery"), ECH_FORCE_QUERY_OPTIONS,
                        enabled, "${tagPrefix}_echforce", picker, openPicker
                    ) { value ->
                        onEdit { item ->
                            val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                            val sockopt = t.ensureObj("echSockopt")
                            sockopt.putTextOrRemove("forceQuery", value)
                            if (sockopt.length() == 0) t.remove("echSockopt")
                        }
                    }
                }
            }
        } else {
            VText(
                R.string.core_visual_fingerprint, tls?.str("fingerprint") ?: "", enabled, "${tagPrefix}_fp",
                hintRes = R.string.core_visual_ph_fingerprint
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("fingerprint", value) }
            }
        }
        if (!outbound) {
            // پنل برای hysteria با TLS، minVersion/maxVersion را رندر نمی‌کند.
            if (protocol != "hysteria") {
                VPair {
                VChoice(
                    R.string.core_visual_tls_min_version, tls?.str("minVersion") ?: "", TLS_VERSION_OPTIONS,
                    enabled, "${tagPrefix}_tlsmin", picker, openPicker, modifier = Modifier.weight(1f)
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("minVersion", value) }
                }
                VChoice(
                    R.string.core_visual_tls_max_version, tls?.str("maxVersion") ?: "", TLS_VERSION_OPTIONS,
                    enabled, "${tagPrefix}_tlsmax", picker, openPicker, modifier = Modifier.weight(1f)
                ) { value ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("maxVersion", value) }
                }
                }
            }
            VText(R.string.core_visual_tls_cipher_suites, tls?.str("cipherSuites") ?: "", enabled, "${tagPrefix}_cipher") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("cipherSuites", value) }
            }
            VSubHeader(R.string.core_visual_tls_curve_preferences)
            StringListEditor(tls?.arr("curvePreferences").toStringList(), enabled, "${tagPrefix}_curves") { values ->
                onEdit { item ->
                    val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                    if (values.isEmpty()) t.remove("curvePreferences") else t.put("curvePreferences", JSONArray().apply { values.forEach { put(it) } })
                }
            }
            VText(R.string.core_visual_tls_master_key_log, tls?.str("masterKeyLog") ?: "", enabled, "${tagPrefix}_masterkeylog") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("masterKeyLog", value) }
            }
            VText(R.string.core_visual_tls_pinned_peer_cert, tls?.str("pinnedPeerCertSha256") ?: "", enabled, "${tagPrefix}_pinned") { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("pinnedPeerCertSha256", value) }
            }
            VText(
                R.string.core_visual_tls_verify_peer_cert,
                when (val raw = tls?.opt("verifyPeerCertByName")) {
                    is JSONArray -> (0 until raw.length()).joinToString(", ") { raw.optString(it) }
                    is String -> raw
                    else -> ""
                },
                enabled, "${tagPrefix}_verifypeer"
            ) { value ->
                onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").putTextOrRemove("verifyPeerCertByName", value) }
            }
            // شبکهٔ سوییچ‌های TLS پنل: دو ردیفِ دوتایی از سلول‌های هم‌تراز،
            // با نوشتنِ صریحِ boolean.
            VPair {
                VSwitchCell(
                    title = stringResource(R.string.core_visual_tls_allow_insecure),
                    checked = tls?.optBoolean("allowInsecure", false) ?: false,
                    enabled = enabled, modifier = Modifier.weight(1f)
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("allowInsecure", checked) }
                }
                VSwitchCell(
                    title = stringResource(R.string.core_visual_tls_session_resumption),
                    checked = tls?.optBoolean("enableSessionResumption", false) ?: false,
                    enabled = enabled, modifier = Modifier.weight(1f)
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("enableSessionResumption", checked) }
                }
            }
            VPair {
                VSwitchCell(
                    title = stringResource(R.string.core_visual_tls_disable_system_root),
                    checked = tls?.optBoolean("disableSystemRoot", false) ?: false,
                    enabled = enabled, modifier = Modifier.weight(1f)
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("disableSystemRoot", checked) }
                }
                VSwitchCell(
                    title = stringResource(R.string.core_visual_tls_reject_unknown_sni),
                    checked = tls?.optBoolean("rejectUnknownSni", false) ?: false,
                    enabled = enabled, modifier = Modifier.weight(1f)
                ) { checked ->
                    onEdit { item -> item.ensureObj("streamSettings").ensureObj("tlsSettings").put("rejectUnknownSni", checked) }
                }
            }
            // آکاردئونِ ECH پنل: هر سه مقدار داخلِ echSockopt می‌نشینند
            // (serverKeys/configList/forceQuery) و خالی‌شدنِ هر سه، کلِ
            // آبجکت را حذف می‌کند — عینِ applyTlsEchPatch پنل.
            val ech = tls?.obj("echSockopt")
            HostEditorSection(
                title = stringResource(R.string.core_visual_ech_title), tag = "${tagPrefix}_ech", enabled = enabled,
                summary = if (ech != null) stringResource(R.string.core_visual_configured) else null
            ) {
                VText(
                    R.string.core_visual_ech_key, ech?.str("serverKeys") ?: "", enabled, "${tagPrefix}_echkeys",
                    singleLine = false, hintRes = R.string.core_visual_ph_ech_server_keys
                ) { value ->
                    onEdit { item ->
                        val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                        val sockopt = t.ensureObj("echSockopt")
                        sockopt.putTextOrRemove("serverKeys", value)
                        if (sockopt.length() == 0) t.remove("echSockopt")
                    }
                }
                VText(
                    R.string.core_visual_ech_config, ech?.str("configList") ?: "", enabled, "${tagPrefix}_echconfig",
                    singleLine = false, hintRes = R.string.core_visual_ph_ech_config_list
                ) { value ->
                    onEdit { item ->
                        val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                        val sockopt = t.ensureObj("echSockopt")
                        sockopt.putTextOrRemove("configList", value)
                        if (sockopt.length() == 0) t.remove("echSockopt")
                    }
                }
                VChoice(
                    R.string.core_visual_ech_force_query, ech?.str("forceQuery") ?: "", ECH_FORCE_QUERY_OPTIONS,
                    enabled, "${tagPrefix}_echforce", picker, openPicker
                ) { value ->
                    onEdit { item ->
                        val t = item.ensureObj("streamSettings").ensureObj("tlsSettings")
                        val sockopt = t.ensureObj("echSockopt")
                        sockopt.putTextOrRemove("forceQuery", value)
                        if (sockopt.length() == 0) t.remove("echSockopt")
                    }
                }
            }
        }
    }
}

/** بلوکِ REALITY سمتِ سرور (اینباند) — از بدنهٔ StreamFields بدونِ تغییرِ رفتاری جدا شده. */
@Composable
private fun RealityServerFields(
    reality: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onOpenScan: () -> Unit
) {
    // ترتیبِ پنل: serverNames، دکمهٔ جفت‌کلید، privateKey، publicKey
    // (فقط‌خواندنی)، دکمهٔ تولیدِ شناسهٔ کوتاه، shortIds، target + اسکن،
    // fingerprint، Spider X، maxTimeDiff، show، xver، جفتِ ML-DSA-65.
    VSubHeader(R.string.core_visual_server_names)
    StringListEditor(reality?.arr("serverNames").toStringList(), enabled, "${tagPrefix}_servernames") { values ->
        onEdit { item ->
            val r = item.ensureObj("streamSettings").ensureObj("realitySettings")
            if (values.isEmpty()) r.remove("serverNames") else r.put("serverNames", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    PGSecondaryButton(
        stringResource(R.string.core_visual_reality_key_pair),
        onClick = {
            val keyPair = RealityKeyGen.generateKeyPair()
            onEdit { item ->
                val r = item.ensureObj("streamSettings").ensureObj("realitySettings")
                r.put("privateKey", keyPair.first)
                r.put("publicKey", keyPair.second)
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
    VText(
        R.string.core_visual_private_key, reality?.str("privateKey") ?: "", enabled, "${tagPrefix}_privkey",
        hintRes = R.string.core_visual_ph_reality_private_key
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("privateKey", value) }
    }
    VText(
        R.string.core_visual_public_key, reality?.str("publicKey") ?: "", false, "${tagPrefix}_pubkey",
        hintRes = R.string.core_visual_ph_reality_public_key
    ) { }
    PGSecondaryButton(
        stringResource(R.string.core_visual_generate_short_id),
        onClick = {
            val generated = RealityKeyGen.shortId()
            onEdit { item ->
                val r = item.ensureObj("streamSettings").ensureObj("realitySettings")
                val current = r.arr("shortIds").toStringList()
                if (generated !in current) {
                    r.put("shortIds", JSONArray().apply { (current + generated).forEach { put(it) } })
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
    VSubHeader(R.string.core_visual_short_ids)
    StringListEditor(reality?.arr("shortIds").toStringList(), enabled, "${tagPrefix}_shortids") { values ->
        onEdit { item ->
            val r = item.ensureObj("streamSettings").ensureObj("realitySettings")
            if (values.isEmpty()) r.remove("shortIds") else r.put("shortIds", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VText(
        R.string.core_visual_dest, reality?.str("dest") ?: "", enabled, "${tagPrefix}_dest",
        hintRes = R.string.core_visual_ph_reality_target
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("dest", value) }
    }
    PGSecondaryButton(
        stringResource(R.string.core_visual_scan_target),
        onClick = onOpenScan,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
    VText(
        R.string.core_visual_fingerprint, reality?.str("fingerprint") ?: "", enabled, "${tagPrefix}_rfp",
        hintRes = R.string.core_visual_ph_fingerprint
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("fingerprint", value) }
    }
    VText(
        R.string.core_visual_reality_spider_x, reality?.str("spiderX") ?: "", enabled, "${tagPrefix}_spiderx",
        hintRes = R.string.core_visual_ph_reality_spider_x
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("spiderX", value) }
    }
    VIntField(
        R.string.core_visual_reality_max_time_diff, reality?.intValue("maxTimeDiff"), enabled, "${tagPrefix}_maxtimediff",
        hintRes = R.string.core_visual_ph_reality_max_time_diff
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putIntOrRemove("maxTimeDiff", value) }
    }
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_reality_show),
        checked = reality?.optBoolean("show", false) ?: false,
        enabled = enabled
    ) { checked ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").put("show", checked) }
    }
    VIntField(
        R.string.core_visual_reality_xver, reality?.intValue("xver"), enabled, "${tagPrefix}_xver",
        hintRes = R.string.core_visual_ph_reality_xver
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putIntOrRemove("xver", value) }
    }
    VText(
        R.string.core_visual_reality_mldsa65_verify, reality?.str("mldsa65Verify") ?: "", enabled, "${tagPrefix}_mldsa65verify",
        hintRes = R.string.core_visual_ph_reality_mldsa_verify
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("mldsa65Verify", value) }
    }
    VText(
        R.string.core_visual_reality_mldsa65_seed, reality?.str("mldsa65Seed") ?: "", enabled, "${tagPrefix}_mldsa65seed",
        hintRes = R.string.core_visual_ph_reality_mldsa_seed
    ) { value ->
        onEdit { item -> item.ensureObj("streamSettings").ensureObj("realitySettings").putTextOrRemove("mldsa65Seed", value) }
    }
}

/**
 * فرمِ مبهم‌سازیِ HTTP هدرِ TCP عینِ tcp-header-obfuscation-form پنل:
 * سوییچ بینِ نبودنِ هدر و type=http جابه‌جا می‌شود (روشن = هدرِ پیش‌فرضِ
 * پنل نوشته می‌شود، خاموش = کلیدِ header حذف می‌شود) و با http فرمِ
 * درخواست/پاسخ می‌آید. مرحلهٔ ۷ همین را برای اوتباند هم صدا می‌زند.
 */
@Composable
private fun TcpObfuscationFields(
    tcp: JSONObject?,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEditTcp: ((JSONObject) -> Unit) -> Unit
) {
    val header = tcp?.obj("header")
    val obfsEnabled = header?.str("type") == "http"
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_tcp_http_obfuscation),
        subtitle = stringResource(R.string.core_visual_tcp_http_obfuscation_hint),
        checked = obfsEnabled,
        enabled = enabled
    ) { checked ->
        onEditTcp { t -> if (checked) t.put("header", defaultTcpHttpHeader()) else t.remove("header") }
    }
    if (!obfsEnabled) return
    val request = header?.obj("request")
    val response = header?.obj("response")
    VSubHeader(R.string.core_visual_tcp_request)
    VPair {
        VChoice(
            R.string.core_visual_tcp_version, request?.str("version")?.ifBlank { "1.1" } ?: "1.1",
            TCP_HTTP_VERSIONS, enabled, "${tagPrefix}_tcpreqv", picker, openPicker,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEditTcp { t -> t.ensureObj("header").ensureObj("request").put("version", value) }
        }
        VChoice(
            R.string.core_visual_tcp_method, request?.str("method")?.ifBlank { "GET" } ?: "GET",
            TCP_HTTP_METHODS, enabled, "${tagPrefix}_tcpreqm", picker, openPicker,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEditTcp { t -> t.ensureObj("header").ensureObj("request").put("method", value) }
        }
    }
    VText(
        R.string.core_visual_tcp_paths, arrayToCsv(request?.arr("path")), enabled, "${tagPrefix}_tcpreqp",
        hintRes = R.string.core_visual_ph_tcp_paths
    ) { value ->
        onEditTcp { t ->
            val paths = JSONArray().apply {
                value.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
            }
            // پنل وقتی مسیر خالی شود «/» را نگه می‌دارد.
            if (paths.length() == 0) paths.put("/")
            t.ensureObj("header").ensureObj("request").put("path", paths)
        }
    }
    VSubHeader(R.string.core_visual_tcp_request_headers)
    HeadersMapEditor(
        headersJoinedView(request?.obj("headers")), enabled, "${tagPrefix}_tcpreqh", excludeKey = null, headerRes = 0
    ) { rebuilt ->
        onEditTcp { t ->
            val req = t.ensureObj("header").ensureObj("request")
            if (rebuilt.length() == 0) req.remove("headers") else req.put("headers", headersSplitObject(rebuilt))
        }
    }
    VSubHeader(R.string.core_visual_tcp_response)
    VPair {
        VChoice(
            R.string.core_visual_tcp_version, response?.str("version")?.ifBlank { "1.1" } ?: "1.1",
            TCP_HTTP_VERSIONS, enabled, "${tagPrefix}_tcpresv", picker, openPicker,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEditTcp { t -> t.ensureObj("header").ensureObj("response").put("version", value) }
        }
        VText(
            R.string.core_visual_tcp_status, response?.str("status") ?: "", enabled, "${tagPrefix}_tcpress",
            keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f)
        ) { value ->
            onEditTcp { t -> t.ensureObj("header").ensureObj("response").putTextOrRemove("status", value) }
        }
    }
    VText(
        R.string.core_visual_tcp_reason, response?.str("reason") ?: "", enabled, "${tagPrefix}_tcpresr"
    ) { value ->
        onEditTcp { t -> t.ensureObj("header").ensureObj("response").putTextOrRemove("reason", value) }
    }
    VSubHeader(R.string.core_visual_tcp_response_headers)
    HeadersMapEditor(
        headersJoinedView(response?.obj("headers")), enabled, "${tagPrefix}_tcpresh", excludeKey = null, headerRes = 0
    ) { rebuilt ->
        onEditTcp { t ->
            val res = t.ensureObj("header").ensureObj("response")
            if (rebuilt.length() == 0) res.remove("headers") else res.put("headers", headersSplitObject(rebuilt))
        }
    }
}

/**
 * بقیهٔ فیلدهای اینباندِ xhttp/splithttp عینِ ترتیبِ پنل (بعد از host/path/mode):
 * هدرها، متد و جای‌گذاری‌های آپلینک/دنباله، سقف‌های SC، بلوکِ X-Padding،
 * بلوکِ نشست و h2Params. مقادیر در خودِ آبجکتِ تنظیمات می‌نشینند (فرمِ
 * ذخیره‌شدهٔ پنل هم تخت است؛ extra فقط مدلِ داخلیِ کیت است).
 * کلیدهای نشست با نامِ sessionID* نوشته می‌شوند و نامِ قدیمیِ session*
 * پاک می‌شود — عینِ رفتارِ دسته‌ایِ پنل.
 */
@Composable
private fun XhttpInboundFields(
    transport: JSONObject?,
    settingsKey: String,
    enabled: Boolean,
    tagPrefix: String,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val editSettings: ((JSONObject) -> Unit) -> Unit =
        { edit -> onEdit { item -> edit(item.ensureObj("streamSettings").ensureObj(settingsKey)) } }
    HeadersMapEditor(transport?.obj("headers"), enabled, "${tagPrefix}_xhheaders", excludeKey = null) { rebuilt ->
        editSettings { s -> if (rebuilt.length() == 0) s.remove("headers") else s.put("headers", rebuilt) }
    }
    VChoice(
        R.string.host_editor_xhttp_uplink_method, transport?.str("uplinkHTTPMethod") ?: "",
        UPLINK_HTTP_METHODS, enabled, "${tagPrefix}_xhum", picker, openPicker
    ) { value ->
        editSettings { s -> s.putTextOrRemove("uplinkHTTPMethod", value) }
    }
    VChoice(
        R.string.host_editor_xhttp_seq_placement, transport?.str("seqPlacement") ?: "",
        PLACEMENT_OPTIONS, enabled, "${tagPrefix}_xhseqp", picker, openPicker
    ) { value ->
        editSettings { s -> s.putTextOrRemove("seqPlacement", value) }
    }
    VText(R.string.host_editor_xhttp_seq_key, transport?.str("seqKey") ?: "", enabled, "${tagPrefix}_xhseqk") { value ->
        editSettings { s -> s.putTextOrRemove("seqKey", value) }
    }
    VText(R.string.host_editor_xhttp_uplink_placement, transport?.str("uplinkDataPlacement") ?: "", enabled, "${tagPrefix}_xhudp") { value ->
        editSettings { s -> s.putTextOrRemove("uplinkDataPlacement", value) }
    }
    VText(R.string.host_editor_xhttp_uplink_key, transport?.str("uplinkDataKey") ?: "", enabled, "${tagPrefix}_xhudk") { value ->
        editSettings { s -> s.putTextOrRemove("uplinkDataKey", value) }
    }
    VText(R.string.host_editor_xhttp_uplink_chunk, transport?.rangeText("uplinkChunkSize") ?: "", enabled, "${tagPrefix}_xhuc") { value ->
        editSettings { s -> s.putTextOrRemove("uplinkChunkSize", value) }
    }
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_xhttp_no_sse_header),
        checked = transport?.optBoolean("noSSEHeader", false) ?: false,
        enabled = enabled
    ) { checked ->
        editSettings { s -> s.put("noSSEHeader", checked) }
    }
    VText(
        R.string.core_visual_xhttp_sc_max_each_post_bytes, transport?.rangeText("scMaxEachPostBytes") ?: "",
        enabled, "${tagPrefix}_xhscb"
    ) { value ->
        editSettings { s -> s.putTextOrRemove("scMaxEachPostBytes", value) }
    }
    VIntField(
        R.string.core_visual_xhttp_sc_max_buffered_posts, transport?.intValue("scMaxBufferedPosts"),
        enabled, "${tagPrefix}_xhscp"
    ) { value ->
        editSettings { s -> s.putIntOrRemove("scMaxBufferedPosts", value) }
    }
    VText(
        R.string.core_visual_xhttp_sc_stream_up_server_secs, transport?.rangeText("scStreamUpServerSecs") ?: "",
        enabled, "${tagPrefix}_xhscs"
    ) { value ->
        editSettings { s -> s.putTextOrRemove("scStreamUpServerSecs", value) }
    }
    VIntField(
        R.string.core_visual_xhttp_server_max_header_bytes, transport?.intValue("serverMaxHeaderBytes"),
        enabled, "${tagPrefix}_xhsmh"
    ) { value ->
        editSettings { s -> s.putIntOrRemove("serverMaxHeaderBytes", value) }
    }
    // بلوکِ X-Padding پنل: سوییچ + پنج فیلد که فقط با سوییچِ روشن دیده می‌شوند؛
    // روشن‌کردن، xPaddingBytes پیش‌فرضِ پنل («100-1000») را هم می‌نشاند.
    val paddingEnabled = transport?.optBoolean("xPaddingObfsMode", false) ?: false
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_xhttp_padding_obfs_mode),
        checked = paddingEnabled,
        enabled = enabled
    ) { checked ->
        editSettings { s ->
            s.put("xPaddingObfsMode", checked)
            if (checked && s.rangeText("xPaddingBytes").isBlank()) s.put("xPaddingBytes", "100-1000")
        }
    }
    if (paddingEnabled) {
        VText(
            R.string.core_visual_xhttp_padding_bytes, transport?.rangeText("xPaddingBytes") ?: "",
            enabled, "${tagPrefix}_xhpb"
        ) { value ->
            editSettings { s -> s.putTextOrRemove("xPaddingBytes", value) }
        }
        VText(R.string.core_visual_xhttp_padding_key, transport?.str("xPaddingKey") ?: "", enabled, "${tagPrefix}_xhpk") { value ->
            editSettings { s -> s.putTextOrRemove("xPaddingKey", value) }
        }
        VText(R.string.core_visual_xhttp_padding_header, transport?.str("xPaddingHeader") ?: "", enabled, "${tagPrefix}_xhph") { value ->
            editSettings { s -> s.putTextOrRemove("xPaddingHeader", value) }
        }
        VChoice(
            R.string.core_visual_xhttp_padding_placement, transport?.str("xPaddingPlacement") ?: "",
            XPADDING_PLACEMENT_OPTIONS, enabled, "${tagPrefix}_xhpp", picker, openPicker
        ) { value ->
            editSettings { s -> s.putTextOrRemove("xPaddingPlacement", value) }
        }
        VChoice(
            R.string.core_visual_xhttp_padding_method, transport?.str("xPaddingMethod") ?: "",
            XPADDING_METHOD_OPTIONS, enabled, "${tagPrefix}_xhpm", picker, openPicker
        ) { value ->
            editSettings { s -> s.putTextOrRemove("xPaddingMethod", value) }
        }
    }
    // بلوکِ نشستِ پنل: جای‌گذاری و کلید با نامِ sessionID* خوانده/نوشته می‌شوند.
    VChoice(
        R.string.core_visual_xhttp_session_placement,
        transport?.str("sessionIDPlacement")?.takeIf { it.isNotBlank() } ?: transport?.str("sessionPlacement") ?: "",
        SESSION_PLACEMENT_OPTIONS, enabled, "${tagPrefix}_xhssp", picker, openPicker
    ) { value ->
        editSettings { s ->
            s.putTextOrRemove("sessionIDPlacement", value)
            s.remove("sessionPlacement")
        }
    }
    VText(
        R.string.core_visual_xhttp_session_key,
        transport?.str("sessionIDKey")?.takeIf { it.isNotBlank() } ?: transport?.str("sessionKey") ?: "",
        enabled, "${tagPrefix}_xhssk"
    ) { value ->
        editSettings { s ->
            s.putTextOrRemove("sessionIDKey", value)
            s.remove("sessionKey")
        }
    }
    VText(R.string.core_visual_xhttp_session_id_table, transport?.str("sessionIDTable") ?: "", enabled, "${tagPrefix}_xhsst") { value ->
        editSettings { s -> s.putTextOrRemove("sessionIDTable", value) }
    }
    VText(
        R.string.core_visual_xhttp_session_id_length, transport?.rangeText("sessionIDLength") ?: "",
        enabled, "${tagPrefix}_xhssl"
    ) { value ->
        editSettings { s -> s.putTextOrRemove("sessionIDLength", value) }
    }
    JsonObjectField(
        R.string.core_visual_xhttp_h2_params, transport?.obj("h2Params"), enabled, "${tagPrefix}_xhh2",
        hintRes = R.string.core_visual_xhttp_h2_params_hint,
        invalidRes = R.string.core_visual_xhttp_h2_params_invalid
    ) { parsed ->
        editSettings { s -> if (parsed == null) s.remove("h2Params") else s.put("h2Params", parsed) }
    }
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
    onEdit: ((JSONObject) -> Unit) -> Unit,
    framed: Boolean = false
) {
    val theme = LocalThemeState.current
    var text by remember(stream) { mutableStateOf(stream?.obj("finalMask")?.toString(2) ?: "") }
    val trimmed = text.trim()
    val parsed = remember(text) { if (trimmed.isEmpty()) null else runCatching { JSONObject(trimmed) }.getOrNull() }
    val invalid = trimmed.isNotEmpty() && parsed == null
    // در حالتِ قاب‌دار تیترِ کارت همان برچسب است؛ برچسبِ خودِ فیلد حذف
    // می‌شود تا عنوان دو بار تکرار نشود (بازبینیِ ۲۰۲۶-۱۲-۰۶).
    VText(if (framed) null else R.string.host_editor_final_mask, text, enabled, "${tagPrefix}_finalmask", singleLine = false) { text = it }
    Text(stringResource(R.string.host_editor_final_mask_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
    if (invalid) {
        Text(stringResource(R.string.host_editor_final_mask_invalid), fontSize = DsFont.Caption, color = theme.dangerTextColor)
    }
    // «اعمال JSON» است نه «اعمال»ِ فوتر — این دکمه JSONِ همین فیلد را روی
    // آیتم می‌نشاند و فوتر آیتم را می‌بندد؛ هر دو قبلاً «Apply» بودند و با
    // هم اشتباه گرفته می‌شدند (بازبینیِ ۲۰۲۶-۱۲-۰۶).
    PGSecondaryButton(
        stringResource(R.string.core_visual_apply_json),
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
    val theme = LocalThemeState.current
    var showRaw by remember(item) { mutableStateOf(false) }
    var rawText by remember(item) { mutableStateOf(item.toString(2)) }
    // JSONِ خام راهِ فرار است، نه فیلدِ اصلیِ فرم — دکمهٔ متنیِ جمع‌وجور،
    // نه دکمهٔ تمام‌عرضِ هم‌وزنِ بقیهٔ فرم (بازبینیِ مرحلهٔ ۱). چورونِ کنارش
    // فقط نشانهٔ بازشونده‌بودن است تا مثلِ برچسب خوانده نشود (بازبینیِ ۲۰۲۶-۱۲-۰۶).
    Row(verticalAlignment = Alignment.CenterVertically) {
        PGTextButton(
            stringResource(R.string.core_visual_raw_item),
            onClick = { showRaw = !showRaw },
            enabled = enabled
        )
        RoundedAppIcon(
            AppIcon.ChevronDown,
            tint = theme.mutedColor, size = 16.dp,
            modifier = Modifier.dsChevronRotation(showRaw)
        )
    }
    DsAccordionContent(expanded = showRaw) {
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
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
 * فرمِ تنظیماتِ tun (شاخهٔ C، بدونِ بلوکِ استریم) به ترتیبِ پنل: نامِ رابط،
 * MTU، توضیحاتِ آداپتور، سطحِ کاربر، فهرست‌های Gateway و DNS، جدولِ مسیریابیِ
 * خودکار، رابطِ خروجیِ خودکار، سوییچِ DNS خودکار و قوانینِ WFP. همه در
 * settings می‌نشینند (name/mtu/desc/userLevel/gateway/dns/
 * autoSystemRoutingTable/autoOutboundsInterface/autoSystemDnsToGateway/
 * autoSystemWfpBlockLeak) — همان کلیدهایی که کامپایلرِ کیتِ پنل می‌نویسد.
 */
@Composable
private fun TunItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    VText(
        R.string.core_visual_tun_name, settings?.str("name") ?: "", enabled, "in_tunname"
    ) { value ->
        onEdit { it.ensureObj("settings").putTextOrRemove("name", value) }
    }
    VIntField(
        R.string.core_visual_tun_mtu, settings?.intValue("mtu"), enabled, "in_tunmtu"
    ) { value ->
        onEdit { it.ensureObj("settings").putIntOrRemove("mtu", value) }
    }
    VText(
        R.string.core_visual_tun_desc, settings?.str("desc") ?: "", enabled, "in_tundesc",
        hintRes = R.string.core_visual_ph_tun_desc
    ) { value ->
        onEdit { it.ensureObj("settings").putTextOrRemove("desc", value) }
    }
    VIntField(
        R.string.core_visual_tun_user_level, settings?.intValue("userLevel"), enabled, "in_tunlevel",
        hintRes = R.string.core_visual_ph_tun_user_level
    ) { value ->
        onEdit { it.ensureObj("settings").putIntOrRemove("userLevel", value) }
    }
    VSubHeader(R.string.core_visual_tun_gateway)
    StringListEditor(settings?.arr("gateway").toStringList(), enabled, "in_tungateway") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("gateway") else s.put("gateway", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VSubHeader(R.string.core_visual_tun_dns)
    StringListEditor(settings?.arr("dns").toStringList(), enabled, "in_tundns") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("dns") else s.put("dns", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VSubHeader(R.string.core_visual_tun_auto_routing_table)
    StringListEditor(settings?.arr("autoSystemRoutingTable").toStringList(), enabled, "in_tunroutes") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("autoSystemRoutingTable") else s.put("autoSystemRoutingTable", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VText(
        R.string.core_visual_tun_auto_outbounds_interface, settings?.str("autoOutboundsInterface") ?: "",
        enabled, "in_tuniface", hintRes = R.string.core_visual_ph_tun_auto_interface
    ) { value ->
        onEdit { it.ensureObj("settings").putTextOrRemove("autoOutboundsInterface", value) }
    }
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_tun_auto_system_dns),
        subtitle = stringResource(R.string.core_visual_tun_auto_system_dns_hint),
        checked = settings?.optBoolean("autoSystemDnsToGateway", false) ?: false,
        enabled = enabled
    ) { checked ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            // عینِ پنل: روشن = true صریح، خاموش = حذفِ کلید.
            if (checked) s.put("autoSystemDnsToGateway", true) else s.remove("autoSystemDnsToGateway")
        }
    }
    VSubHeader(R.string.core_visual_tun_wfp_rules)
    StringListEditor(settings?.arr("autoSystemWfpBlockLeak").toStringList(), enabled, "in_tunwfp") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("autoSystemWfpBlockLeak") else s.put("autoSystemWfpBlockLeak", JSONArray().apply { values.forEach { put(it) } })
        }
    }
}

/**
 * فرمِ اینباندِ WireGuard (شاخهٔ C) عینِ WireguardInboundFields پنل: کلیدِ
 * محرمانه (settings.secretKey) + دکمهٔ تولید، کلیدِ عمومیِ مشتق‌شدهٔ
 * فقط‌خواندنی، فهرستِ آدرسِ سرور (settings.address) و جفتِ MTU|Reserved.
 * Reserved متن است («1, 2, 3») و آرایهٔ سه‌بایتی در settings.reserved می‌نشیند.
 * همتا‌ها (peers) را بک‌اند مدیریت می‌کند و این‌جا ویرایش نمی‌شوند.
 */
@Composable
private fun WireguardItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val theme = LocalThemeState.current
    val settings = item.obj("settings")
    val secretKey = settings?.str("secretKey") ?: ""
    VText(
        R.string.core_visual_wg_secret_key, secretKey, enabled, "in_wgsecret"
    ) { value ->
        onEdit { it.ensureObj("settings").putTextOrRemove("secretKey", value) }
    }
    PGSecondaryButton(
        stringResource(R.string.core_visual_wg_generate_secret_key),
        onClick = {
            val keyPair = RealityKeyGen.generateWireGuardKeys()
            onEdit { it.ensureObj("settings").put("secretKey", keyPair.first) }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
    VText(
        R.string.core_visual_wg_public_key, RealityKeyGen.wireGuardPublicKey(secretKey) ?: "", false, "in_wgpublic",
        hintRes = R.string.core_visual_ph_wg_public_key
    ) { }
    Text(stringResource(R.string.core_visual_wg_public_key_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
    VSubHeader(R.string.core_visual_wg_address)
    StringListEditor(settings?.arr("address").toStringList(), enabled, "in_wgaddress") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("address") else s.put("address", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VPair {
        VIntField(
            R.string.core_visual_wg_mtu, settings?.intValue("mtu"), enabled, "in_wgmtu",
            hintRes = R.string.core_visual_wg_mtu_hint, modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("settings").putIntOrRemove("mtu", value) }
        }
        VText(
            R.string.core_visual_wg_reserved, formatWgReserved(settings?.opt("reserved")), enabled, "in_wgreserved",
            hintRes = R.string.core_visual_ph_wg_reserved, modifier = Modifier.weight(1f)
        ) { value ->
            val parsed = parseWgReservedInput(value)
            if (parsed != null) {
                onEdit { target ->
                    val s = target.ensureObj("settings")
                    if (parsed.isEmpty()) s.remove("reserved") else s.put("reserved", JSONArray().apply { parsed.forEach { put(it) } })
                }
            }
        }
    }
}

/**
 * فرمِ http (شاخهٔ C) عینِ پنل: سوییچِ Allow Transparent (settings.
 * allowTransparent، صریح نوشته می‌شود) و سوییچِ رمز که بودونبودِ حساب‌هاست —
 * روشن‌کردنش اگر حسابی نیست یک حسابِ تصادفی می‌کارد و خاموش‌کردنش
 * settings.accounts را حذف می‌کند؛ http کلیدِ auth ندارد.
 */
@Composable
private fun HttpItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    val accounts = settings?.arr("accounts")
    val hasAccounts = accounts != null && accounts.length() > 0
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_http_allow_transparent),
        checked = settings?.optBoolean("allowTransparent", false) ?: false,
        enabled = enabled
    ) { checked ->
        onEdit { it.ensureObj("settings").put("allowTransparent", checked) }
    }
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_accounts_password),
        checked = hasAccounts,
        enabled = enabled
    ) { checked ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (checked) {
                val current = s.arr("accounts")
                if (current == null || current.length() == 0) {
                    val (user, pass) = generateAccountCredentials()
                    s.put("accounts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("user", user)
                            put("pass", pass)
                        })
                    })
                }
            } else {
                s.remove("accounts")
            }
        }
    }
    if (hasAccounts) {
        AccountsEditor(accounts, enabled, "in_http") { rebuilt ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (rebuilt == null) s.remove("accounts") else s.put("accounts", rebuilt)
            }
        }
    }
}

/**
 * فرمِ mixed/socks (شاخهٔ C) عینِ پنل: سوییچِ UDP (settings.udp) و فیلدِ IP
 * (settings.ip) که فقط با UDP روشن دیده می‌شود، بعد سوییچِ رمز که همان
 * settings.auth است — روشن = «password» + کاشتنِ حسابِ تصادفی اگر حسابی
 * نیست، خاموش = «noauth» + حذفِ حساب‌ها. ویرایشگرِ حساب‌ها فقط وقتی
 * auth=password است می‌آید و خالی‌شدنش auth را دست نمی‌زند (عینِ حذفِ ردیفِ پنل).
 */
@Composable
private fun MixedItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    val udpEnabled = settings?.optBoolean("udp", false) ?: false
    val passwordEnabled = settings?.str("auth") == "password"
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_mixed_udp),
        checked = udpEnabled,
        enabled = enabled
    ) { checked ->
        onEdit { it.ensureObj("settings").put("udp", checked) }
    }
    if (udpEnabled) {
        VText(
            R.string.core_visual_mixed_ip, settings?.str("ip") ?: "", enabled, "in_mixedip"
        ) { value ->
            onEdit { it.ensureObj("settings").putTextOrRemove("ip", value) }
        }
    }
    SettingsSwitchRow(
        title = stringResource(R.string.core_visual_accounts_password),
        checked = passwordEnabled,
        enabled = enabled
    ) { checked ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (checked) {
                s.put("auth", "password")
                val current = s.arr("accounts")
                if (current == null || current.length() == 0) {
                    val (user, pass) = generateAccountCredentials()
                    s.put("accounts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("user", user)
                            put("pass", pass)
                        })
                    })
                }
            } else {
                s.put("auth", "noauth")
                s.remove("accounts")
            }
        }
    }
    if (passwordEnabled) {
        AccountsEditor(settings?.arr("accounts"), enabled, "in_mixed") { rebuilt ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (rebuilt == null) s.remove("accounts") else s.put("accounts", rebuilt)
            }
        }
    }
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
    // دمِ شاخهٔ تونل در پنل هم Sockopt و Sniffing دارد (فرمِ tunnel پنل هر دو
    // را رندر می‌کند)؛ ساک‌اپتِ تونل در streamSettings خودش می‌نشیند.
    SockoptFields(item.obj("streamSettings"), enabled, "in_tunnel", picker, openPicker, onEdit)
    SniffingFields(item, enabled, "in_tunnel", onEdit)
}

@Composable
private fun InboundItemEditor(
    item: JSONObject,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    openPicker: (VisualPicker) -> Unit,
    picker: VisualPicker?,
    onOpenScan: () -> Unit = {}
) {
    val protocol = item.str("protocol")
    VSectionCard(title = stringResource(R.string.core_visual_sec_base)) {
        // جفت‌های عینِ پنل: Tag|Protocol و Listen|Port.
        VPair {
            VText(R.string.core_visual_tag, item.str("tag"), enabled, "in_tag", modifier = Modifier.weight(1f)) { value ->
                onEdit { it.put("tag", value) }
            }
            VChoice(
                R.string.core_visual_protocol, protocol, INBOUND_PROTOCOLS, enabled, "in_protocol", picker, openPicker,
                modifier = Modifier.weight(1f)
            ) { value ->
                onEdit { target ->
                    target.put("protocol", value)
                    // حملِ hysteria/masque ثابت است و هر دو فقط TLS دارند (مدلِ
                    // ساختِ پنل): network و security هم‌زمان با پروتکل می‌نشینند
                    // تا فرمِ ثابتِ حمل و بخشِ امنیت روی مقادیرِ واقعی کار کنند.
                    if (value == "hysteria" || value == "masque") {
                        val s = target.ensureObj("streamSettings")
                        s.put("network", value)
                        s.put("security", "tls")
                        if (s.obj("tlsSettings") == null) s.put("tlsSettings", JSONObject())
                    }
                }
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
    }
    if (protocol == "vless") {
        VSectionCard(title = protocol) {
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
    }
    if (protocol == "shadowsocks") {
        VSectionCard(title = protocol) {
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
    }
    // شاخه‌بندیِ پنل: B تونل فرمِ خودش را دارد؛ C (tun/wireguard/http/mixed/socks)
    // فرمِ تنظیماتِ اختصاصی می‌گیرد و بلوکِ استریم ندارد؛ بقیه (شاخهٔ A و
    // پروتکل‌های ناشناخته) بلوکِ استریم می‌گیرند.
    when (protocol) {
        "tunnel", "dokodemo-door" -> VSectionCard(title = protocol) {
            TunnelItemEditor(item, enabled, picker, openPicker, onEdit)
        }
        "tun" -> {
            VSectionCard(title = protocol) {
                TunItemEditor(item, enabled, onEdit)
            }
            // دمِ شاخهٔ C برای tun فقط اسنیفینگ است؛ پنل برای tun ساک‌اپت و
            // FinalMask رندر نمی‌کند.
            SniffingFields(item, enabled, "in_tun", onEdit)
        }
        "wireguard", "http", "mixed", "socks" -> {
            VSectionCard(title = protocol) {
                when (protocol) {
                    "wireguard" -> WireguardItemEditor(item, enabled, onEdit)
                    "http" -> HttpItemEditor(item, enabled, onEdit)
                    else -> MixedItemEditor(item, enabled, onEdit)
                }
            }
            // دمِ شاخهٔ C عینِ پنل: Sockopt، بعد FinalMask، بعد اسنیفینگ —
            // هر سه روی streamSettings خودِ آیتم می‌نشینند.
            SockoptFields(item.obj("streamSettings"), enabled, "in_c", picker, openPicker, onEdit)
            VSectionCard(title = stringResource(R.string.host_editor_final_mask)) {
                FinalMaskField(item.obj("streamSettings"), enabled, "in_c", onEdit)
            }
            SniffingFields(item, enabled, "in_c", onEdit)
        }
        else -> {
            StreamFields(
                stream = item.obj("streamSettings"), enabled = enabled, realityMode = RealityMode.SERVER,
                outbound = false, picker = picker, openPicker = openPicker, tagPrefix = "in",
                protocol = protocol, flow = item.obj("settings")?.str("flow") ?: "",
                itemSettings = item.obj("settings"), onEdit = onEdit,
                onOpenScan = onOpenScan, grouped = true
            )
            // دمِ شاخهٔ A عینِ پنل: فال‌بک‌ها (فقط vless/trojan با حملِ tcp) و
            // بعد اسنیفینگ (همهٔ شاخهٔ A جز hysteria که پنل برایش رندر نمی‌کند).
            val streamNetwork = item.obj("streamSettings")?.str("network")?.ifBlank { "tcp" } ?: "tcp"
            if ((protocol == "vless" || protocol == "trojan") && streamNetwork == "tcp") {
                FallbacksEditor(item.obj("settings"), enabled, "in", picker, openPicker, onEdit)
            }
            if (protocol != "hysteria") {
                SniffingFields(item, enabled, "in", onEdit)
            }
        }
    }
    RawItemEditor(item, enabled, "in", onEdit)
}

// ---------------------------------------------------------------------------
// مرحلهٔ ۷: بلوک‌های اختصاصیِ اوتباند (freedom/blackhole/dns/loopback/
// wireguard/masque) + آکاردئون‌های Mux و Chain Proxy، عینِ
// outbound-special-protocol-settings و xray-outbounds-section پنل.
// شکل‌های روی دیسک از kit/outbound-editor-json.ts پنل گرفته شده‌اند:
// vless/vmess روی settings.vnext[0].users[0]، و trojan/shadowsocks/
// socks/http/hysteria روی settings.servers[0] (trojan: password+flow).
// ---------------------------------------------------------------------------

private data class FreedomNoiseRow(val type: String, val packet: String, val delay: String)

private data class FreedomFinalRuleRow(
    val action: String, val network: String, val port: String, val ipText: String, val blockDelay: String
)

private data class DnsRuleRow(val action: String, val qtype: String, val domainText: String)

/** ردیف‌های نویزِ freedom از JSON، عینِ parseNoiseRows پنل (نوعِ پیش‌فرض rand). */
private fun freedomNoiseRowsOf(arr: JSONArray?): List<FreedomNoiseRow> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).map { index ->
        val obj = arr.objAt(index) ?: return@map FreedomNoiseRow("rand", "", "")
        FreedomNoiseRow(
            type = obj.str("type").ifBlank { "rand" },
            packet = if (obj.isNull("packet")) "" else obj.opt("packet")?.toString() ?: "",
            delay = if (obj.isNull("delay")) "" else obj.opt("delay")?.toString() ?: ""
        )
    }
}

/** سریال‌سازیِ نویزها عینِ syncNoisesAndRules پنل: ردیفِ بدونِ packet و delay می‌افتد. */
private fun freedomNoisesToJson(rows: List<FreedomNoiseRow>): JSONArray {
    val out = JSONArray()
    rows.forEach { row ->
        val packet = row.packet.trim()
        val delay = row.delay.trim()
        if (packet.isEmpty() && delay.isEmpty()) return@forEach
        val obj = JSONObject().put("type", row.type.trim().ifBlank { "rand" })
        if (packet.isNotEmpty()) obj.put("packet", packet)
        if (delay.isNotEmpty()) obj.put("delay", delay)
        out.put(obj)
    }
    return out
}

/** ردیف‌های قانونِ نهاییِ freedom از JSON، عینِ parseFinalRuleRows پنل. */
private fun freedomFinalRuleRowsOf(arr: JSONArray?): List<FreedomFinalRuleRow> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).map { index ->
        val obj = arr.objAt(index) ?: return@map FreedomFinalRuleRow("block", "", "", "", "")
        val ip = obj.arr("ip")
        FreedomFinalRuleRow(
            action = if (obj.str("action") == "allow") "allow" else "block",
            network = when (val raw = obj.opt("network")) {
                is JSONArray -> (0 until raw.length()).joinToString(",") { raw.optString(it) }
                is String -> raw
                else -> ""
            },
            port = if (obj.isNull("port")) "" else obj.opt("port")?.toString() ?: "",
            ipText = if (ip == null) "" else (0 until ip.length()).joinToString("\n") { ip.optString(it) },
            blockDelay = if (obj.isNull("blockDelay")) "" else obj.opt("blockDelay")?.toString() ?: ""
        )
    }
}

/**
 * سریال‌سازیِ قانون‌های نهایی عینِ پنل: network با ویرگول آرایه می‌شود و
 * ردیفِ blockِ کاملاً خالی می‌افتد (allow همیشه می‌ماند).
 */
private fun freedomFinalRulesToJson(rows: List<FreedomFinalRuleRow>): JSONArray {
    val out = JSONArray()
    rows.forEach { row ->
        val obj = JSONObject().put("action", row.action)
        val network = row.network.trim()
        if (network.isNotEmpty()) {
            if (network.contains(",")) {
                obj.put("network", JSONArray().apply {
                    network.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
                })
            } else {
                obj.put("network", network)
            }
        }
        if (row.port.isNotBlank()) obj.put("port", row.port.trim())
        val ips = row.ipText.split("\n", ",").map { it.trim() }.filter { it.isNotEmpty() }
        if (ips.isNotEmpty()) obj.put("ip", JSONArray().apply { ips.forEach { put(it) } })
        if (row.blockDelay.isNotBlank()) obj.put("blockDelay", row.blockDelay.trim())
        val hasCondition = obj.has("network") || obj.has("port") || obj.has("ip") || obj.has("blockDelay")
        if (row.action == "allow" || hasCondition) out.put(obj)
    }
    return out
}

/** ردیف‌های قانونِ dns از JSON، عینِ parseDnsRuleRows پنل (اکشنِ نامعتبر = hijack). */
private fun dnsRuleRowsOf(arr: JSONArray?): List<DnsRuleRow> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).map { index ->
        val obj = arr.objAt(index) ?: return@map DnsRuleRow("hijack", "", "")
        val domain = obj.arr("domain")
        DnsRuleRow(
            action = obj.str("action").takeIf { it in DNS_RULE_ACTIONS } ?: "hijack",
            qtype = if (obj.isNull("qtype")) "" else obj.opt("qtype")?.toString() ?: "",
            domainText = if (domain == null) "" else (0 until domain.length()).joinToString("\n") { domain.optString(it) }
        )
    }
}

/** سریال‌سازیِ قانون‌های dns عینِ buildDnsRuleObject پنل: qtype عددی Int می‌شود، دامنه‌ها آرایه. */
private fun dnsRulesToJson(rows: List<DnsRuleRow>): JSONArray {
    val out = JSONArray()
    rows.forEach { row ->
        if (row.action.isBlank()) return@forEach
        val obj = JSONObject().put("action", row.action)
        val qtype = row.qtype.trim()
        if (qtype.isNotEmpty()) {
            val numeric = qtype.toIntOrNull()
            if (numeric != null) obj.put("qtype", numeric) else obj.put("qtype", qtype)
        }
        val domains = row.domainText.split("\n", ",").map { it.trim() }.filter { it.isNotEmpty() }
        if (domains.isNotEmpty()) obj.put("domain", JSONArray().apply { domains.forEach { put(it) } })
        out.put(obj)
    }
    return out
}

/** ویرایشگرِ فهرستِ نویزهای UDP freedom (زیرآکاردئونِ پنل) با الگوی ردیفِ محلیِ FallbacksEditor. */
@Composable
private fun FreedomNoisesEditor(
    settings: JSONObject?,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val noisesArr = settings?.arr("noises")
    var rows by remember(noisesArr?.toString() ?: "") { mutableStateOf(freedomNoiseRowsOf(noisesArr)) }
    fun commit(next: List<FreedomNoiseRow>) {
        rows = next
        onEdit { item ->
            val s = item.ensureObj("settings")
            val converted = freedomNoisesToJson(next)
            if (converted.length() == 0) s.remove("noises") else s.put("noises", converted)
        }
    }
    HostEditorSection(
        title = stringResource(R.string.core_visual_freedom_noises),
        tag = "out_freedom_noises", enabled = enabled
    ) {
        rows.forEachIndexed { index, row ->
            VChoice(
                R.string.core_visual_freedom_noise_type, row.type, FREEDOM_NOISE_TYPES,
                enabled, "out_noise${index}_type", picker, openPicker
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(type = value) else r })
            }
            VText(
                R.string.core_visual_freedom_noise_packet, row.packet, enabled, "out_noise${index}_packet"
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(packet = value) else r })
            }
            VText(
                R.string.core_visual_freedom_noise_delay, row.delay, enabled, "out_noise${index}_delay",
                hintRes = R.string.core_visual_ph_noise_delay
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(delay = value) else r })
            }
            PGTextButton(
                stringResource(R.string.core_visual_tunnel_remove_mapping),
                onClick = { commit(rows.filterIndexed { i, _ -> i != index }) },
                enabled = enabled, danger = true
            )
        }
        PGSecondaryButton(
            stringResource(R.string.core_visual_freedom_add_noise),
            onClick = { commit(rows + FreedomNoiseRow("rand", "", "")) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled
        )
    }
}

/** ویرایشگرِ فهرستِ قانون‌های نهاییِ freedom (۵ فیلدِ ساخت‌یافتهٔ پنل: action/network/port/ip/blockDelay). */
@Composable
private fun FreedomFinalRulesEditor(
    settings: JSONObject?,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val rulesArr = settings?.arr("finalRules")
    var rows by remember(rulesArr?.toString() ?: "") { mutableStateOf(freedomFinalRuleRowsOf(rulesArr)) }
    fun commit(next: List<FreedomFinalRuleRow>) {
        rows = next
        onEdit { item ->
            val s = item.ensureObj("settings")
            val converted = freedomFinalRulesToJson(next)
            if (converted.length() == 0) s.remove("finalRules") else s.put("finalRules", converted)
        }
    }
    HostEditorSection(
        title = stringResource(R.string.core_visual_freedom_final_rules),
        tag = "out_freedom_finalrules", enabled = enabled
    ) {
        rows.forEachIndexed { index, row ->
            VChoice(
                R.string.core_visual_freedom_rule_action, row.action, listOf("allow", "block"),
                enabled, "out_frule${index}_action", picker, openPicker
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(action = value) else r })
            }
            VText(
                R.string.core_visual_freedom_rule_network, row.network, enabled, "out_frule${index}_network",
                hintRes = R.string.core_visual_ph_rule_network
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(network = value) else r })
            }
            VPair {
                VText(
                    R.string.core_visual_port, row.port, enabled, "out_frule${index}_port",
                    modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_rule_port
                ) { value ->
                    commit(rows.mapIndexed { i, r -> if (i == index) r.copy(port = value) else r })
                }
                VText(
                    R.string.core_visual_freedom_rule_block_delay, row.blockDelay, enabled, "out_frule${index}_delay",
                    modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_rule_block_delay
                ) { value ->
                    commit(rows.mapIndexed { i, r -> if (i == index) r.copy(blockDelay = value) else r })
                }
            }
            VText(
                R.string.core_visual_freedom_rule_ip, row.ipText, enabled, "out_frule${index}_ip",
                singleLine = false
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(ipText = value) else r })
            }
            PGTextButton(
                stringResource(R.string.core_visual_tunnel_remove_mapping),
                onClick = { commit(rows.filterIndexed { i, _ -> i != index }) },
                enabled = enabled, danger = true
            )
        }
        PGSecondaryButton(
            stringResource(R.string.core_visual_freedom_add_rule),
            onClick = { commit(rows + FreedomFinalRuleRow("block", "", "", "", "")) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled
        )
    }
}

/**
 * بلوکِ اختصاصیِ freedom عینِ OutboundFreedomSettings پنل: استراتژیِ دامنه و
 * پروتکلِ PROXY کنار هم، بعد redirect و سطحِ کاربر، بعد زیرآکاردئون‌های
 * تکه‌تکه‌سازیِ TCP، نویزها و قانون‌های نهایی. خالی‌شدنِ هر فیلد کلیدش را
 * حذف می‌کند (pruneFreedomSettings پنل) و domainStrategy صریح می‌ماند.
 */
@Composable
private fun FreedomOutboundFields(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    val proxyProtocolValue = when (settings?.intValue("proxyProtocol")) {
        1 -> "1"
        2 -> "2"
        else -> "0"
    }
    VPair {
        VChoice(
            R.string.core_visual_freedom_domain_strategy,
            settings?.str("domainStrategy")?.ifBlank { "AsIs" } ?: "AsIs",
            SOCKOPT_DOMAIN_STRATEGIES, enabled, "out_freedom_strategy", picker, openPicker,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("settings").put("domainStrategy", value) }
        }
        VChoice(
            R.string.core_visual_freedom_proxy_protocol, proxyProtocolValue, listOf("0", "1", "2"),
            enabled, "out_freedom_proxy", picker, openPicker,
            modifier = Modifier.weight(1f),
            labels = mapOf(
                "0" to stringResource(R.string.core_visual_freedom_proxy_off),
                "1" to "v1",
                "2" to "v2"
            )
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (value == "0") s.remove("proxyProtocol") else s.put("proxyProtocol", value.toInt())
            }
        }
    }
    VText(
        R.string.core_visual_freedom_redirect, settings?.str("redirect") ?: "", enabled, "out_freedom_redirect",
        hintRes = R.string.core_visual_ph_freedom_redirect
    ) { value ->
        onEdit { it.ensureObj("settings").putTextOrRemove("redirect", value) }
    }
    VIntField(
        R.string.core_visual_user_level, settings?.intValue("userLevel"), enabled, "out_freedom_userlevel"
    ) { value ->
        onEdit { it.ensureObj("settings").putIntOrRemove("userLevel", value) }
    }
    val fragment = settings?.obj("fragment")
    HostEditorSection(
        title = stringResource(R.string.core_visual_freedom_fragment),
        tag = "out_freedom_fragment", enabled = enabled
    ) {
        VText(
            R.string.core_visual_freedom_fragment_packets, fragment?.str("packets") ?: "", enabled, "out_frag_packets",
            hintRes = R.string.core_visual_ph_fragment_packets
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                val f = s.ensureObj("fragment")
                f.putTextOrRemove("packets", value)
                if (f.length() == 0) s.remove("fragment")
            }
        }
        VPair {
            VText(
                R.string.core_visual_freedom_fragment_length, fragment?.str("length") ?: "", enabled, "out_frag_length",
                modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_fragment_length
            ) { value ->
                onEdit { target ->
                    val s = target.ensureObj("settings")
                    val f = s.ensureObj("fragment")
                    f.putTextOrRemove("length", value)
                    if (f.length() == 0) s.remove("fragment")
                }
            }
            VText(
                R.string.core_visual_freedom_fragment_interval, fragment?.str("interval") ?: "", enabled, "out_frag_interval",
                modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_fragment_interval
            ) { value ->
                onEdit { target ->
                    val s = target.ensureObj("settings")
                    val f = s.ensureObj("fragment")
                    f.putTextOrRemove("interval", value)
                    if (f.length() == 0) s.remove("fragment")
                }
            }
        }
    }
    FreedomNoisesEditor(settings, enabled, picker, openPicker, onEdit)
    FreedomFinalRulesEditor(settings, enabled, picker, openPicker, onEdit)
}

/**
 * بلوکِ blackhole عینِ پنل: انتخاب‌گرِ نوعِ پاسخ؛ none کلِ settings.response
 * را حذف می‌کند و http دقیقاً {type: "http"} می‌نویسد.
 */
@Composable
private fun BlackholeOutboundFields(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val responseType = if (item.obj("settings")?.obj("response")?.str("type") == "http") "http" else "none"
    VChoice(
        R.string.core_visual_blackhole_response, responseType, listOf("none", "http"),
        enabled, "out_blackhole_response", picker, openPicker,
        labels = mapOf(
            "none" to stringResource(R.string.core_visual_blackhole_response_none),
            "http" to stringResource(R.string.core_visual_blackhole_response_http)
        )
    ) { value ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (value == "http") s.put("response", JSONObject().put("type", "http")) else s.remove("response")
        }
    }
}

/** ویرایشگرِ فهرستِ قانون‌های اوتباندِ dns (action/qtype/domain) با الگوی ردیفِ محلی. */
@Composable
private fun DnsRulesEditor(
    settings: JSONObject?,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val rulesArr = settings?.arr("rules")
    var rows by remember(rulesArr?.toString() ?: "") { mutableStateOf(dnsRuleRowsOf(rulesArr)) }
    fun commit(next: List<DnsRuleRow>) {
        rows = next
        onEdit { item ->
            val s = item.ensureObj("settings")
            val converted = dnsRulesToJson(next)
            if (converted.length() == 0) s.remove("rules") else s.put("rules", converted)
        }
    }
    HostEditorSection(
        title = stringResource(R.string.core_visual_dns_rules),
        tag = "out_dns_rules", enabled = enabled
    ) {
        rows.forEachIndexed { index, row ->
            VPair {
                VChoice(
                    R.string.core_visual_dns_rule_action, row.action, DNS_RULE_ACTIONS,
                    enabled, "out_dnsrule${index}_action", picker, openPicker,
                    modifier = Modifier.weight(1f)
                ) { value ->
                    commit(rows.mapIndexed { i, r -> if (i == index) r.copy(action = value) else r })
                }
                VText(
                    R.string.core_visual_dns_rule_qtype, row.qtype, enabled, "out_dnsrule${index}_qtype",
                    modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_dns_qtype
                ) { value ->
                    commit(rows.mapIndexed { i, r -> if (i == index) r.copy(qtype = value) else r })
                }
            }
            VText(
                R.string.core_visual_dns_rule_domain, row.domainText, enabled, "out_dnsrule${index}_domain",
                singleLine = false
            ) { value ->
                commit(rows.mapIndexed { i, r -> if (i == index) r.copy(domainText = value) else r })
            }
            PGTextButton(
                stringResource(R.string.core_visual_tunnel_remove_mapping),
                onClick = { commit(rows.filterIndexed { i, _ -> i != index }) },
                enabled = enabled, danger = true
            )
        }
        PGSecondaryButton(
            stringResource(R.string.core_visual_dns_add_rule),
            onClick = { commit(rows + DnsRuleRow("hijack", "", "")) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled
        )
    }
}

/**
 * بلوکِ اختصاصیِ dns عینِ OutboundDnsSettings پنل روی کلیدهای واقعیِ
 * DNSOutboundConfig (network/address/port — نه rewrite*)؛ کلیدهای قدیمیِ
 * rewrite* موقعِ خواندن fallback و موقعِ نوشتن پاک می‌شوند و userLevelِ صفر
 * هم مثلِ pruneDnsOutboundSettings پنل حذف می‌شود.
 */
@Composable
private fun DnsOutboundFields(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    val network = settings?.str("network")?.takeIf { it.isNotBlank() } ?: settings?.str("rewriteNetwork") ?: ""
    val address = settings?.str("address")?.takeIf { it.isNotBlank() } ?: settings?.str("rewriteAddress") ?: ""
    VChoice(
        R.string.core_visual_dns_rewrite_network, network, listOf("", "tcp", "udp"),
        enabled, "out_dns_network", picker, openPicker,
        labels = mapOf("" to stringResource(R.string.core_visual_dns_network_keep))
    ) { value ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            s.remove("rewriteNetwork")
            if (value.isBlank()) s.remove("network") else s.put("network", value)
        }
    }
    VText(
        R.string.core_visual_dns_rewrite_address, address, enabled, "out_dns_address",
        hintRes = R.string.core_visual_ph_dns_address
    ) { value ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            s.remove("rewriteAddress")
            s.putTextOrRemove("address", value)
        }
    }
    VPair {
        VIntField(
            R.string.core_visual_dns_rewrite_port,
            settings?.intValue("port") ?: settings?.intValue("rewritePort"),
            enabled, "out_dns_port", hintRes = R.string.core_visual_ph_dns_port,
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                s.remove("rewritePort")
                s.putIntOrRemove("port", value)
            }
        }
        VIntField(
            R.string.core_visual_user_level, settings?.intValue("userLevel"), enabled, "out_dns_userlevel",
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (value == null || value == 0) s.remove("userLevel") else s.put("userLevel", value)
            }
        }
    }
    DnsRulesEditor(settings, enabled, picker, openPicker, onEdit)
}

/** ویرایشگرِ همتاهای وایروگاردِ اوتباند، عینِ بخشِ Peers پنل؛ ویرایش‌ها مستقیم روی JSON می‌نشینند تا کلیدهای ناشناختهٔ هر همتا بمانند. */
@Composable
private fun WgPeersEditor(
    settings: JSONObject?,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val peers = settings?.arr("peers")
    val count = peers?.length() ?: 0
    VSubHeader(R.string.core_visual_out_wg_peers)
    for (index in 0 until count) {
        val peer = peers?.objAt(index) ?: continue
        Text(
            stringResource(R.string.core_visual_out_wg_peer_label, index + 1),
            fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = LocalThemeState.current.mutedColor
        )
        VText(
            R.string.core_visual_out_wg_public_key, peer.str("publicKey"), enabled, "out_wgpeer${index}_pub"
        ) { value ->
            onEdit { it.ensureObj("settings").ensureArr("peers").ensureObjAt(index).put("publicKey", value) }
        }
        VText(
            R.string.core_visual_out_wg_preshared_key, peer.str("preSharedKey"), enabled, "out_wgpeer${index}_psk"
        ) { value ->
            onEdit { it.ensureObj("settings").ensureArr("peers").ensureObjAt(index).putTextOrRemove("preSharedKey", value) }
        }
        VPair {
            VText(
                R.string.core_visual_out_wg_endpoint, peer.str("endpoint"), enabled, "out_wgpeer${index}_endpoint",
                modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_wg_endpoint
            ) { value ->
                onEdit { it.ensureObj("settings").ensureArr("peers").ensureObjAt(index).putTextOrRemove("endpoint", value) }
            }
            VIntField(
                R.string.core_visual_out_wg_keep_alive, peer.intValue("keepAlive"), enabled, "out_wgpeer${index}_keepalive",
                hintRes = R.string.core_visual_ph_wg_keep_alive, modifier = Modifier.weight(1f)
            ) { value ->
                onEdit { it.ensureObj("settings").ensureArr("peers").ensureObjAt(index).putIntOrRemove("keepAlive", value) }
            }
        }
        VSubHeader(R.string.core_visual_out_wg_allowed_ips)
        StringListEditor(peer.arr("allowedIPs").toStringList(), enabled, "out_wgpeer${index}_allowed") { values ->
            onEdit { target ->
                val p = target.ensureObj("settings").ensureArr("peers").ensureObjAt(index)
                if (values.isEmpty()) p.remove("allowedIPs") else p.put("allowedIPs", JSONArray().apply { values.forEach { put(it) } })
            }
        }
        PGTextButton(
            stringResource(R.string.core_visual_tunnel_remove_mapping),
            onClick = {
                onEdit { target -> target.ensureObj("settings").arr("peers")?.remove(index) }
            },
            enabled = enabled, danger = true
        )
    }
    PGSecondaryButton(
        stringResource(R.string.core_visual_out_wg_add_peer),
        onClick = {
            onEdit { target ->
                target.ensureObj("settings").ensureArr("peers").put(
                    JSONObject().put("publicKey", "").put(
                        "allowedIPs", JSONArray().apply { put("0.0.0.0/0"); put("::/0") }
                    )
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
}

/**
 * بلوکِ اختصاصیِ wireguard اوتباند عینِ OutboundWireGuardSettings پنل و
 * kit/wireguard-outbound-settings: کلیدِ محرمانه + تولید + کلیدِ عمومیِ
 * مشتق (فقط‌خواندنی)، آدرس‌ها، MTU|Workers، Reserved (همان کنترلِ مرحلهٔ ۶)،
 * استراتژیِ دامنه، DNS راه‌دور، حالتِ کرنل (ذخیره به‌صورتِ noKernelTun و
 * حذفِ kernelMode قدیمی) و فهرستِ همتاها.
 */
@Composable
private fun WireguardOutboundFields(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    val secretKey = settings?.str("secretKey") ?: ""
    VText(
        R.string.core_visual_wg_secret_key, secretKey, enabled, "out_wgsecret"
    ) { value ->
        onEdit { it.ensureObj("settings").putTextOrRemove("secretKey", value) }
    }
    PGSecondaryButton(
        stringResource(R.string.core_visual_wg_generate_secret_key),
        onClick = {
            val keyPair = RealityKeyGen.generateWireGuardKeys()
            onEdit { it.ensureObj("settings").put("secretKey", keyPair.first) }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
    VText(
        R.string.core_visual_wg_public_key, RealityKeyGen.wireGuardPublicKey(secretKey) ?: "", false, "out_wgpublic",
        hintRes = R.string.core_visual_ph_wg_public_key
    ) { }
    VSubHeader(R.string.core_visual_wg_address)
    StringListEditor(settings?.arr("address").toStringList(), enabled, "out_wgaddress") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("address") else s.put("address", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    VPair {
        VIntField(
            R.string.core_visual_wg_mtu, settings?.intValue("mtu"), enabled, "out_wgmtu",
            hintRes = R.string.core_visual_ph_wg_out_mtu, modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("settings").putIntOrRemove("mtu", value) }
        }
        VIntField(
            R.string.core_visual_out_wg_workers, settings?.intValue("workers"), enabled, "out_wgworkers",
            hintRes = R.string.core_visual_ph_wg_workers, modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("settings").putIntOrRemove("workers", value) }
        }
    }
    VText(
        R.string.core_visual_wg_reserved, formatWgReserved(settings?.opt("reserved")), enabled, "out_wgreserved",
        hintRes = R.string.core_visual_ph_wg_reserved
    ) { value ->
        val parsed = parseWgReservedInput(value)
        if (parsed != null) {
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (parsed.isEmpty()) s.remove("reserved") else s.put("reserved", JSONArray().apply { parsed.forEach { put(it) } })
            }
        }
    }
    val kernelChoice = when {
        settings?.opt("noKernelTun") is Boolean -> if (settings.optBoolean("noKernelTun", false)) "userspace" else "kernel"
        settings?.opt("kernelMode") is Boolean -> if (settings.optBoolean("kernelMode", false)) "kernel" else "userspace"
        else -> ""
    }
    VPair {
        VChoice(
            R.string.core_visual_out_wg_domain_strategy, settings?.str("domainStrategy") ?: "",
            listOf("", "ForceIP", "ForceIPv4", "ForceIPv6"),
            enabled, "out_wgstrategy", picker, openPicker, modifier = Modifier.weight(1f),
            labels = mapOf("" to stringResource(R.string.core_visual_out_wg_default))
        ) { value ->
            onEdit { it.ensureObj("settings").putTextOrRemove("domainStrategy", value) }
        }
        VChoice(
            R.string.core_visual_out_wg_kernel_mode, kernelChoice, listOf("", "kernel", "userspace"),
            enabled, "out_wgkernel", picker, openPicker, modifier = Modifier.weight(1f),
            labels = mapOf(
                "" to stringResource(R.string.core_visual_out_wg_default),
                "kernel" to stringResource(R.string.core_visual_out_wg_kernel),
                "userspace" to stringResource(R.string.core_visual_out_wg_userspace)
            )
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                s.remove("kernelMode")
                when (value) {
                    "kernel" -> s.put("noKernelTun", false)
                    "userspace" -> s.put("noKernelTun", true)
                    else -> s.remove("noKernelTun")
                }
            }
        }
    }
    VSubHeader(R.string.core_visual_out_wg_dns)
    val remoteDnsValues = settings?.arr("remoteDNS").toStringList().takeIf { it.isNotEmpty() }
        ?: settings?.str("remoteDNS")?.takeIf { it.isNotBlank() }?.let { listOf(it) }
        ?: settings?.str("DNS")?.takeIf { it.isNotBlank() }?.let { listOf(it) }
        ?: emptyList()
    StringListEditor(remoteDnsValues, enabled, "out_wgdns") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            s.remove("DNS")
            if (values.isEmpty()) s.remove("remoteDNS") else s.put("remoteDNS", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    WgPeersEditor(settings, enabled, onEdit)
}

/** حالتِ HTTP کلاینتِ masque از روی ALPN، عینِ masqueHttpMode پنل برای سمتِ کلاینت: h2 فقط وقتی h2 هست و h3 نیست. */
private fun masqueClientHttpModeOf(alpn: JSONArray?): String {
    val list = alpn.toStringList()
    return if ("h2" in list && "h3" !in list) "h2" else "h3"
}

/**
 * فرمِ کلاینتِ masque اوتباند عینِ MasqueSettingsFields سمتِ client پنل و
 * kit/masque-fields: آدرس/پورتِ سرور در settings، remoteDNS، نسخهٔ HTTP روی
 * tlsSettings.alpn، احراز هویت (none/basic/warp با پاک‌سازیِ کلیدهای حالتِ
 * دیگر و کاشتنِ warp خالی) روی streamSettings.masqueSettings و
 * host/path/headers/xmux همان‌جا.
 */
@Composable
private fun MasqueOutboundFields(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val settings = item.obj("settings")
    val stream = item.obj("streamSettings")
    val transport = stream?.obj("masqueSettings")
    val security = stream?.str("security") ?: ""
    VSubHeader(R.string.core_visual_masque_title)
    VPair {
        VText(
            R.string.core_visual_masque_server_address, settings?.str("address") ?: "", enabled, "out_mqaddress",
            modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_address
        ) { value ->
            onEdit { it.ensureObj("settings").putTextOrRemove("address", value) }
        }
        VIntField(
            R.string.core_visual_masque_server_port, settings?.intValue("port"), enabled, "out_mqport",
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("settings").putIntOrRemove("port", value) }
        }
    }
    VSubHeader(R.string.core_visual_masque_remote_dns)
    StringListEditor(settings?.arr("remoteDNS").toStringList(), enabled, "out_mqdns") { values ->
        onEdit { target ->
            val s = target.ensureObj("settings")
            if (values.isEmpty()) s.remove("remoteDNS") else s.put("remoteDNS", JSONArray().apply { values.forEach { put(it) } })
        }
    }
    val httpLabels = listOf(
        stringResource(R.string.core_visual_masque_http_h3),
        stringResource(R.string.core_visual_masque_http_h2)
    )
    val httpModes = listOf("h3", "h2")
    val currentMode = masqueClientHttpModeOf(stream?.obj("tlsSettings")?.arr("alpn"))
    VChoice(
        R.string.core_visual_masque_http_version, httpLabels[httpModes.indexOf(currentMode).coerceAtLeast(0)],
        httpLabels, enabled && security == "tls", "out_mqhttp", picker, openPicker
    ) { label ->
        val mode = httpModes[httpLabels.indexOf(label).coerceAtLeast(0)]
        onEdit { target ->
            val tls = target.ensureObj("streamSettings").ensureObj("tlsSettings")
            tls.put("alpn", JSONArray().apply { masqueAlpnForMode(mode).forEach { put(it) } })
        }
    }
    val storedAuthMode = when {
        transport?.obj("warp") != null -> "warp"
        !transport?.str("user").isNullOrEmpty() || !transport?.str("pass").isNullOrEmpty() -> "basic"
        else -> "none"
    }
    var authChoice by remember { mutableStateOf<String?>(null) }
    val authMode = authChoice ?: storedAuthMode
    val authLabels = listOf(
        stringResource(R.string.core_visual_masque_auth_none),
        stringResource(R.string.core_visual_masque_auth_basic),
        stringResource(R.string.core_visual_masque_auth_warp)
    )
    val authModes = listOf("none", "basic", "warp")
    VChoice(
        R.string.core_visual_masque_auth, authLabels[authModes.indexOf(authMode).coerceAtLeast(0)],
        authLabels, enabled, "out_mqauth", picker, openPicker
    ) { label ->
        val mode = authModes[authLabels.indexOf(label).coerceAtLeast(0)]
        authChoice = mode
        onEdit { target ->
            val t = target.ensureObj("streamSettings").ensureObj("masqueSettings")
            when (mode) {
                "none" -> {
                    t.remove("user"); t.remove("pass"); t.remove("warp")
                }
                "basic" -> t.remove("warp")
                "warp" -> {
                    t.remove("user"); t.remove("pass")
                    if (t.obj("warp") == null) {
                        t.put(
                            "warp", JSONObject().put("privateKey", "").put("publicKey", "")
                                .put("address", JSONArray())
                        )
                    }
                }
            }
        }
    }
    val showBasic = authMode == "basic" ||
        (authMode == "warp" && (!transport?.str("user").isNullOrEmpty() || !transport?.str("pass").isNullOrEmpty()))
    if (showBasic) {
        VPair {
            VText(
                R.string.core_visual_masque_user, transport?.str("user") ?: "", enabled, "out_mquser",
                modifier = Modifier.weight(1f)
            ) { value ->
                onEdit { it.ensureObj("streamSettings").ensureObj("masqueSettings").putTextOrRemove("user", value) }
            }
            VText(
                R.string.core_visual_password, transport?.str("pass") ?: "", enabled, "out_mqpass",
                modifier = Modifier.weight(1f)
            ) { value ->
                onEdit { it.ensureObj("streamSettings").ensureObj("masqueSettings").putTextOrRemove("pass", value) }
            }
        }
    }
    if (authMode == "warp") {
        val warp = transport?.obj("warp")
        VText(
            R.string.core_visual_masque_warp_private_key, warp?.str("privateKey") ?: "", enabled, "out_mqwarppriv",
            singleLine = false
        ) { value ->
            onEdit { it.ensureObj("streamSettings").ensureObj("masqueSettings").ensureObj("warp").put("privateKey", value) }
        }
        VText(
            R.string.core_visual_masque_warp_public_key, warp?.str("publicKey") ?: "", enabled, "out_mqwarppub",
            singleLine = false
        ) { value ->
            onEdit { it.ensureObj("streamSettings").ensureObj("masqueSettings").ensureObj("warp").put("publicKey", value) }
        }
        VSubHeader(R.string.core_visual_masque_warp_address)
        StringListEditor(warp?.arr("address").toStringList(), enabled, "out_mqwarpaddr") { values ->
            onEdit { target ->
                val w = target.ensureObj("streamSettings").ensureObj("masqueSettings").ensureObj("warp")
                w.put("address", JSONArray().apply { values.forEach { put(it) } })
            }
        }
    }
    VPair {
        VText(
            R.string.core_visual_path, transport?.str("path") ?: "", enabled, "out_mqpath",
            modifier = Modifier.weight(1f), hintRes = R.string.core_visual_ph_masque_path
        ) { value ->
            onEdit { it.ensureObj("streamSettings").ensureObj("masqueSettings").putTextOrRemove("path", value) }
        }
        VText(
            R.string.core_visual_masque_host, transport?.str("host") ?: "", enabled, "out_mqhost",
            modifier = Modifier.weight(1f)
        ) { value ->
            onEdit { it.ensureObj("streamSettings").ensureObj("masqueSettings").putTextOrRemove("host", value) }
        }
    }
    JsonObjectField(
        R.string.core_visual_masque_headers, transport?.obj("headers"), enabled, "out_mqheaders",
        hintRes = R.string.core_visual_masque_headers_hint,
        invalidRes = R.string.core_visual_masque_headers_invalid
    ) { parsed ->
        onEdit { target ->
            val t = target.ensureObj("streamSettings").ensureObj("masqueSettings")
            if (parsed == null) t.remove("headers") else t.put("headers", parsed)
        }
    }
    JsonObjectField(
        R.string.core_visual_masque_xmux, transport?.obj("xmux"), enabled, "out_mqxmux",
        hintRes = R.string.core_visual_masque_xmux_hint,
        invalidRes = R.string.core_visual_masque_xmux_invalid
    ) { parsed ->
        onEdit { target ->
            val t = target.ensureObj("streamSettings").ensureObj("masqueSettings")
            if (parsed == null) t.remove("xmux") else t.put("xmux", parsed)
        }
    }
}

/**
 * آکاردئونِ Mux اوتباند عینِ OutboundAdvancedAccordion پنل: سوییچِ فعال‌سازی
 * روشن = mux.enabled=true (ساختنِ آبجکت اگر نیست)، خاموش = enabled=false
 * روی آبجکتِ موجود؛ فیلدهای concurrency/xudpConcurrency/xudpProxyUDP443
 * فقط وقتی enabled است می‌آیند و مقدارِ خالیِ UDP443 کلید را حذف می‌کند.
 */
@Composable
private fun MuxOutboundSection(
    item: JSONObject,
    enabled: Boolean,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val mux = item.obj("mux")
    val muxEnabled = mux?.optBoolean("enabled", false) ?: false
    HostEditorSection(
        title = stringResource(R.string.core_visual_mux_section),
        tag = "out_mux", enabled = enabled
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.core_visual_mux_enabled),
            checked = muxEnabled, enabled = enabled
        ) { checked ->
            onEdit { target ->
                if (checked) target.ensureObj("mux").put("enabled", true)
                else target.obj("mux")?.put("enabled", false)
            }
        }
        if (muxEnabled && mux != null) {
            VPair {
                VIntField(
                    R.string.core_visual_mux_concurrency, mux.intValue("concurrency"), enabled, "out_mux_concurrency",
                    hintRes = R.string.core_visual_ph_mux_concurrency, modifier = Modifier.weight(1f)
                ) { value ->
                    onEdit { it.ensureObj("mux").putIntOrRemove("concurrency", value) }
                }
                VIntField(
                    R.string.core_visual_mux_xudp_concurrency, mux.intValue("xudpConcurrency"), enabled, "out_mux_xudp",
                    hintRes = R.string.core_visual_ph_mux_concurrency, modifier = Modifier.weight(1f)
                ) { value ->
                    onEdit { it.ensureObj("mux").putIntOrRemove("xudpConcurrency", value) }
                }
            }
            VChoice(
                R.string.core_visual_mux_xudp_443, mux.str("xudpProxyUDP443"),
                listOf("", "allow", "reject", "skip"),
                enabled, "out_mux_udp443", picker, openPicker,
                labels = mapOf(
                    "" to stringResource(R.string.core_visual_mux_udp_default),
                    "allow" to stringResource(R.string.core_visual_mux_udp_allow),
                    "reject" to stringResource(R.string.core_visual_mux_udp_block),
                    "skip" to stringResource(R.string.core_visual_mux_udp_skip)
                )
            ) { value ->
                onEdit { it.ensureObj("mux").putTextOrRemove("xudpProxyUDP443", value) }
            }
        }
    }
}

/**
 * آکاردئونِ Chain Proxy اوتباند عینِ پنل: برچسبِ اوتباندِ واسط از فهرستِ
 * برچسب‌های کانفیگ؛ خالی‌کردنش کلِ proxySettings را حذف می‌کند (رفتارِ
 * patchProxySettings پنل) و سوییچِ لایهٔ حمل فقط با بودنِ آبجکت می‌آید
 * (روشن = true صریح، خاموش = حذفِ کلید).
 */
@Composable
private fun ChainProxyOutboundSection(
    item: JSONObject,
    enabled: Boolean,
    outboundTags: List<String>,
    picker: VisualPicker?,
    openPicker: (VisualPicker) -> Unit,
    onEdit: ((JSONObject) -> Unit) -> Unit
) {
    val proxy = item.obj("proxySettings")
    HostEditorSection(
        title = stringResource(R.string.core_visual_proxy_section),
        tag = "out_chainproxy", enabled = enabled
    ) {
        VChoice(
            R.string.core_visual_proxy_tag, proxy?.str("tag") ?: "", outboundTags,
            enabled, "out_proxy_tag", picker, openPicker
        ) { value ->
            onEdit { target ->
                if (value.isBlank()) target.remove("proxySettings")
                else target.ensureObj("proxySettings").put("tag", value)
            }
        }
        if (proxy != null) {
            SettingsSwitchRow(
                title = stringResource(R.string.core_visual_proxy_transport_layer),
                checked = proxy.optBoolean("transportLayer", false), enabled = enabled
            ) { checked ->
                onEdit { target ->
                    val p = target.ensureObj("proxySettings")
                    if (checked) p.put("transportLayer", true) else p.remove("transportLayer")
                }
            }
        }
    }
}

@Composable
private fun OutboundItemEditor(
    item: JSONObject,
    enabled: Boolean,
    inboundTags: List<String>,
    outboundTags: List<String>,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    openPicker: (VisualPicker) -> Unit,
    picker: VisualPicker?
) {
    val protocol = item.str("protocol")
    val settings = item.obj("settings")
    // جفتِ عینِ پنل: Tag|Protocol (با برچسب‌های دوستانهٔ پنل برای freedom/blackhole/dns).
    VPair {
        VText(R.string.core_visual_tag, item.str("tag"), enabled, "out_tag", modifier = Modifier.weight(1f)) { value ->
            onEdit { it.put("tag", value) }
        }
        VChoice(
            R.string.core_visual_protocol, protocol, OUTBOUND_PROTOCOLS, enabled, "out_protocol", picker, openPicker,
            modifier = Modifier.weight(1f),
            labels = mapOf(
                "freedom" to stringResource(R.string.core_visual_proto_freedom),
                "blackhole" to stringResource(R.string.core_visual_proto_blackhole),
                "dns" to stringResource(R.string.core_visual_proto_dns_label)
            )
        ) { value ->
            onEdit { target ->
                target.put("protocol", value)
                // رفتن به masque استریم را هم مثلِ پنل می‌کارد: network=masque و security=tls اگر نباشند.
                if (value == "masque") {
                    val s = target.ensureObj("streamSettings")
                    if (s.isNull("network")) s.put("network", "masque")
                    if (s.isNull("security")) s.put("security", "tls")
                }
            }
        }
    }
    // sendThrough فقط وقتی کلیدش در آیتم هست می‌آید (عینِ پنل)؛ خالی‌کردنش کلید را حذف می‌کند.
    if (!item.isNull("sendThrough")) {
        VText(
            R.string.core_visual_send_through, item.str("sendThrough"), enabled, "out_sendthrough",
            hintRes = R.string.core_visual_ph_send_through
        ) { value ->
            onEdit { target ->
                if (value.isBlank()) target.remove("sendThrough") else target.put("sendThrough", value)
            }
        }
    }
    // بلوک‌های اختصاصیِ پروتکل، بینِ Tag|Protocol و تیترِ «سرور راه‌دور» — ترتیبِ پنل.
    when (protocol) {
        "freedom" -> FreedomOutboundFields(item, enabled, picker, openPicker, onEdit)
        "blackhole" -> BlackholeOutboundFields(item, enabled, picker, openPicker, onEdit)
        "dns" -> DnsOutboundFields(item, enabled, picker, openPicker, onEdit)
        "loopback" -> VChoice(
            R.string.core_visual_loopback_inbound_tag, settings?.str("inboundTag") ?: "", inboundTags,
            enabled, "out_loopback_tag", picker, openPicker
        ) { value ->
            onEdit { target ->
                val s = target.ensureObj("settings")
                if (value.isBlank()) s.remove("inboundTag") else s.put("inboundTag", value)
            }
        }
        "wireguard" -> WireguardOutboundFields(item, enabled, picker, openPicker, onEdit)
        "masque" -> MasqueOutboundFields(item, enabled, picker, openPicker, onEdit)
    }
    if (protocol == "vless" || protocol == "vmess") {
        val reverse = settings?.obj("reverse")
        val reverseTag = when {
            reverse != null -> reverse.str("tag")
            settings != null && !settings.isNull("reverse") -> settings.opt("reverse")?.toString() ?: ""
            else -> ""
        }
        val hasReverse = reverse != null || (settings != null && !settings.isNull("reverse") && settings.opt("reverse") is String)
        if (protocol == "vless" && hasReverse) {
            // بخشِ پروکسیِ معکوسِ پنل جای بلوکِ اندپوینت را می‌گیرد: فقط برچسبِ reverse.
            VSectionHeader(R.string.core_visual_sec_remote_server)
            VSubHeader(R.string.core_visual_reverse_section)
            VText(R.string.core_visual_tag, reverseTag, enabled, "out_reverse_tag") { value ->
                onEdit { target ->
                    val s = target.ensureObj("settings")
                    val r = s.obj("reverse") ?: JSONObject()
                    r.put("tag", value)
                    s.put("reverse", r)
                }
            }
        } else {
            val vnext = settings?.arr("vnext")?.objAt(0)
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
                VChoice(
                    R.string.core_visual_flow, user?.str("flow") ?: "", VLESS_FLOW_OPTIONS, enabled, "out_flow",
                    picker, openPicker,
                    labels = mapOf("" to stringResource(R.string.core_visual_flow_default))
                ) { value ->
                    onEdit { target ->
                        val u = target.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                            .ensureArr("users").ensureObjAt(0)
                        if (value.isBlank()) u.remove("flow") else u.put("flow", value)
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
            if (protocol == "vmess") {
                VPair {
                    VIntField(
                        R.string.core_visual_alter_id, user?.intValue("alterId"), enabled, "out_alterid",
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit {
                            it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                                .ensureArr("users").ensureObjAt(0).putIntOrRemove("alterId", value)
                        }
                    }
                    VChoice(
                        R.string.core_visual_security, user?.str("security")?.ifBlank { "auto" } ?: "auto",
                        VMESS_SECURITY_OPTIONS, enabled, "out_vmess_security", picker, openPicker,
                        modifier = Modifier.weight(1f)
                    ) { value ->
                        onEdit {
                            it.ensureObj("settings").ensureArr("vnext").ensureObjAt(0)
                                .ensureArr("users").ensureObjAt(0).put("security", value)
                        }
                    }
                }
            }
        }
    }
    if (protocol == "trojan" || protocol == "shadowsocks" || protocol == "socks" || protocol == "http" || protocol == "hysteria") {
        // trojan/shadowsocks/socks/http/hysteria روی settings.servers[0] ذخیره
        // می‌شوند (kit/outbound-editor-json.ts پنل: flattenServersLike) — trojan
        // قبلاً اشتباهاً روی vnext بود و این‌جا اصلاح شد.
        val server = settings?.arr("servers")?.objAt(0)
        VSectionHeader(R.string.core_visual_sec_remote_server)
        VText(
            R.string.core_visual_address, server?.str("address") ?: "", enabled, "out_srv_address",
            hintRes = R.string.core_visual_ph_address
        ) { value ->
            onEdit { target ->
                target.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("address", value)
                if (protocol == "hysteria") ensureHysteriaVersion(target)
            }
        }
        VText(
            R.string.core_visual_port, server?.let { if (it.isNull("port")) "" else it.optInt("port").toString() } ?: "",
            enabled, "out_srv_port", keyboardType = KeyboardType.Number, hintRes = R.string.core_visual_ph_out_port
        ) { value ->
            onEdit { target ->
                val port = value.toIntOrNull()
                if (port != null) {
                    target.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("port", port)
                    if (protocol == "hysteria") ensureHysteriaVersion(target)
                }
            }
        }
        if (protocol == "trojan") {
            VText(R.string.core_visual_password, server?.str("password") ?: "", enabled, "out_trojan_password") { value ->
                onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("password", value) }
            }
            VChoice(
                R.string.core_visual_flow, server?.str("flow") ?: "", TROJAN_FLOW_OPTIONS, enabled, "out_trojan_flow",
                picker, openPicker,
                labels = mapOf("" to stringResource(R.string.core_visual_flow_default))
            ) { value ->
                onEdit { target ->
                    val s = target.ensureObj("settings").ensureArr("servers").ensureObjAt(0)
                    if (value.isBlank()) s.remove("flow") else s.put("flow", value)
                }
            }
        }
        if (protocol == "shadowsocks") {
            VText(R.string.core_visual_password, server?.str("password") ?: "", enabled, "out_ss_password") { value ->
                onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("password", value) }
            }
            VText(R.string.core_visual_method, server?.str("method") ?: "", enabled, "out_ss_method") { value ->
                onEdit { it.ensureObj("settings").ensureArr("servers").ensureObjAt(0).put("method", value) }
            }
        }
        if (protocol == "socks" || protocol == "http") {
            val serverUser = server?.arr("users")?.objAt(0)
            VPair {
                VText(
                    R.string.core_visual_username, serverUser?.str("user") ?: "", enabled, "out_socks_user",
                    modifier = Modifier.weight(1f)
                ) { value ->
                    onEdit {
                        it.ensureObj("settings").ensureArr("servers").ensureObjAt(0)
                            .ensureArr("users").ensureObjAt(0).put("user", value)
                    }
                }
                VText(
                    R.string.core_visual_password, serverUser?.str("pass") ?: "", enabled, "out_socks_pass",
                    modifier = Modifier.weight(1f)
                ) { value ->
                    onEdit {
                        it.ensureObj("settings").ensureArr("servers").ensureObjAt(0)
                            .ensureArr("users").ensureObjAt(0).put("pass", value)
                    }
                }
            }
        }
    }
    if (protocol in OUTBOUND_STREAM_PROTOCOLS) {
        StreamFields(
            stream = item.obj("streamSettings"), enabled = enabled, realityMode = RealityMode.CLIENT,
            outbound = true, picker = picker, openPicker = openPicker, tagPrefix = "out",
            protocol = protocol, onEdit = onEdit
        )
    }
    if (protocol == "freedom" || protocol == "blackhole" || protocol == "dns") {
        // این سه استریم ندارند؛ پنل برایشان آکاردئونِ ساک‌اپت و FinalMask جدا می‌دهد.
        SockoptFields(item.obj("streamSettings"), enabled, "out", picker, openPicker, onEdit, outbound = true)
        FinalMaskField(item.obj("streamSettings"), enabled, "out", onEdit)
    }
    // آکاردئون‌های Mux و Chain Proxy بعد از استریم می‌آیند (ترتیبِ پنل)؛ برای
    // سه پروتکلِ ساده فقط وقتی کلیدشان از قبل هست (رفتارِ پنل).
    if (protocol in OUTBOUND_STREAM_PROTOCOLS || !item.isNull("mux")) {
        MuxOutboundSection(item, enabled, picker, openPicker, onEdit)
    }
    if (protocol in OUTBOUND_STREAM_PROTOCOLS || !item.isNull("proxySettings")) {
        ChainProxyOutboundSection(item, enabled, outboundTags, picker, openPicker, onEdit)
    }
    RawItemEditor(item, enabled, "out", onEdit)
}

/** hysteria اوتباند بدونِ version: 2 از طرفِ Xray رد می‌شود؛ پنل موقعِ ذخیره همیشه آن را می‌نویسد (normalizeHysteriaOutboundSettings). */
private fun ensureHysteriaVersion(item: JSONObject) {
    val s = item.ensureObj("settings")
    if (s.isNull("version")) s.put("version", 2)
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
    if (tag.isNotBlank()) {
        // Unique across inbounds/outbounds/balancers, not just "-copy"
        // (duplicating twice used to recreate the same tag).
        val existing = mutableSetOf<String>()
        fun collect(array: JSONArray?) {
            if (array == null) return
            for (i in 0 until array.length()) {
                array.objAt(i)?.str("tag")?.takeIf { it.isNotBlank() }?.let { existing += it }
            }
        }
        collect(copy.arr("inbounds"))
        collect(copy.arr("outbounds"))
        collect(copy.obj("routing")?.arr("balancers"))
        var candidate = "$tag-copy"
        var suffix = 2
        while (candidate in existing) candidate = "$tag-copy-${suffix++}"
        dup.put("tag", candidate)
    }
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

/**
 * برچسب‌های اینباندِ کانفیگ برای انتخاب‌گرِ inboundTag اوتباندِ loopback،
 * عینِ پنل: بدونِ تکرار و مرتب‌شده (localeCompare در پنل ≈ مرتب‌سازیِ ساده).
 */
internal fun inboundTagsOf(configJson: String): List<String> {
    val root = parseRoot(configJson) ?: return emptyList()
    val arr = root.arr("inbounds") ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            arr.objAt(i)?.str("tag")?.trim()?.takeIf { it.isNotBlank() }?.let { if (it !in this) add(it) }
        }
    }.sorted()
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
    var deleteConfirm by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .heightIn(min = 48.dp)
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
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                if (onDuplicate != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.ce_duplicate), fontSize = DsFont.Body, color = theme.inkColor) },
                        onClick = { menuOpen = false; onDuplicate() },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                if (onDelete != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.core_visual_delete_item), fontSize = DsFont.Body, color = theme.dangerTextColor) },
                        // حذف از منوی ⋮ هم مثل فوتر صفحهٔ ویرایش تأیید می‌خواهد؛
                        // قبلاً یک تپ اشتباه آیتم را بی‌صدا از پیش‌نویس می‌انداخت.
                        onClick = { menuOpen = false; deleteConfirm = true },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
    if (deleteConfirm && onDelete != null) {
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

/** قابِ صفحهٔ ویرایشِ یک آیتم: فرمِ ساخت‌یافته + حذف (با تأیید) در فوتر + «تمام». */
@Composable
private fun CoreItemEditorPage(
    title: String,
    subtitle: String?,
    windowTag: String,
    closeTag: String,
    enabled: Boolean,
    onClose: () -> Unit,
    onDone: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    var deleteConfirm by rememberSaveable { mutableStateOf(false) }
    CoreConfigPageFrame(
        title = title,
        subtitle = subtitle,
        windowTag = windowTag,
        closeTag = closeTag,
        onClose = onClose,
        closeEnabled = enabled,
        footer = {
            VFooterDeleteButton(
                stringResource(R.string.core_visual_delete_item), onClick = { deleteConfirm = true },
                modifier = Modifier.weight(0.35f), enabled = enabled
            )
            // «تمام» ویرایش‌های زندهٔ روی درفت را نگه می‌دارد و می‌بندد؛ نگهبانِ
            // دورانداختن فقط برای برگشت/لغو است (onClose)، نه برای تأیید.
            com.mrm.pgmanager.ui.components.PGPrimaryButton(
                stringResource(R.string.action_done), onClick = onDone,
                modifier = Modifier.weight(0.65f), icon = null, adorned = false,
                enabled = enabled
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

/** Inbound editing is an activity page, consistent with other Core item editors. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoreInboundEditorSheet(
    item: JSONObject,
    coreName: String,
    enabled: Boolean,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
    isDirty: () -> Boolean,
    onDirtyDismiss: () -> Unit,
    onOpenScan: () -> Unit = {}
) {
    val theme = LocalThemeState.current
    val title = stringResource(R.string.ce_edit_inbound)
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    var deleteConfirm by rememberSaveable { mutableStateOf(false) }
    com.mrm.pgmanager.ui.components.AppEditorPage(onBack = { if (enabled) { if (isDirty()) onDirtyDismiss() else onClose() } }, key = "core-inbound") {
        Column(
            Modifier.fillMaxSize().background(theme.dialogBgColor)
                .testTag("core_inbound_window")
                .semantics { paneTitle = title }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = DsSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // برگشت در لبهٔ شروع، هم‌قالبِ قابِ بقیهٔ آیتم‌ها (CoreConfigPageFrame).
                HostEditorSmallIconButton(
                    icon = AppIcon.Prev, label = stringResource(R.string.cd_back),
                    enabled = enabled, tag = "core_inbound_close", onClick = onClose
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        title, Modifier.semantics { heading() },
                        fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.inkColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        coreName,
                        fontSize = DsFont.Body, color = theme.mutedColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                InboundItemEditor(item = item, enabled = enabled, onEdit = onEdit, openPicker = { picker = it }, picker = picker, onOpenScan = onOpenScan)
            }
            Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
            Row(
                Modifier.fillMaxWidth().background(theme.dialogBgColor)
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VFooterDeleteButton(
                    stringResource(R.string.core_visual_delete_item), onClick = { deleteConfirm = true },
                    modifier = Modifier.weight(0.35f), enabled = enabled
                )
                // «اعمال» = تأیید و بستن با نگه‌داشتنِ ویرایش‌ها؛ برگشت نگهبان دارد.
                com.mrm.pgmanager.ui.components.PGPrimaryButton(
                    stringResource(R.string.action_apply), onClick = onDone,
                    modifier = Modifier.weight(0.65f), icon = null, adorned = false,
                    enabled = enabled
                )
            }
        }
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
    picker?.let { active ->
        HostEditorOptionsDialog(
            title = active.title,
            searchLabel = stringResource(R.string.search),
            choices = active.options.map { HostEditorChoice(it, active.labels[it] ?: it) },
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
    inboundTags: List<String>,
    outboundTags: List<String>,
    onEdit: ((JSONObject) -> Unit) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_outbound),
        subtitle = coreName,
        windowTag = "core_outbound_window",
        closeTag = "core_outbound_close",
        enabled = enabled,
        onClose = onClose,
        onDone = onDone,
        onDelete = onDelete
    ) {
        OutboundItemEditor(
            item = item, enabled = enabled, inboundTags = inboundTags, outboundTags = outboundTags,
            onEdit = onEdit, openPicker = { picker = it }, picker = picker
        )
    }
    picker?.let { active ->
        HostEditorOptionsDialog(
            title = active.title,
            searchLabel = stringResource(R.string.search),
            choices = active.options.map { HostEditorChoice(it, active.labels[it] ?: it) },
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
    onClose: () -> Unit,
    onDone: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_rule),
        subtitle = coreName,
        windowTag = "core_rule_window",
        closeTag = "core_rule_close",
        enabled = enabled,
        onClose = onClose,
        onDone = onDone,
        onDelete = onDelete
    ) {
        RoutingRuleEditor(item = item, enabled = enabled, outboundTags = outboundTags, onEdit = onEdit, openPicker = { picker = it }, picker = picker)
    }
    picker?.let { active ->
        HostEditorOptionsDialog(
            title = active.title,
            searchLabel = stringResource(R.string.search),
            choices = active.options.map { HostEditorChoice(it, active.labels[it] ?: it) },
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
    onClose: () -> Unit,
    onDone: () -> Unit
) {
    var picker by remember { mutableStateOf<VisualPicker?>(null) }
    CoreItemEditorPage(
        title = stringResource(R.string.ce_edit_balancer),
        subtitle = coreName,
        windowTag = "core_balancer_window",
        closeTag = "core_balancer_close",
        enabled = enabled,
        onClose = onClose,
        onDone = onDone,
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
            choices = active.options.map { HostEditorChoice(it, active.labels[it] ?: it) },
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
    onClose: () -> Unit,
    onDone: () -> Unit
) {
    CoreItemEditorPage(
        title = stringResource(R.string.ce_dns_obj),
        subtitle = coreName,
        windowTag = "core_dns_window",
        closeTag = "core_dns_close",
        enabled = enabled,
        onClose = onClose,
        onDone = onDone,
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
            choices = active.options.map { HostEditorChoice(it, active.labels[it] ?: it) },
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
