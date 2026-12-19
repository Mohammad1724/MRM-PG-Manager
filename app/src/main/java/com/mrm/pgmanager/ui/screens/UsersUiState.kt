package com.mrm.pgmanager.ui.screens

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.userBaselineSignature
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserFilter
import com.mrm.pgmanager.data.model.UserSort
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.utils.DateLogic
import com.mrm.pgmanager.utils.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import com.mrm.pgmanager.utils.PendingUserAction
import com.mrm.pgmanager.utils.singleUseCallback
import kotlinx.coroutines.launch

/* ──────────────────────────────────────────────────────────────────────────
 *  state-holder صفحهٔ کاربران — فاز ۱.۳ نقشه راه UX.
 *
 *  همهٔ stateهای داده/فیلتر/انتخاب/دیالوگ‌ها + منطقِ load (صفحه‌ای/کامل/
 *  بیشتر)، ساختِ کوئری، اجرای اکشن‌ها و خروجیِ فایل اینجا جمع شده‌اند تا
 *  ترکیبِ UI در `UsersScreen.kt` بماند. رفتار عیناً همانِ قبلِ تفکیک است:
 *  همان initializerها (کشِ حافظه، نمای پیش‌فرض، بدهکاران) و همان مسیرها.
 * ────────────────────────────────────────────────────────────────────────── */

/** اندازهٔ هر صفحه از فهرستِ کاربران (سمتِ سرور). */
internal const val PAGE_SIZE = 60

/** یک عملیاتِ گروهیِ در انتظارِ تأییدِ کاربر. */
internal data class PendingBulk(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val action: () -> Unit,
    val danger: Boolean = false,
    /**
     * عملیاتِ برگشت‌ناپذیرِ پرخطر (حذفِ گروهی): واژه‌ای که کاربر باید تایپ کند.
     * `null` یعنی تأییدِ ساده کافی است.
     */
    val confirmWord: String? = null
)

internal class UsersUiState(
    val scope: CoroutineScope,
    val context: Context,
    val session: Session,
    val store: SessionStore,
    monitoring: MonitoringSettings,
    var onSessionExpired: () -> Unit
) {
    private val requests = UsersRequestGate()
    private var listJob: kotlinx.coroutines.Job? = null
    private var moreJob: kotlinx.coroutines.Job? = null
    private var queryClock: java.time.Instant = java.time.Instant.now()
    private var activeQuery: com.mrm.pgmanager.data.model.UserQuery? = null
    var pageError by mutableStateOf<String?>(null)
    private var actionsInFlight by mutableStateOf(0)
    val actionBusy: Boolean get() = actionsInFlight > 0
    // Bulk vs single in-flight are tracked apart so each can gate the other
    // without a blanket lock: a bulk run gates single-row open/more/share,
    // a single run gates the bulk bar's mutating actions — but neither ever
    // gates Clear/All or row selection (captured ids are unaffected), so an
    // offline-queued action cannot freeze the selection indefinitely.
    private var bulkActionsInFlight by mutableStateOf(0)
    private var singleActionsInFlight by mutableStateOf(0)
    val bulkBusy: Boolean get() = bulkActionsInFlight > 0
    val singleBusy: Boolean get() = singleActionsInFlight > 0
    var waitingAction by mutableStateOf(false)
    var waitingLabel by mutableStateOf("")
    var editorSaving by mutableStateOf(false)
    var editorError by mutableStateOf<String?>(null)
    var editorWriteUnconfirmed by mutableStateOf(false)
    var onEditorCommitted: (Long?) -> Unit = {}
    var editorCommitVersion by mutableStateOf(0L)

    /**
     * Scope change (search/filter/sort/group/owner) keeps the selection: the
     * selected rows are snapshotted in [selectedRows], so previews and export
     * still know exactly who is selected even when they are filtered out of
     * the visible list. Only an explicit Clear/None or a completed action
     * drops ids.
     */
    fun changeScope() {
        requests.next(); listJob?.cancel(); moreJob?.cancel()
        loading = true; loadingMore = false; pageError = null
        users = emptyList(); activeQuery = null; localCountsComplete = false
    }

    fun cancelWaitingAction() { pendingOfflineAction.cancellationCallback().invoke() }

    fun saveEditor(action: suspend () -> Unit) {
        if (editorSaving || editorWriteUnconfirmed) return
        editorSaving = true; editorError = null
        val editedUser = selectedUser
        scope.launch {
            try {
                if (store.read() != session) return@launch
                action()
                currentCoroutineContext().ensureActive()
                if (store.read() != session) return@launch
                onEditorCommitted(editedUser?.id)
                editorWriteUnconfirmed = false
                // Create sheet closes itself (animated) on the commit
                // version bump below; removing it here snapped it shut.
                // A successful edit returns to this user's quick details, not
                // the list. The details owner refreshes on the commit version.
                editorCommitVersion++
                com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.action_done))
                load(resetHeader = false, silent = true)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                // پاسخِ حساب قبلی نباید فرم یا نشستِ حساب تازه را تغییر دهد.
                if (store.read() != session) return@launch
                editorWriteUnconfirmed = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                editorError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                if (PanelApi.isUnauthorized(e)) onSessionExpired()
            } finally { editorSaving = false }
        }
    }

    /**
     * تنظیماتِ مانیتورینگِ در حالِ استفاده. مقدارِ اولیه از پارامترِ کامپوزیبل
     * می‌آید و بعد از هر recomposition با `SideEffect` در `UsersScreen` تازه
     * می‌شود؛ state نیست عمداً — فقط متد‌ها آن را می‌خوانند.
     */
    var monitoringSettings: MonitoringSettings = monitoring
    private val pendingOfflineAction = PendingUserAction()

    /** کلیدِ کشِ فهرست برای این پنل. */
    val usersKey = PanelCache.usersKey(session)

    // ── دادهٔ فهرست و سربرگ ──────────────────────────────────────────────
    var users by mutableStateOf<List<PanelUser>>(PanelCache.get<List<PanelUser>>(usersKey) ?: emptyList())
    var query by mutableStateOf("")
    var loading by mutableStateOf(PanelCache.get<List<PanelUser>>(usersKey) == null)
    var error by mutableStateOf<String?>(null)
    var offlineAt by mutableStateOf<Long?>(null)
    var onlineCount by mutableStateOf(PanelCache.get<List<PanelUser>>(usersKey)?.count { it.isOnline } ?: 0)
    var lastUserStates by mutableStateOf<Map<Long, String>>(emptyMap())
    // شمارنده‌های سربرگ از خودِ پنل می‌آیند (فقط یک صفحه دانلود می‌شود).
    var counts by mutableStateOf<com.mrm.pgmanager.data.model.SystemStats?>(null)
    /**
     * True only when [users] is known to be the complete, unfiltered list
     * (loadAll, or a default-view page that covered the panel total).
     * Header counts may fall back to local numbers only then; a downloaded
     * page must never pose as the total when the stats request failed.
     */
    var localCountsComplete by mutableStateOf(false)

    // ── فیلتر/مرتب‌سازی/نمایش ────────────────────────────────────────────
    var currentFilter by mutableStateOf(UserFilter.ALL)
    // فیلترِ گروه — پنل خودش با پارامترِ `group` اعمالش می‌کند.
    var groupFilterId by mutableStateOf<Int?>(null)
    // فیلترِ مالک (`admin=`) — فقط در پنل‌های چندادمینی معنا دارد.
    var ownerFilter by mutableStateOf<String?>(null)
    var adminOptions by mutableStateOf<List<com.mrm.pgmanager.data.model.PanelAdmin>>(emptyList())
    var groupOptions by mutableStateOf<List<com.mrm.pgmanager.data.model.Group>>(emptyList())
    /** Distinct from "no groups": load failure / no permission, with retry. */
    var groupOptionsError by mutableStateOf<String?>(null)
    var groupOptionsLoading by mutableStateOf(false)
    var currentSort by mutableStateOf(UserSort.CREATED)
    var viewMode by mutableStateOf(store.readViewMode())

    // ── صفحه‌بندیِ سمتِ سرور ──────────────────────────────────────────────
    var totalMatches by mutableStateOf(0)
    var loadingMore by mutableStateOf(false)
    var endReached by mutableStateOf(false)
    var firstLoad by mutableStateOf(true)

    /**
     * آفستِ جمع‌شدنِ سربرگ (پیکسل). عمداً `val` رویِ MutableState مانده تا
     * همهٔ خواندن‌ها/نوشتن‌ها `scrollOffset.value` بمانند؛ loadها هم با
     * `resetHeader` صفرش می‌کنند (همان رفتارِ قبل از تفکیک).
     */
    val scrollOffset = mutableStateOf(0f)

    // ── انتخاب و دیالوگ‌ها ───────────────────────────────────────────────
    var selectedUser by mutableStateOf<PanelUser?>(null)
    var createUser by mutableStateOf(false)
    var deleteUser by mutableStateOf<PanelUser?>(null)
    var qrUser by mutableStateOf<PanelUser?>(null)
    var selectedUserIds by mutableStateOf<Set<Long>>(emptySet())
    /**
     * Snapshot of the selected rows, kept in lockstep with [selectedUserIds]
     * by the helpers below. This is what lets the selection survive search /
     * scope changes (where the rows leave the loaded list) while confirm
     * previews and export still name the actual users.
     */
    var selectedRows by mutableStateOf<Map<Long, PanelUser>>(emptyMap())

    fun toggleSelection(user: PanelUser) {
        if (user.id in selectedUserIds) {
            selectedUserIds = selectedUserIds - user.id
            selectedRows = selectedRows - user.id
        } else {
            selectedUserIds = selectedUserIds + user.id
            selectedRows = selectedRows + (user.id to user)
        }
    }

    /** Add [rows] to the selection (Select All never drops cross-scope picks). */
    fun addToSelection(rows: Collection<PanelUser>) {
        if (rows.isEmpty()) return
        selectedUserIds = selectedUserIds + rows.map { it.id }
        selectedRows = selectedRows + rows.associateBy { it.id }
    }

    /** Remove only [ids] from the selection (None / completed action). */
    fun removeFromSelection(ids: Set<Long>) {
        if (ids.isEmpty()) return
        selectedUserIds = selectedUserIds - ids
        selectedRows = selectedRows - ids
    }

    fun clearSelection() {
        selectedUserIds = emptySet()
        selectedRows = emptyMap()
    }

    /** Selected rows in selection order, refreshed from the loaded list when present. */
    fun selectedUsers(): List<PanelUser> {
        val loaded = users.associateBy { it.id }
        return selectedUserIds.mapNotNull { loaded[it] ?: selectedRows[it] }
    }
    var createMenuOpen by mutableStateOf(false)
    var bulkCreateOpen by mutableStateOf(false)
    var exportChooserOpen by mutableStateOf(false)
    var exportPending by mutableStateOf<Pair<String, List<PanelUser>>?>(null)
    var quickActionUser by mutableStateOf<PanelUser?>(null)
    var quickTemplateUser by mutableStateOf<PanelUser?>(null)
    var quickTemplates by mutableStateOf<List<UserTemplateItem>>(emptyList())
    var quickTemplatesLoading by mutableStateOf(true)
    var quickTemplatesFailed by mutableStateOf(false)
    var debtorDialogUser by mutableStateOf<PanelUser?>(null)
    var resetExpiryTarget by mutableStateOf<PanelUser?>(null)
    /** دیالوگِ «مدیریتِ دستگاه‌ها» (HWID) — از ورقهٔ جزئیات و اکشنِ سریع باز می‌شود. */
    var devicesUser by mutableStateOf<PanelUser?>(null)

    // ── عملیاتِ گروهی ────────────────────────────────────────────────────
    // انتخابگرِ گروه برای عملیاتِ گروهی
    var bulkGroupPicker by mutableStateOf(false)
    var bulkGroupAdd by mutableStateOf(true)
    // دیالوگِ عددی برای تمدید/افزودنِ حجمِ گروهی
    var bulkAmountKind by mutableStateOf<String?>(null)   // "days" یا "data"
    var bulkAmountText by mutableStateOf("")
    /** تعدادِ کاربرانِ متأثر از عملیات — از `dry_run` پنل؛ `-1` یعنی نامعلوم، `null` یعنی هنوز نرسیده. */
    var bulkPreviewCount by mutableStateOf<Int?>(null)
    var bulkPreviewLoading by mutableStateOf(false)
    var bulkRevokeConfirm by mutableStateOf(false)
    var showBulkTemplateDialog by mutableStateOf(false)
    var pendingBulk by mutableStateOf<PendingBulk?>(null)
    // پاک‌سازیِ منقضی‌ها — پیش‌نمایشِ منجمد (نام + شناسهٔ دقیقِ همان‌ها)؛
    // حذف فقط همان شناسه‌ها را می‌زند، نه ارزیابیِ دوبارهٔ هدف در پنل.
    var cleanupPreview by mutableStateOf<com.mrm.pgmanager.data.model.CleanupPreview?>(null)
    /**
     * هدفِ پاک‌سازیِ در جریان: `expired` (پیش‌فرض) یا `inactive` — دومی از
     * **PasarGuard v5.5** اضافه شده و بر اساسِ «آخرین فعالیت» فیلتر می‌کند.
     * فقط برای متنِ تأیید نگه داشته می‌شود؛ مجموعهٔ حذف در پیش‌نمایش منجمد است.
     */
    var cleanupTarget by mutableStateOf("expired")
    /** تعداد روزهای بی‌فعالیتی که فهرستِ فعلی با آن گرفته شده (برای متنِ تأیید). */
    var cleanupInactiveDays by mutableStateOf(0)
    /** دیالوگِ گرفتنِ تعداد روز برای پاک‌سازیِ کاربرانِ بی‌فعال. */
    var inactiveCleanupOpen by mutableStateOf(false)

    // ── بدهکاران ─────────────────────────────────────────────────────────
    var debtors by mutableStateOf(store.readDebtors())

    // کش derived: فیلتر و نقشه فقط وقتی debtors عوض شود از نو ساخته
    // می‌شوند، نه در هر خواندن/ردیف لیست.
    val debtorsForCurrentPanel: List<DebtorInfo> by derivedStateOf {
        debtors.values.filter { it.belongsToAdmin(session.baseUrl, session.username) }
    }
    val debtorByUsername: Map<String, DebtorInfo> by derivedStateOf {
        debtorsForCurrentPanel.associateBy { it.username }
    }
    fun debtorFor(user: PanelUser): DebtorInfo? = debtorByUsername[user.username]?.takeIf {
        it.canDisplayFor(session.baseUrl, user.id, user.username)
    }
    val debtorCount: Int
        get() {
            val mine = debtorsForCurrentPanel
            // فهرست کامل کاربران معلوم است: بدهکارِ کاربر حذف‌شده (در فهرست
            // نیست) شمرده نمی‌شود. فهرست ناقص/فیلتردار چنین حکمی نمی‌دهد.
            if (!localCountsComplete) return mine.size
            return mine.count { debt ->
                users.any { debt.canDisplayFor(session.baseUrl, it.id, it.username) }
            }
        }

    /** پس از حذف موفق کاربر، رکورد بدهکاری‌اش هم می‌رود تا شمارش نماند. */
    fun removeDebtorsFor(deleted: Collection<PanelUser>) {
        if (deleted.isEmpty()) return
        var changed = false
        deleted.forEach { user ->
            val debt = debtorFor(user) ?: return@forEach
            if (store.removeDebtorIfUnchanged(debt)) changed = true
        }
        if (changed) reloadDebtors()
    }

    /** آیا فیلترِ فعلی را پنل می‌تواند اعمال کند؟ (بدهکار و نزدیک‌به‌سقف محلی‌اند) */
    val serverMode: Boolean
        get() = currentFilter.serverSide

    fun reloadDebtors() { debtors = store.readDebtors() }

    /** هر دو ورودیِ تسویه (جزئیات و فرمِ بدهی) دقیقاً همین گاردها را دارند. */
    fun clearDebt(user: PanelUser, expected: DebtorInfo?): Boolean {
        if (store.read() != session || expected == null ||
            !expected.canDisplayFor(session.baseUrl, user.id, user.username)) return false
        if (!store.removeDebtorIfUnchanged(expected)) { reloadDebtors(); return false }
        reloadDebtors()
        com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.us_debt_cleared))
        if (expected.canAutoEnable(session.baseUrl, user.id, user.username)) {
            scope.launch {
                runCatching {
                    com.mrm.pgmanager.data.api.DebtorActions.enableAfterClear(session, expected, store)
                }.onSuccess { enabled ->
                    if (enabled) {
                        patchRows(setOf(user.id)) { it.copy(status = optimisticEnabledStatus(it)) }
                        load(resetHeader = false, silent = true)
                        com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.us_user_enabled))
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                    )
                }
            }
        }
        return true
    }

    fun fetchSub(user: PanelUser, onResult: (PanelUser) -> Unit) {
        scope.launch {
            runCatching { PanelApi.user(session, user) }.onSuccess(onResult)
                .onFailure { com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.ud_sub_failed)) }
        }
    }

    fun copySubWithFetch(user: PanelUser) {
        if (user.subUrl.isNotBlank()) copySubscription(context, user)
        else fetchSub(user) { fetched ->
            // A fetched user can still have no link; never report a copy
            // of an empty string as success.
            if (fetched.subUrl.isBlank()) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.ud_sub_empty))
            } else copySubscription(context, fetched)
        }
    }

    fun qrWithFetch(user: PanelUser) {
        if (user.subUrl.isNotBlank()) qrUser = user
        else fetchSub(user) { fetched ->
            if (fetched.subUrl.isBlank()) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.ud_sub_empty))
            } else qrUser = fetched
        }
    }

    /** نمای پیش‌فرض (بدونِ جست‌وجو/فیلتر/مرتب‌سازیِ خاص) — تنها نمایی که کش می‌شود. */
    fun isDefaultView(): Boolean =
        query.isBlank() && currentFilter == UserFilter.ALL && groupFilterId == null &&
            ownerFilter == null && currentSort == UserSort.CREATED

    fun buildQuery(offset: Int, limit: Int = PAGE_SIZE): com.mrm.pgmanager.data.model.UserQuery {
        val expiring = if (currentFilter == UserFilter.EXPIRING_SOON)
            com.mrm.pgmanager.data.model.UserQuery.expiringWindow(com.mrm.pgmanager.data.model.UserQuery.expiringWindowDays(monitoringSettings.nearExpiryDays), queryClock)
        else null
        return com.mrm.pgmanager.data.model.UserQuery(
            search = query.trim().takeIf { it.isNotBlank() },
            status = currentFilter.panelStatus,
            online = currentFilter.panelOnline,
            groupId = groupFilterId,
            sort = currentSort.panelSort,
            expireAfter = expiring?.first,
            expireBefore = expiring?.second,
            noDataLimit = currentFilter.panelNoDataLimit,
            noExpire = currentFilter.panelNoExpire,
            noGroup = currentFilter.panelNoGroup,
            admin = ownerFilter,
            offset = offset,
            limit = limit
        )
    }

    /**
     * تعدادِ دستگاه (hwid_count) غنی‌سازیِ پاسخِ لیست است و پنل آن را در
     * همهٔ پاسخ‌ها نمی‌فرستد؛ یک رفرشِ بدونِ آن نباید بجِ دستگاهِ
     * ردیف‌ها را پاک کند (باگِ «باز و بستنِ پنجرهٔ کاربر بج‌ها را
     * می‌برد»). هرجا مقدارِ تازه null است و مقدارِ قبلی را داریم،
     * همان قبلی می‌ماند.
     */
    private val hwidCountMemory = HashMap<Long, Int>()

    private fun preserveHwidCounts(incoming: List<PanelUser>): List<PanelUser> {
        incoming.forEach { u -> u.hwidCount?.let { hwidCountMemory[u.id] = it } }
        users.forEach { u -> u.hwidCount?.let { hwidCountMemory[u.id] = it } }
        if (hwidCountMemory.isEmpty() || incoming.isEmpty()) return incoming
        return incoming.map { u ->
            if (u.hwidCount == null) hwidCountMemory[u.id]?.let { c -> u.copy(hwidCount = c) } ?: u else u
        }
    }

    /**
     * همان چسباندن، در مسیرِ رندر: ردیف‌ها از processedUsers می‌آیند و
     * این تابع آخرین فیلترِ قبلِ نمایش است — هر مسیری که فهرست را عوض
     * کرده باشد (رفرش، کش، سِیدِ اولیه) از این‌جا رد می‌شود، پس بجِ
     * دستگاه تا وقتی مقدارِ تازه‌ای از پنل نرسد با مقدارِ شناخته‌شده
     * می‌ماند و فقط با عددِ تازه آپدیت می‌شود.
     */
    internal fun withKnownHwidCounts(list: List<PanelUser>): List<PanelUser> {
        list.forEach { u -> u.hwidCount?.let { hwidCountMemory[u.id] = it } }
        if (hwidCountMemory.isEmpty()) return list
        return list.map { u ->
            if (u.hwidCount == null) hwidCountMemory[u.id]?.let { c -> u.copy(hwidCount = c) } ?: u else u
        }
    }

    /**
     * A device was forgotten/reset in the devices dialog: the row badge
     * (and its memory, which would otherwise resurrect the old count on
     * the next refresh) moves to the exact remaining count immediately.
     */
    fun setKnownHwidCount(userId: Long, count: Int) {
        val exact = count.coerceAtLeast(0)
        hwidCountMemory[userId] = exact
        patchRows(setOf(userId)) { it.copy(hwidCount = exact) }
        if (selectedUser?.id == userId) selectedUser = selectedUser?.copy(hwidCount = exact)
        selectedRows[userId]?.let { selectedRows = selectedRows + (userId to it.copy(hwidCount = exact)) }
    }

    /**
     * بارگذاریِ صفحه‌ایِ سمتِ سرور — حالتِ عادی.
     * فقط همان چند ده کاربری که دیده می‌شوند از شبکه می‌آیند.
     */
    fun loadPage(silent: Boolean = false, resetHeader: Boolean = true) {
        val ticket = requests.next()
        listJob?.cancel(); moreJob?.cancel(); loadingMore = false; pageError = null
        queryClock = java.time.Instant.now()
        val querySnapshot = buildQuery(0)
        activeQuery = querySnapshot
        listJob = scope.launch {
            if (!silent) loading = true
            error = null
            endReached = false
            // رفرشِ بی‌صدا (خودکار/پس از عملیات) همان تعداد سطری را می‌گیرد که الان روی
            // صفحه است؛ وگرنه کاربری که سه صفحه پایین رفته بود با هر رفرش به ۶۰ سطرِ اول
            // پرت می‌شد. سقفِ تک‌درخواستیِ ۶۰۰ سطر هم دمِ فهرستِ بلندتر را بی‌صدا
            // می‌انداخت؛ حالا در تکه‌های ۶۰۰تایی تا پوششِ همهٔ سطرهای بارگذاری‌شده می‌رویم.
            val refreshTarget = if (silent) maxOf(PAGE_SIZE, users.size) else PAGE_SIZE
            val defaultView = isDefaultView()
            // فاز ۶.۲ — رفرشِ بی‌صدا لیست را «جایگزین» نمی‌کند، «هم‌تراز» می‌کند:
            // ردیف‌های تازه از پنل می‌آیند، ولی ترتیبِ فعلی و ردیف‌هایی که هنوز
            // در پاسخ نیستند دست‌نخورده می‌مانند تا لیست نلرزد.
            val previousOrder = if (silent) users.map { it.id } else emptyList()
            runCatching {
                val collected = mutableListOf<PanelUser>()
                var total = 0
                for (offset in usersRefreshOffsets(refreshTarget)) {
                    if (collected.size >= refreshTarget) break
                    if (total > 0 && collected.size >= total) break
                    val chunk = PanelApi.usersPage(
                        session,
                        querySnapshot.copy(
                            offset = offset,
                            limit = minOf(PAGE_SIZE * 10, refreshTarget - offset)
                        )
                    )
                    total = chunk.total
                    if (chunk.users.isEmpty()) break
                    collected += chunk.users
                }
                com.mrm.pgmanager.data.model.UsersPage(collected, total)
            }.onSuccess { page ->
                currentCoroutineContext().ensureActive()
                if (!requests.accepts(ticket) || querySnapshot != buildQuery(0)) return@launch
                val fresh = if (previousOrder.isEmpty()) page.users else {
                    val incoming = page.users.associateBy { it.id }
                    val merged = previousOrder.mapNotNull { incoming[it] } + page.users.filter { it.id !in previousOrder }
                    merged.ifEmpty { page.users }
                }
                users = preserveHwidCounts(fresh)
                totalMatches = page.total
                localCountsComplete = defaultView && page.users.size >= page.total
                endReached = page.users.isEmpty() || page.users.size >= page.total
                offlineAt = null
                if (resetHeader) scrollOffset.value = 0f
                if (defaultView) {
                    // همان نقشی که loadAll برای کشِ حافظه/دیسک داشت — حالا در مسیرِ عادی هم:
                    // برگشتن به این تب دوباره اسکلت+درخواست نمی‌شود و حالتِ آفلاین داده دارد.
                    PanelCache.put(usersKey, users)
                    if (monitoringSettings.offlineCacheEnabled) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            // فهرستِ کاملی که MonitoringWorker هر ۱۵ دقیقه می‌نویسد را با یک صفحه
                            // خراب نمی‌کنیم؛ فقط اگر این صفحه خودش کلِ فهرست است یا کشِ دیسک کهنه/غایب است.
                            // و حتی وقتی فهرست کامل است، هر رفرشِ خودکار (شاید هر ۵ ثانیه) دیسک را
                            // بازنویسی نمی‌کند؛ رمزنگاری و نوشتنِ کلِ prefs برای کشِ آفلاین حداکثر دقیقه‌ای یک‌بار کافی است.
                            val age = store.usersCacheAgeMs(session)
                            val complete = page.users.size >= page.total
                            if (age == null || (complete && age > 60_000L) || age > 30L * 60L * 1000L) store.saveUsersCache(session, users)
                        }
                    }
                }
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (!requests.accepts(ticket) || querySnapshot != buildQuery(0)) return@launch
                if (PanelApi.isUnauthorized(it)) {
                    onSessionExpired()
                    loading = false
                    return@launch
                } else if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) {
                    users = emptyList()
                    onlineCount = 0
                    offlineAt = null
                    PanelCache.invalidate(usersKey)
                    store.invalidateUsersCache(session)
                    error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                } else {
                    val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it)
                    val cache = if (defaultView && users.isEmpty() && monitoringSettings.offlineCacheEnabled &&
                        com.mrm.pgmanager.data.AdminAccess.can("users", "read") &&
                        com.mrm.pgmanager.utils.ApiErrorMapper.isTransient(kind)) store.readUsersCache(session) else null
                    if (cache != null) {
                        users = cache.first
                        offlineAt = cache.second
                        endReached = true
                        error = null
                    } else if (!silent) {
                        val friendly = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                        // ردیف‌ها روی صفحه‌اند: خطای رفرش نباید لیست را ببلعد — اسنک‌بار کافی است.
                        if (users.isNotEmpty()) com.mrm.pgmanager.ui.feedback.AppFeedback.error(friendly) else error = friendly
                    }
                }
            }
            // شمارنده‌های سربرگ از خودِ پنل، نه از روی صفحهٔ دانلودشده.
            runCatching { PanelApi.systemStats(session) }
                .onSuccess { if (requests.accepts(ticket)) { counts = it; onlineCount = it.onlineUsers } }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            if (requests.accepts(ticket)) loading = false
        }
    }

    /** صفحهٔ بعدی — با نزدیک‌شدن به تهِ فهرست صدا زده می‌شود. */
    fun loadMore() {
        if (!serverMode || loadingMore || endReached || loading || activeQuery != buildQuery(0)) return
        val querySnapshot = buildQuery(0)
        val ticket = requests.next()
        val offset = users.size
        pageError = null
        loadingMore = true
        moreJob = scope.launch {
            runCatching { PanelApi.usersPage(session, querySnapshot.copy(offset = offset)) }.onSuccess { page ->
                currentCoroutineContext().ensureActive()
                if (!requests.accepts(ticket) || querySnapshot != buildQuery(0)) return@launch
                val seen = users.map { it.id }.toSet()
                users = users + page.users.filterNot { seen.contains(it.id) }
                totalMatches = page.total
                endReached = page.users.isEmpty() || users.size >= page.total
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (!requests.accepts(ticket) || querySnapshot != buildQuery(0)) return@launch
                if (PanelApi.isUnauthorized(it)) {
                    onSessionExpired()
                } else if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) {
                    users = emptyList()
                    onlineCount = 0
                    offlineAt = null
                    PanelCache.invalidate(usersKey)
                    store.invalidateUsersCache(session)
                    error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                }
                else pageError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
            }
            if (requests.accepts(ticket)) loadingMore = false
        }
    }

    /**
     * بارگذاریِ کاملِ فهرست — فقط برای فیلترهایی که پنل نمی‌شناسد (بدهکار،
     * نزدیک‌به‌سقف) و برای کشِ آفلاین و تشخیصِ تغییرِ وضعیتِ کاربران.
     */
    fun loadAll(resetHeader: Boolean = true, silent: Boolean = false) {
        val ticket = requests.next()
        listJob?.cancel(); moreJob?.cancel(); loadingMore = false; pageError = null
        queryClock = java.time.Instant.now()
        val querySnapshot = buildQuery(0)
        activeQuery = querySnapshot
        listJob = scope.launch {
            if (!silent) loading = true
            error = null
            runCatching {
                val list = PanelApi.users(session)
                currentCoroutineContext().ensureActive()
                if (!requests.accepts(ticket) || querySnapshot != buildQuery(0)) return@launch
                val mergedList = preserveHwidCounts(list)
                users = mergedList; onlineCount = list.count { it.isOnline }
                totalMatches = list.size
                localCountsComplete = true
                PanelCache.put(usersKey, mergedList)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val age = store.usersCacheAgeMs(session)
                    if (age == null || age > 60_000L) store.saveUsersCache(session, mergedList)
                }
                offlineAt = null
                val settings = store.readMonitoringSettings()
                val nextStates = list.associate { u ->
                    val usage = if (u.dataLimit > 0L) com.mrm.pgmanager.utils.roundedPercent(u.usedTraffic, u.dataLimit) else 0
                    val nearExpiry = DateLogic.isNearExpiry(u.expire, settings.nearExpiryDays)
                    u.id to "${u.status}|$usage|$nearExpiry"
                }
                // Shared baseline with the background worker (this used
                // to be an in-memory map, so foreground and worker both
                // posted the same transition, and a stale user signature
                // re-baselines silently exactly like the worker).
                // Transitions are claimed atomically; a dropped
                // notification keeps the old entry so it retries.
                val signature = settings.userBaselineSignature()
                val baselineStale = store.readMonitoringSignature(session, "users") != signature
                val oldStates = store.readNotificationStates(session)
                val advanced = nextStates.toMutableMap()
                val perUserNotifications = settings.notificationsEnabled &&
                    (settings.notifyLimited || settings.notifyExpired || settings.notifyNearLimit || settings.notifyNearExpiry)
                if (perUserNotifications && !baselineStale && oldStates.isNotEmpty()) {
                    list.forEach { u ->
                        val previous = oldStates[u.id] ?: return@forEach
                        val current = nextStates[u.id] ?: return@forEach
                        if (previous == current) return@forEach
                        val usage = if (u.dataLimit > 0L) com.mrm.pgmanager.utils.roundedPercent(u.usedTraffic, u.dataLimit) else 0
                        val oldUsage = previous.split("|").getOrNull(1)?.toIntOrNull() ?: 0
                        val kinds = buildList {
                            if (settings.notifyLimited && u.status == "limited" && !previous.startsWith("limited")) add("limited")
                            if (settings.notifyExpired && u.status == "expired" && !previous.startsWith("expired")) add("expired")
                            if (settings.notifyNearLimit && usage >= settings.nearLimitPercent && oldUsage < settings.nearLimitPercent) add("near_limit")
                            // قبلاً "near_expire" بود و با طرحِ "near_expiry" ورکر دو اعلان می‌ساخت.
                            if (settings.notifyNearExpiry && current.substringAfterLast("|").toBoolean() && !previous.substringAfterLast("|").toBoolean()) add("near_expiry")
                        }
                        if (kinds.isEmpty()) return@forEach
                        if (!store.claimNotificationState(session, u.id, previous, current)) {
                            advanced.remove(u.id)
                            return@forEach
                        }
                        var delivered = true
                        kinds.forEach { kind ->
                            // F2: kind همان کلید MUTE_TARGETS است تا اعلان پیش‌زمینه هم
                            // دکمه‌ی بی‌صداکردن داشته باشد و IDاش با ورکر یکی بماند.
                            val (title, text) = when (kind) {
                                "limited" -> context.getString(R.string.us_n_limited) to context.getString(R.string.us_n_limited_body, u.username)
                                "expired" -> context.getString(R.string.us_n_expired) to context.getString(R.string.us_n_expired_body, u.username)
                                "near_limit" -> context.getString(R.string.us_n_near_limit) to context.getString(R.string.us_n_near_limit_body, u.username, usage)
                                else -> context.getString(R.string.us_n_near_expiry) to context.getString(R.string.us_n_near_expiry_body, u.username)
                            }
                            if (!NotificationHelper.post(context, com.mrm.pgmanager.utils.NotificationIds.userEvent(kind, u.id), NotificationHelper.CHANNEL_EVENTS, title, text, targetUsername = u.username, targetSession = session, targetUserId = u.id, kind = kind)) {
                                delivered = false
                            }
                        }
                        if (!delivered) {
                            store.revertNotificationState(session, u.id, current, previous)
                            advanced[u.id] = previous
                        }
                    }
                }
                if (store.read() == session) {
                    store.mergeNotificationStates(session, oldStates, advanced)
                    store.saveMonitoringSignature(session, "users", signature)
                }
                lastUserStates = advanced
                if (resetHeader) scrollOffset.value = 0f
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (!requests.accepts(ticket) || querySnapshot != buildQuery(0)) return@launch
                if (PanelApi.isUnauthorized(it)) {
                    onSessionExpired()
                    loading = false
                    return@launch
                } else if (com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN) {
                    users = emptyList()
                    onlineCount = 0
                    offlineAt = null
                    PanelCache.invalidate(usersKey)
                    store.invalidateUsersCache(session)
                    error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                } else {
                    val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it)
                    val cache = if (monitoringSettings.offlineCacheEnabled &&
                        com.mrm.pgmanager.data.AdminAccess.can("users", "read") &&
                        com.mrm.pgmanager.utils.ApiErrorMapper.isTransient(kind)) store.readUsersCache(session) else null
                    if (cache != null) {
                        users = preserveHwidCounts(cache.first)
                        // شمارش از روی همان فهرستِ کش‌شده (مثل مسیر موفقیت)؛ صفرگذاشتن،
                        // کارتِ «آنلاین» را در فیلترهای محلیِ آفلاین بی‌دلیل خالی می‌کرد.
                        onlineCount = cache.first.count { it.isOnline }
                        offlineAt = cache.second
                        error = null
                    } else if (!silent) {
                        // پیامِ انسانی جای متنِ خام: «به پنل دسترسی پیدا نشد…»
                        val friendly = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it)
                        // ردیف‌ها روی صفحه‌اند: خطای رفرش نباید لیست را ببلعد — اسنک‌بار کافی است.
                        if (users.isNotEmpty()) com.mrm.pgmanager.ui.feedback.AppFeedback.error(friendly) else error = friendly
                    }
                }
            }
            if (requests.accepts(ticket)) loading = false
        }
    }

    /**
     * پیش‌نمایشِ عملیاتِ گروهیِ عددی (تمددید/افزودنِ حجم) با `dry_run` پنل.
     *
     * چرا لازم است؟ چون پنل فقط کاربرانی را می‌گیرد که واقعاً هدفِ معتبرند
     * (مثلاً کاربرِ بدونِ تاریخِ انقضا در «افزودن روز» بی‌اثر است) و ادمین بدونِ
     * این عدد فکر می‌کند همهٔ انتخاب‌شده‌ها تغییر کرده‌اند.
     */
    private val bulkPreviewRequests = UsersRequestGate()
    private var bulkPreviewJob: kotlinx.coroutines.Job? = null

    /** خروج از فرم هم نتیجهٔ در راه را باطل می‌کند، حتی اگر شبکه لغو را نپذیرد. */
    fun cancelBulkPreview() {
        bulkPreviewRequests.next()
        bulkPreviewJob?.cancel()
        bulkPreviewJob = null
        bulkPreviewCount = null
        bulkPreviewLoading = false
    }

    fun loadBulkPreview(
        kind: String,
        ids: Set<Long>,
        fetch: suspend (Session, Set<Long>, String) -> Int = { account, targets, type ->
            PanelApi.bulkPreview(account, targets, type)
        }
    ) {
        val ticket = bulkPreviewRequests.next()
        bulkPreviewJob?.cancel()
        bulkPreviewCount = null
        bulkPreviewLoading = false
        if (ids.isEmpty() || store.read() != session) return
        val targets = ids.toSet()
        bulkPreviewLoading = true
        bulkPreviewJob = scope.launch {
            try {
                if (store.read() != session) return@launch
                val count = fetch(session, targets, kind)
                currentCoroutineContext().ensureActive()
                if (bulkPreviewRequests.accepts(ticket) && store.read() == session) {
                    bulkPreviewCount = count
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (bulkPreviewRequests.accepts(ticket) && store.read() == session) {
                    bulkPreviewCount = -1
                }
            } finally {
                if (bulkPreviewRequests.accepts(ticket)) bulkPreviewLoading = false
            }
        }
    }

    /**
     * Group choices for the filter and bulk picker. Failure keeps any prior
     * list and records the error — it must never look like "no groups".
     * Panel: read_simple or read (neither implies the other); PanelApi picks.
     */
    fun loadGroupOptions() {
        if (groupOptionsLoading) return
        groupOptionsLoading = true
        scope.launch {
            try {
                groupOptions = PanelApi.groups(session)
                groupOptionsError = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                groupOptionsError = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, error)
            } finally {
                groupOptionsLoading = false
            }
        }
    }

    /** مسیرِ درست را خودش انتخاب می‌کند. */
    fun load(resetHeader: Boolean = true, silent: Boolean = false) {
        if (serverMode) loadPage(silent = silent, resetHeader = resetHeader)
        else loadAll(resetHeader = resetHeader, silent = silent)
    }

    /**
     * **وصلهٔ موضعیِ ردیف‌ها (فاز ۶.۱)** — قلبِ «Optimistic UI».
     *
     * چرا: پیش از این هر عملیات بعد از موفقیت `load()` می‌زد که (الف) اسکلتِ
     * بارگذاری را روشن می‌کرد، (ب) سربرگ را جمع می‌کرد و (ج) لیست را از صفر
     * می‌ساخت. کاربر بعد از تأییدِ هر عمل یک سکوتِ بصری و یک پرشِ اسکرول
     * می‌دید. حالا تغییر **همان لحظه** روی ردیف‌های موجود اعمال می‌شود و بعد
     * یک رفرشِ بی‌صدا فقط برای هم‌ترازی با پنل می‌آید.
     */
    fun patchRows(ids: Set<Long>, transform: (PanelUser) -> PanelUser) {
        if (ids.isEmpty()) return
        users = users.map { if (it.id in ids) transform(it) else it }
    }

    /**
     * برداشتنِ فوریِ ردیف‌ها از لیست (برای حذف).
     *
     * عمداً بازگردانی («rollback») ندارد: اگر پنل نپذیرد، `runAction` پیام می‌دهد
     * و رفرشِ بی‌صدا ردیف را از خودِ پنل برمی‌گرداند. برگرداندنِ خوش‌بینانه‌یِ
     * ردیفی که شاید واقعاً حذف شده باشد، بدترین حالت است (کاربر فکر می‌کند اپ
     * دروغ گفته) — اینجا صداقت را به سرعت ترجیح می‌دهیم.
     */
    fun removeRows(ids: Set<Long>) {
        if (ids.isEmpty()) return
        users = users.filterNot { it.id in ids }
        totalMatches = (totalMatches - ids.size).coerceAtLeast(0)
    }

    /** عکسِ لحظه‌ایِ ردیف‌های هدف — برای بازگردانی در صورتِ خطا. */
    fun snapshotRows(ids: Set<Long>): Map<Long, PanelUser> =
        if (ids.isEmpty()) emptyMap() else users.filter { it.id in ids }.associateBy { it.id }

    /** فقط پیش‌نمایشِ هنوز دست‌نخورده برگردد؛ نه ردیفِ خارج از دامنه یا دادهٔ تازه. */
    fun restoreRows(snapshot: Map<Long, PanelUser>, preview: Map<Long, PanelUser>) {
        users = rollbackUserRows(users, snapshot, preview)
    }

    /**
     * اجرای عملیات با پیش‌نمایشِ فوری.
     *
     * ترتیب عمدی است: **اول** وصله، **بعد** درخواست. اگر درخواست شکست بخورد
     * عکسِ لحظه‌ای برمی‌گردد و پنل هم بی‌صدا هم‌تراز می‌شود؛ اگر موفق شود فقط
     * یک رفرشِ بی‌صدا می‌آید (بدونِ اسکلت و بدونِ پرشِ اسکرول).
     */
    fun runOptimistic(
        ids: Set<Long>,
        notification: Pair<String, String>? = null,
        undo: (suspend () -> Unit)? = null,
        /** True for bulk-bar/dialog actions; gates single-row actions while running. */
        bulk: Boolean = false,
        resultMessage: ((Any?) -> Pair<String, String>?)? = null,
        patch: (PanelUser) -> PanelUser,
        action: suspend () -> Any?
    ) {
        // The preview patch is unconditional: a bulk run that leaves rows
        // frozen until the server answers (the old applyPreview=false) reads
        // as a hang, and rollback below already covers failure. Selection is
        // retained for the whole run and only the captured ids are dropped
        // on success, so picks made meanwhile survive.
        val snapshot = snapshotRows(ids)
        val querySnapshot = buildQuery(0)
        patchRows(ids, patch)
        val preview = snapshotRows(ids)
        runAction(
            notification = notification,
            undo = undo,
            rollback = {
                if (store.read() == session && buildQuery(0) == querySnapshot) {
                    restoreRows(snapshot, preview)
                }
            },
            selectionToClear = ids,
            bulk = bulk,
            resultMessage = resultMessage
        ) { action() }
    }

    /**
     * اجرای یک عملیاتِ نوشتاری با بازخوردِ واحد.
     *
     * @param notification (عنوان، متن) — اسنکِ موفقیت + (اختیاری) اعلانِ سیستمی.
     * @param undo عملِ **معکوس** برای «بازگرداندن»؛ اگر داده شود، اسنک یک اکشن
     *   «بازگرداندن» می‌گیرد. فقط برای عملیات‌های برگشت‌پذیر پر می‌شود
     *   (فعال/غیرفعال، افزودن/کاستنِ زمان و حجم). حذف و ریستِ مصرف برگشت‌پذیر نیستند.
     * @param successMessage پیامِ موفقیتِ مستقل (برای اجرای undo که عنوانِ اعلان ندارد).
     */
    fun runAction(
        notification: Pair<String, String>? = null,
        undo: (suspend () -> Unit)? = null,
        successMessage: String? = null,
        /**
         * بازگردانیِ پیش‌نمایشِ خوش‌بینانه در صورتِ خطا (فاز ۶.۱). برای عملیاتِ
         * بدونِ وصله (حذف/ساخت) عمداً خالی می‌ماند — وگرنه ردیفی که پنل واقعاً
         * حذف کرده به لیست برمی‌گشت و کاربر فکر می‌کرد حذف نشده.
         */
        rollback: (() -> Unit)? = null,
        selectionToClear: Set<Long> = emptySet(),
        /** True for bulk actions; see [bulkBusy]. */
        bulk: Boolean = false,
        /**
         * Caller-specific failure reporting (partial cleanup, next-plan
         * unconfirmed). Return true when handled so the generic error
         * (and its retry, which would repeat a partly-applied write)
         * is skipped. Also invoked when the single-flight gate refuses
         * the action, with an [IllegalStateException], so callers that
         * set a busy flag never wait forever.
         */
        onFailure: ((Throwable) -> Boolean)? = null,
        /**
         * Builds the success (title, body) from the action's actual
         * result — e.g. the panel's affected count — instead of the
         * precomputed selected-count claim. Null keeps [notification].
         */
        resultMessage: ((Any?) -> Pair<String, String>?)? = null,
        action: suspend () -> Any?
    ) {
        // Single-flight gate: while any user action (single or bulk,
        // including one waiting for a connection) is running, a second
        // mutating action is refused instead of racing it — enable then
        // delete, disable then enable, and similar contradictions used to
        // both reach the panel. The optimistic preview of the refused
        // action is rolled back so the row never shows a change that
        // was not sent. Browsing/selection stay available.
        if (actionsInFlight > 0) {
            rollback?.invoke()
            com.mrm.pgmanager.ui.feedback.AppFeedback.info(
                context.getString(R.string.us_action_busy)
            )
            onFailure?.invoke(IllegalStateException("Another user action is already running"))
            return
        }
        actionsInFlight++
        if (bulk) bulkActionsInFlight++ else singleActionsInFlight++
        val job = scope.launch {
            currentCoroutineContext().ensureActive()
            if (store.read() != session) {
                rollback?.invoke()
                onFailure?.invoke(IllegalStateException("Account changed"))
                return@launch
            }
            if (!com.mrm.pgmanager.utils.NetworkStatus.isOnline(context)) {
                val waitingJob = currentCoroutineContext().job
                if (!pendingOfflineAction.tryClaim(waitingJob)) {
                    rollback?.invoke()
                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(
                        context.getString(R.string.us_action_already_waiting),
                        actionLabel = context.getString(R.string.us_cancel),
                        onAction = pendingOfflineAction.cancellationCallback()
                    )
                    onFailure?.invoke(IllegalStateException("Another action is waiting for a connection"))
                    return@launch
                }
                waitingLabel = listOfNotNull(notification?.first ?: successMessage ?: context.getString(R.string.action_done), notification?.second).joinToString(" — ")
                waitingAction = true
                try {
                    // اکشنِ اسنک «لغو» است، نه Retryای که یک job دوم بسازد.
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        context.getString(R.string.err_offline_queued),
                        actionLabel = context.getString(R.string.us_cancel),
                        onAction = pendingOfflineAction.cancellationCallback()
                    )
                    val connected = com.mrm.pgmanager.utils.NetworkStatus.awaitOnline(context)
                    currentCoroutineContext().ensureActive()
                    if (!connected || store.read() != session) {
                        rollback?.invoke()
                        if (!connected) com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.us_action_wait_expired))
                        onFailure?.invoke(IllegalStateException("Action did not run"))
                        return@launch
                    }
                } catch (e: CancellationException) {
                    rollback?.invoke()
                    onFailure?.invoke(IllegalStateException("Action cancelled"))
                    throw e
                } finally {
                    pendingOfflineAction.release(waitingJob)
                    waitingAction = false
                }
            }
            currentCoroutineContext().ensureActive()
            if (store.read() != session) {
                rollback?.invoke()
                onFailure?.invoke(IllegalStateException("Account changed"))
                return@launch
            }
            runCatching { action() }.onFailure {
                if (it is CancellationException) {
                    rollback?.invoke()
                    onFailure?.invoke(IllegalStateException("Action cancelled"))
                    throw it
                }
                if (store.read() != session) {
                    rollback?.invoke()
                    onFailure?.invoke(IllegalStateException("Account changed"))
                    return@launch
                }
                // پیش‌نمایشِ خوش‌بینانه باید فوراً پس گرفته شود؛ بعدش پیامِ خطا.
                // رفرشِ بی‌صدا هم می‌آید تا اگر بخشی از تغییرات روی پنل اعمال شده
                // بود، لیست به واقعیتِ سرور برگردد (نه به حدسِ ما).
                rollback?.invoke()
                load(resetHeader = false, silent = true)
                val kind = com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(it)
                // عمداً `error` (state خطای سطحِ صفحه) را دست نمی‌زنیم: آن state
                // فقط برای شکستِ بارگذاریِ خودِ فهرست است. خطای یک اکشن (مثلاً
                // ناموفق‌بودنِ غیرفعال‌سازی) از طریق اسنک گزارش می‌شود؛ در غیر این
                // صورت فهرستِ سالمِ روی صفحه با یک صفحهٔ خطای تمام‌صفحه عوض می‌شد
                // و کاربر context کاری‌اش را از دست می‌داد (یافتهٔ B4 ممیزی UX).
                val handled = onFailure?.invoke(it) == true
                if (kind == com.mrm.pgmanager.utils.ApiErrorKind.UNAUTHORIZED) {
                    onSessionExpired()
                } else if (!handled) {
                    // خطاهای گذرا «تلاش دوباره» می‌گیرند؛ متنِ خام فقط در جزئیاتِ فنی.
                    val retryable = com.mrm.pgmanager.utils.ApiErrorMapper.isTransient(kind)
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                        message = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, it),
                        actionLabel = if (retryable) context.getString(R.string.err_retry) else null,
                        onAction = if (retryable) {
                            singleUseCallback { runAction(
                                notification = notification,
                                undo = undo,
                                successMessage = successMessage,
                                rollback = rollback,
                                selectionToClear = selectionToClear,
                                bulk = bulk,
                                onFailure = onFailure,
                                resultMessage = resultMessage,
                                action = action
                            ) }
                        } else null,
                        detail = com.mrm.pgmanager.utils.ApiErrorMapper.technical(it)
                    )
                }
            }.onSuccess { result ->
                if (store.read() != session) return@launch
                val resultNotification = resultMessage?.invoke(result)
                removeFromSelection(selectionToClear)
                // بازخوردِ در‌جا (اسنک + لمس) فوری است؛ اعلانِ سیستمی فقط وقتی
                // خودِ کاربر در تنظیمات فعالش کرده باشد می‌رود (تنظیمات ← رویدادها).
                com.mrm.pgmanager.utils.Haptics.confirm(context)
                // یک «بازگرداندن» کافی است: undoِ خودِ undo پیشنهاد نمی‌شود.
                val undoRunner: (() -> Unit)? = undo?.let { inverse ->
                    singleUseCallback {
                        runAction(successMessage = context.getString(R.string.undo_done)) { inverse() }
                    }
                }
                val headline = resultNotification?.first ?: notification?.first ?: successMessage
                when {
                    undoRunner != null -> com.mrm.pgmanager.ui.feedback.AppFeedback.success(
                        headline ?: context.getString(R.string.action_done),
                        actionLabel = context.getString(R.string.undo),
                        onAction = undoRunner
                    )
                    headline != null -> com.mrm.pgmanager.ui.feedback.AppFeedback.success(headline)
                }
                (resultNotification ?: notification)?.let { (title, message) ->
                    val settings = store.readMonitoringSettings()
                    if (settings.notificationsEnabled && settings.notifyUserActions) NotificationHelper.post(context, com.mrm.pgmanager.utils.NotificationIds.userAction(title, message), NotificationHelper.CHANNEL_ACTIONS, title, message, targetSession = session)
                }
                // فاز ۶.۲ — رفرشِ بی‌صدا و بدونِ برگشت به بالا: ردیف‌ها همین حالا
                // به‌روز شده‌اند؛ این فقط هم‌ترازیِ نهایی با پنل است.
                load(resetHeader = false, silent = true)
            }
        }
        job.invokeOnCompletion {
            actionsInFlight = (actionsInFlight - 1).coerceAtLeast(0)
            if (bulk) bulkActionsInFlight = (bulkActionsInFlight - 1).coerceAtLeast(0)
            else singleActionsInFlight = (singleActionsInFlight - 1).coerceAtLeast(0)
        }
    }

    /**
     * Activate a queued next plan under the same single-flight action
     * lock as every other user mutation. It used to run in the details
     * sheet's own scope, so edit/toggle/delete could race it and the
     * bulk/single gates never saw it. [onResult] always fires exactly
     * once: success carries the re-fetched user; failure carries the
     * error (WRITE_UNCONFIRMED means the panel may have applied it —
     * the caller verifies by refreshing instead of locking forever).
     * A successful activation whose re-fetch fails is also reported as
     * unconfirmed, never as a clean success on stale data.
     */
    fun activateNextPlan(user: PanelUser, onResult: (Result<PanelUser>) -> Unit) {
        var delivered = false
        fun deliver(result: Result<PanelUser>) {
            if (!delivered) { delivered = true; onResult(result) }
        }
        runAction(
            successMessage = context.getString(R.string.action_done),
            onFailure = { error ->
                deliver(Result.failure(error))
                // The details sheet reports the outcome itself (including
                // the unconfirmed state); no generic retry that would
                // activate twice.
                true
            }
        ) {
            PanelApi.activateNextPlan(session, user)
            val fresh = try {
                PanelApi.user(session, user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw com.mrm.pgmanager.data.api.PanelWriteUnconfirmedException(
                    e as? java.io.IOException ?: java.io.IOException(e.message, e)
                )
            }
            patchRows(setOf(fresh.id)) { fresh }
            deliver(Result.success(fresh))
        }
    }

    fun exportFileName(format: String) = "mrm-users-selected-" + java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date()) + ".$format"

    fun writeExport(uri: android.net.Uri?) {
        val payload = exportPending; exportPending = null
        if (uri == null || payload == null) return
        // Last line of defence for the JSON warning: never write a file
        // whose subscription URLs are empty.
        if (payload.first == "json") {
            val missing = com.mrm.pgmanager.utils.usersMissingSubscriptionUrl(payload.second)
            if (missing.isNotEmpty()) {
                com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                    context.getString(R.string.us_export_sub_missing, missing.size)
                )
                return
            }
        }
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching {
                val out = context.contentResolver.openOutputStream(uri) ?: error("no stream")
                out.use { it.write(if (payload.first == "json") com.mrm.pgmanager.utils.usersToJson(payload.second).toByteArray(Charsets.UTF_8) else com.mrm.pgmanager.utils.usersToCsv(payload.second).toByteArray(Charsets.UTF_8)) }
            }.isSuccess
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                val feedback = com.mrm.pgmanager.ui.feedback.AppFeedback
                if (ok) feedback.success(context.getString(R.string.us_file_saved))
                else feedback.error(context.getString(R.string.us_file_save_failed))
            }
        }
    }

    companion object {
        /**
         * فقط رقم‌های محلی نرمال شوند؛ حذفِ علامت/اعشار/حرف، ورودی نامعتبر را
         * بی‌صدا به عددی دیگر تبدیل می‌کند (مثلاً 1.5 روز به 15 روز).
         * اعتبارسنجی در parseBulkUserAmount انجام می‌شود، نه با دست‌کاریِ مقدار.
         */
        @Suppress("UNUSED_PARAMETER")
        fun sanitizeBulkAmount(raw: String, kind: String): String =
            com.mrm.pgmanager.utils.normalizePersianDigits(raw)

        /**
         * فیلتر + مرتب‌سازیِ سمتِ گوشی — فقط برای فیلترهایی که پنل اعمال نمی‌کند.
         * در حالتِ سمتِ سرور، پنل قبلاً فیلتر و مرتب کرده؛ دوباره‌کاری در گوشی فقط
         * نتیجه را خراب می‌کند (مثلاً صفحهٔ دوم را با معیارِ دیگری مرتب می‌کند).
         */
        fun processUsers(
            users: List<PanelUser>,
            query: String,
            filter: UserFilter,
            sort: UserSort,
            nearLimitPercent: Int,
            debtorByUsername: Map<String, DebtorInfo>,
            serverMode: Boolean,
            groupFilterId: Int? = null,
            ownerFilter: String? = null
        ): List<PanelUser> {
            if (serverMode) return users
            val q = query.trim()
            var list = if (q.isEmpty()) users else users.filter {
                it.username.contains(q, ignoreCase = true) ||
                    (it.note ?: "").contains(q, ignoreCase = true)
            }
            if (groupFilterId != null) list = list.filter { groupFilterId in it.groupIds }
            if (ownerFilter != null) list = list.filter { it.ownerAdmin == ownerFilter }
            list = when (filter) {
                UserFilter.ONLINE -> list.filter { it.isOnline }
                UserFilter.NEAR_LIMIT -> list.filter { val p = if (it.dataLimit > 0L) it.usedTraffic.toDouble() / it.dataLimit else 0.0; p >= nearLimitPercent / 100.0 }
                UserFilter.DEBTOR -> list.filter { user ->
                    debtorByUsername[user.username]?.let { it.canDisplayFor(it.baseUrl, user.id, user.username) } == true
                }
                else -> filter.panelStatus?.let { st -> list.filter { it.status == st } } ?: list
            }
            return when (sort) {
                UserSort.NAME -> list.sortedBy { it.username.lowercase() }
                UserSort.USAGE -> list.sortedByDescending { it.usedTraffic }
                UserSort.EXPIRY -> list.sortedBy { it.expire ?: "9999" }
                UserSort.CREATED -> list.sortedByDescending { it.id }
                UserSort.LAST_ONLINE -> list.sortedByDescending { com.mrm.pgmanager.utils.DateLogic.parseOnlineAtMillis(it.onlineAt) ?: 0L }
            }
        }
    }
}
