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
    enabled: Boolean = true,
    compact: Boolean = false
) {
    val theme = LocalThemeState.current
    val canResetUsage = com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage")
    val templateResets = template.resetUsages == true
    val toggleEnabled = enabled && !templateResets && canResetUsage
    if (compact) {
        // Compact form (approved mockup): one switch row. The status
        // caption only appears when the switch is locked, so the
        // reason is stated exactly where it cannot be changed.
        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(DsRadius.Md)
                    .semantics(mergeDescendants = true) {}
                    .toggleable(
                        value = templateResets || (resetUsage && canResetUsage),
                        enabled = toggleEnabled,
                        role = Role.Switch
                    ) { onResetUsageChange(it) }
                    .padding(horizontal = DsSpacing.Mid),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
            ) {
                Text(
                    stringResource(R.string.bt_reset_usage_toggle),
                    fontSize = DsFont.Body, lineHeight = DsFont.Body * 1.2f, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (toggleEnabled || templateResets) theme.inkColor else theme.mutedColor,
                    modifier = Modifier.weight(1f)
                )
                PGSwitch(checked = templateResets || (resetUsage && canResetUsage), enabled = toggleEnabled || templateResets)
            }
            // No status caption while the toggle is on/unlocked — it
            // only wasted a line. The lock reason stays for the one
            // case the admin cannot change: no reset permission.
            if (!canResetUsage && !templateResets) Text(
                stringResource(R.string.bt_reset_usage_no_permission),
                color = theme.dangerTextColor, fontSize = DsFont.Caption,
                modifier = Modifier.padding(horizontal = DsSpacing.Mid)
            )
        }
        return
    }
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
    // Follow the admin's drag order from the Templates page (stored
    // locally; the panel has no template-order endpoint).
    val dialogContext = androidx.compose.ui.platform.LocalContext.current
    val orderedTemplates = remember(templates) {
        val store = SessionStore(dialogContext)
        val active = store.read()
        if (active == null) templates
        else templates.inStoredTemplateOrder(store.readTemplateOrder(active))
    }
    val memory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val draft = draftKey?.let { memory.bucket(it) }
    val templateState: MutableState<Int?> = if (draft != null)
        draft.retain("template") { mutableStateOf<Int?>(orderedTemplates.firstOrNull()?.id) }
    else remember { mutableStateOf<Int?>(orderedTemplates.firstOrNull()?.id) }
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
    LaunchedEffect(orderedTemplates, isLoading, loadFailed) {
        if (!isLoading && !loadFailed) {
            selectedTemplateId = reconciledTemplateSelection(selectedTemplateId, orderedTemplates)
        }
    }
    val applyEnabled = templateSelectionUsable(selectedTemplateId, orderedTemplates, isLoading, loadFailed) &&
        !saving && !saveBlocked
    val dismiss: () -> Unit = { if (!saving) { draftKey?.let { memory.forget(it) }; onDismiss() } }
    var formError by remember { mutableStateOf<String?>(null) }
    // The optional note starts collapsed; a retained draft note opens
    // expanded so it is never hidden from the admin who wrote it.
    var noteExpanded by remember { mutableStateOf(note.isNotBlank()) }

    // Approved Design 2: a centred popup dialog, not a sheet.
    // Compact rows with a volume badge; every template is visible
    // in the dialog flow — no small inner scroll box. Only when
    // there are many templates does the middle of the dialog scroll
    // as a whole, with the footer pinned below it. Dismissal is
    // vetoed while an apply is saving (see dismiss).
    AppDialog(
        onDismissRequest = dismiss,
        paneTitle = stringResource(R.string.bt_title, selectedCount)
    ) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 600.dp)
                    .clip(DsRadius.Xxl)
                    .background(theme.dialogBgColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                    .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Md)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    Text(stringResource(R.string.bt_sheet_title), fontSize = DsFont.BaseLg, lineHeight = DsFont.BaseLg * 1.2f, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
                    Text(stringResource(R.string.bt_selected_count, selectedCount), fontSize = DsFont.Caption, lineHeight = DsFont.Caption * 1.2f, color = theme.mutedColor)
                }
                Spacer(Modifier.height(DsSpacing.Sm))

                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                val templatesState: BulkApplyTemplatesState = when {
                    isLoading -> BulkApplyTemplatesState.Loading
                    loadFailed -> BulkApplyTemplatesState.Failed
                    orderedTemplates.any { it.isDisabled != true } ->
                        BulkApplyTemplatesState.Content(orderedTemplates.filter { it.isDisabled != true })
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
                    modifier = Modifier.heightIn(min = 52.dp).semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    }
                ) {
                    MrmBusyIndicator(color = theme.accentIconColor, size = 13.dp, strokeWidth = 2.dp)
                    Text(stringResource(R.string.bt_loading), fontSize = DsFont.Caption, color = theme.mutedColor)
                }
                BulkApplyTemplatesState.Failed -> Text(
                    stringResource(R.string.bt_load_failed),
                    fontSize = DsFont.Caption, color = theme.dangerTextColor,
                    modifier = Modifier.heightIn(min = 52.dp).semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    }
                )
                is BulkApplyTemplatesState.Content -> {
                    Column(Modifier.fillMaxWidth()) {
                        currentTemplates.templates.forEachIndexed { index, t ->
                            val sel = selectedTemplateId == t.id
                            // Exactly 48dp, content centred: the old
                            // min-height row let the tall Persian line
                            // box inflate it with empty space below.
                            Box(Modifier.fillMaxWidth().height(48.dp)) {
                            Row(
                                Modifier.fillMaxSize()
                                    .semantics { selected = sel }
                                    .clickable(role = Role.RadioButton) { if (!saving) selectedTemplateId = t.id }
                                    .primarySurface(theme, sel, DsRadius.Md, idle = Color.Transparent)
                                    .padding(horizontal = DsSpacing.Mid),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                            ) {
                                // Honest volume badge: the real limit,
                                // infinity only when details are known
                                // and there is no limit, and no badge
                                // for read_simple entries (unknown).
                                if (t.detailsKnown) {
                                    Box(
                                        Modifier.clip(DsRadius.Sm)
                                            .background(if (sel) theme.onPrimary.copy(alpha = 0.22f) else theme.searchBgColor)
                                            .padding(horizontal = DsSpacing.Sm, vertical = DsSpacing.Xxs)
                                    ) {
                                        Text(
                                            t.dataLimit?.takeIf { it > 0 }?.let { formatBytes(it) } ?: "\u221e",
                                            fontSize = DsFont.Caption, lineHeight = DsFont.Caption * 1.2f,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (sel) theme.onPrimary else theme.inkColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Text(
                                    t.name, fontSize = DsFont.Body, lineHeight = DsFont.Body * 1.2f,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (sel) theme.onPrimary else theme.inkColor,
                                    modifier = Modifier.weight(1f)
                                )
                                if (sel) RoundedAppIcon(AppIcon.Check, contentDescription = stringResource(R.string.bt_selected), tint = theme.onPrimary, size = 16.dp)
                            }
                            if (!sel && index < currentTemplates.templates.lastIndex) Box(
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                    .padding(horizontal = DsSpacing.Mid).height(DsBorder.Hairline)
                                    .background(theme.borderColor)
                            )
                            }
                        }
                    }
                }
                BulkApplyTemplatesState.Empty -> Text(
                    stringResource(R.string.bt_none),
                    fontSize = DsFont.Caption, color = theme.dangerTextColor,
                    modifier = Modifier.heightIn(min = 52.dp).semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                    }
                )
                }
                }

                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
                // Reset toggle and the optional-note button share one
                // 48dp row — the old separate note row was cut off
                // above the footer. A written note tints the icon.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val picked = orderedTemplates.firstOrNull { it.id == selectedTemplateId && it.isDisabled != true }
                    if (picked != null) {
                        Box(Modifier.weight(1f)) {
                            TemplateResetUsageOption(
                                template = picked,
                                resetUsage = resetUsage,
                                onResetUsageChange = { resetUsage = it },
                                enabled = !saving,
                                compact = true
                            )
                        }
                    } else Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(48.dp).clip(DsRadius.Md)
                            .semantics { selected = noteExpanded }
                            .clickable(enabled = !saving, role = Role.Button) { noteExpanded = !noteExpanded },
                        contentAlignment = Alignment.Center
                    ) {
                        RoundedAppIcon(
                            AppIcon.Note,
                            contentDescription = stringResource(R.string.bt_note_hint),
                            tint = if (note.isNotBlank()) theme.accentIconColor else theme.mutedColor,
                            size = 18.dp
                        )
                    }
                }
                DsAccordionContent(expanded = noteExpanded) {
                    CompactGlassField(value = note, onValueChange = { if (!saving) note = it }, placeholder = stringResource(R.string.bt_note_hint), label = stringResource(R.string.ue_note), leading = "", keyboardType = androidx.compose.ui.text.input.KeyboardType.Text)
                }

                saveError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }
                formError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }
                }

                Spacer(Modifier.height(DsSpacing.Sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                    PGSecondaryButton(stringResource(R.string.bt_cancel), onClick = dismiss, enabled = !saving, modifier = Modifier.weight(1f))
                    val pickFirstMsg = stringResource(R.string.bt_pick_first)
                    PGPrimaryButton(stringResource(R.string.bt_apply), enabled = applyEnabled, loading = saving, adorned = false, modifier = Modifier.weight(1f), onClick = {
                        val picked = orderedTemplates.firstOrNull { it.id == selectedTemplateId }
                        if (!templateSelectionUsable(selectedTemplateId, orderedTemplates, isLoading, loadFailed) || picked == null) {
                            formError = pickFirstMsg
                        } else onApply(
                            picked,
                            note,
                            resetUsage && com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage")
                        )
                    })
                }
            }
        }
    }
}
