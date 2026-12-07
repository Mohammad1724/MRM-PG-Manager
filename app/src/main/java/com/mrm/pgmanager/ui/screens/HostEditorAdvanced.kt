package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.HostSecurity
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.dialogs.CheckboxGlyph
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.normalizePersianDigits

@Composable
internal fun HostEditorAdvancedSections(draft: HostDraft, enabled: Boolean, onChange: (HostDraft) -> Unit) {
    val theme = LocalThemeState.current
    val defaultLabel = stringResource(R.string.host_editor_inherit)
    val commaHint = stringResource(R.string.host_editor_comma_list)

    val setFmt = stringResource(R.string.infra_section_set_fmt)
    fun setSummary(keys: List<String>): String? {
        val count = keys.count { draft.field(it).isNotBlank() }
        return if (count > 0) String.format(setFmt, count) else null
    }
    HostEditorSection(
        stringResource(R.string.host_editor_network), "network", enabled,
        summary = draft.field("host").ifBlank { null }
            ?: setSummary(listOf("path", "random_user_agent")),
        icon = AppIcon.Wifi
    ) {
        DraftText(draft, "host", enabled, onChange, hint = commaHint, singleLine = false,
            help = stringResource(R.string.host_editor_help_network_host), customVariables = true)
        DraftText(draft, "path", enabled, onChange, help = stringResource(R.string.host_editor_help_path), customVariables = true)
        DraftSwitch(draft, "random_user_agent", enabled, onChange)
        HostHttpHeadersEditor(draft, enabled, onChange)
    }
    HostEditorSection(
        stringResource(R.string.host_security), "security", enabled,
        summary = when (draft.security) {
            HostSecurity.TLS -> stringResource(R.string.host_security_tls)
            HostSecurity.NONE -> stringResource(R.string.host_security_none)
            else -> stringResource(R.string.host_security_inbound_default)
        },
        icon = AppIcon.Lock
    ) {
        HostEditorSelect(
            label = stringResource(R.string.host_security), value = draft.security, enabled = enabled,
            tag = "host_editor_security", help = stringResource(R.string.host_editor_help_security),
            choices = listOf(
                HostEditorChoice(HostSecurity.INBOUND_DEFAULT, stringResource(R.string.host_security_inbound_default)),
                HostEditorChoice(HostSecurity.NONE, stringResource(R.string.host_security_none)),
                HostEditorChoice(HostSecurity.TLS, stringResource(R.string.host_security_tls))
            ),
            onChange = { onChange(draft.copy(security = it)) }
        )
        DraftText(draft, "sni", enabled, onChange, hint = commaHint, singleLine = false,
            help = stringResource(R.string.host_editor_help_sni), customVariables = true)
        HostAlpnFilter(draft, enabled, onChange)
        val fingerprints = listOf("chrome", "firefox", "safari", "ios", "android", "edge", "360", "qq", "random", "randomized", "randomizednoalpn", "unsafe")
        DraftSelect(
            draft, "fingerprint", enabled, onChange,
            listOf(HostEditorChoice("", stringResource(R.string.host_editor_fingerprint_default))) + fingerprints.map { HostEditorChoice(it, it) }
        )
        if (draft.field("fingerprint") == "unsafe" || draft.field("cipher_suites").isNotEmpty()) {
            DraftText(draft, "cipher_suites", enabled, onChange)
        }
        HostEditorSelect(
            label = stringResource(R.string.host_editor_tls_verification),
            value = draft.field("allowinsecure"), enabled = enabled, tag = "host_editor_tls_verification",
            choices = listOf(
                HostEditorChoice("", stringResource(R.string.host_editor_tls_inherit)),
                HostEditorChoice("false", stringResource(R.string.host_editor_tls_verify)),
                HostEditorChoice("true", stringResource(R.string.host_editor_tls_insecure))
            ),
            onChange = { onChange(draft.withField("allowinsecure", it)) }
        )
        Text(stringResource(R.string.host_editor_allow_insecure_hint), fontSize = DsFont.Body, color = theme.mutedColor)
        DraftSwitch(draft, "use_sni_as_host", enabled, onChange)
        DraftText(draft, "pinned_peer_cert_sha256", enabled, onChange)
        DraftText(draft, "verify_peer_cert_by_name", enabled, onChange, hint = commaHint, singleLine = false)
        HostEditorSection(
            stringResource(R.string.host_editor_ech), "ech", enabled,
            summary = setSummary(
                listOf(
                    "ech.xray.config_list", "ech.mihomo.config", "ech.sing_box.config"
                )
            ),
            icon = AppIcon.Lock
        ) {
            DraftText(draft, "ech.xray.config_list", enabled, onChange, singleLine = false)
            DraftSelect(
                draft, "ech.xray.query_strategy", enabled, onChange,
                listOf(HostEditorChoice("", defaultLabel)) + listOf("none", "half", "full").map { HostEditorChoice(it, it) }
            )
            DraftText(draft, "ech.mihomo.config", enabled, onChange, singleLine = false)
            DraftText(draft, "ech.mihomo.query_server_name", enabled, onChange)
            DraftText(draft, "ech.sing_box.config", enabled, onChange, singleLine = false)
            DraftText(draft, "ech.sing_box.query_server_name", enabled, onChange)
        }
    }
    HostEditorSection(
        stringResource(R.string.host_editor_transport), "transport", enabled,
        summary = setSummary(
            draft.fields.keys.filter { it.startsWith("transport_settings.") }
        ),
        icon = AppIcon.Share
    ) {
        Text(stringResource(R.string.host_editor_transport_hint), fontSize = DsFont.Body, color = theme.mutedColor)
        HostTransportSections(draft, enabled, onChange)
    }
    HostEditorSection(
        stringResource(R.string.host_editor_camouflage), "camouflage", enabled,
        summary = setSummary(
            listOf(
                "fragment_settings.xray.packets", "fragment_settings.xray.length",
                "fragment_settings.xray.interval", "fragment_settings.sing_box.fragment"
            )
        ) ?: if (draft.noise.isNotEmpty() || draft.finalMaskText.isNotBlank()) {
            String.format(setFmt, 1)
        } else null,
        icon = AppIcon.Palette
    ) {
        HostEditorLabel(
            label = stringResource(R.string.host_editor_xray_fragment), tag = "host_editor_fragment",
            help = stringResource(R.string.host_editor_help_fragment)
        )
        Text(stringResource(R.string.host_editor_xray_fragment_hint), fontSize = DsFont.Body, color = theme.mutedColor)
        if (listOf("packets", "length", "interval").any { draft.field("fragment_settings.xray.$it").isNotBlank() } || draft.noise.isNotEmpty()) {
            Text(stringResource(R.string.host_editor_fragment_deprecated), fontSize = DsFont.Body, color = theme.inkColor)
        }
        listOf("packets", "length", "interval").forEach { key ->
            DraftText(draft, "fragment_settings.xray.$key", enabled, onChange)
        }
        HostNoiseEditor(draft, enabled, onChange)
        HostFinalMaskEditor(draft, enabled, onChange)
        DraftSwitch(draft, "fragment_settings.sing_box.fragment", enabled, onChange)
        DraftText(
            draft, "fragment_settings.sing_box.fragment_fallback_delay", enabled, onChange,
            hint = stringResource(R.string.host_editor_delay_hint)
        )
        DraftSwitch(draft, "fragment_settings.sing_box.record_fragment", enabled, onChange)
    }
    HostEditorSection(
        stringResource(R.string.host_editor_mux), "mux", enabled,
        summary = setSummary(draft.fields.keys.filter { it.startsWith("mux_settings.") }),
        icon = AppIcon.GridView
    ) {
        Text(stringResource(R.string.host_editor_mux_exclusive), fontSize = DsFont.Body, color = theme.mutedColor)
        DraftMuxSwitch(draft, "mux_settings.xray.enabled", enabled, onChange)
        DraftText(draft, "mux_settings.xray.concurrency", enabled, onChange, number = true)
        DraftText(draft, "mux_settings.xray.xudp_concurrency", enabled, onChange, number = true)
        DraftSelect(draft, "mux_settings.xray.xudp_proxy_udp_443", enabled, onChange, listOf(
            HostEditorChoice("reject", stringResource(R.string.host_editor_xudp_reject)),
            HostEditorChoice("allow", stringResource(R.string.host_editor_xudp_allow)),
            HostEditorChoice("skip", stringResource(R.string.host_editor_xudp_skip))
        ))
        MuxClientFields(draft, "sing_box", enabled, onChange)
        MuxClientFields(draft, "clash", enabled, onChange)
    }
    HostEditorSection(
        stringResource(R.string.host_editor_routing), "routing", enabled,
        summary = draft.field("vless_route").ifBlank { null },
        icon = AppIcon.Folder
    ) {
        DraftText(draft, "vless_route", enabled, onChange, hint = stringResource(R.string.host_editor_vless_hint),
            help = stringResource(R.string.host_editor_help_vless))
    }
    HostEditorSection(
        stringResource(R.string.host_editor_wireguard), "wireguard", enabled,
        summary = setSummary(draft.fields.keys.filter { it.startsWith("wireguard_overrides.") }),
        icon = AppIcon.Server
    ) {
        Text(stringResource(R.string.host_editor_wireguard_hint), fontSize = DsFont.Body, color = theme.mutedColor)
        DraftText(draft, "wireguard_overrides.allowed_ips", enabled, onChange, hint = commaHint, singleLine = false)
        DraftText(draft, "wireguard_overrides.mtu", enabled, onChange, number = true)
        DraftText(draft, "wireguard_overrides.keepalive_seconds", enabled, onChange, number = true)
        DraftText(draft, "wireguard_overrides.reserved", enabled, onChange)
        DraftText(draft, "wireguard_overrides.dns", enabled, onChange, hint = commaHint, singleLine = false)
    }
}

@Composable
private fun HostHttpHeadersEditor(draft: HostDraft, enabled: Boolean, onChange: (HostDraft) -> Unit) {
    val theme = LocalThemeState.current
    Column(Modifier.fillMaxWidth().testTag("host_editor_http_headers"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.host_editor_http_headers), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = theme.inkColor)
            HostEditorSmallIconButton(
                icon = AppIcon.Add, label = stringResource(R.string.host_editor_http_header_add),
                enabled = enabled && draft.httpHeadersSupported, tag = "host_editor_http_header_add",
                onClick = { onChange(draft.withHttpHeaders(draft.httpHeaders + HostHttpHeader("", ""))) }
            )
        }
        if (!draft.httpHeadersSupported) {
            Text(stringResource(R.string.host_editor_http_headers_unsupported), fontSize = DsFont.Body, color = theme.mutedColor)
        } else {
            Text(stringResource(R.string.host_editor_http_headers_hint), fontSize = DsFont.Body, color = theme.mutedColor)
            draft.httpHeaders.forEachIndexed { index, header ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.host_editor_http_header_number, index + 1), Modifier.weight(1f),
                        fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
                    HostEditorSmallIconButton(
                        icon = AppIcon.Close, label = stringResource(R.string.host_editor_http_header_remove, index + 1),
                        enabled = enabled, tag = "host_editor_http_header_remove_$index",
                        onClick = { onChange(draft.withHttpHeaders(draft.httpHeaders.filterIndexed { i, _ -> i != index })) }
                    )
                }
                HostEditorTextField(
                    label = stringResource(R.string.host_editor_http_header_name, index + 1), value = header.name,
                    enabled = enabled, tag = "host_editor_http_header_name_$index", technical = true,
                    onChange = { value -> onChange(draft.withHttpHeaders(draft.httpHeaders.toMutableList().also { it[index] = header.copy(name = value) })) }
                )
                HostEditorTextField(
                    label = stringResource(R.string.host_editor_http_header_value, index + 1), value = header.value,
                    enabled = enabled, tag = "host_editor_http_header_value_$index", technical = true,
                    onChange = { value -> onChange(draft.withHttpHeaders(draft.httpHeaders.toMutableList().also { it[index] = header.copy(value = value) })) }
                )
            }
        }
    }
}

@Composable
private fun MuxClientFields(draft: HostDraft, client: String, enabled: Boolean, onChange: (HostDraft) -> Unit) {
    val prefix = "mux_settings.$client"
    val theme = LocalThemeState.current
    Text(
        stringResource(if (client == "clash") R.string.host_editor_clash_mux else R.string.host_editor_sing_mux),
        fontWeight = FontWeight.SemiBold, color = theme.inkColor
    )
    DraftMuxSwitch(draft, "$prefix.enable", enabled, onChange)
    DraftSelect(draft, "$prefix.protocol", enabled, onChange, listOf("smux", "yamux", "h2mux").map { HostEditorChoice(it, it) })
    DraftText(draft, "$prefix.max_connections", enabled, onChange, number = true)
    DraftText(draft, "$prefix.min_streams", enabled, onChange, number = true)
    DraftText(draft, "$prefix.max_streams", enabled, onChange, number = true)
    DraftSwitch(draft, "$prefix.padding", enabled, onChange)
    if (client == "clash") {
        DraftSwitch(draft, "$prefix.statistic", enabled, onChange)
        DraftSwitch(draft, "$prefix.only_tcp", enabled, onChange)
    }
}

@Composable
internal fun DraftText(
    draft: HostDraft,
    key: String,
    enabled: Boolean,
    onChange: (HostDraft) -> Unit,
    hint: String = "",
    singleLine: Boolean = true,
    number: Boolean = false,
    normalizeDigits: Boolean = number,
    help: String? = null,
    customVariables: Boolean = false
) {
    HostEditorTextField(
        label = stringResource(hostEditorFieldLabel(key)),
        value = draft.field(key),
        onChange = { onChange(draft.withField(key, if (normalizeDigits) normalizePersianDigits(it) else it)) },
        enabled = enabled,
        hint = hint,
        singleLine = singleLine,
        // The panel accepts signed values for some transport and mux settings.
        keyboardType = if (number) KeyboardType.Ascii else KeyboardType.Text,
        tag = "host_editor_field_$key",
        technical = true, help = help, customVariables = customVariables
    )
}

@Composable
private fun DraftMuxSwitch(draft: HostDraft, key: String, enabled: Boolean, onChange: (HostDraft) -> Unit) {
    SettingsSwitchRow(
        title = stringResource(hostEditorFieldLabel(key)),
        checked = draft.field(key) == "true", enabled = enabled,
        onChange = { onChange(draft.withMuxEnabled(key, it)) }
    )
}

@Composable
internal fun DraftSwitch(
    draft: HostDraft,
    key: String,
    enabled: Boolean,
    onChange: (HostDraft) -> Unit,
    subtitle: String? = null
) {
    SettingsSwitchRow(
        title = stringResource(hostEditorFieldLabel(key)), subtitle = subtitle,
        checked = draft.field(key) == "true", enabled = enabled,
        onChange = { onChange(draft.withField(key, it.toString())) }
    )
}

@Composable
internal fun DraftSelect(
    draft: HostDraft,
    key: String,
    enabled: Boolean,
    onChange: (HostDraft) -> Unit,
    choices: List<HostEditorChoice>
) {
    HostEditorSelect(
        label = stringResource(hostEditorFieldLabel(key)), value = draft.field(key),
        choices = choices, enabled = enabled, tag = "host_editor_field_$key",
        onChange = { onChange(draft.withField(key, it)) }
    )
}

@Composable
private fun HostAlpnFilter(draft: HostDraft, enabled: Boolean, onChange: (HostDraft) -> Unit) {
    val theme = LocalThemeState.current
    val selected = hostStringValues(draft.field("alpn"))
    val values = (listOf("h3", "h2", "http/1.1") + selected).distinct()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.host_editor_alpn), fontSize = DsFont.BodyLg, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
        values.forEach { value ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(value = value in selected, enabled = enabled, role = Role.Checkbox) { checked ->
                        val next = if (checked) selected + value else selected.filterNot { it == value }
                        onChange(draft.withField("alpn", next.joinToString(", ")))
                    }.testTag("host_editor_alpn_$value"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CheckboxGlyph(selected = value in selected)
                Text(value, color = theme.inkColor, fontSize = DsFont.BodyLg)
            }
        }
    }
}
