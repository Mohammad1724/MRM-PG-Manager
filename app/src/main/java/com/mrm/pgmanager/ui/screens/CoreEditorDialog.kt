package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.canonicalCoreConfig
import com.mrm.pgmanager.data.api.coreTagCanRoundTrip
import com.mrm.pgmanager.data.model.CoreType
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGChoiceDialogFrame
import com.mrm.pgmanager.ui.components.PGChoiceOption
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.PGSingleChoiceDialog
import com.mrm.pgmanager.ui.components.PGStartAlign
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.designsystem.DsFont
import org.json.JSONObject
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * ویرایشگرِ کور — حالا صفحهٔ تمام‌صفحه است (ماکاپِ تأییدشدهٔ کاربر، ۲۰۲۶-۱۱-۳۰):
 * فرمِ فراداده این‌جا می‌ماند و کانفیگ فقط یک کارتِ خلاصه است با دو دکمه که
 * ویرایشگرِ بصری و ویرایشگرِ JSON را هر کدام در صفحهٔ تمام‌صفحهٔ خودشان باز
 * می‌کنند (CoreConfigPages.kt). عنوان و فوتر ثابت‌اند و فرم مستقل اسکرول می‌شود.
 */
@Composable
internal fun CoreEditorDialog(
    initial: PanelCore,
    draft: CoreEditorDraft,
    saving: Boolean,
    error: String?,
    availableTags: List<String>?,
    tagsLoading: Boolean = false,
    onDraftChange: (CoreEditorDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    initialInboundTag: String? = null,
    onOpenRealityScan: () -> Unit = {}
) {
    val theme = LocalThemeState.current
    val creating = initial.id == 0
    val title = stringResource(if (creating) R.string.core_create_title else R.string.core_edit_title)
    val name = draft.name
    val type = draft.type
    val exclude = draft.exclude
    val fallbacks = draft.fallbacks
    var attempted by rememberSaveable(initial.id) { mutableStateOf(false) }
    var discardConfirmation by rememberSaveable(initial.id) { mutableStateOf(false) }
    var picker by rememberSaveable(initial.id) { mutableStateOf<String?>(null) }
    var section by rememberSaveable(initial.id) { mutableStateOf(0) }
    var editingItem by remember(initial.id) {
        mutableStateOf(
            initialInboundTag?.let { tag ->
                val idx = inboundIndexOf(draft.config, tag)
                if (idx >= 0) CoreEditingItem(0, idx) else null
            }
        )
    }
    var jsonOpen by rememberSaveable(initial.id) { mutableStateOf(false) }
    var logPicker by rememberSaveable(initial.id) { mutableStateOf(false) }
    val dirty = draft.isDirty(initial)
    fun requestDismiss() {
        if (saving) return
        if (dirty) discardConfirmation = true else onDismiss()
    }

    // An untouched config is the server's own — it never blocks a metadata-only save.
    // Only a config the user actually edited (or a new core's) is validated here.
    val configEdited = creating || draft.configChanged(initial)
    val validationMessage = if (!attempted) null else when {
        draft.nameError() == CoreNameError.EMPTY -> stringResource(R.string.err_core_name)
        draft.nameError() == CoreNameError.TOO_LONG -> stringResource(R.string.err_core_name_length)
        configEdited && draft.configError() == CoreConfigError.INVALID -> stringResource(R.string.core_config_invalid)
        configEdited && draft.configError() == CoreConfigError.EMPTY -> stringResource(R.string.core_config_empty)
        draft.tagsTooLong() -> stringResource(R.string.err_core_tags_length)
        draft.hasUnstorableTags() -> stringResource(R.string.err_core_tags_storage)
        draft.wireGuardHasTags() -> stringResource(R.string.err_core_wg_tags)
        else -> null
    }
    val displayedError = error ?: validationMessage
    val allTags = remember(availableTags, initial, exclude, fallbacks) {
        (availableTags.orEmpty() + initial.excludeInboundTags + initial.fallbacksInboundTags + exclude + fallbacks).distinct()
    }
    // The panel ignores null on update and v5.5.1 implements Xray and WireGuard.
    // A new core picks its type explicitly; there is no stored null to preserve.
    val typeOptions = if (creating) listOf(CoreType.XRAY, CoreType.WG)
        else ((if (initial.type == null) listOf("") else emptyList()) +
            listOf(CoreType.XRAY, CoreType.WG) + listOfNotNull(initial.type)).distinct()
    val wireGuard = type == CoreType.WG
    val currentLogLevel = remember(draft.config) {
        runCatching { JSONObject(draft.config).optJSONObject("log")?.optString("loglevel") }
            .getOrNull()?.ifBlank { "warning" } ?: "warning"
    }

    // صفحهٔ رویی در درختِ خودِ اکتیویتی است، نه پنجرهٔ دیالوگ: پنجره‌های
    // تمام‌صفحه روی گوشیِ کاربر از قابِ نمایش بلندتر می‌شدند و فوتر زیرِ لبه
    // می‌افتاد (اینست و پدینگِ ثابت هم درستش نکرد)؛ صفحه‌های روییِ خودِ اپ
    // (لاگ‌ها، تنظیماتِ پنل) همین الگو را دارند و درست‌اند (بازبینیِ کاربر).
    androidx.activity.compose.BackHandler(
        enabled = com.mrm.pgmanager.ui.components.LocalPageActive.current
    ) { requestDismiss() }
    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    Box(
        Modifier.fillMaxSize().background(theme.dialogBgColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
            .imePadding().paneTitle(title).testTag("core_editor_window")
    ) {
                var footerHeightPx by remember { mutableIntStateOf(0) }
                val footerHeight = with(LocalDensity.current) { footerHeightPx.toDp() }
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("core_editor_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = DsFont.Title,
                            fontWeight = FontWeight.Bold, color = theme.inkColor)
                        HostEditorSmallIconButton(
                            icon = AppIcon.Close, label = stringResource(R.string.cd_close), enabled = !saving,
                            tag = "core_editor_close", onClick = ::requestDismiss
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // نام و نوع کنارِ هم — فرمِ کور کوتاه‌تر می‌شود (مرحلهٔ ۳).
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HostEditorTextField(
                                label = stringResource(R.string.core_name), value = name,
                                onChange = { onDraftChange(draft.copy(name = it)) }, enabled = !saving,
                                hint = stringResource(R.string.core_name_hint), tag = "core_editor_name",
                                modifier = Modifier.weight(1f)
                            )
                            HostEditorPickerField(
                                label = stringResource(R.string.core_type), value = coreTypeLabel(type), enabled = !saving,
                                tag = "core_editor_type", expanded = picker == "type",
                                modifier = Modifier.weight(1f), onClick = { picker = "type" }
                            )
                        }
                        Text(stringResource(R.string.core_type_conversion_hint), fontSize = DsFont.Body, color = theme.mutedColor)
                    }
                    if (!wireGuard) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            PGTabBar(
                                labels = listOf(
                                    stringResource(R.string.ce_sec_inbounds),
                                    stringResource(R.string.ce_sec_outbounds),
                                    stringResource(R.string.ce_sec_routing),
                                    stringResource(R.string.ce_sec_balancers),
                                    stringResource(R.string.ce_sec_dns),
                                    stringResource(R.string.ce_sec_bindings),
                                    stringResource(R.string.ce_sec_api),
                                    stringResource(R.string.ce_sec_advanced)
                                ),
                                selectedIndex = section,
                                onSelect = { section = it },
                                compact = true,
                                singleRow = true,
                                modifier = Modifier.testTag("core_editor_tabs")
                            )
                        }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                            .testTag("core_editor_scroll").padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // تب‌های ویرایشگر عینِ پنل (Inbounds اول)؛ «اتصال‌ها»
                        // همان انتخابِ تگ‌های مستثنی/فالبکِ پنل است.
                        if (wireGuard) {
                            Text(stringResource(R.string.core_visual_wg_hint), fontSize = DsFont.Body, color = theme.mutedColor)
                            CoreBindingsContent(
                                draft = draft, saving = saving, tagsLoading = tagsLoading,
                                availableTags = availableTags, picker = picker,
                                onPickerChange = { picker = it }, wireGuard = true
                            )
                            CoreAdvancedContent(
                                draft = draft, creating = creating, saving = saving,
                                logLevel = currentLogLevel,
                                onLogLevelClick = { logPicker = true },
                                onDraftChange = onDraftChange,
                                onOpenJson = { jsonOpen = true }
                            )
                        } else {
                            when (section) {
                                0 -> CoreInboundsTab(
                                    configJson = draft.config, enabled = !saving,
                                    onChange = { onDraftChange(draft.copy(config = it)) },
                                    onEditItem = { editingItem = CoreEditingItem(0, it) },
                                    onOpenScan = onOpenRealityScan
                                )
                                1 -> CoreOutboundsTab(
                                    configJson = draft.config, enabled = !saving,
                                    onChange = { onDraftChange(draft.copy(config = it)) },
                                    onEditItem = { editingItem = CoreEditingItem(1, it) }
                                )
                                2 -> CoreRoutingTab(
                                    configJson = draft.config, enabled = !saving,
                                    onChange = { onDraftChange(draft.copy(config = it)) },
                                    onEditItem = { editingItem = CoreEditingItem(2, it) }
                                )
                                3 -> CoreBalancersTab(
                                    configJson = draft.config, enabled = !saving,
                                    onChange = { onDraftChange(draft.copy(config = it)) },
                                    onEditItem = { editingItem = CoreEditingItem(3, it) }
                                )
                                4 -> CoreDnsTab(
                                    configJson = draft.config, enabled = !saving,
                                    onChange = { onDraftChange(draft.copy(config = it)) },
                                    onEditObject = { editingItem = CoreEditingItem(4, it) }
                                )
                                5 -> CoreBindingsContent(
                                    draft = draft, saving = saving, tagsLoading = tagsLoading,
                                    availableTags = availableTags, picker = picker,
                                    onPickerChange = { picker = it }
                                )
                                6 -> CoreApiTab(
                                    configJson = draft.config, enabled = !saving,
                                    onChange = { onDraftChange(draft.copy(config = it)) }
                                )
                                else -> CoreAdvancedContent(
                                    draft = draft, creating = creating, saving = saving,
                                    logLevel = currentLogLevel,
                                    onLogLevelClick = { logPicker = true },
                                    onDraftChange = onDraftChange,
                                    onOpenJson = { jsonOpen = true }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(footerHeight))
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(theme.dialogBgColor)
                        .onSizeChanged { footerHeightPx = it.height }.testTag("core_editor_footer")
                ) {
                    displayedError?.let {
                        Text(
                            it, modifier = Modifier.fillMaxWidth().heightIn(max = 80.dp)
                                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite }.testTag("core_editor_error"),
                            fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold,
                            color = Color(WcagContrast.forTextOn(DsSemantic.Danger.toArgb(), theme.dialogBgColor.toArgb()))
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.mrm.pgmanager.ui.components.PGTextButton(
                            stringResource(R.string.cancel), onClick = ::requestDismiss,
                            modifier = Modifier.weight(1f).testTag("core_editor_cancel"), enabled = !saving
                        )
                        PGPrimaryButton(
                            stringResource(if (creating) R.string.core_create_title else R.string.save_changes),
                            onClick = {
                                attempted = true
                                if (draft.nameError() == null && (!configEdited || draft.configError() == null) &&
                                    !draft.tagsTooLong() &&
                                    !draft.hasUnstorableTags() && !draft.wireGuardHasTags()) onSave()
                            },
                            modifier = Modifier.weight(1f).testTag("core_editor_save"), icon = null,
                            enabled = !saving && dirty, loading = saving
                        )
                    }
                }
            }

    // صفحهٔ ویرایشِ آیتمِ انتخاب‌شده — در سطحِ تابع رندر می‌شود تا تمام‌صفحه
    // روی خودِ ویرایشگر بنشیند، نه داخلِ ستونِ اسکرول.
    editingItem?.let { editing ->
        val item = remember(draft.config, editing.section, editing.index) {
            configItemAt(draft.config, editing.section, editing.index)
        }
        if (item != null) {
            // نگهبانِ دورانداختنِ صفحهٔ آیتم (عینِ پنل): عکسِ فوریِ آیتم لحظهٔ
            // بازشدن گرفته می‌شود — کلیدِ remember فقط بخش/ایندکس است تا با
            // ویرایش‌ها تازه نشود. بستنِ آیتمِ تغییریافته اول تأیید می‌خواهد و
            // با تأیید، عکسِ فوری برمی‌گردد (ویرایشِ زنده روی درفت نشسته است).
            val itemSnapshot = remember(editing.section, editing.index) { item.toString() }
            var itemDiscardConfirm by remember(editing.section, editing.index) { mutableStateOf(false) }
            val closeItem = { editingItem = null }
            val itemIsDirty: () -> Boolean = {
                canonicalCoreConfig(item.toString()) != canonicalCoreConfig(itemSnapshot)
            }
            val guardedClose: () -> Unit = {
                if (itemIsDirty()) {
                    itemDiscardConfirm = true
                } else {
                    closeItem()
                }
            }
            val deleteItem = {
                onDraftChange(
                    draft.copy(
                        config = if (editing.section == 4) configRemoveDnsServer(draft.config, editing.index)
                        else configRemoveItem(draft.config, editing.section, editing.index)
                    )
                )
                editingItem = null
            }
            val editItem: ((JSONObject) -> Unit) -> Unit = { edit ->
                onDraftChange(
                    draft.copy(
                        config = if (editing.section == 4) configEditDnsServer(draft.config, editing.index, edit)
                        else configEditItem(draft.config, editing.section, editing.index, edit)
                    )
                )
            }
            when (editing.section) {
                0 -> CoreInboundEditorSheet(
                    item, name, !saving, editItem, deleteItem, guardedClose,
                    isDirty = itemIsDirty,
                    onDirtyDismiss = { itemDiscardConfirm = true },
                    onOpenScan = onOpenRealityScan
                )
                1 -> CoreOutboundEditorPage(
                    item, name, !saving,
                    remember(draft.config) { inboundTagsOf(draft.config) },
                    remember(draft.config) { outboundTagsOf(draft.config) },
                    editItem, deleteItem, guardedClose
                )
                2 -> CoreRoutingRuleEditorPage(item, name, !saving, remember(draft.config) { outboundTagsOf(draft.config) }, editItem, deleteItem, guardedClose)
                3 -> CoreBalancerEditorPage(item, name, !saving, editItem, deleteItem, guardedClose)
                4 -> CoreDnsObjectEditorPage(item, name, !saving, editItem, deleteItem, guardedClose)
            }
            if (itemDiscardConfirm) {
                ConfirmActionDialog(
                    title = stringResource(R.string.host_editor_discard_title),
                    message = stringResource(R.string.core_editor_discard_message),
                    confirmLabel = stringResource(R.string.host_editor_discard),
                    danger = true,
                    onDismiss = { itemDiscardConfirm = false },
                    onConfirm = {
                        editItem { target ->
                            val keys = target.keys().asSequence().toList()
                            keys.forEach { target.remove(it) }
                            val snapshot = JSONObject(itemSnapshot)
                            snapshot.keys().forEach { key -> target.put(key, snapshot.get(key)) }
                        }
                        itemDiscardConfirm = false
                        closeItem()
                    }
                )
            }
        }
    }
    if (jsonOpen) {
        CoreConfigJsonPage(
            coreName = name,
            configJson = draft.config,
            enabled = !saving,
            onApply = { onDraftChange(draft.copy(config = it)) },
            onClose = { jsonOpen = false }
        )
    }
    if (logPicker) {
        PGSingleChoiceDialog(
            title = stringResource(R.string.ce_log_level), searchLabel = stringResource(R.string.search),
            choices = listOf("debug", "info", "warning", "error", "none").map { PGChoiceOption(it, it) },
            selected = currentLogLevel,
            onDismiss = { logPicker = false },
            onSelect = { level ->
                val copy = JSONObject(draft.config)
                val log = copy.optJSONObject("log") ?: JSONObject()
                log.put("loglevel", level)
                copy.put("log", log)
                onDraftChange(draft.copy(config = copy.toString(2)))
                logPicker = false
            },
            tag = "core_editor_log_picker"
        )
    }
    if (discardConfirmation) {
        ConfirmActionDialog(
            title = stringResource(R.string.host_editor_discard_title),
            message = stringResource(R.string.core_editor_discard_message),
            confirmLabel = stringResource(R.string.host_editor_discard),
            danger = true,
            onDismiss = { discardConfirmation = false },
            onConfirm = { discardConfirmation = false; onDismiss() }
        )
    }
    if (picker == "type") {
        PGSingleChoiceDialog(
            title = stringResource(R.string.core_type), searchLabel = stringResource(R.string.core_search_type),
            choices = typeOptions.map { PGChoiceOption(it, coreTypeLabel(it)) }, selected = type,
            onDismiss = { picker = null }, onSelect = { onDraftChange(draft.copy(type = it)); picker = null },
            tag = "core_editor_type_picker"
        )
    }
    if (picker == "exclude" || picker == "fallbacks") {
        val editingExclude = picker == "exclude"
        CoreTagSelectorDialog(
            title = stringResource(if (editingExclude) R.string.core_exclude_tags else R.string.core_fallback_tags),
            tags = if (wireGuard || availableTags == null) (if (editingExclude) exclude else fallbacks).toList() else allTags,
            selected = if (editingExclude) exclude else fallbacks,
            onDismiss = { picker = null },
            onToggle = { tag ->
                if (editingExclude) onDraftChange(draft.copy(exclude = if (tag in exclude) exclude - tag else exclude + tag))
                else onDraftChange(draft.copy(fallbacks = if (tag in fallbacks) fallbacks - tag else fallbacks + tag))
            }
        )
    }
}


/** Each checkbox has a single accessible 48dp target; selections apply immediately. */
@Composable
internal fun CoreTagSelectorDialog(
    title: String,
    tags: List<String>,
    selected: Set<String>,
    onDismiss: () -> Unit,
    onToggle: (String) -> Unit
) {
    val theme = LocalThemeState.current
    var query by rememberSaveable(title) { mutableStateOf("") }
    val filtered = remember(tags, query) { tags.distinct().filter { it.contains(query.trim(), ignoreCase = true) } }
    PGChoiceDialogFrame(
        title = title, searchLabel = stringResource(R.string.core_search_tags), query = query,
        onQueryChange = { query = it }, onDismiss = onDismiss, tag = "core_editor_tag_picker",
        headerAction = {
            HostEditorSmallIconButton(AppIcon.Close, stringResource(R.string.cd_close), true,
                "core_editor_tag_picker_close", onDismiss)
        }
    ) {
        if (filtered.isEmpty()) {
            Text(stringResource(if (tags.isEmpty()) R.string.core_no_tags else R.string.no_results),
                modifier = Modifier.padding(8.dp), fontSize = DsFont.BodyLg, color = theme.mutedColor)
        } else {
            LazyColumn(Modifier.weight(1f, fill = false).testTag("core_editor_tag_picker_list")) {
                items(filtered, key = { it }) { tag ->
                    val checked = tag in selected
                    val storable = coreTagCanRoundTrip(tag)
                    val canToggle = storable || checked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = checked, enabled = canToggle, role = Role.Checkbox, onValueChange = { onToggle(tag) })
                            .testTag("core_editor_tag_option_$tag").padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            val label = when {
                                tag.isEmpty() -> stringResource(R.string.core_empty_tag)
                                tag.isBlank() -> stringResource(R.string.core_whitespace_tag)
                                else -> tag
                            }
                            Text(label, fontSize = DsFont.Base, color = theme.inkColor, textAlign = PGStartAlign())
                            if (!storable) {
                                Text(stringResource(R.string.core_tag_unstorable), fontSize = DsFont.Body, color = theme.mutedColor)
                            }
                        }
                        // مربعِ تیکِ خودِ اپ (CheckboxIcon) — چک‌باکسِ استوکِ
                        // متریال با رنگ‌های پیش‌فرضش از زبانِ بصریِ اپ بیرون بود.
                        com.mrm.pgmanager.ui.dialogs.CheckboxIcon(
                            selected = checked,
                            onToggle = { if (canToggle) onToggle(tag) },
                            modifier = if (canToggle) Modifier else Modifier.alpha(0.4f)
                        )
                    }
                }
            }
        }
        PGSecondaryButton(stringResource(R.string.action_done), onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().testTag("core_editor_tag_picker_done"))
    }
}

/** تبِ «پیشرفته» عینِ پنل: سطحِ لاگ + حضورِ بخش‌های دیگر + JSONِ کامل + ری‌استارتِ نودها. */
@Composable
private fun CoreAdvancedContent(
    draft: CoreEditorDraft,
    creating: Boolean,
    saving: Boolean,
    logLevel: String,
    onLogLevelClick: () -> Unit,
    onDraftChange: (CoreEditorDraft) -> Unit,
    onOpenJson: () -> Unit
) {
    val theme = LocalThemeState.current
    HostEditorPickerField(
        label = stringResource(R.string.ce_log_level), value = logLevel, enabled = !saving,
        tag = "core_editor_log_level", expanded = false, onClick = onLogLevelClick
    )
    val topKeys = remember(draft.config) {
        runCatching {
            val obj = JSONObject(draft.config)
            val keys = mutableListOf<String>()
            val iter = obj.keys()
            while (iter.hasNext()) keys.add(iter.next())
            keys
        }.getOrDefault(emptyList())
    }
    if (topKeys.isNotEmpty()) {
        Text(
            topKeys.joinToString(" · "),
            fontSize = DsFont.Caption, color = theme.mutedColor
        )
    }
    if (!creating) {
        SettingsSwitchRow(
            title = stringResource(R.string.core_restart_nodes),
            subtitle = stringResource(R.string.core_restart_nodes_hint),
            checked = draft.restartNodes, enabled = !saving,
            onChange = { onDraftChange(draft.copy(restartNodes = it)) }
        )
    }
    PGSecondaryButton(
        stringResource(R.string.core_open_json),
        onClick = onOpenJson,
        modifier = Modifier.fillMaxWidth(),
        enabled = !saving
    )
    Text(
        stringResource(R.string.core_editor_scope_hint), fontSize = DsFont.Body, color = theme.mutedColor,
        modifier = Modifier.testTag("core_editor_scope_hint")
    )
}

/** تبِ «اتصال‌ها» عینِ پنل: انتخابِ تگ‌های اینباندِ مستثنی و فالبک. */
@Composable
private fun CoreBindingsContent(
    draft: CoreEditorDraft,
    saving: Boolean,
    tagsLoading: Boolean,
    availableTags: List<String>?,
    picker: String?,
    onPickerChange: (String?) -> Unit,
    wireGuard: Boolean = false
) {
    val theme = LocalThemeState.current
    val exclude = draft.exclude
    val fallbacks = draft.fallbacks
    HostEditorPickerField(
        label = stringResource(R.string.core_exclude_tags),
        value = stringResource(R.string.selected_count, exclude.size),
        enabled = !saving && !tagsLoading && (availableTags != null || exclude.isNotEmpty()) &&
            (!wireGuard || exclude.isNotEmpty()),
        tag = "core_editor_exclude", expanded = picker == "exclude", onClick = { onPickerChange("exclude") }
    )
    HostEditorPickerField(
        label = stringResource(R.string.core_fallback_tags),
        value = stringResource(R.string.selected_count, fallbacks.size),
        enabled = !saving && !tagsLoading && (availableTags != null || fallbacks.isNotEmpty()) &&
            (!wireGuard || fallbacks.isNotEmpty()),
        tag = "core_editor_fallbacks", expanded = picker == "fallbacks", onClick = { onPickerChange("fallbacks") }
    )
    if (draft.hasUnstorableTags()) {
        Text(stringResource(R.string.err_core_tags_storage), fontSize = DsFont.Body, color = theme.mutedColor)
    }
    if (tagsLoading) {
        Text(
            stringResource(R.string.core_tags_loading), fontSize = DsFont.Body, color = theme.mutedColor,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("core_editor_tags_loading")
        )
    } else if (availableTags == null) {
        Text(
            stringResource(R.string.core_tags_unavailable), fontSize = DsFont.Body, color = theme.mutedColor,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("core_editor_tags_error")
        )
    }
}
