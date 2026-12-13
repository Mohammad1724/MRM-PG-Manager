package com.mrm.pgmanager.ui.screens
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.PanelSupport
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.ApiKeyQuotaConflictException
import com.mrm.pgmanager.data.api.ApiKeyQuotaUnsupportedException
import com.mrm.pgmanager.data.api.ApiKeyWriteUnconfirmedException
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.CreatedApiKey
import com.mrm.pgmanager.data.model.ApiKeyQuota
import com.mrm.pgmanager.data.model.PanelApiKey
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGBadge
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.dialogs.CheckboxIcon
import com.mrm.pgmanager.ui.components.PGTextButton
import com.mrm.pgmanager.ui.components.SelectionBarOverlay
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.dialogs.ChipSelector
import com.mrm.pgmanager.ui.dialogs.CompactGlassField
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.dsStateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import com.mrm.pgmanager.utils.DateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * **کلیدهای API** — ساخت/چرخش/غیرفعال‌سازی/حذفِ کلیدهای پنل.
 *
 * ### چرا این صفحه ارزشِ یک صفحهٔ کامل را دارد
 * ورودِ اپ با کلیدِ API تنها راهی است که توکن هر ۲۴ ساعت نمی‌میرد، پس ورکرِ
 * مانیتورینگ و ویجت با آن زنده می‌مانند. تا امروز ساختنِ کلید فقط در پنلِ وب ممکن
 * بود و ادمینی که فقط گوشی داشت، مانیتورینگش یک روز پس از نصب خاموش می‌شد.
 *
 * ### قراردادهایی که از پنل می‌آیند
 *  • متنِ کاملِ کلید **فقط یک‌بار** (در پاسخِ ساخت یا چرخش) برمی‌گردد؛ در اپ
 *    ذخیره نمی‌شود و بعد از بستنِ دیالوگ فقط `api_key_trimmed` می‌ماند.
 *  • `POST …/{id}/revoke` در واقع **چرخش** است: همان کلید با متنِ تازه، و کلیدِ
 *    قبلی بی‌درنگ باطل می‌شود. برای خاموش‌کردن از `PATCH status=disabled` استفاده
 *    می‌کنیم و برای «دیگر هیچ‌وقت کار نکند» از حذف.
 *  • مجوزها جدا هستند (`api_keys.read/create/update/delete`) و هر اکشن با همان
 *    گیت می‌شود؛ ۴۰۳ پنل هم با `detail` خودش نشان داده می‌شود.
 */
@Composable
fun ApiKeysScreen(
    session: Session,
    onBack: (() -> Unit)?,
    onModalOpenChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val theme = LocalThemeState.current
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val sectionMemory = memory.bucket("panel-api-keys")
    val scope = sectionMemory.scope

    val cacheKey = remember(session) { PanelCache.apiKeysKey(session) }
    val canRead = AdminAccess.canFor(session, "api_keys", "read")
    var keys by sectionMemory.retain("keys") {
        mutableStateOf(if (canRead) PanelCache.get<List<PanelApiKey>>(cacheKey) ?: emptyList() else emptyList())
    }
    var loading by sectionMemory.retain("loading") {
        mutableStateOf(canRead && PanelCache.get<List<PanelApiKey>>(cacheKey) == null)
    }
    var loadError by sectionMemory.retain("loadError") { mutableStateOf<String?>(null) }
    var refreshing by sectionMemory.retain("refreshing") { mutableStateOf(false) }
    var loadRequest by sectionMemory.retain("loadRequest") { mutableStateOf(0L) }
    var banner by sectionMemory.retain("banner") { mutableStateOf<String?>(null) }
    var toast by sectionMemory.retain("toast") { mutableStateOf<String?>(null) }
    var busyId by sectionMemory.retain("busyId") { mutableStateOf<Int?>(null) }

    var creating by sectionMemory.retain("creating") { mutableStateOf(false) }
    // One-time secret: never retained in SessionMemory, and leaving the
    // section (pager neighbour / unmount) clears any shown reveal.
    var revealed by remember { mutableStateOf<CreatedApiKey?>(null) }
    val pageActive = com.mrm.pgmanager.ui.components.LocalPageActive.current
    LaunchedEffect(pageActive) { if (!pageActive) revealed = null }
    var rotating by sectionMemory.retain("rotating") { mutableStateOf<PanelApiKey?>(null) }
    var deleting by sectionMemory.retain("deleting") { mutableStateOf<PanelApiKey?>(null) }
    var editingQuota by sectionMemory.retain("editingQuota") { mutableStateOf<PanelApiKey?>(null) }
    var query by sectionMemory.retain("query") { mutableStateOf("") }
    var selectedIds by sectionMemory.retain("selectedIds") { mutableStateOf<Set<Int>>(emptySet()) }
    var bulkDeleting by sectionMemory.retain("bulkDeleting") { mutableStateOf(false) }
    var bulkBusy by sectionMemory.retain("bulkBusy") { mutableStateOf(false) }
    var rotateBusy by sectionMemory.retain("rotateBusy") { mutableStateOf(false) }
    var totalKeys by sectionMemory.retain("totalKeys") { mutableStateOf(0) }
    var loadingMore by sectionMemory.retain("loadingMore") { mutableStateOf(false) }

    val canCreate = AdminAccess.canFor(session, "api_keys", "create")
    val canUpdate = canRead && AdminAccess.canFor(session, "api_keys", "update")
    val canDelete = canRead && AdminAccess.canFor(session, "api_keys", "delete")

    // Retained action dialogs must not outlive their permission: revoking
    // delete/update unmounts and clears them instead of leaving a confirm
    // that can only fail (or resurrect when permission returns).
    LaunchedEffect(canDelete, canUpdate) {
        if (!canDelete) {
            rotating = null; deleting = null; bulkDeleting = false
            selectedIds = emptySet()
        }
        if (!canUpdate) editingQuota = null
    }
    // Rotation in flight (and the one-time reveal after it) locks shell
    // navigation: leaving mid-rotate would lose the only copy of the new
    // secret, since the old one is already invalidated.
    val secretLock = rotateBusy || revealed != null
    LaunchedEffect(secretLock) { onModalOpenChange(secretLock) }
    DisposableEffect(Unit) { onDispose { onModalOpenChange(false) } }

    val msgRotated = stringResource(R.string.ak_rotated)
    val msgDeleted = stringResource(R.string.ak_deleted)
    val msgEnabled = stringResource(R.string.ak_enabled_msg)
    val msgDisabled = stringResource(R.string.ak_disabled_msg)
    val msgQuotaSaved = stringResource(R.string.ak_quota_saved)
    val filtered = keys.filter { key ->
        query.isBlank() || key.name.contains(query, ignoreCase = true) ||
            key.trimmed.contains(query, ignoreCase = true) ||
            key.note.orEmpty().contains(query, ignoreCase = true)
    }
    // انتخاب فقط روی کلیدهای موجود می‌ماند (پس از بازخوانی/حذف).
    // Prune against the full list, not the search-filtered one: searching
    // must not destroy a selection made outside the current query.
    LaunchedEffect(keys, canDelete) { selectedIds = if (canDelete) selectedIds intersect keys.map { it.id }.toSet() else emptySet() }

    fun keyError(error: Throwable): String = when (error) {
        is ApiKeyQuotaConflictException -> context.getString(R.string.ak_quota_conflict)
        is ApiKeyQuotaUnsupportedException -> context.getString(R.string.ak_quota_unavailable)
        is ApiKeyWriteUnconfirmedException -> context.getString(R.string.ak_write_unconfirmed)
        else -> ApiErrorMapper.friendly(context, error)
    }

    suspend fun load() {
        if (!AdminAccess.canFor(session, "api_keys", "read")) return
        val request = ++loadRequest
        refreshing = true
        try {
            val result = PanelApi.apiKeysPage(session)
            currentCoroutineContext().ensureActive()
            if (request == loadRequest && AdminAccess.canFor(session, "api_keys", "read")) {
                keys = result.keys
                totalKeys = result.total
                loadError = null
                banner = null
                PanelCache.put(cacheKey, result.keys)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            if (request == loadRequest && AdminAccess.canFor(session, "api_keys", "read")) {
                val kind = ApiErrorMapper.kindOf(error)
                if (kind == ApiErrorKind.FORBIDDEN || kind == ApiErrorKind.UNAUTHORIZED) {
                    keys = emptyList(); totalKeys = 0
                    PanelCache.invalidate(cacheKey)
                }
                val message = ApiErrorMapper.friendly(context, error)
                loadError = message
                if (keys.isNotEmpty()) banner = message
            }
        } finally {
            if (request == loadRequest) { loading = false; refreshing = false }
        }
    }

    suspend fun loadMore() {
        if (loadingMore || !AdminAccess.canFor(session, "api_keys", "read")) return
        if (keys.size >= totalKeys) return
        loadingMore = true
        try {
            val result = PanelApi.apiKeysPage(session, offset = keys.size)
            currentCoroutineContext().ensureActive()
            if (AdminAccess.canFor(session, "api_keys", "read")) {
                val known = keys.map { it.id }.toSet()
                keys = keys + result.keys.filter { it.id !in known }
                totalKeys = maxOf(result.total, keys.size)
                PanelCache.put(cacheKey, keys)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            if (AdminAccess.canFor(session, "api_keys", "read")) {
                banner = ApiErrorMapper.friendly(context, error)
            }
        } finally {
            loadingMore = false
        }
    }

    LaunchedEffect(session, canRead) {
        loadRequest++
        if (!canRead) {
            keys = emptyList(); totalKeys = 0; selectedIds = emptySet()
            refreshing = false; loading = false; banner = null; loadError = null
            PanelCache.invalidate(cacheKey)
        } else if (!PanelCache.isFresh(cacheKey)) load()
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2200)
            toast = null
        }
    }

    fun toggle(key: PanelApiKey) {
        if (!AdminAccess.canFor(session, "api_keys", "update")) return
        busyId = key.id
        scope.launch {
            if (!AdminAccess.canFor(session, "api_keys", "update")) {
                busyId = null
                return@launch
            }
            runCatching { PanelApi.setApiKeyDisabled(session, key.id, disabled = key.isEnabled) }
                .onSuccess {
                    currentCoroutineContext().ensureActive()
                    if (AdminAccess.canFor(session, "api_keys", "read")) {
                        toast = if (key.isEnabled) msgDisabled else msgEnabled
                        load()
                    }
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    if (AdminAccess.canFor(session, "api_keys", "read")) banner = ApiErrorMapper.friendly(context, it)
                }
            busyId = null
        }
    }

    // در حالتِ خالی دکمهٔ ساختِ خودِ حالتِ خالی تنها مسیرِ ساخت است؛ دکمهٔ +
    // سربرگ آن‌جا تکراری می‌شود و پنهان می‌ماند (در بارگذاری/خطا/فهرستِ
    // غیرخالی سربرگ تنها مسیر است).
    val emptyStateCreate = canCreate && keys.isEmpty() && !loading && loadError == null
    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    RegisterSectionRefresh(
        refreshing = refreshing,
        onRefresh = if (canRead) ({ scope.launch { load() } }) else null
    )
    Column(Modifier.fillMaxSize().background(theme.backgroundColor)
        .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())) {
        if (!embedded) PGPageHeader(title = stringResource(R.string.ak_title),
            subtitle = stringResource(R.string.ak_subtitle), onBack = onBack, compact = true,
            modifier = Modifier.padding(horizontal = DsSpacing.Screen))
        Box(Modifier.fillMaxSize()) {
            val intro = if (filtered.isNotEmpty()) rememberListIntro() else null
            InfraScrollableContent(listTag = "panel_api_keys_list", refreshing = refreshing,
                onRefresh = if (canRead) ({ scope.launch { load() } }) else null, header = {
                    Column(Modifier.fillMaxWidth()) {
                        AnimatedInfraBanner(text = toast, success = true, bottomSpacing = DsSpacing.Mid)
                        AnimatedInfraBanner(text = banner, success = false, bottomSpacing = DsSpacing.Mid) { banner = null }
                        AnimatedInfraBanner(
                            text = if (canRead && totalKeys > keys.size)
                                stringResource(R.string.ak_list_truncated_fmt, keys.size, totalKeys) else null,
                            success = false, bottomSpacing = DsSpacing.Mid
                        )
                        if (canRead && (keys.isNotEmpty() || (canCreate && !emptyStateCreate))) InfraSearchRow(
                            query = query, onQueryChange = { query = it },
                            placeholder = stringResource(R.string.search_cd),
                            showSearch = keys.isNotEmpty(),
                            onAdd = if (canCreate && !emptyStateCreate) ({ creating = true }) else null,
                            addLabel = stringResource(R.string.ak_create)
                        )
                    }
                }) {
                when {
                    !canRead -> item("permission") {
                        MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.err_forbidden_panel),
                            subtitle = stringResource(R.string.common_forbidden_hint), icon = AppIcon.Lock) {
                            if (canCreate) PGPrimaryButton(stringResource(R.string.ak_create),
                                onClick = { creating = true }, icon = AppIcon.Add)
                        }
                    }
                    loading && keys.isEmpty() -> item("loading") { InfraSkeletonRows(modifier = dsStateItem()) }
                    loadError != null && keys.isEmpty() -> item("error") {
                        MrmErrorState(modifier = dsStateItem(), onRetry = { scope.launch { loading = true; load() } }, message = loadError)
                    }
                    keys.isEmpty() -> item("empty") {
                        MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.ak_empty), subtitle = stringResource(R.string.ak_empty_hint), icon = AppIcon.Key) {
                            if (canCreate) PGPrimaryButton(stringResource(R.string.ak_create),
                                onClick = { creating = true }, icon = AppIcon.Add)
                        }
                    }
                    filtered.isEmpty() -> item("no_results") {
                        MrmEmptyState(modifier = dsStateItem(), title = stringResource(R.string.no_results), subtitle = stringResource(R.string.no_results_hint), icon = AppIcon.Search) {
                            PGTextButton(stringResource(R.string.clear_search), onClick = { query = "" })
                        }
                    }
                    else -> itemsIndexed(filtered, key = { _, key -> key.id }) { index, key ->
                        Box(dsAnimateItem().listIntro(requireNotNull(intro), index)) {
                            ApiKeyRow(
                                key = key,
                                busy = busyId == key.id || bulkBusy,
                                selected = if (canDelete) key.id in selectedIds else null,
                                onToggleSelected = {
                                    selectedIds = if (key.id in selectedIds)
                                        selectedIds - key.id else selectedIds + key.id
                                },
                                selectionEnabled = !bulkBusy,
                                canUpdate = canUpdate,
                                canDelete = canDelete,
                                bulkBusy = bulkBusy,
                                onToggle = { toggle(key) },
                                onRotate = { rotating = key },
                                onDelete = { deleting = key },
                                onEditQuota = { editingQuota = key }
                            )
                        }
                    }
                }
                if (canRead && keys.isNotEmpty() && keys.size < totalKeys) {
                    item("load_more") {
                        PGSecondaryButton(
                            text = stringResource(
                                if (loadingMore) R.string.ak_loading_more else R.string.ak_load_more
                            ),
                            onClick = { scope.launch { loadMore() } },
                            enabled = !loadingMore,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            SelectionBarOverlay(visible = canDelete && selectedIds.isNotEmpty()) {
            InfraBulkBar(
            count = selectedIds.size,
            busy = bulkBusy,
            allSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds },
            onSelectAllToggle = {
                val visible = filtered.map { it.id }.toSet()
                selectedIds = if (visible.isNotEmpty() && visible.all { it in selectedIds })
                    selectedIds - visible else selectedIds + visible
            },
            onClose = { selectedIds = emptySet() },
            actions = listOf(
                InfraBulkAction(
                    stringResource(R.string.ak_delete), AppIcon.Delete,
                    stringResource(R.string.cc_delete), danger = true
                ) { bulkDeleting = true }
            ),
            modifier = Modifier
        )
        }
        }
    }

    // ── ساخت
    if (creating) CreateApiKeyDialog(
        // Empty list: capability cannot be proven from a key, so derive it
        // from the panel version (unknown version stays tolerant, a known
        // pre-5.5.1 panel hides the fields).
        quotaSupported = keys.any { it.supportsRequestLimits } ||
            (keys.isEmpty() && PanelSupport.supportsCurrentFeatures),
        onDismiss = { memory.forget("panel-api-key-create"); creating = false },
        // نامِ پارامتر `onCreate` نبود: با `override fun onCreate(savedInstanceState)`
        // اکتیویتی هم‌نام می‌شد و ابزارِ `kt-lambdaargs` این فراخوانی را با آن امضا
        // مقایسه می‌کرد؛ نامِ یکتا هم خواناست هم تله را برمی‌دارد.
        submit = { name, note, days, quota, onResult ->
            scope.launch {
                if (!AdminAccess.canFor(session, "api_keys", "create")) {
                    onResult(context.getString(R.string.err_forbidden_panel), false)
                    return@launch
                }
                runCatching { PanelApi.createApiKey(session, name, note, days, quota) }
                    .onSuccess {
                        currentCoroutineContext().ensureActive()
                        memory.forget("panel-api-key-create")
                        creating = false
                        // The secret exists only in this response; reveal it
                        // even if read permission was revoked mid-create.
                        revealed = it
                        if (AdminAccess.canFor(session, "api_keys", "read")) load()
                    }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        onResult(keyError(e), ApiErrorMapper.kindOf(e) == ApiErrorKind.WRITE_UNCONFIRMED)
                    }
            }
        }
    )

    editingQuota?.let { target ->
        ApiKeyQuotaDialog(
            key = target,
            onDismiss = { editingQuota = null },
            onSave = { quota, onError ->
                scope.launch {
                    if (!AdminAccess.canFor(session, "api_keys", "update")) {
                        onError(context.getString(R.string.err_forbidden_panel), false)
                        return@launch
                    }
                    runCatching { PanelApi.updateApiKeyQuota(session, target, quota) }
                        .onSuccess {
                            currentCoroutineContext().ensureActive()
                            editingQuota = null
                            toast = msgQuotaSaved
                            if (AdminAccess.canFor(session, "api_keys", "read")) load()
                        }
                        .onFailure {
                            if (it is CancellationException) throw it
                            onError(keyError(it), ApiErrorMapper.kindOf(it) == ApiErrorKind.WRITE_UNCONFIRMED)
                        }
                }
            }
        )
    }

    // ── نمایشِ یک‌بارهٔ متنِ کلید (پس از ساخت یا چرخش)
    // قابِ دیالوگ اینجا است و محتوا بیرون (`ApiKeyRevealContent`)، تا همان محتوا در
    // تستِ Compose بدونِ `Dialog` رندر شود: در Robolectric پنجرهٔ دیالوگ هرگز idle
    // گزارش نمی‌کند و `performClick` روی دکمهٔ بازکردنش کلاس را ۶۰ ثانیه می‌خواباند
    // (`docs/CI.md` §۳).
    revealed?.let { fresh ->
        AppDialog(onDismissRequest = { revealed = null }, paneTitle = stringResource(R.string.ak_reveal_title)) {
            // The full API key is a secret; protect this dialog's own window as well.
            com.mrm.pgmanager.ui.designsystem.SecureContent {
                ApiKeyRevealContent(fresh = fresh, onDismiss = { revealed = null })
            }
        }
    }

    // ── چرخش
    rotating?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.ak_revoke_title),
            message = stringResource(R.string.ak_rotate_confirm, target.name),
            confirmLabel = stringResource(R.string.ak_rotate),
            onDismiss = { rotating = null },
            onConfirm = {
                rotating = null
                if (rotateBusy) return@ConfirmActionDialog
                rotateBusy = true
                busyId = target.id
                scope.launch {
                    if (!AdminAccess.canFor(session, "api_keys", "delete")) {
                        busyId = null; rotateBusy = false
                        return@launch
                    }
                    runCatching { PanelApi.rotateApiKey(session, target.id) }
                        .onSuccess {
                            currentCoroutineContext().ensureActive()
                            // Same one-time secret rule as create: always reveal.
                            toast = msgRotated
                            revealed = it
                            if (AdminAccess.canFor(session, "api_keys", "read")) load()
                        }
                        .onFailure {
                            if (it is CancellationException) throw it
                            if (AdminAccess.canFor(session, "api_keys", "read")) banner = keyError(it)
                        }
                    busyId = null
                    rotateBusy = false
                }
            }
        )
    }

    // ── حذف
    deleting?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.ak_delete),
            message = stringResource(R.string.ak_delete_confirm, target.name),
            confirmLabel = stringResource(R.string.ak_delete),
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                busyId = target.id
                scope.launch {
                    if (!AdminAccess.canFor(session, "api_keys", "delete")) {
                        busyId = null
                        return@launch
                    }
                    runCatching { PanelApi.deleteApiKey(session, target.id) }
                        .onSuccess {
                            currentCoroutineContext().ensureActive()
                            if (AdminAccess.canFor(session, "api_keys", "read")) { toast = msgDeleted; load() }
                        }
                        .onFailure {
                            if (it is CancellationException) throw it
                            if (AdminAccess.canFor(session, "api_keys", "read")) banner = ApiErrorMapper.friendly(context, it)
                        }
                    busyId = null
                }
            }
        )
    }

    // ── حذفِ گروهی
    if (bulkDeleting) {
        ConfirmActionDialog(
            title = stringResource(R.string.ak_bulk_delete_title),
            message = stringResource(R.string.ak_bulk_delete_confirm, selectedIds.size) +
                infraBulkPreview(keys.filter { it.id in selectedIds }.map { it.name }),
            confirmLabel = stringResource(R.string.ak_delete),
            danger = true,
            onDismiss = { bulkDeleting = false },
            onConfirm = {
                bulkDeleting = false
                if (bulkBusy) return@ConfirmActionDialog
                bulkBusy = true
                val ids = selectedIds.toList()
                scope.launch {
                    if (!AdminAccess.canFor(session, "api_keys", "delete")) {
                        bulkBusy = false
                        return@launch
                    }
                    runCatching { PanelApi.bulkDeleteApiKeys(session, ids) }
                        .onSuccess { count ->
                            currentCoroutineContext().ensureActive()
                            selectedIds = selectedIds - ids.toSet()
                            toast = context.getString(R.string.ak_bulk_deleted, count)
                            if (AdminAccess.canFor(session, "api_keys", "read")) load()
                        }
                        .onFailure {
                            if (it is CancellationException) throw it
                            if (AdminAccess.canFor(session, "api_keys", "read")) banner = keyError(it)
                        }
                    bulkBusy = false
                }
            }
        )
    }
}

/**
 * بدنهٔ دیالوگِ «یک‌بار نمایش» — عمداً بیرونِ `Dialog` زندگی می‌کند تا همین گره‌ها در
 * `ApiKeyRevealContentTest` آزموده شوند.
 *
 * دو قرارداد اینجا نباید جابه‌جا شود: متنِ کاملِ کلید فقط همین‌جا دیده می‌شود
 * (پنل بعد از بستنِ این دیالوگ دیگر `api_key` کامل را نمی‌دهد — فهرست فقط
 * `api_key_trimed` است) و «کپی» همان `SettingsInfoRow` خودش است، نه دکمهٔ جدا.
 */
@Composable
internal fun ApiKeyRevealContent(fresh: CreatedApiKey, onDismiss: () -> Unit) {
    val theme = LocalThemeState.current
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Xxl).background(theme.dialogBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
            .padding(DsSpacing.Dialog),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        Text(
            stringResource(R.string.ak_reveal_title), fontSize = DsFont.Headline,
            fontWeight = FontWeight.ExtraBold, color = theme.inkColor
        )
        Text(
            stringResource(R.string.ak_reveal_hint), fontSize = DsFont.Caption, color = theme.mutedColor
        )
        AnimatedInfraBanner(
            text = if (!fresh.requestLimitConfirmed)
                stringResource(R.string.ak_quota_not_confirmed) else null,
            success = false
        )
        // Inheritance is never silent: a fresh/rotated key that carries
        // every admin permission says so at reveal time too.
        if (fresh.item.inheritPermissions) {
            Text(
                stringResource(R.string.ak_reveal_inherit_warning),
                fontSize = DsFont.Caption, color = theme.dangerTextColor
            )
        }
        // Full key, wrapped (never ellipsised), with show/hide and a
        // sensitive-marked copy: this is the only time it exists.
        var shown by remember(fresh.key) { mutableStateOf(true) }
        val context = LocalContext.current
        val copiedLabel = stringResource(R.string.copied)
        Column(
            Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Mid),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            Text(fresh.item.name, fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Bold)
            MrmText(
                if (shown) fresh.key else "••••••••••••••••",
                fontSize = DsFont.Body, fontWeight = FontWeight.Bold, isTechnical = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGTextButton(
                    stringResource(if (shown) R.string.common_hide else R.string.common_show),
                    onClick = { shown = !shown }
                )
                PGTextButton(stringResource(R.string.ud_copy), onClick = {
                    com.mrm.pgmanager.utils.copySensitiveText(context, fresh.item.name, fresh.key)
                    com.mrm.pgmanager.ui.feedback.AppFeedback.success(copiedLabel)
                })
            }
        }
        PGPrimaryButton(
            text = stringResource(R.string.ak_reveal_done),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * اکشن‌های منوی ⋮ ردیفِ کلید — جدا از کامپوزبل، مثلِ `hostRowActions`، تا
 * گیت‌های مجوز/سهمیه بدونِ بازکردنِ منوی پاپ‌آپ در تست سنجیده شوند. ترتیب و
 * برچسب‌ها همان منوی قبلی‌اند؛ ویرایشِ سهمیه فقط وقتی پاسخِ سرور کامل است
 * (`supportsRequestLimits`) و در حینِ حذفِ گروهی هیچ اکشنی پیشنهاد نمی‌شود.
 */
internal fun apiKeyRowActions(
    key: PanelApiKey,
    canUpdate: Boolean,
    canDelete: Boolean,
    bulkBusy: Boolean,
    onEditQuota: () -> Unit,
    onRotate: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
): List<InfraRowAction> = if (bulkBusy) emptyList() else buildList {
    if (canUpdate && key.supportsRequestLimits) add(InfraRowAction(R.string.ak_edit_quota) { onEditQuota() })
    if (canDelete) add(InfraRowAction(R.string.ak_rotate) { onRotate() })
    if (canUpdate) add(InfraRowAction(if (key.isEnabled) R.string.ak_disable else R.string.ak_enable) { onToggle() })
    if (canDelete) add(InfraRowAction(R.string.ak_delete, danger = true) { onDelete() })
}

/** یک ردیفِ کلید: چک‌باکسِ انتخاب (همیشه دیده می‌شود، مثل پنل)، نام، متنِ
 *  ماسک‌شده، وضعیت، انقضا و منوی اکشنِ ⋮ مشترکِ زیرساخت. */
@Composable
private fun ApiKeyRow(
    key: PanelApiKey,
    busy: Boolean,
    selected: Boolean?,
    onToggleSelected: () -> Unit,
    selectionEnabled: Boolean = true,
    canUpdate: Boolean,
    canDelete: Boolean,
    bulkBusy: Boolean,
    onToggle: () -> Unit,
    onRotate: () -> Unit,
    onDelete: () -> Unit,
    onEditQuota: () -> Unit
) {
    val theme = LocalThemeState.current
    val daysLeft = DateLogic.remainingDays(key.expireDate)
    val statusColor = when {
        key.isExpired || (daysLeft != null && daysLeft < 0) -> DsSemantic.Danger
        key.isEnabled && key.isRequestLimitReached -> DsSemantic.Danger
        key.isActive -> DsSemantic.Success
        else -> theme.mutedColor
    }
    val statusText = when {
        key.isExpired -> stringResource(R.string.ak_status_expired)
        key.isEnabled && key.isRequestLimitReached -> stringResource(R.string.ak_status_limit_reached)
        key.isEnabled && key.requestLimitUnknown -> stringResource(R.string.ak_status_limit_unknown)
        key.isEnabled && key.isRequestCountUnknown -> stringResource(R.string.ak_status_count_unknown)
        key.isActive -> stringResource(R.string.ak_status_active)
        else -> stringResource(R.string.ak_status_disabled)
    }
    val expiryText = when {
        key.expireDate == null -> stringResource(R.string.ak_no_expiry)
        daysLeft != null && daysLeft < 0 -> stringResource(R.string.ak_status_expired)
        daysLeft != null -> stringResource(R.string.ak_expires_in_fmt, daysLeft.toString())
        else -> key.expireDate.orEmpty()
    }

    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            if (selected != null) CheckboxIcon(selected = selected, onToggle = onToggleSelected, enabled = selectionEnabled, itemName = key.name)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
                Text(
                    key.name, fontSize = DsFont.Base, fontWeight = FontWeight.Bold,
                    color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                MrmText(
                    key.trimmed, fontSize = DsFont.Caption, color = theme.mutedColor,
                    isTechnical = true, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            PGBadge(statusText, color = statusColor)
            val rowActions = apiKeyRowActions(
                key = key, canUpdate = canUpdate, canDelete = canDelete, bulkBusy = bulkBusy,
                onEditQuota = onEditQuota, onRotate = onRotate, onToggle = onToggle, onDelete = onDelete
            )
            // No empty 48dp slot for read-only rows; the busy spinner lives
            // only here (not duplicated in the expiry row below).
            if (busy || rowActions.isNotEmpty()) InfraRowActions(busy = busy, actions = rowActions)
        }
        // Permission scope is always visible: inherited keys carry every
        // admin permission; custom keys were scoped in the web panel.
        Text(
            stringResource(
                if (key.inheritPermissions) R.string.ak_full_access else R.string.ak_custom_access
            ),
            fontSize = DsFont.BodyLg,
            color = if (key.inheritPermissions) theme.dangerTextColor else theme.mutedColor
        )
        if (!key.note.isNullOrBlank()) Text(
            key.note.orEmpty(), fontSize = DsFont.BodyLg, color = theme.mutedColor, maxLines = 2
        )
        key.requestCount?.let { count ->
            val summary = key.maxRequests?.let { limit ->
                stringResource(R.string.ak_request_usage_limited, count.toString(), limit.toString())
            } ?: stringResource(R.string.ak_request_usage, count.toString())
            Text(summary, fontSize = DsFont.BodyLg, color = theme.mutedColor)
        }
        if (key.deleteOnLimit == true) {
            Text(stringResource(R.string.ak_delete_on_limit), fontSize = DsFont.BodyLg, color = theme.mutedColor)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(
                expiryText, fontSize = DsFont.BodyLg, color = theme.mutedColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * دیالوگِ ساخت: نام (الزامی)، یادداشت و انقضا.
 *
 * انقضا با چیپ انتخاب می‌شود نه تاریخ‌شمار: کلیدِ API معمولاً برای یک دستگاه یا
 * یک اسکریپت ساخته می‌شود و «۳۰/۹۰/۳۶۵ روز یا هرگز» تمامِ نیازِ واقعی است.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CreateApiKeyDialog(
    quotaSupported: Boolean,
    onDismiss: () -> Unit,
    submit: (name: String, note: String, days: Long?, quota: ApiKeyQuota?, onResult: (String, Boolean) -> Unit) -> Unit
) {
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val editorMemory = memory.bucket("panel-api-key-create")
    val theme = LocalThemeState.current
    var name by editorMemory.retain("name") { mutableStateOf("") }
    var note by editorMemory.retain("note") { mutableStateOf("") }
    var days by editorMemory.retain("days") { mutableStateOf("0") }
    var limit by editorMemory.retain("limit") { mutableStateOf("") }
    var deleteOnLimit by editorMemory.retain("deleteOnLimit") { mutableStateOf(false) }
    var error by editorMemory.retain("error") { mutableStateOf<String?>(null) }
    var writeBlocked by editorMemory.retain("writeBlocked") { mutableStateOf(false) }
    var busy by editorMemory.retain("busy") { mutableStateOf(false) }

    val invalidQuota = stringResource(R.string.ak_quota_invalid)
    val never = stringResource(R.string.ak_never)
    val labels = listOf(
        never,
        stringResource(R.string.ak_days_30),
        stringResource(R.string.ak_days_90),
        stringResource(R.string.ak_days_365)
    )
    val values = listOf("0", "30", "90", "365")

    val dirty = name.isNotEmpty() || note.isNotEmpty() || days != "0" || limit.isNotEmpty() || deleteOnLimit
    var discardConfirm by editorMemory.retain("discardConfirm") { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (!busy) { if (dirty) discardConfirm = true else onDismiss() }
    }
    com.mrm.pgmanager.ui.components.AppEditorPage(onBack = requestBack, key = "api-key-create") {
        androidx.compose.runtime.CompositionLocalProvider(
            com.mrm.pgmanager.ui.components.LocalFormEnabled provides (!busy && !writeBlocked)
        ) {
            Column(
                Modifier.fillMaxSize()
                    .padding(bottom = DsSpacing.Md)
            ) {
                InfraEditorHeader(
                    page = true,
                    icon = AppIcon.Lock,
                    title = stringResource(R.string.ak_create),
                    subtitle = stringResource(R.string.ak_create_hint),
                    onClose = requestBack,
                    closeEnabled = !busy
                )
                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DsSpacing.Dialog, vertical = DsSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    // Declared before creation, not discovered after: this
                    // key inherits all admin permissions and scoped keys
                    // are unsupported in the app (web panel only).
                    Text(
                        stringResource(R.string.ak_inherit_warning),
                        fontSize = DsFont.Body, color = theme.dangerTextColor
                    )
                    InfraFieldLabel(stringResource(R.string.ak_name))
                    CompactGlassField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        placeholder = "",
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Text
                    )
                    InfraFieldLabel(stringResource(R.string.ak_note))
                    CompactGlassField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = "",
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Text
                    )
                    InfraFieldLabel(stringResource(R.string.ak_expiry))
                    ChipSelector(values = values, labels = labels, selected = days, onSelect = { days = it })
                    if (quotaSupported) {
                        InfraFieldLabel(stringResource(R.string.ak_max_requests))
                        CompactGlassField(value = limit, onValueChange = {
                                limit = it.trim(); error = null
                                if (limit.isBlank()) deleteOnLimit = false
                            },
                            placeholder = stringResource(R.string.ak_quota_unlimited),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        Text(stringResource(R.string.ak_quota_hint), fontSize = DsFont.Small, color = theme.mutedColor)
                        SettingsSwitchRow(title = stringResource(R.string.ak_delete_on_limit),
                            subtitle = stringResource(R.string.ak_delete_on_limit_hint),
                            checked = deleteOnLimit, enabled = limit.isNotBlank() && !busy && !writeBlocked,
                            onChange = { deleteOnLimit = it })
                    }
                }
                // Error pinned above the footer, outside the scroll area, so
                // a long form cannot scroll the failure out of sight.
                AnimatedInfraBanner(
                    text = error, success = false,
                    modifier = Modifier.padding(horizontal = DsSpacing.Dialog, vertical = DsSpacing.Xs)
                )
                InfraEditorFooter(
                    cancelLabel = stringResource(R.string.cancel),
                    // برچسبِ تأیید جدا از عنوان: «ساخت کلید» عنوان است، «بساز» کار.
                    saveLabel = stringResource(R.string.ak_create_action),
                    onCancel = requestBack,
                    onSave = {
                        val parsed = limit.toLongOrNull()
                        val quota = if (quotaSupported && parsed != null) ApiKeyQuota(parsed, deleteOnLimit) else null
                        if (quotaSupported && limit.isNotBlank() && (quota == null || !quota.isValid())) {
                            error = invalidQuota
                        } else {
                            busy = true
                            submit(name.trim(), note.trim(), days.toLongOrNull()?.takeIf { it > 0 }, quota) { message, blocked ->
                                writeBlocked = blocked
                                busy = false
                                error = message
                            }
                        }
                    },
                    saveEnabled = name.isNotBlank() && !writeBlocked,
                    saving = busy
                )
            }
        }
    }
    if (discardConfirm) {
        com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
            title = stringResource(R.string.ue_discard_title),
            message = stringResource(R.string.ue_discard_msg),
            confirmLabel = stringResource(R.string.ue_discard_confirm), danger = true,
            onDismiss = { discardConfirm = false },
            onConfirm = { if (!busy) { discardConfirm = false; onDismiss() } }
        )
    }
}
