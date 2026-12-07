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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import kotlinx.coroutines.launch

/**
 * **«مدیریتِ پنل»** — شلِ پنج ورودیِ مدیریتِ همان پنل: زیرساخت، تنظیماتِ
 * پنل، کلیدهای API، اپراتورها و نقش‌ها، لاگِ نودها.
 *
 * ورودی‌ها دیگر کارت‌هایی نیستند که صفحهٔ رویی باز کنند: خودشان صفحه‌های یک
 * پیجرند و با سوایپ یا ضربه روی نوارِ تب عوض می‌شوند — همان الگوی تب‌های
 * اصلی و تنظیماتِ اپ. ترتیب، برچسب و آیکونِ تب‌ها همان کارت‌های قبلی است و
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
    val scope = rememberCoroutineScope()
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

    // صفحهٔ تثبیت‌شده انتخابِ ذخیره‌شده می‌شود؛ تثبیتِ اولیه (قبل از رسیدنِ
    // مجوزها فقط زیرساخت هست) انتخابِ قبلی را بازنویسی نمی‌کند.
    var lastSettledPage by remember { mutableStateOf(pagerState.settledPage) }
    LaunchedEffect(pagerState.settledPage, accessResolved) {
        if (accessResolved && pagerState.settledPage != lastSettledPage) {
            entries.getOrNull(pagerState.settledPage)?.let { selectedEntryId = it.id }
        }
        lastSettledPage = pagerState.settledPage
    }
    // فهرستِ ورودی‌ها با رسیدن/رفتنِ مجوزها عوض می‌شود: روی همان ورودیِ
    // انتخابی بمان (یا اگر رفت، داخلِ بازهٔ تازه فرود بیا) بدونِ پرشِ اشتباه.
    LaunchedEffect(entries, pagerState.settledPage) {
        if (entries.isEmpty() || pagerState.isScrollInProgress) return@LaunchedEffect
        val index = entries.indexOfFirst { it.id == selectedEntryId }
        when {
            index >= 0 && pagerState.currentPage != index -> pagerState.scrollToPage(index)
            index < 0 && pagerState.currentPage >= entries.size ->
                pagerState.scrollToPage(entries.lastIndex)
        }
    }
    // دیپ‌لینک: به ورودیِ خواسته‌شده بلغز؛ اگر مجوزش نیست و مجوزها معلوم‌اند،
    // درخواست دور ریخته می‌شود تا بعداً بی‌ربط فعال نشود.
    LaunchedEffect(entryRequestNonce, entries, accessResolved) {
        val request = entryRequest ?: return@LaunchedEffect
        if (entryRequestNonce == 0) return@LaunchedEffect
        val index = entries.indexOfFirst { it.id == request }
        when {
            index >= 0 -> {
                selectedEntryId = request
                if (MotionPrefs.reduceMotion) pagerState.scrollToPage(index)
                else pagerState.animateScrollToPage(index)
                onEntryRequestHandled()
            }
            accessResolved -> onEntryRequestHandled()
        }
    }

    var infraModal by remember(session) { mutableStateOf(false) }
    var adminsModal by remember(session) { mutableStateOf(false) }
    var settingsLock by remember(session) { mutableStateOf(false) }
    val navigationLocked = infraModal || adminsModal || settingsLock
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
                refreshing = false, onRefresh = {}, showRefresh = false,
                onOpenSettings = onOpenSettings,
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
                            scope.launch {
                            if (MotionPrefs.reduceMotion) pagerState.scrollToPage(index)
                            else pagerState.animateScrollToPage(index)
                            }
                        }
                    },
                    singleRow = true
                )
            }

            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .padding(bottom = DsSpacing.NavClearance),
                beyondViewportPageCount = 1,
                userScrollEnabled = !navigationLocked,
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
