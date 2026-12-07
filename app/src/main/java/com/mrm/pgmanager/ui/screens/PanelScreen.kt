package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.mrm.pgmanager.ui.components.rememberTabPagerNavigation
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.AdminAccessState
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.LocalEmbeddedInShell
import com.mrm.pgmanager.ui.components.LocalPageActive
import com.mrm.pgmanager.ui.components.PGScreenHeader
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * **«مدیریتِ پنل»** — شلِ پنج ورودیِ مدیریتِ همان پنل: زیرساخت، تنظیماتِ
 * پنل، کلیدهای API، اپراتورها و نقش‌ها، لاگِ نودها.
 *
 * ورودی‌ها دیگر کارت‌هایی نیستند که صفحهٔ رویی باز کنند: خودشان صفحه‌های یک
 * پیجرند و با ضربه روی نوارِ تب عوض می‌شوند. سوایپِ محتوا فقط متعلق به
 * تب‌های داخلی است، نه ورودی‌های شل یا صفحات اصلی اپ.
 * ترتیب، برچسب و آیکونِ تب‌ها همان کارت‌های قبلی است و
 * فیلترِ مجوز هم همان: ورودیِ بدونِ مجوز اصلاً صفحه نمی‌شود.
 *
 * قفلِ ناوبری: ویرایشگرِ درختیِ باز (کور، ادمین/نقش) یا پیش‌نویسِ
 * ذخیره‌نشدهٔ تنظیماتِ پنل، سوایپ و ضربهٔ تب را می‌بندد و به MainActivity
 * هم گزارش می‌شود تا پیجرِ اصلی و نوارِ پایین هم صفحه را از زیرِ ویرایشگر
 * نکشند. شیت‌ها و دیالوگ‌ها پنجرهٔ جدا هستند و خودشان مودال‌اند.
 *
 * @param entryRequest ورودیِ مقصدِ دیپ‌لینک (مثلاً «logs» از آمار)؛ با
 *   [entryRequestNonce] هر درخواست یک‌بار مصرف می‌شود.
 * @param onExitToDashboard پس از تأییدِ دورریختنِ پیش‌نویس‌های تنظیماتِ پنل.
 */
@Composable
fun PanelScreen(
    session: Session?,
    onOpenSettings: () -> Unit,
    entryRequest: String? = null,
    entryRequestNonce: Int = 0,
    onEntryRequestHandled: () -> Unit = {},
    nodeLogsId: Int? = null,
    nodeLogsRequestNonce: Int = 0,
    onExitToDashboard: () -> Unit = {},
    onNavigationLockChange: (Boolean) -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val mainPageActive = LocalPageActive.current

    // همان ترتیب و همان گیتِ مجوزِ کارت‌های قبلی؛ هر ورودی فقط با مجوزِ
    // خواندنِ خودش می‌آید. زیرساخت هم گیت دارد (مرحله ۳د، تنها ورودیِ
    // بی‌گیت بود): دست‌کم یکی از خواندن‌های تب‌هایش — نود/کور/هاست/قالبِ
    // کلاینت (وایِرگارد روی cores.read است).
    val canReadInfra = AdminAccess.can("nodes", "read") || AdminAccess.can("cores", "read") ||
        AdminAccess.can("hosts", "read") || AdminAccess.can("client_templates", "read")
    val entries = buildList {
        if (session != null) {
            if (canReadInfra) {
                add(PanelEntry("infra", AppIcon.Server, R.string.infra_settings_entry_title))
            }
            if (AdminAccess.can("settings", "read")) {
                // Tune، نه چرخ‌دنده: چرخ‌دنده مالِ تنظیماتِ خودِ اپ در سربرگ است.
                add(PanelEntry("settings", AppIcon.Tune, R.string.panel_settings_entry_title))
            }
            if (AdminAccess.can("api_keys", "read")) {
                add(PanelEntry("api_keys", AppIcon.Key, R.string.ak_entry_title))
            }
            if (AdminAccess.can("admins", "read")) {
                add(PanelEntry("admins", AppIcon.Users, R.string.ar_entry_title))
            }
            if (AdminAccess.can("nodes", "logs")) {
                add(PanelEntry("logs", AppIcon.Terminal, R.string.nl_entry_title))
            }
        }
    }
    val accessResolved = AdminAccess.state == AdminAccessState.Ready ||
        AdminAccess.state == AdminAccessState.Unavailable

    var selectedEntryId by rememberSaveable { mutableStateOf("infra") }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = entries.indexOfFirst { it.id == selectedEntryId }.coerceAtLeast(0)
    ) { maxOf(1, entries.size) }

    var infraModal by remember(session) { mutableStateOf(false) }
    var adminsModal by remember(session) { mutableStateOf(false) }
    var settingsLock by remember(session) { mutableStateOf(false) }
    val panelMemory: SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    var apiCreating by panelMemory.bucket("panel-api-keys").retain("creating") { mutableStateOf(false) }
    // اگر ورودیِ کلیدهای API (یا مجوزِ ساختش) رفت، پرچمِ retained «در حال ساخت»
    // نباید قفلِ ناوبری را برای همیشه نگه دارد؛ هیچ صفحه‌ای نیست که پاکش کند.
    val apiEntryPresent = entries.any { it.id == "api_keys" } && AdminAccess.can("api_keys", "create")
    LaunchedEffect(apiEntryPresent, accessResolved) {
        if (accessResolved && !apiEntryPresent && apiCreating) apiCreating = false
    }
    val navigationLocked = infraModal || adminsModal || settingsLock ||
        (apiCreating && apiEntryPresent)

    // Restore only when the available entry IDs change, never on each settled
    // page. A single coroutine then records idle selections; it cannot race a
    // second effect trying to scroll back to the previously selected entry.
    val entryIds = entries.map { it.id }
    // بازیابیِ انتخابِ ذخیره‌شده فقط یک‌بار برای هر مجموعهٔ ورودی؛ بازشدنِ قفل
    // نباید پیجر را به انتخابِ کهنه برگرداند (snap-back بعد از بستنِ ویرایشگر).
    var restoredEntryIds by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(entryIds, accessResolved, entryRequestNonce, navigationLocked) {
        if (entries.isEmpty() || !accessResolved || navigationLocked) return@LaunchedEffect
        val request = entryRequest?.takeIf { entryRequestNonce != 0 }
        val requestedIndex = entries.indexOfFirst { it.id == request }
        val restoredIndex = entries.indexOfFirst { it.id == selectedEntryId }
        val needsRestore = restoredEntryIds != entryIds
        val destination = when {
            requestedIndex >= 0 -> requestedIndex
            needsRestore && restoredIndex >= 0 -> restoredIndex
            else -> pagerState.settledPage.coerceIn(entries.indices)
        }
        restoredEntryIds = entryIds
        selectedEntryId = entries[destination].id
        // A user tab tap may interrupt this movement. Cancel only the child
        // animation, not the long-lived selection observer below it.
        if (requestedIndex >= 0 || needsRestore) launch {
            if (requestedIndex >= 0 && !MotionPrefs.reduceMotion) {
                pagerState.animateScrollToPage(destination)
            } else {
                pagerState.scrollToPage(destination)
            }
        }.join()
        if (request != null) onEntryRequestHandled()
        snapshotFlow {
            if (pagerState.isScrollInProgress) null else pagerState.settledPage
        }.collect { page ->
            page?.let { entries.getOrNull(it) }?.let { selectedEntryId = it.id }
        }
    }

    val navigateToEntry = rememberTabPagerNavigation(pagerState, !navigationLocked)
    LaunchedEffect(navigationLocked) { onNavigationLockChange(navigationLocked) }
    DisposableEffect(Unit) { onDispose { onNavigationLockChange(false) } }

    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding()
            .padding(top = DsSpacing.Mid),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Screen)) {
            PGScreenHeader(
                title = stringResource(R.string.acct_open_panel),
                subtitle = stringResource(R.string.panel_subtitle),
                compact = true,
                modifier = Modifier.testTag("manage_panel_header"),
                refreshing = false, onRefresh = {}, showRefresh = false,
                // چرخ‌دنده راهِ دورزدنِ قفل نیست: با پیش‌نویسِ کثیف/ویرایشگرِ باز
                // غیرفعال است، مثل تب‌ها و نوارِ پایین.
                onOpenSettings = { if (!navigationLocked) onOpenSettings() },
                settingsEnabled = !navigationLocked,
                settingsLabel = stringResource(R.string.app_settings),
                refreshLabel = stringResource(R.string.refresh)
            )
        }

        if (entries.isEmpty()) {
            // بدونِ نشست یا بدونِ هیچ مجوزی صفحهٔ خالیِ بی‌توضیح نمی‌ماند؛
            // تا مجوزها معلوم نشده‌اند فقط نشانگرِ بارگذاری است.
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = DsSpacing.Screen)
            ) {
                if (accessResolved) MrmEmptyState(
                    title = stringResource(R.string.err_forbidden_panel),
                    subtitle = stringResource(R.string.common_forbidden_hint),
                    icon = AppIcon.Lock
                ) else Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    MrmBusyIndicator(color = theme.accentPrimary, size = DsComponent.SpinnerLarge)
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Screen)) {
                PGTabBar(
                    labels = entries.map { stringResource(it.titleRes) },
                    icons = entries.map { it.icon },
                    selectedIndex = pagerState.currentPage.coerceIn(entries.indices),
                    onSelect = { index ->
                        if (!navigationLocked) {
                            com.mrm.pgmanager.utils.Haptics.tick(context)
                            navigateToEntry(index)
                        }
                    },
                    compact = true, singleRow = true,
                    modifier = Modifier.testTag("panel_entry_tabs")
                )
            }

            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .padding(bottom = DsSpacing.NavClearance).testTag("panel_entry_pager"),
                beyondViewportPageCount = 1,
                // Shell entries are selected with their tab bar. Only the
                // innermost tab pager owns body swipes, including at its edges.
                userScrollEnabled = false,
                // کلید با نشست گره خورده تا با سوئیچِ حساب، وضعیتِ صفحهٔ حسابِ
                // قبلی (ویرایشگرِ باز، فیلترها) به حسابِ تازه نیاید.
                key = { page ->
                    "${session?.baseUrl}|${session?.username}|${entries.getOrNull(page)?.id ?: page}"
                }
            ) { page ->
                val activeSession = session
                if (activeSession != null) {
                    CompositionLocalProvider(
                        LocalPageActive provides (mainPageActive && pagerState.settledPage == page),
                        LocalEmbeddedInShell provides true
                    ) {
                        when (entries.getOrNull(page)?.id) {
                            "infra" -> PanelInfraScreen(
                                session = activeSession,
                                onBack = null,
                                onModalOpenChange = { infraModal = it }
                            )
                            "settings" -> PanelSettingsScreen(
                                session = activeSession,
                                onBack = onExitToDashboard,
                                onLockChange = { settingsLock = it }
                            )
                            "api_keys" -> ApiKeysScreen(session = activeSession, onBack = null)
                            "admins" -> AdminsRolesScreen(
                                session = activeSession,
                                onBack = null,
                                onModalOpenChange = { adminsModal = it }
                            )
                            "logs" -> NodeLogsScreen(
                                session = activeSession,
                                nodeId = nodeLogsId,
                                nodeRequest = nodeLogsRequestNonce,
                                onBack = null
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class PanelEntry(val id: String, val icon: AppIcon, val titleRes: Int)
