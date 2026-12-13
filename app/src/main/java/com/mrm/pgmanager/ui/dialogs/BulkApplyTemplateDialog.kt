package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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

@Composable
fun BulkApplyTemplateDialog(
    templates: List<UserTemplateItem>,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onApply: (templateId: Int, note: String) -> Unit,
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
    var selectedTemplateId by templateState
    var note by noteState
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

    AppDialog(onDismissRequest = dismiss) {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            Box(
                Modifier.fillMaxWidth().paneTitle(stringResource(R.string.bt_title, selectedCount)).padding(horizontal = DsSpacing.Lg).clip(GlassShape).background(theme.dialogBgColor).border(BorderStroke(1.dp, theme.borderColor), GlassShape).padding(DsSpacing.Xxxl)
            ) {
            Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Screen)) {
                Text(stringResource(R.string.bt_title, selectedCount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
                Text(stringResource(R.string.bt_subtitle, selectedCount), color = theme.mutedColor, fontSize = DsFont.BodyLg)
                // Overwrite disclosure naming the picked template: this
                // replaces limits/expiry/groups/etc., it does not add to
                // them. Shown before Apply, not after.
                templates.firstOrNull { it.id == selectedTemplateId && it.isDisabled != true }?.let { picked ->
                    Text(
                        stringResource(R.string.bt_overwrite_warning, picked.name),
                        color = theme.warningTextColor,
                        fontSize = DsFont.Caption,
                        fontWeight = FontWeight.Medium
                    )
                }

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
                    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm), modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                        currentTemplates.templates.forEach { t ->
                            val sel = selectedTemplateId == t.id
                            // ردیف انتخاب تمپلت: انتخاب‌شده = پرکنندهٔ اصلیِ تم + متنِ روی آن، بقیه = کاشی خاکستری.
                            Box(
                                Modifier.padding(vertical = 2.dp).fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).clickable(role = Role.Button) { if (!saving) selectedTemplateId = t.id }
                                    .primarySurface(theme, sel, DsRadius.Md, idle = theme.searchBgColor, idleBorder = theme.borderColor, idleBorderWidth = 1.dp)
                                    .padding(horizontal = DsSpacing.Lg),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.name, fontSize = DsFont.Body, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Bold, color = if (sel) theme.onPrimary else theme.inkColor)
                                    if (sel) Text(stringResource(R.string.bt_selected), fontSize = DsFont.Caption, color = theme.onPrimary, fontWeight = FontWeight.Bold)
                                }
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

                CompactGlassField(value = note, onValueChange = { if (!saving) note = it }, placeholder = stringResource(R.string.bt_note_hint), label = stringResource(R.string.ue_note), leading = "", keyboardType = androidx.compose.ui.text.input.KeyboardType.Text)

                saveError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }
                formError?.let { Text(it, color = theme.dangerTextColor, fontSize = DsFont.Caption) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                    PGSecondaryButton(stringResource(R.string.bt_cancel), onClick = dismiss, enabled = !saving, modifier = Modifier.weight(1f))
                    val pickFirstMsg = stringResource(R.string.bt_pick_first)
                    // بی‌وزن تا متنِ دکمه بریده نشود؛ «لغو» باقیِ جا را می‌گیرد.
                    PGPrimaryButton(stringResource(R.string.bt_apply), enabled = applyEnabled, loading = saving, onClick = {
                        val picked = selectedTemplateId
                        if (!templateSelectionUsable(picked, templates, isLoading, loadFailed) || picked == null) {
                            formError = pickFirstMsg
                        } else onApply(picked, note)
                    })
                }
            }
        }
      }
    }
}