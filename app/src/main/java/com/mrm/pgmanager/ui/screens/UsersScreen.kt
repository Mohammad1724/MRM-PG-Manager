package com.mrm.pgmanager.ui.screens

import android.content.Context
import com.mrm.pgmanager.ui.designsystem.rememberFabScrollVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserFilter
import com.mrm.pgmanager.data.model.ViewMode
import com.mrm.pgmanager.data.model.UserEditorValues
import com.mrm.pgmanager.data.model.UserSort
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.dialogs.*
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.GlassShape
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.ThemeState
import com.mrm.pgmanager.utils.DateLogic
import com.mrm.pgmanager.utils.JalaliCalendar
import com.mrm.pgmanager.utils.lastSeenText
import com.mrm.pgmanager.utils.lastSeenShort
import com.mrm.pgmanager.utils.formatBytes
import com.mrm.pgmanager.utils.NotificationHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.temporal.ChronoUnit

import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.DsElevation
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.DsPullRefreshIndicator
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsTileRadius

/* ──────────────────────────────────────────────────────────────────────────
 *  صفحهٔ کاربران — فقطِ ترکیبِ UI (فاز ۱.۳: تفکیک بدونِ تغییرِ رفتار)
 *
 *  state و منطقِ load/فیلتر/اکشن‌ها بیرون کشیده شده‌اند؛ اجزای دیگر:
 *    · UsersUiState.kt        → state-holder + بارگذاری + ساختِ کوئری + خروجی فایل
 *    · UsersScreenDialogs.kt  → دیالوگ‌ها/ورقه‌ها (جزئیات، ساخت، حذف، …)
 *    · UsersListItems.kt      → کارت/ردیف‌های فهرست
 *    · UsersScreenControls.kt → سربرگ، آمار، جست‌وجو، فیلترها
 * ────────────────────────────────────────────────────────────────────────── */



/**
 * Stats-cards collapse progress 0..1. Height and alpha both derive from
 * this single value: alpha used to run 1.3x faster, leaving a stretch
 * where the cards were invisible but still occupied their height.
 */
internal fun usersStatsCollapseProgress(scrollOffsetPx: Float, maxHeightPx: Float): Float =
    if (maxHeightPx > 0f) (scrollOffsetPx / maxHeightPx).coerceIn(0f, 1f) else 0f

/**
 * The retained header offset must reset when the list it collapses
 * against is fresh at its top (language recreate, view-mode switch,
 * loading finishing): the offset lives in SessionMemory-backed state
 * while list states are plain remember, so after a recreate the cards
 * stayed faded/collapsed over a list sitting at the top, leaving a
 * blank gap. Never reset mid-gesture: collapsing the header consumes
 * pre-scroll while the list is still at its top by design.
 */
internal fun shouldResetUsersHeader(listAtTop: Boolean, scrollInProgress: Boolean): Boolean =
    listAtTop && !scrollInProgress

/**

 * Whole-body state for the users list crossfade. The error message and
 * the empty variant travel inside the state so the leaving layer
 * renders what was shown, not whatever the live variables say after
 * the switch (see DsStateCrossfade's snapshot contract).
 */
private sealed interface UsersBodyState {
    data object Loading : UsersBodyState
    data class Error(val message: String?) : UsersBodyState
    data class Empty(val noMatches: Boolean) : UsersBodyState
    data object Content : UsersBodyState
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun UsersScreen(
    session: Session,
    /** پنل ۴۰۱ داد: نشست منقضی شده — حساب حفظ می‌شود و به صفحهٔ ورود می‌رویم. */
    onSessionExpired: () -> Unit,
    themeState: ThemeState,
    monitoringSettings: com.mrm.pgmanager.data.model.MonitoringSettings = com.mrm.pgmanager.data.model.MonitoringSettings(),
    deepLinkTarget: com.mrm.pgmanager.utils.NotificationTarget? = null,
    onDeepLinkHandled: () -> Unit = {},
    /** درخواستِ بازکردنِ دیالوگ «ساخت گروهی» از بیرون (صفحهٔ تنظیمات). */
    openBulkCreate: Boolean = false,
    onBulkCreateHandled: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onUserModalChange: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val defaultCurrency = stringResource(R.string.us_currency)
    val store = remember { SessionStore(context) }
    // ── فاز ۱.۳: state + منطقِ load/فیلتر در UsersUiState؛ اینجا فقطِ ترکیبِ UI ──
    val memory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val retained = memory.bucket("users")
    val ui = retained.retain("state") { UsersUiState(retained.scope, context.applicationContext, session, store, monitoringSettings, onSessionExpired) }
    SideEffect {
        ui.onSessionExpired = onSessionExpired
        ui.onEditorCommitted = { id ->
            memory.forget("editor:${id ?: "new"}")
            if (id != null) {
                val details = memory.bucket("details:$id")
                details.retain("editOpen") { mutableStateOf(false) }.value = false
                details.retain("templatePickerOpen") { mutableStateOf(false) }.value = false
                memory.forget("apply-template:$id")
            }
        }
    }
    // مقدارِ تازهٔ تنظیماتِ مانیتورینگ (که در composition عوض می‌شود) به state-holder می‌رسد.
    SideEffect { ui.monitoringSettings = monitoringSettings }
    /** آیا فیلترِ فعلی را پنل می‌تواند اعمال کند؟ (بدهکار و نزدیک‌به‌سقف محلی‌اند) */
    val serverMode = ui.serverMode

    val density = androidx.compose.ui.platform.LocalDensity.current
    val statsCardsHeightPx = remember { mutableStateOf(0f) }
    val totalHeaderHeightPx = remember { mutableStateOf(0f) }
    val visibleHeaderHeightPx = remember { mutableStateOf(0) }

    val fallbackStatsPx = remember(density) { with(density) { 114.dp.toPx() } }
    val headerHeight = if (statsCardsHeightPx.value > 0f) statsCardsHeightPx.value else fallbackStatsPx
    val fallbackTotalDp = 200.dp
    val totalHeaderDp = if (totalHeaderHeightPx.value > 0f) with(density) { totalHeaderHeightPx.value.toDp() } else fallbackTotalDp
    // با اسکرول به پایین دکمهٔ «کاربر جدید» پنهان و با اسکرول به بالا دوباره ظاهر می‌شود
    val fabVisibility = rememberFabScrollVisibility()

    val reportUserModal by rememberUpdatedState(onUserModalChange)
    SideEffect { reportUserModal(ui.createUser || ui.selectedUser != null) }
    DisposableEffect(Unit) { onDispose { reportUserModal(false) } }

    val exportCsvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")) { ui.writeExport(it) }
    val exportJsonLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { ui.writeExport(it) }
    var exportPreparing by remember { mutableStateOf(false) }
    fun beginExport(format: String) {
        if (exportPreparing) return
        val chosen = ui.selectedUsers()
        if (chosen.isEmpty()) { com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_select_first)); return }
        if (format != "json") {
            ui.exportPending = format to chosen
            exportCsvLauncher.launch(ui.exportFileName("csv"))
            return
        }
        // List rows carry no subscription URL, but the JSON warning says
        // the file contains them. Fetch the links first and only open
        // the file picker once every chosen user really has one.
        exportPreparing = true
        com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_export_preparing))
        ui.scope.launch {
            try {
                val fetched = PanelApi.users(session, loadSub = true)
                if (store.read() != session) return@launch
                val merged = com.mrm.pgmanager.utils.mergeExportSubscriptionUrls(chosen, fetched)
                if (merged == null) {
                    val missing = chosen.count { user ->
                        fetched.firstOrNull { it.id == user.id }?.subUrl.isNullOrBlank()
                    }
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        context.getString(R.string.us_export_sub_missing, missing)
                    )
                    return@launch
                }
                ui.exportPending = format to merged
                exportJsonLauncher.launch(ui.exportFileName("json"))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (store.read() == session) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                    )
                    if (PanelApi.isUnauthorized(e)) onSessionExpired()
                }
            } finally {
                exportPreparing = false
            }
        }
    }
    // فاز ۲.۵ — نشانهٔ یک‌بارهٔ long-press: نخستین باری که کارتی در فهرست هست، یک‌بار نمایش داده می‌شود.
    val longPressHint = stringResource(R.string.us_hint_long_press)
    LaunchedEffect(ui.users.isNotEmpty()) {
        if (ui.users.isNotEmpty() && !store.hintShown(SessionStore.HINT_LONG_PRESS)) {
            kotlinx.coroutines.delay(900)
            com.mrm.pgmanager.ui.feedback.AppFeedback.info(longPressHint)
            store.markHintShown(SessionStore.HINT_LONG_PRESS)
        }
    }
    LaunchedEffect(session, ui.query, ui.currentFilter, ui.currentSort, ui.groupFilterId, ui.ownerFilter) {
        if (ui.firstLoad) {
            ui.firstLoad = false
            // Reconcile cached rows silently once to initialize the exact query/total for pagination.
            // The retained state prevents every tab remount from becoming another first load.
            ui.load(silent = ui.users.isNotEmpty())
            return@LaunchedEffect
        }
        // دیبانس: با هر حرفی که تایپ می‌شود درخواست نفرست.
        kotlinx.coroutines.delay(350)
        ui.load(resetHeader = false, silent = ui.users.isNotEmpty())
    }
    // فهرستِ گروه‌ها برای فیلتر — یک‌بار و سبک.
    LaunchedEffect(session) {
        ui.loadGroupOptions()
        // فهرستِ ادمین‌ها برای فیلترِ مالک — فقط اگر نقش اجازهٔ دیدنِ ادمین‌ها را بدهد (وگرنه ۴۰۳ می‌گیرد).
        if (com.mrm.pgmanager.data.AdminAccess.can("admins", "read")) {
            runCatching { PanelApi.admins(session) }.onSuccess { ui.adminOptions = it }
        }
    }
    LaunchedEffect(deepLinkTarget, session) {
        val link = deepLinkTarget ?: return@LaunchedEffect
        try {
            if (!link.belongsTo(session) || link.userId == null) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.ux_notification_account_missing))
                return@LaunchedEffect
            }
            // Fetch by immutable id; never fall back to a same-named replacement.
            val target = PanelApi.user(session, PanelUser(link.userId, link.username, "", 0L, 0L, null, null))
                .takeIf { link.matches(it.id, it.username) }
            if (target == null) com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.ux_notification_user_missing))
            else {
                ui.changeScope()
                ui.query = ""; ui.currentFilter = UserFilter.ALL
                ui.groupFilterId = null; ui.ownerFilter = null
                ui.selectedUser = target
                ui.load(resetHeader = false)
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) {
            val message = if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.NOT_FOUND)
                context.getString(R.string.ux_notification_user_missing) else com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
            com.mrm.pgmanager.ui.feedback.AppFeedback.error(message)
        }
        finally { onDeepLinkHandled() }
    }
    // درخواستِ ساخت گروهی از صفحهٔ تنظیمات: دیالوگ را همین‌جا باز می‌کنیم تا
    // پس از پایان، لیست کاربران رفرش شود.
    LaunchedEffect(openBulkCreate) {
        if (openBulkCreate) {
            ui.bulkCreateOpen = true
            onBulkCreateHandled()
        }
    }
    var inForeground by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalContext.current as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            inForeground = event == androidx.lifecycle.Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    // فقط وقتی این تب واقعاً جلوی چشم است رفرشِ دوره‌ای می‌فرستیم. Pager صفحه‌های
    // همسایه را هم ساخته نگه می‌دارد، و قبلاً داشبورد و کاربران هم‌زمان هر چند
    // ثانیه درخواست می‌زدند و JSON پارس می‌کردند — در حالی که فقط یکی دیده می‌شد.
    val pageActive = rememberUpdatedState(com.mrm.pgmanager.ui.components.LocalPageActive.current)
    LaunchedEffect(session, monitoringSettings.autoRefreshEnabled, monitoringSettings.refreshWhileAppOpen, monitoringSettings.refreshIntervalSeconds) {
        if (monitoringSettings.autoRefreshEnabled && monitoringSettings.refreshWhileAppOpen) {
            while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                if (inForeground && pageActive.value) ui.load(resetHeader = false, silent = true)
                kotlinx.coroutines.delay(monitoringSettings.refreshIntervalSeconds.coerceIn(5, 3600) * 1_000L)
            }
        }
    }
    // برگشتن به این تب بعد از مدتی: اگر داده کهنه شده، بی‌صدا تازه‌اش کن
    // (نه اسکلت، نه پرش) تا رفرشِ دوره‌ای که در غیابِ تب خاموش بود جبران شود.
    // فقط در گذارِ «غایب → حاضر»؛ نه در اولین ساخت (آن را firstLoad پوشش می‌دهد).
    var wasInactive by remember { mutableStateOf(false) }
    LaunchedEffect(pageActive.value) {
        if (!pageActive.value) { wasInactive = true; return@LaunchedEffect }
        if (!wasInactive) return@LaunchedEffect
        wasInactive = false
        if (ui.users.isNotEmpty() && !PanelCache.isFresh(ui.usersKey)) ui.load(resetHeader = false, silent = true)
    }

    // در حالتِ سمتِ سرور، پنل قبلاً فیلتر و مرتب کرده؛ دوباره‌کاری در گوشی فقط
    // نتیجه را خراب می‌کند (مثلاً صفحهٔ دوم را با معیارِ دیگری مرتب می‌کند).
    // منطقِ فیلتر/مرتب‌سازیِ سمتِ گوشی در `UsersUiState.processUsers` است؛
    // اینجا فقط با همان کلیدها صدا زده می‌شود (بدونِ تغییرِ رفتار).
    val processedUsers = remember(ui.users, ui.query, ui.currentFilter, ui.currentSort, monitoringSettings.nearLimitPercent, ui.debtorByUsername, serverMode, ui.groupFilterId, ui.ownerFilter) {
        // بجِ دستگاه در مسیرِ رندر دوباره چسبانده می‌شود تا هیچ مسیرِ
        // جایگزینیِ فهرست نتواند آن را بی‌صدا پاک کند.
        ui.withKnownHwidCounts(
            UsersUiState.processUsers(
                users = ui.users,
                query = ui.query,
                filter = ui.currentFilter,
                sort = ui.currentSort,
                nearLimitPercent = monitoringSettings.nearLimitPercent,
                debtorByUsername = ui.debtorByUsername,
                serverMode = serverMode,
                groupFilterId = ui.groupFilterId, ownerFilter = ui.ownerFilter
            )
        )
    }
    // تاریخ‌های تمدیدِ داخلِ اپ یک‌جا خوانده می‌شوند تا مدتِ کلِ هر ردیف
    // («24/30d») بدون پارسِ JSON به‌ازای هر کارت معلوم باشد؛ با تغییرِ
    // فهرست (تمدید/ریفرش) دوباره خوانده می‌شوند.
    val renewalDates = remember(session, ui.users) { store.readRenewalDates(session.baseUrl) }
    val periodRecords = remember(session, ui.users) { store.readPeriodRecords(session.baseUrl) }
    // Templates load/cache once here for honest total-duration inference in
    // rows and details; no per-row or per-sheet template request.
    val templatesKey = PanelCache.templatesKey(session)
    var periodTemplates by retained.retain("periodTemplates") {
        mutableStateOf(PanelCache.get<List<UserTemplateItem>>(templatesKey) ?: emptyList())
    }
    LaunchedEffect(session) {
        if (!com.mrm.pgmanager.data.AdminAccess.canFor(session, "templates", "read")) {
            periodTemplates = emptyList()
            PanelCache.invalidate(templatesKey)
        } else if (!PanelCache.isFresh(templatesKey)) {
            runCatching { PanelApi.userTemplates(session) }
                .onSuccess { periodTemplates = it; PanelCache.put(templatesKey, it) }
        } else {
            periodTemplates = PanelCache.get<List<UserTemplateItem>>(templatesKey) ?: periodTemplates
        }
    }

    // Prune only against the full loaded list in the default view, never
    // against the filtered/processed list: searching or filtering must not
    // destroy a selection made outside the visible scope. In a narrowed
    // scope the snapshot in selectedRows carries the picks until the user
    // clears them or an action completes.
    LaunchedEffect(ui.users, ui.loading) {
        // Only when the loaded list really is the full list — a first page
        // (60 of N) must not prune picks made on later pages.
        if (!ui.loading && ui.users.isNotEmpty() && ui.isDefaultView() &&
            ui.users.size >= ui.totalMatches) {
            ui.removeFromSelection(ui.selectedUserIds - ui.users.map { it.id }.toSet())
        }
    }
    // Scroll positions are retained with the rest of the users state:
    // switching tabs disposes this page, and returning used to land at
    // the top of a long list with filters still applied.
    val loadingGridState = rememberLazyGridState()
    val gridState = retained.retain("gridState") {
        androidx.compose.foundation.lazy.grid.LazyGridState()
    }
    val compactListState = retained.retain("compactListState") {
        androidx.compose.foundation.lazy.LazyListState()
    }
    val microListState = retained.retain("microListState") {
        androidx.compose.foundation.lazy.LazyListState()
    }
    val activeList: ScrollableState? = when {
        ui.loading -> loadingGridState
        ui.error != null || processedUsers.isEmpty() -> null
        ui.viewMode == ViewMode.GRID -> gridState
        ui.viewMode == ViewMode.COMPACT_LIST -> compactListState
        else -> microListState
    }
    // List states are retained too, so the collapse offset and the
    // scroll position agree after a tab switch; the sync below still
    // resets the header when the active list sits at its top.
    // Same sync when the active list identity changes (view-mode switch,
    // loading finishing, empty<->list): if that list sits at its top and
    // no gesture is running, the header belongs fully expanded.
    LaunchedEffect(activeList) {
        val list = activeList ?: return@LaunchedEffect
        if (shouldResetUsersHeader(
                listAtTop = !list.canScrollBackward,
                scrollInProgress = list.isScrollInProgress
            )
        ) {
            ui.scrollOffset.value = 0f
        }
    }
    val headerScrollState = rememberUsersHeaderScrollState(activeList)

    val nestedScrollConnection = remember(headerHeight) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // جهتِ اسکرول را بگیر و دکمهٔ شناور را پنهان/آشکار کن
                // (مستقل از هدر، چون هدر بعد از چند پیکسل جمع می‌شود و دیگر رویداد نمی‌دهد)
                fabVisibility.onScrollDelta(available.y)

                if (headerHeight <= 0f) return Offset.Zero

                val delta = -available.y
                val current = ui.scrollOffset.value
                if (delta > 0f && current < headerHeight) {
                    val newOffset = (current + delta).coerceIn(0f, headerHeight)
                    val consumedY = newOffset - current
                    ui.scrollOffset.value = newOffset
                    return Offset(0f, -consumedY)
                }
                else if (delta < 0f && current > 0f) {
                    val newOffset = (current + delta).coerceIn(0f, headerHeight)
                    val consumedY = newOffset - current
                    ui.scrollOffset.value = newOffset
                    return Offset(0f, -consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                return Offset.Zero
            }
        }
    }

    Scaffold(containerColor = Color.Transparent, floatingActionButton = {
        // ادمینی که مجوزِ users.create ندارد، دکمهٔ ساخت را نمی‌بیند (پنل ۴۰۳ می‌داد).
        if (com.mrm.pgmanager.data.AdminAccess.can("users", "create")) {
            // هنگام اسکرول به پایین محو می‌شود تا جلوی ردیف‌ها را نگیرد (PGFAB).
            // Selection appearing animates it away (visible=false)
            // instead of removing it from composition in one frame.
            PGFAB(
                icon = AppIcon.UserAdd,
                contentDescription = stringResource(R.string.create_user),
                modifier = Modifier.padding(bottom = DsSpacing.FabClearance, end = DsSpacing.Xs),
                visible = fabVisibility.visible && ui.selectedUserIds.isEmpty(),
                compact = true
            ) { ui.createMenuOpen = true }
        }
    }) { padding ->
        val topInsets = padding.calculateTopPadding()

        Box(
            Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        ) {
            val fallbackTopPx = with(density) { (totalHeaderDp + topInsets + 4.dp).roundToPx() }
            val headerGapPx = with(density) { 4.dp.roundToPx() }
            val headerBottomPx = {
                val measured = visibleHeaderHeightPx.value
                if (measured > 0) measured + headerGapPx
                else (fallbackTopPx - ui.scrollOffset.value.roundToInt()).coerceAtLeast(0)
            }
            val ptrState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = ui.loading,
                onRefresh = { ui.load() },
                modifier = Modifier.fillMaxSize(),
                state = ptrState,
                indicator = {
                    DsPullRefreshIndicator(
                        isRefreshing = ui.loading,
                        state = ptrState,
                        containerColor = themeState.cardSurfaceColor,
                        color = themeState.accentIconColor,
                        modifier = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, headerBottomPx()) }
                    )
                }
            ) {
                val usersNoMatches = ui.query.isNotBlank() || ui.currentFilter != com.mrm.pgmanager.data.model.UserFilter.ALL || ui.groupFilterId != null || ui.ownerFilter != null
                val usersBodyState: UsersBodyState = when {
                    ui.loading -> UsersBodyState.Loading
                    ui.error != null -> UsersBodyState.Error(ui.error)
                    processedUsers.isEmpty() -> UsersBodyState.Empty(usersNoMatches)
                    else -> UsersBodyState.Content
                }
                val usersLoadingDesc = stringResource(R.string.state_loading)
                Box(Modifier.fillMaxSize().usersListViewport(headerBottomPx).testTag("users_screen_viewport")) {
                // Loading skeleton / error / empty / no-results / list
                // crossfade as one body state; the leaving layer is out
                // of semantics and pointer-blocked by DsStateCrossfade.
                DsStateCrossfade(state = usersBodyState, label = "usersBody") { bodyState ->
                when (bodyState) {
                    UsersBodyState.Loading -> when (ui.viewMode) {
                        ViewMode.GRID -> LazyVerticalGrid(state = loadingGridState, modifier = Modifier.testTag("users_screen_loading_list").semantics { contentDescription = usersLoadingDesc; liveRegion = LiveRegionMode.Polite }, columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid), contentPadding = PaddingValues(bottom = 152.dp)) { items(6) { SkeletonCard() } }
                        ViewMode.COMPACT_LIST -> LazyColumn(state = compactListState, modifier = Modifier.testTag("users_screen_loading_list").semantics { contentDescription = usersLoadingDesc; liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid), contentPadding = PaddingValues(bottom = 152.dp)) { items(6) { SkeletonRow(96.dp) } }
                        ViewMode.MICRO_LIST -> LazyColumn(state = microListState, modifier = Modifier.testTag("users_screen_loading_list").semantics { contentDescription = usersLoadingDesc; liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(DsSpacing.Md), contentPadding = PaddingValues(start = DsSpacing.Md, end = DsSpacing.Md, bottom = 152.dp)) { items(8) { SkeletonRow(60.dp) } }
                    }
                    is UsersBodyState.Error -> MrmErrorState(
                        modifier = Modifier,
                        onRetry = { ui.load() },
                        message = bodyState.message
                    )
                    is UsersBodyState.Empty -> {
                        val noMatches = bodyState.noMatches
                        MrmEmptyState(
                            modifier = Modifier,
                            title = if (noMatches) stringResource(R.string.no_results) else stringResource(R.string.no_user_found),
                            subtitle = if (noMatches) stringResource(R.string.clear_filter_or_create) else stringResource(R.string.create_first_user),
                            icon = if (noMatches) AppIcon.Search else AppIcon.Users
                        ) {
                            if (noMatches) {
                                com.mrm.pgmanager.ui.components.PGSecondaryButton(stringResource(R.string.clear_filter), onClick = { ui.changeScope(); ui.query = ""; ui.currentFilter = com.mrm.pgmanager.data.model.UserFilter.ALL; ui.groupFilterId = null; ui.ownerFilter = null }, modifier = Modifier.heightIn(min = 48.dp))
                            }
                            if (com.mrm.pgmanager.data.AdminAccess.can("users", "create")) com.mrm.pgmanager.ui.components.PGPrimaryButton(stringResource(R.string.create_user), onClick = { ui.createUser = true }, icon = AppIcon.UserAdd)
                        }
                    }
                    UsersBodyState.Content -> {
                    // ورودِ پلکانیِ ردیف‌های اول — فقط در اولین نمایش بعد از بارگذاری.
                    val listIntro = rememberListIntro()
                    androidx.compose.animation.AnimatedContent(targetState = ui.viewMode, transitionSpec = com.mrm.pgmanager.ui.designsystem.DsTransition.tabSwitch(forward = true), label = "viewModeSwitch") { mode ->
                        when (mode) {
                        ViewMode.GRID -> LazyVerticalGrid(state = gridState, modifier = Modifier.testTag("users_screen_list"), columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid), contentPadding = PaddingValues(bottom = 152.dp)) {
                            itemsIndexed(processedUsers, key = { _, u -> u.id }) { index, user ->
                                if (index >= processedUsers.lastIndex - 4) {
                                    LaunchedEffect(index, processedUsers.size) { if (ui.pageError == null) ui.loadMore() }
                                }
                                Box(dsAnimateItem().listIntro(listIntro, index)) { LuxuryGridCard(user, selected = ui.selectedUserIds.contains(user.id), rowActionsEnabled = !ui.bulkBusy, onSelectToggle = { ui.toggleSelection(user) }, onClick = { if (!ui.bulkBusy) ui.selectedUser = user }, onShareSubscription = { if (!ui.bulkBusy) ui.qrWithFetch(it) }, onLongClick = { if (!ui.bulkBusy) ui.quickActionUser = user }, onMore = { if (!ui.bulkBusy) ui.quickActionUser = user }, debtorInfo = ui.debtorFor(user), renewalDate = renewalDates[user.id], periodRecord = periodRecords[user.id], templates = periodTemplates) }
                            }
                            if (ui.pageError != null) {
                                item {
                                    Column(Modifier.fillMaxWidth().padding(DsSpacing.Md)) {
                                        Text(ui.pageError.orEmpty(), color = themeState.mutedColor)
                                        PGSecondaryButton(stringResource(R.string.retry), onClick = { ui.loadMore() })
                                    }
                                }
                            }
                            if (ui.loadingMore) {
                                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth().padding(DsSpacing.Lg), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.us_loading_more), fontSize = DsFont.Caption, color = themeState.mutedColor)
                                    }
                                }
                            }
                        }
                        ViewMode.COMPACT_LIST -> LazyColumn(state = compactListState, modifier = Modifier.testTag("users_screen_list"), verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid), contentPadding = PaddingValues(bottom = 152.dp)) {
                            itemsIndexed(processedUsers, key = { _, u -> u.id }) { index, user ->
                                if (index >= processedUsers.lastIndex - 4) {
                                    LaunchedEffect(index, processedUsers.size) { if (ui.pageError == null) ui.loadMore() }
                                }
                                Box(dsAnimateItem().listIntro(listIntro, index)) { LuxuryCompactRow(user, selected = ui.selectedUserIds.contains(user.id), rowActionsEnabled = !ui.bulkBusy, onSelectToggle = { ui.toggleSelection(user) }, onClick = { if (!ui.bulkBusy) ui.selectedUser = user }, onShareSubscription = { if (!ui.bulkBusy) ui.qrWithFetch(it) }, onLongClick = { if (!ui.bulkBusy) ui.quickActionUser = user }, onMore = { if (!ui.bulkBusy) ui.quickActionUser = user }, debtorInfo = ui.debtorFor(user), renewalDate = renewalDates[user.id], periodRecord = periodRecords[user.id], templates = periodTemplates) }
                            }
                            if (ui.pageError != null) {
                                item {
                                    Column(Modifier.fillMaxWidth().padding(DsSpacing.Md)) {
                                        Text(ui.pageError.orEmpty(), color = themeState.mutedColor)
                                        PGSecondaryButton(stringResource(R.string.retry), onClick = { ui.loadMore() })
                                    }
                                }
                            }
                            if (ui.loadingMore) {
                                item {
                                    Box(Modifier.fillMaxWidth().padding(DsSpacing.Lg), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.us_loading_more), fontSize = DsFont.Caption, color = themeState.mutedColor)
                                    }
                                }
                            }
                        }
                        ViewMode.MICRO_LIST -> LazyColumn(state = microListState, modifier = Modifier.testTag("users_screen_list"), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md), contentPadding = PaddingValues(start = DsSpacing.Md, end = DsSpacing.Md, bottom = 152.dp)) {
                            itemsIndexed(processedUsers, key = { _, u -> u.id }) { index, user ->
                                if (index >= processedUsers.lastIndex - 4) {
                                    LaunchedEffect(index, processedUsers.size) { if (ui.pageError == null) ui.loadMore() }
                                }
                                Box(dsAnimateItem().listIntro(listIntro, index)) { LuxuryMicroRow(user, selected = ui.selectedUserIds.contains(user.id), rowActionsEnabled = !ui.bulkBusy, onSelectToggle = { ui.toggleSelection(user) }, onClick = { if (!ui.bulkBusy) ui.selectedUser = user }, onShareSubscription = { if (!ui.bulkBusy) ui.qrWithFetch(it) }, onLongClick = { if (!ui.bulkBusy) ui.quickActionUser = user }, onMore = { if (!ui.bulkBusy) ui.quickActionUser = user }, debtorInfo = ui.debtorFor(user), renewalDate = renewalDates[user.id], periodRecord = periodRecords[user.id], templates = periodTemplates) }
                            }
                            if (ui.pageError != null) {
                                item {
                                    Column(Modifier.fillMaxWidth().padding(DsSpacing.Md)) {
                                        Text(ui.pageError.orEmpty(), color = themeState.mutedColor)
                                        PGSecondaryButton(stringResource(R.string.retry), onClick = { ui.loadMore() })
                                    }
                                }
                            }
                            if (ui.loadingMore) {
                                item {
                                    Box(Modifier.fillMaxWidth().padding(DsSpacing.Lg), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.us_loading_more), fontSize = DsFont.Caption, color = themeState.mutedColor)
                                    }
                                }
                            }
                        }
                        }
                    }
                    }
                }
                }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            val height = coords.size.height
                            if (height > 0 && visibleHeaderHeightPx.value != height) {
                                visibleHeaderHeightPx.value = height
                            }
                            if (ui.scrollOffset.value == 0f && height > 0) {
                                val h = (height.toFloat() - with(density) { topInsets.toPx() }).coerceAtLeast(0f)
                                if (totalHeaderHeightPx.value != h) {
                                    totalHeaderHeightPx.value = h
                                }
                            }
                        }
                        .usersHeaderDrag(headerScrollState)
                        .testTag("users_screen_header")
                        .background(themeState.chromeBgColor)
                        .border(BorderStroke(DsBorder.Hairline, themeState.borderColor))
                        .padding(top = topInsets)
                        // دکمهٔ همبرگری حذف شده؛ فقط یک فاصلهٔ نفس‌کشیدن زیرِ نوارِ وضعیت.
                        .padding(top = DsSpacing.Sm)
                        .padding(horizontal = DsSpacing.Xl)
                        .padding(bottom = DsSpacing.Lg)
                ) {
                    TopBarHeader(onRefresh = { ui.load() }, loading = ui.loading, onOpenSettings = onOpenSettings)

                    Box(Modifier.fillMaxWidth()) {
                        SelectionBarOverlay(visible = ui.selectedUserIds.isNotEmpty(), inHeader = true) {
                                BulkActionsBar(
                                    selectedCount = ui.selectedUserIds.size,
                                    busy = ui.actionBusy || ui.waitingAction,
                                    onClear = { ui.clearSelection() },
                                    allSelected = processedUsers.isNotEmpty() && processedUsers.all { it.id in ui.selectedUserIds },
                                    onSelectAll = {
                                        val allIds = processedUsers.map { it.id }.toSet()
                                        // Nothing selectable in this scope (e.g. search
                                        // matched nobody) but a cross-scope selection
                                        // exists: All/None must be a no-op, never wipe
                                        // the selection and vanish the bar.
                                        if (allIds.isEmpty()) return@BulkActionsBar
                                        if (ui.selectedUserIds.containsAll(allIds)) {
                                            // توگل: «هیچ‌کدام» فقط انتخابِ همین دامنه را برمی‌دارد؛
                                            // انتخاب‌های بیرون از این نما می‌مانند.
                                            ui.removeFromSelection(allIds)
                                            return@BulkActionsBar
                                        }
                                        ui.addToSelection(processedUsers)
                                        // با صفحه‌بندیِ سمتِ سرور فقط ردیف‌های بارگذاری‌شده قابلِ
                                        // انتخاب‌اند؛ اگر کلِ مطابق‌ها بیشتر بود ادمین باید بداند
                                        // «انتخاب همه» همه‌ی نتیجه‌ها را پوشش نداده است.
                                        if (serverMode && ui.totalMatches > processedUsers.size) {
                                            com.mrm.pgmanager.ui.feedback.AppFeedback.info(
                                                context.getString(
                                                    R.string.us_select_all_limited,
                                                    processedUsers.size,
                                                    ui.totalMatches
                                                )
                                            )
                                        }
                                    },
                                    onExport = { ui.exportChooserOpen = true },
                                    onDelete = { val ids = ui.selectedUserIds.toSet(); val deletedUsers = ui.selectedUsers(); ui.pendingBulk = PendingBulk(title = context.getString(R.string.us_bulk_delete_title, ids.size), message = context.getString(R.string.us_bulk_delete_msg) + bulkDeletePreviewText(context, ui.selectedUsers()), confirmLabel = context.getString(R.string.us_delete), danger = true, confirmWord = if (ids.size >= 5) context.getString(R.string.us_confirm_delete_word) else null, action = {
                                        // Keep rows until server reconciliation; deletion has no safe optimistic inverse.
                                        ui.runAction(selectionToClear = ids, bulk = true, resultMessage = bulkResultMessage(context, R.string.us_n_bulk_delete, R.string.us_n_bulk_delete_body)) { val affected = PanelApi.bulkDeleteUsers(session, ids); ui.removeDebtorsFor(deletedUsers); affected }
                                    }) },
                                    onResetUsage = { val ids = ui.selectedUserIds.toSet(); ui.pendingBulk = PendingBulk(title = context.getString(R.string.us_bulk_reset_title, ids.size), message = context.getString(R.string.us_bulk_reset_msg) + bulkResetPreviewText(context, ui.selectedUsers()), confirmLabel = context.getString(R.string.us_confirm), action = { ui.runOptimistic(ids = ids, bulk = true, resultMessage = bulkResultMessage(context, R.string.us_n_bulk_reset, R.string.us_n_bulk_reset_body), patch = { row -> row.copy(usedTraffic = 0L) }) { PanelApi.bulkResetUsersUsage(session, ids) } }) },
                                    onDisable = { val ids = ui.selectedUserIds.toSet(); ui.pendingBulk = PendingBulk(title = context.getString(R.string.us_bulk_disable_title, ids.size), message = context.getString(R.string.us_bulk_disable_msg) + bulkDisablePreviewText(context, ui.selectedUsers()), confirmLabel = context.getString(R.string.us_confirm), action = { ui.runOptimistic(ids = ids, bulk = true, resultMessage = bulkResultMessage(context, R.string.us_n_bulk_disable, R.string.us_n_bulk_disable_body), undo = null, patch = { row -> row.copy(status = "disabled") }) { PanelApi.bulkDisableUsers(session, ids) } }) },
                                    onEnable = { val ids = ui.selectedUserIds.toSet(); ui.pendingBulk = PendingBulk(title = context.getString(R.string.us_bulk_enable_title, ids.size), message = context.getString(R.string.us_bulk_enable_msg) + bulkEnablePreviewText(context, ui.selectedUsers()), confirmLabel = context.getString(R.string.us_confirm), action = { ui.runOptimistic(ids = ids, bulk = true, resultMessage = bulkResultMessage(context, R.string.us_n_bulk_enable, R.string.us_n_bulk_enable_body), undo = null, patch = { row -> row.copy(status = optimisticEnabledStatus(row)) }) { PanelApi.bulkEnableUsers(session, ids) } }) },
                                    onApplyTemplate = {
                                        ui.showBulkTemplateDialog = true
                                    },
                                    onGroupAdd = { ui.bulkGroupAdd = true; ui.bulkGroupPicker = true },
                                    onGroupRemove = { ui.bulkGroupAdd = false; ui.bulkGroupPicker = true },
                                    onAddDays = { ui.bulkAmountText = ""; ui.bulkAmountKind = "days" },
                                    onAddData = { ui.bulkAmountText = ""; ui.bulkAmountKind = "data" },
                                    onRevokeSubs = { ui.bulkRevokeConfirm = true },
                                    // پنل برای bulk/expire و bulk/data_limit مجوزِ scope=ALL می‌خواهد
                                    // (`require_scope_all("users","update")`)؛ برای ادمینِ محدود به
                                    // کاربرانِ خودش این دو آیتم پنهان می‌شوند تا به ۴۰۳ نخورد.
                                    showAddDays = com.mrm.pgmanager.data.AdminAccess.scopeAll("users", "update"),
                                    showAddData = com.mrm.pgmanager.data.AdminAccess.scopeAll("users", "update"),
                                    // اکشن‌های مخربِ گروهی — بدونِ مجوز پنهان می‌شوند (پنل ۴۰۳ می‌داد).
                                    canDelete = com.mrm.pgmanager.data.AdminAccess.can("users", "delete"),
                                    canToggle = com.mrm.pgmanager.data.AdminAccess.can("users", "update"),
                                    canResetUsage = com.mrm.pgmanager.data.AdminAccess.can("users", "reset_usage"),
                                    canRevokeSubs = com.mrm.pgmanager.data.AdminAccess.can("users", "revoke_sub"),
                                    // Panel: apply-template needs users.update;
                                    // bulk group add/remove needs groups.update.
                                    canApplyTemplate = com.mrm.pgmanager.data.AdminAccess.can("users", "update"),
                                    canBulkGroups = com.mrm.pgmanager.data.AdminAccess.can("groups", "update")
                                )
                        }
                    }

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (ui.scrollOffset.value == 0f && coords.size.height > 0) {
                                    if (statsCardsHeightPx.value != coords.size.height.toFloat()) {
                                        statsCardsHeightPx.value = coords.size.height.toFloat()
                                    }
                                }
                            }
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val maxH = if (statsCardsHeightPx.value > 0f) statsCardsHeightPx.value else placeable.height.toFloat()
                                val progress = usersStatsCollapseProgress(ui.scrollOffset.value, maxH)
                                val currentH = (placeable.height * (1f - progress)).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, currentH) {
                                    placeable.placeRelative(0, (-progress * placeable.height * 0.38f).roundToInt())
                                }
                            }
                            .graphicsLayer {
                                // Same progress as the height above: the
                                // cards fade exactly as fast as they
                                // collapse, never invisible-but-present.
                                val maxH = if (statsCardsHeightPx.value > 0f) statsCardsHeightPx.value else 1f
                                val progress = usersStatsCollapseProgress(ui.scrollOffset.value, maxH)
                                this.alpha = 1f - progress
                            }
                            // فاصله از سربرگ. عمداً *داخلِ* زنجیرهٔ جمع‌شونده است (بعد از
                            // layout و graphicsLayer)، تا با اسکرول همراهِ خودِ کارت‌ها جمع
                            // شود؛ اگر بیرون بود، بعد از جمع‌شدنِ کارت‌ها یک نوارِ خالی
                            // زیرِ سربرگ باقی می‌ماند.
                            .padding(top = DsSpacing.Mid)
                    ) {
                        StatsCardsRow(
                            // از خودِ پنل، نه از روی صفحهٔ دانلودشده — وگرنه با
                            // صفحه‌بندی، «۷۳ کاربر» می‌شد «۶۰ کاربر».
                            // Stats error must not turn the downloaded page
                            // into the "total": local numbers only count
                            // when the local list is the complete list.
                            totalUsers = headerCountValue(ui.counts?.totalUsers, ui.users.size, ui.localCountsComplete),
                            activeUsers = headerCountValue(ui.counts?.activeUsers, ui.users.count { it.status == "active" }, ui.localCountsComplete),
                            onlineUsers = headerCountValue(ui.counts?.onlineUsers, ui.onlineCount, ui.localCountsComplete),
                            debtorCount = ui.debtorCount
                        )
                    }

                    Spacer(Modifier.height(DsSpacing.Sm))
                    if (ui.waitingAction) {
                        Text(stringResource(R.string.err_offline_queued) + "\n" + ui.waitingLabel, color = themeState.mutedColor)
                        PGSecondaryButton(stringResource(R.string.us_cancel), onClick = { ui.cancelWaitingAction() })
                    }
                    GlassSearchBar(query = ui.query, onQueryChange = { if (ui.query != it) { ui.changeScope(); ui.query = it } })
                    Spacer(Modifier.height(DsSpacing.Md))
                    FilterAndControlBar(
                        currentFilter = ui.currentFilter,
                        onFilterChange = { if (ui.currentFilter != it) { ui.changeScope(); ui.currentFilter = it } },
                        currentSort = ui.currentSort,
                        onSortChange = { if (ui.currentSort != it) { ui.changeScope(); ui.currentSort = it } },
                        viewMode = ui.viewMode,
                        onViewModeChange = { ui.viewMode = it; store.saveViewMode(it) },
                        debtorCount = ui.debtorCount,
                        groups = ui.groupOptions,
                        groupFilterId = ui.groupFilterId,
                        onGroupFilterChange = { if (ui.groupFilterId != it) { ui.changeScope(); ui.groupFilterId = it } },
                        admins = ui.adminOptions,
                        ownerFilter = ui.ownerFilter,
                        onOwnerFilterChange = { if (ui.ownerFilter != it) { ui.changeScope(); ui.ownerFilter = it } },
                        expiringWindowDays = com.mrm.pgmanager.data.model.UserQuery.expiringWindowDays(monitoringSettings.nearExpiryDays)
                    )
                    // چند تا از چند تا — با صفحه‌بندی، دانستنش لازم است.
                    if (ui.query.isNotBlank() || ui.currentFilter != com.mrm.pgmanager.data.model.UserFilter.ALL || ui.groupFilterId != null || ui.ownerFilter != null || ui.currentSort != com.mrm.pgmanager.data.model.UserSort.CREATED) {
                        Text(
                            stringResource(R.string.us_showing_count, processedUsers.size, if (serverMode) ui.totalMatches else ui.users.size),
                            fontSize = DsFont.Caption, color = themeState.mutedColor,
                            modifier = Modifier.padding(top = DsSpacing.Sm, start = DsSpacing.Xxs)
                        )
                    }
                    // پاک‌سازیِ منقضی‌ها: فقط وقتی فیلترِ «منقضی» فعال است پیدایش می‌شود،
                    // چون همان‌جاست که به آدم فکرِ حذفِ دسته‌جمعی می‌رسد. اول فهرست را
                    // از پنل می‌گیریم تا کاربر ببیند چه کسانی حذف می‌شوند.
                    // `/api/users/expired` در پنل فقط با دامنهٔ «همهٔ کاربران» مجاز است (require_scope_all).
                    if (ui.currentFilter == UserFilter.EXPIRED && com.mrm.pgmanager.data.AdminAccess.scopeAll("users", "read") && com.mrm.pgmanager.data.AdminAccess.scopeAll("users", "delete")) {
                        // Cleanup targets the WHOLE panel. With a search /
                        // group / owner filter active it would silently
                        // delete far beyond what is on screen, so it is
                        // unavailable until those filters are cleared.
                        val cleanupScopeFiltered = ui.query.isNotBlank() ||
                            ui.groupFilterId != null || ui.ownerFilter != null
                        if (cleanupScopeFiltered) {
                            Text(
                                stringResource(R.string.us_cleanup_scope_filtered),
                                fontSize = DsFont.Caption,
                                color = themeState.warningTextColor,
                                modifier = Modifier.padding(top = DsSpacing.Md, start = DsSpacing.Xxs)
                            )
                        }
                        Row(
                            Modifier.heightIn(min = 48.dp).fillMaxWidth().padding(top = DsSpacing.Md).clip(DsRadius.Sm).clickable(enabled = !cleanupScopeFiltered, role = Role.Button) {
                                    scope.launch {
                                        runCatching { PanelApi.cleanupPreview(session) }
                                            .onSuccess { preview ->
                                                if (preview.names.isEmpty()) {
                                                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_cleanup_none))
                                                } else {
                                                    ui.cleanupTarget = "expired"
                                                    ui.cleanupInactiveDays = 0
                                                    ui.cleanupPreview = preview
                                                }
                                            }
                                            .onFailure {
                                                if (it is kotlinx.coroutines.CancellationException) throw it
                                                com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                                                    com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                                                )
                                            }
                                    }
                                }
                                .background(GlassRed.copy(0.10f))
                                .border(BorderStroke(DsBorder.Hairline, GlassRed.copy(0.26f)), DsRadius.Sm)
                                .pressScale(0.98f)

                                .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            RoundedAppIcon(AppIcon.Delete, tint = themeState.dangerTextColor, size = 13.dp)
                            Text(stringResource(R.string.us_cleanup), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = themeState.dangerTextColor)
                        }
                        // PasarGuard v5.5: پاک‌سازیِ کاربرانی که مدتی هیچ فعالیتی نداشته‌اند
                        // (`target=inactive`). فقط روی پنلِ 5.5.1+ و برای نقشِ مجاز نشان داده
                        // می‌شود؛ روی پنلِ قدیمی پنل با ۴۲۲ پاسخ می‌داد.
                        if (com.mrm.pgmanager.data.PanelSupport.supportsInactiveCleanup) {
                            Row(
                                Modifier.heightIn(min = 48.dp).fillMaxWidth().padding(top = DsSpacing.Sm).clip(DsRadius.Sm)
                                    .clickable(enabled = !cleanupScopeFiltered, role = Role.Button) { ui.inactiveCleanupOpen = true }
                                    .background(GlassAmber.copy(0.10f))
                                    .border(BorderStroke(DsBorder.Hairline, GlassAmber.copy(0.26f)), DsRadius.Sm)
                                    .pressScale(0.98f)
                                    .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                            ) {
                                RoundedAppIcon(AppIcon.Timer, tint = themeState.warningTextColor, size = 13.dp)
                                Text(stringResource(R.string.us_cleanup_inactive), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = themeState.warningTextColor)
                            }
                        }
                    }
                    ui.offlineAt?.let { cachedAt ->
                        Row(
                            Modifier.fillMaxWidth().padding(top = DsSpacing.Md).clip(DsRadius.Sm).background(GlassAmber.copy(.12f)).border(BorderStroke(DsBorder.Hairline, GlassAmber.copy(.30f)), DsRadius.Sm).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            RoundedAppIcon(AppIcon.Warning, tint = themeState.warningTextColor, size = 14.dp)
                            Text(
                                stringResource(R.string.offline_data, com.mrm.pgmanager.utils.JalaliCalendar.formatEpochDateTime(cachedAt, com.mrm.pgmanager.utils.rememberIsFa())),
                                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                                color = LocalThemeState.current.warningTextColor, maxLines = 1,
                                // ظهورِ این بنر یعنی «دادهٔ زنده نیست» — باید اعلام شود.
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                    }
                }
            }

            if (ui.selectedUserIds.isNotEmpty()) {
                // فاز ۲.۵ — راهنمای یک‌بارهٔ انتخاب چندتایی: نخستین باری که نوار انتخاب باز می‌شود.
                val multiHint = stringResource(R.string.us_hint_multi_select)
                LaunchedEffect(Unit) {
                    if (!store.hintShown(SessionStore.HINT_MULTI_SELECT)) {
                        kotlinx.coroutines.delay(600)
                        com.mrm.pgmanager.ui.feedback.AppFeedback.info(multiHint)
                        store.markHintShown(SessionStore.HINT_MULTI_SELECT)
                    }
                }
            }

        }
    }

    UsersScreenDialogs(
        ui = ui,
        session = session,
        templates = periodTemplates,
        monitoringSettings = monitoringSettings,
        defaultCurrency = defaultCurrency,
        themeState = themeState,
        onBeginExport = { beginExport(it) }
    )

    LaunchedEffect(ui.users, monitoringSettings.debtorAutoDisableEnabled, monitoringSettings.debtorAutoDisableAfterHours) {
        if (!monitoringSettings.debtorAutoDisableEnabled) return@LaunchedEffect
        if (ui.users.isEmpty()) return@LaunchedEffect
        // بدونِ شبکه هیچ درخواستی نزن: این افکت با هر تغییرِ لیست ری‌استارت می‌شود و
        // در آفلاین برای هر بدهکارِ معوق یک درخواستِ محکوم‌به‌شکست می‌فرستاد
        // (هم‌راستا با گاردِ آفلاینِ `runAction`). با برگشتنِ اتصال، تغییرِ بعدیِ
        // لیست یا رفرشِ دوره‌ای افکت را دوباره اجرا می‌کند.
        if (!com.mrm.pgmanager.utils.NetworkStatus.isOnline(context)) return@LaunchedEffect
        ui.debtorsForCurrentPanel.forEach { d ->
            if (!d.isOverdue(monitoringSettings.debtorAutoDisableAfterHours)) return@forEach
            if (d.autoDisabled) return@forEach
            if (ui.users.none { d.matchesUser(session.baseUrl, it.id, it.username) }) return@forEach
            runCatching {
                com.mrm.pgmanager.data.api.DebtorActions.disableIfOverdue(
                    session, d, monitoringSettings.debtorAutoDisableAfterHours, store
                )
            }.onSuccess { disabled ->
                if (!disabled) return@onSuccess
                ui.reloadDebtors()
                ui.patchRows(setOf(d.userId)) { it.copy(status = "disabled") }
                if (monitoringSettings.notificationsEnabled && monitoringSettings.notifyDebtorOverdue) {
                    val delivered = NotificationHelper.post(context, com.mrm.pgmanager.utils.NotificationIds.debtorOverdue(d.username), NotificationHelper.CHANNEL_EVENTS, context.getString(R.string.us_n_auto_disable), context.getString(R.string.us_n_auto_disable_body, d.username, monitoringSettings.debtorAutoDisableAfterHours, d.amount.toString(), d.currency), targetUsername = d.username, targetSession = session, targetUserId = d.userId, kind = "debtor_overdue")
                    // Dropped: the worker retries from this pending flag
                    // instead of the alert dying with autoDisabled.
                    if (!delivered) store.saveAlertFlag(session, "debtor_pending:${d.username}", true)
                }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }
}

// ─── پیش‌نمایشِ عملیاتِ گروهی ─────────────────────────────────────────────
// پنل برای bulkهای انتخابی dry_run ندارد، ولی ردیف‌های انتخاب‌شده همین‌جا
// لوکال‌اند و اثرِ واقعی از وضعیتِ فعلی‌شان معلوم است — عینِ سمانتیکِ خودِ پنل:
// غیرفعال‌سازی فقط رویِ «غیرِ disabled» اثر دارد و فعال‌سازی فقط رویِ «disabled».

/**
 * Names preview shared by every bulk confirm (infra pattern): first five
 * usernames + «… و N نفر دیگر», so no bulk action is confirmed blind.
 * Internal so the dialogs file (revoke/group/template/days/data) reuses it.
 */
internal fun bulkNamesPreviewText(context: android.content.Context, sel: List<PanelUser>): String {
    if (sel.isEmpty()) return ""
    val shown = sel.take(5).joinToString(", ") { it.username }
    val more = if (sel.size > 5) context.getString(R.string.us_bulk_preview_more, sel.size - 5) else ""
    return "\n\n" + context.getString(R.string.us_bulk_preview_names, shown + more)
}

private fun bulkDisablePreviewText(context: android.content.Context, sel: List<PanelUser>): String {
    val will = sel.count { it.status != "disabled" }
    return "\n\n" + context.getString(R.string.us_bulk_preview_disable, sel.size, will, sel.size - will) +
        bulkNamesPreviewText(context, sel)
}

private fun bulkEnablePreviewText(context: android.content.Context, sel: List<PanelUser>): String {
    val will = sel.count { it.status == "disabled" }
    return "\n\n" + context.getString(R.string.us_bulk_preview_enable, sel.size, will, sel.size - will) +
        bulkNamesPreviewText(context, sel)
}

private fun bulkResetPreviewText(context: android.content.Context, sel: List<PanelUser>): String {
    val withUsage = sel.count { it.usedTraffic > 0L }
    val total = formatBytes(sel.sumOf { it.usedTraffic })
    return "\n\n" + context.getString(R.string.us_bulk_preview_reset, sel.size, withUsage, total, sel.size - withUsage) +
        bulkNamesPreviewText(context, sel)
}

private fun bulkDeletePreviewText(context: android.content.Context, sel: List<PanelUser>): String {
    val out = StringBuilder()
    val activeCount = sel.count { it.status == "active" }
    if (activeCount > 0) {
        out.append("\n\n").append(context.getString(R.string.us_bulk_preview_delete_active, activeCount))
    }
    out.append(bulkNamesPreviewText(context, sel))
    return out.toString()
}

/**
 * Success message from the panel's actual affected count. When the
 * panel reports no count, the body stays generic — claiming every
 * selected user changed would be a guess (already-disabled users,
 * unlimited quotas, …).
 */
internal fun bulkResultMessage(
    context: android.content.Context, titleRes: Int, bodyRes: Int
): (Any?) -> Pair<String, String> = { result ->
    val count = result as? Int
    context.getString(titleRes) to
        if (count != null) context.getString(bodyRes, count)
        else context.getString(R.string.action_done)
}
