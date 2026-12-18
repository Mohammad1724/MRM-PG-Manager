package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.ui.screens.reconciledTemplateSelection
import com.mrm.pgmanager.ui.screens.templateSelectionUsable
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.*
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.*
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.*
import com.mrm.pgmanager.utils.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.LocalDate

/** Bulk-apply template list state for the shared crossfade. */
private sealed interface BulkApplyTemplatesState {
    data object Loading : BulkApplyTemplatesState
    data object Failed : BulkApplyTemplatesState
    data object Empty : BulkApplyTemplatesState
    data class Content(val templates: List<UserTemplateItem>) : BulkApplyTemplatesState
}

/**
 * Explicit reset-usage disclosure for a picked template, shared by the
 * apply dialog and the editor's template tab. The panel resets usage
 * only when the template's own «Reset usage when applied»
 * (`reset_usages`) is on, so the status line says which case this
 * template is (unknown when the panel did not report it) and the
 * toggle — default on — asks the app to reset usage itself after
 * applying. When the template already resets, the toggle is locked
 * on: turning it off could not keep the usage, and claiming
 * otherwise would be a lie. Without the reset-usage permission the
 * toggle is locked off with the reason stated, instead of failing
 * after the template has already landed.
 */
@Composable
internal fun TemplateResetUsageOption(
    template: UserTemplateItem,
    resetUsage: Boolean,
    onResetUsageChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    val canResetUsage = com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage")
    val templateResets = template.resetUsages == true
    val toggleEnabled = enabled && !templateResets && canResetUsage
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
        // One compact row: the honest reset state is the caption under
        // the toggle label, not a separate paragraph above it.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                .semantics(mergeDescendants = true) {}
                .toggleable(
                    value = templateResets || (resetUsage && canResetUsage),
                    enabled = toggleEnabled,
                    role = Role.Checkbox
                ) { onResetUsageChange(it) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
        ) {
            CheckboxGlyph(selected = templateResets || (resetUsage && canResetUsage))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                Text(
                    stringResource(R.string.bt_reset_usage_toggle),
                    fontSize = DsFont.Body,
                    color = if (toggleEnabled || templateResets) theme.inkColor else theme.mutedColor
                )
                Text(
                    stringResource(
                        when (template.resetUsages) {
                            true -> R.string.bt_reset_usage_status_on
                            false -> R.string.bt_reset_usage_status_off
                            null -> R.string.bt_reset_usage_status_unknown
                        }
                    ),
                    color = if (templateResets) theme.mutedColor else theme.warningTextColor,
                    fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (!templateResets && !canResetUsage) Text(
            stringResource(R.string.bt_reset_usage_no_permission),
            color = theme.dangerTextColor,
            fontSize = DsFont.Caption
        )
    }
}

@Composable
fun BulkApplyTemplateDialog(
    templates: List<UserTemplateItem>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onApply: (template: UserTemplateItem, note: String, resetUsage: Boolean) -> Unit,
    isLoading: Boolean = false,
    loadFailed: Boolean = false,
    saving: Boolean = false,
    saveError: String? = null,
    saveBlocked: Boolean = false,
    draftKey: String? = null
) {
    val theme = LocalThemeState.current
    val memory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val draft = draftKey?.let { memory.bucket(it) }
    val templateState: MutableState<Int?> = if (draft != null)
        draft.retain("template") { mutableStateOf<Int?>(templates.firstOrNull()?.id) }
    else remember { mutableStateOf<Int?>(templates.firstOrNull()?.id) }
    val noteState: MutableState<String> = if (draft != null)
        draft.retain("note") { mutableStateOf("") }
    else remember { mutableStateOf("") }
    // Renewal expectation: applying a template resets used traffic
    // unless the admin explicitly turns this off.
    val resetUsageState: MutableState<Boolean> = if (draft != null)
        draft.retain("resetUsage") { mutableStateOf(true) }
    else remember { mutableStateOf(true) }
    var selectedTemplateId by templateState
    var note by noteState
    var resetUsage by resetUsageState
    // The selection is created before templates load (empty list) and may be
    // retained across opens after the template was deleted. Reconcile it
    // against every fresh list so Apply never targets a stale/empty pick.
    LaunchedEffect(templates, isLoading, loadFailed) {
        if (!isLoading && !loadFailed) {
            selectedTemplateId = reconciledTemplateSelection(selectedTemplateId, templates)
        }
    }
    val applyEnabled = templateSelectionUsable(selectedTemplateId, templates, isLoading, loadFailed) &&
        !saving && !saveBlocked
    val dismiss: () -> Unit = { if (!saving) { draftKey?.let { memory.forget(it) }; onDismiss() } }
    var formError by remember { mutableStateOf<String?>(null) }
    // The optional note starts collapsed; a retained draft note opens
    // expanded so it is never hidden from the admin who wrote it.
    var noteExpanded by remember { mutableStateOf(note.isNotBlank()) }

    AppDialog(onDismissRequest = dismiss) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Box(
                Modifier.fillMaxWidth().paneTitle(stringResource(R.string.bt_title, selectedCount)).padding(horizontal = DsSpacing.Lg).clip(GlassShape).background(theme.dialogBgColor).border(BorderStroke(1.dp, theme.borderColor), GlassShape).padding(DsSpacing.Dialog)
            ) {
            // Scrollable: at large font scales Apply must stay reachable.
            // Padding/spacing/title match the neighbouring bulk dialogs.
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
            ) {
                Text(stringResource(R.string.bt_title, selectedCount), fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)

                val templatesState: BulkApplyTemplatesState = when {
                    isLoading -> BulkApplyTemplatesState.Loading
                    loadFailed -> BulkApplyTemplatesState.Failed
                    // Disabled templates cannot be applied (panel rejects
                    // them); simple read_simple entries have no flag and pass.
                    templates.any { it.isDisabled != true } ->
                        BulkApplyTemplatesState.Content(templates.filter { it.isDisabled != true })
                    else -> BulkApplyTemplatesState.Empty
                }
                DsStateCrossfade(
                    state = templatesState,
                    label = "bulkApplyTemplates",
                    contentKey = { it::class }
                ) { currentTemplates ->
                when (currentTemplates) {
                BulkApplyTemplatesState.Loading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md),
                    modifier = Modifier.semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    }
                ) {
                    MrmBusyIndicator(color = theme.accentIconColor, size = 13.dp, strokeWidth = 2.dp)
                    Text(stringResource(R.string.bt_loading), fontSize = DsFont.Caption, color = theme.mutedColor)
                }
                BulkApplyTemplatesState.Failed -> Text(
                    stringResource(R.string.bt_load_failed),
                    fontSize = DsFont.Caption, color = theme.dangerTextColor,
                    modifier = Modifier.semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    }
                )
                is BulkApplyTemplatesState.Content -> {
                    // One grouped surface, compact 48dp rows: the picked
                    // row takes the theme's primary fill plus a check,
                    // the rest stay flat inside the group.
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 168.dp).clip(DsRadius.Md)
                            .background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                            .verticalScroll(rememberScrollState())
                    ) {
                        currentTemplates.templates.forEachIndexed { index, t ->
                            val sel = selectedTemplateId == t.id
                            if (index > 0) Box(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Mid).height(DsBorder.Hairline).background(theme.borderColor))
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .semantics { selected = sel }
                                    .clickable(role = Role.RadioButton) { if (!saving) selectedTemplateId = t.id }
                                    .primarySurface(theme, sel, DsRadius.Md, idle = Color.Transparent)
                                    .padding(horizontal = DsSpacing.Mid),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                Text(
                                    t.name, fontSize = DsFont.Body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (sel) theme.onPrimary else theme.inkColor,
                                    modifier = Modifier.weight(1f)
                                )
                                if (sel) RoundedAppIcon(AppIcon.Check, contentDescription = stringResource(R.string.bt_selected), tint = theme.onPrimary, size = 16.dp)
                            }
                        }
                    }
                }
                BulkApplyTemplatesState.Empty -> Text(
                    stringResource(R.string.bt_none),
                    fontSize = DsFont.Caption, color = theme.dangerTextColor,
                    modifier = Modifier.semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    }
                )
                }
                }

                // Overwrite disclosure naming the picked template: this
                // replaces limits/expiry/groups/etc., it does not add to
                // them. One short line, shown before Apply, not after.
                templates.firstOrNull { it.id == selectedTemplateId && it.isDisabled != true }?.let { picked ->
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        Text(
                            stringResource(R.string.bt_overwrite_warning, picked.name),
                            color = theme.warningTextColor,
                            fontSize = DsFont.Caption,
                            fontWeight = FontWeight.Medium
                        )
                        TemplateResetUsageOption(
                            template = picked,
                            resetUsage = resetUsage,
                            onResetUsageChange = { resetUsage = it },
                            enabled = !saving
                        )
                    }
                }

                // Optional note behind a compact toggle row; a written
                // note stays visible as the row's summary when collapsed.
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
                            .clickable(enabled = !saving, role = Role.Button) { noteExpanded = !noteExpanded }
                            .padding(horizontal = DsSpacing.Mid),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                    ) {
                        RoundedAppIcon(AppIcon.Note, tint = theme.mutedColor, size = 16.dp)
                        Text(
                            if (note.isNotBlank() && !noteExpanded) note else stringResource(R.string.bt_note_hint),
                            fontSize = DsFont.Body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (note.isNotBlank() && !noteExpanded) theme.inkColor else theme.mutedColor,
                            modifier = Modifier.weight(1f)
                        )
                        RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 16.dp, modifier = Modifier.dsChevronRotation(noteExpanded))
                    }
                    DsAccordionContent(expanded = noteExpanded) {
                        CompactGlassField(value = note, onValueChange = { if (!saving) note = it }, placeholder = stringResource(R.string.bt_note_hint), label = stringResource(R.string.ue_note), leading = "", keyboardType = androidx.compose.ui.text.input.KeyboardType.Text)
                    }
                }

                saveError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }
                formError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    PGSecondaryButton(stringResource(R.string.bt_cancel), onClick = dismiss, enabled = !saving, modifier = Modifier.weight(1f))
                    val pickFirstMsg = stringResource(R.string.bt_pick_first)
                    // Standard equal-weight footer, like the neighbouring
                    // bulk dialogs; plain (unadorned) confirm variant.
                    PGPrimaryButton(stringResource(R.string.bt_apply), enabled = applyEnabled, loading = saving, adorned = false, modifier = Modifier.weight(1f), onClick = {
                        val picked = templates.firstOrNull { it.id == selectedTemplateId }
                        if (!templateSelectionUsable(selectedTemplateId, templates, isLoading, loadFailed) || picked == null) {
                            formError = pickFirstMsg
                        } else onApply(
                            picked,
                            note,
                            // Locked-off without the permission (see
                            // TemplateResetUsageOption): never promise
                            // a reset the panel would refuse.
                            resetUsage && com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage")
                        )
                    })
                }
            }
        }
      }
    }
}