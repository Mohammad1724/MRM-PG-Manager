package com.mrm.pgmanager.ui.screens

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.SettingsEditConflictException
import com.mrm.pgmanager.data.api.SettingsMaskedSecretException
import com.mrm.pgmanager.data.api.SettingsUnavailableException
import com.mrm.pgmanager.data.api.SettingsWriteUnconfirmedException
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.PanelSettings
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.components.MrmEmptyState
import com.mrm.pgmanager.ui.components.MrmErrorState
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.feedback.AppFeedback
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorKind
import com.mrm.pgmanager.utils.ApiErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Panel-settings body state for the shared crossfade. Content carries
 * no snapshot: the pager tabs save against the live settings as their
 * base, so the branch reads live state and the leaving layer renders
 * nothing once settings clear. Entering Forbidden is instant.
 */
private sealed interface PanelSettingsBodyState {
    data object Forbidden : PanelSettingsBodyState
    data object Loading : PanelSettingsBodyState
    data class Error(val message: String?) : PanelSettingsBodyState
    data object Content : PanelSettingsBodyState
    data object None : PanelSettingsBodyState
}

/** Server settings are edited as separate drafts, with a fresh read before each write. */
@Composable
fun PanelSettingsScreen(
    session: Session,
    // null داخلِ شلِ Manage Panel: شورونِ برگشت نیست؛ این کال‌بک فقط پس از
    // تأییدِ دورریختنِ پیش‌نویس‌ها صدا زده می‌شود (ترکِ صفحه).
    onBack: (() -> Unit)?,
    onLockChange: (Boolean) -> Unit = {},
    // Hub back-row requests: routed through requestBack so a dirty draft
    // gets its discard confirmation instead of being dropped silently.
    backRequestNonce: Int = 0
) {
    val context = LocalContext.current
    val theme = LocalThemeState.current
    val scope = rememberCoroutineScope()

    val cacheKey = remember(session) { PanelCache.panelSettingsKey(session) }
    val canRead = AdminAccess.canFor(session, "settings", "read")
    var settings by remember(session, canRead) {
        mutableStateOf(if (canRead) PanelCache.get<PanelSettings>(cacheKey) else null)
    }
    var loading by remember(session, canRead) { mutableStateOf(canRead && settings == null) }
    var loadError by remember(session, canRead) { mutableStateOf<String?>(null) }
    var loadRequest by remember(session) { mutableStateOf(0L) }
    var banner by remember(session, canRead) { mutableStateOf<String?>(null) }
    var saving by remember(session, canRead) { mutableStateOf(false) }
    var toolsBusy by remember(session) { mutableStateOf(false) }
    // Fresh settings that arrived while a draft was dirty: applied only
    // once the draft is saved/reverted, never over the user's edits.
    var pendingSettings by remember(session) { mutableStateOf<PanelSettings?>(null) }

    val canEdit = canRead && AdminAccess.canFor(session, "settings", "update")
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val drafts = remember(session) { SettingsDraftRegistry() }
    var confirmDiscard by remember(session) { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (!saving && !toolsBusy) {
            if (drafts.isDirty) confirmDiscard = true else onBack?.invoke()
        }
    }
    // برگشت فقط وقتی پیش‌نویسِ ذخیره‌نشده یا ذخیرهٔ در جریان هست رهگیری
    // می‌شود و فقط وقتی همین صفحه، صفحهٔ جاریِ شل است؛ در غیر این صورت
    // رفتارِ برگشتِ تبِ اصلی حاکم است.
    val pageActive = com.mrm.pgmanager.ui.components.LocalPageActive.current
    androidx.activity.compose.BackHandler(
        enabled = pageActive && (drafts.isDirty || saving || toolsBusy),
        onBack = requestBack
    )
    // پیش‌نویسِ کثیف یا ذخیرهٔ در جریان، ناوبریِ ورودی‌ها را قفل می‌کند تا
    // صفحه با سوایپِ دور از دسترس خارج و پیش‌نویس‌ها بی‌صدا گم نشوند.
    LaunchedEffect(drafts.isDirty, saving, toolsBusy) {
        onLockChange(drafts.isDirty || saving || toolsBusy)
    }
    // Apply a deferred fresh load as soon as no draft would be reset by it.
    LaunchedEffect(drafts.isDirty, pendingSettings) {
        val pending = pendingSettings
        if (!drafts.isDirty && pending != null) {
            settings = pending
            pendingSettings = null
        }
    }
    var handledBackNonce by remember { mutableStateOf(backRequestNonce) }
    LaunchedEffect(backRequestNonce) {
        if (backRequestNonce != handledBackNonce) {
            handledBackNonce = backRequestNonce
            requestBack()
        }
    }
    DisposableEffect(Unit) { onDispose { onLockChange(false) } }
    if (confirmDiscard) com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
        title = stringResource(R.string.host_editor_discard_title),
        message = stringResource(R.string.ui_discard_changes_message),
        confirmLabel = stringResource(R.string.host_editor_discard), danger = true,
        onDismiss = { confirmDiscard = false },
        onConfirm = { confirmDiscard = false; if (!saving && !toolsBusy) onBack?.invoke() }
    )
    val savedMessage = stringResource(R.string.ps_saved)
    // Tab ids keep the order stable while optional sections come and go.
    val tabIds = listOf("general", "subscription", "hwid", "notifications") +
        (if (settings?.telegramBot != null) listOf("telegram") else emptyList()) +
        (if (settings?.webhook != null) listOf("webhook") else emptyList()) +
        (if (settings?.cleanup != null) listOf("cleanup") else emptyList())
    val tabs = tabIds.map { id ->
        when (id) {
            "general" -> R.string.panel_settings_tab_general
            "subscription" -> R.string.panel_settings_tab_subscription
            "hwid" -> R.string.panel_settings_tab_hwid
            "notifications" -> R.string.panel_settings_tab_notifications
            "telegram" -> R.string.panel_settings_tab_telegram
            "webhook" -> R.string.panel_settings_tab_webhook
            else -> R.string.panel_settings_tab_cleanup
        }
    }
    // تب‌ها پیجرند (سوایپ + ضربه)، مثلِ تنظیماتِ اپ. همهٔ صفحه‌ها ساخته
    // می‌مانند (beyondViewport = همه) تا پیش‌نویس/اسکرول/بازبودنِ کارت‌ها
    // دقیقاً مثلِ مدلِ retained قبلی حفظ شود؛ سوایپ به تبِ دیگر هیچ
    // هشداری نمی‌خواهد چون پیش‌نویس زنده می‌ماند و گاردِ برگشت سرِ جایش است.
    // چرخش/بازسازی: خودِ PagerState صفحه را ذخیره و برمی‌گرداند.
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = 0
    ) { tabIds.size }
    val navigateToTab = com.mrm.pgmanager.ui.components.rememberTabPagerNavigation(
        pagerState, !saving && !toolsBusy
    )
    // پاک‌کردنِ فوکوس هنگامِ تثبیتِ صفحه، مثلِ مسیرِ ضربه روی تب.
    LaunchedEffect(pagerState.settledPage) { focusManager.clearFocus(force = true) }

    suspend fun load() {
        if (!AdminAccess.canFor(session, "settings", "read")) return
        val request = ++loadRequest
        try {
            val result = PanelApi.panelSettings(session)
            currentCoroutineContext().ensureActive()
            if (request == loadRequest && AdminAccess.canFor(session, "settings", "read")) {
                // Initial load finishing after the user started editing the
                // cached copy must not reset their drafts (tabs key their
                // draft state on the section). Defer until clean.
                if (drafts.isDirty && settings != null) pendingSettings = result
                else settings = result
                loadError = null
                banner = null
                PanelCache.put(cacheKey, result)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            if (request == loadRequest && AdminAccess.canFor(session, "settings", "read")) {
                val kind = ApiErrorMapper.kindOf(error)
                if (kind == ApiErrorKind.FORBIDDEN || kind == ApiErrorKind.UNAUTHORIZED) {
                    settings = null
                    pendingSettings = null
                    PanelCache.invalidate(cacheKey)
                }
                val message = ApiErrorMapper.friendly(context, error)
                loadError = message
                if (settings != null) banner = message
            }
        } finally {
            if (request == loadRequest) loading = false
        }
    }

    LaunchedEffect(session, canRead) {
        loadRequest++
        if (!canRead) {
            PanelCache.invalidate(cacheKey)
        } else if (!PanelCache.isFresh(cacheKey)) {
            loading = settings == null
            load()
        }
    }
    /**
     * بخش‌های کثیفِ یک تب به‌ترتیب ذخیره می‌شوند (یک فوتر برای هر تب)؛ فقط
     * همان بخش‌هایی که واقعاً عوض شده‌اند در فهرست‌اند. بازخورد روی همهٔ
     * صفحه شناور است (AppFeedback) تا از تهِ تبِ بلند هم دیده شود.
     */
    fun persistAll(calls: List<Pair<String, suspend () -> PanelSettings>>) {
        if (saving || calls.isEmpty() || !AdminAccess.canFor(session, "settings", "update")) return
        // A save supersedes any deferred load; its result is fresher.
        pendingSettings = null
        saving = true
        focusManager.clearFocus()
        scope.launch {
            // Sections save sequentially and the panel has no multi-section
            // transaction: track what actually landed so a later failure
            // reports partial success instead of implying nothing saved.
            val savedSections = mutableListOf<String>()
            try {
                for ((section, call) in calls) {
                    val fresh = call()
                    currentCoroutineContext().ensureActive()
                    savedSections += section
                    if (AdminAccess.canFor(session, "settings", "read")) {
                        settings = settings?.withSavedSection(fresh, section) ?: fresh
                        PanelCache.put(cacheKey, fresh)
                    }
                }
                if (AdminAccess.canFor(session, "settings", "read")) {
                    banner = null
                    AppFeedback.success(savedMessage)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                if (AdminAccess.canFor(session, "settings", "read")) {
                    val failure = when (error) {
                        is SettingsEditConflictException -> context.getString(R.string.ps_edit_conflict)
                        is SettingsMaskedSecretException -> context.getString(R.string.ps_masked_secret)
                        is SettingsUnavailableException -> context.getString(R.string.ps_section_unavailable)
                        is SettingsWriteUnconfirmedException -> context.getString(R.string.ps_write_unconfirmed)
                        else -> ApiErrorMapper.friendly(context, error)
                    }
                    AppFeedback.error(
                        if (savedSections.isEmpty()) failure
                        else context.getString(
                            R.string.ps_partial_saved_fmt,
                            savedSections.joinToString(", ") { section ->
                                context.getString(
                                    when (section) {
                                        "general" -> R.string.panel_settings_tab_general
                                        "runtime" -> R.string.ps_section_runtime
                                        "subscription" -> R.string.panel_settings_tab_subscription
                                        "variables" -> R.string.ps_section_variables
                                        "hwid" -> R.string.panel_settings_tab_hwid
                                        "notifications" -> R.string.panel_settings_tab_notifications
                                        "notificationEnable" -> R.string.ps_section_notification_enable
                                        "telegramBot" -> R.string.panel_settings_tab_telegram
                                        "webhook" -> R.string.panel_settings_tab_webhook
                                        else -> R.string.panel_settings_tab_cleanup
                                    }
                                )
                            },
                            failure
                        )
                    )
                }
            } finally {
                saving = false
            }
        }
    }

    fun persist(section: String, call: suspend () -> PanelSettings) =
        persistAll(listOf(section to call))

    val embedded = com.mrm.pgmanager.ui.components.LocalEmbeddedInShell.current
    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor)
            .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
            .padding(
                start = DsSpacing.Screen, end = DsSpacing.Screen,
                top = if (embedded) DsSpacing.Mid else DsSpacing.Screen, bottom = DsSpacing.Mid
            ),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // Embedded: no title row; shell header names the section and
        // carries refresh (disabled while a draft is dirty, as before).
        // Standalone keeps the page header with its back chevron.
        if (embedded) {
            RegisterSectionRefresh(
                refreshing = loading && settings != null,
                enabled = !saving && !toolsBusy && !drafts.isDirty,
                onRefresh = if (canRead) ({
                    if (!saving && !toolsBusy && !drafts.isDirty) scope.launch { loading = settings == null; load() }
                }) else null
            )
        } else {
            PGPageHeader(
                title = stringResource(R.string.panel_settings_title),
                subtitle = stringResource(R.string.panel_settings_subtitle),
                onBack = requestBack,
                compact = true
            ) {
                if (canRead) InfraIconButton(
                    icon = AppIcon.Refresh,
                    description = stringResource(R.string.refresh),
                    tint = theme.mutedColor,
                    enabled = !saving && !toolsBusy && !drafts.isDirty,
                    onClick = { if (!saving && !toolsBusy && !drafts.isDirty) scope.launch { loading = settings == null; load() } }
                )
            }
        }

        // ── تب‌ها
        PGTabBar(
            // نقطهٔ کثیف روی برچسبِ تبی که پیش‌نویسِ ذخیره‌نشده دارد.
            labels = tabIds.mapIndexed { index, id ->
                stringResource(tabs[index]) + if (id in drafts.dirtyTabs) " •" else ""
            },
            selectedIndex = pagerState.currentPage.coerceIn(tabs.indices),
            onSelect = { index ->
                if (!saving && !toolsBusy) {
                    focusManager.clearFocus(force = true)
                    navigateToTab(index)
                }
            },
            compact = true, singleRow = true,
            pagerFraction = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
            dirtyIndices = tabIds.indices
                .filter { tabIds[it] in drafts.dirtyTabs }.toSet()
        )

        if (drafts.isDirty && !saving) {
            Text(
                stringResource(R.string.ps_refresh_dirty_hint),
                fontSize = DsFont.Caption, color = theme.mutedColor
            )
        }
        // جای ردیفِ «در حال ذخیره» همیشه رزرو است تا محتوا نپرد.
        Box(Modifier.fillMaxWidth().height(DsSpacing.Xxxl), contentAlignment = Alignment.CenterStart) {
            if (saving) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                MrmBusyIndicator(color = theme.accentIconColor, size = DsComponent.SpinnerSmall, strokeWidth = DsBorder.SpinnerStroke)
                Text(stringResource(R.string.ux_saving), fontSize = DsFont.Body, color = theme.mutedColor)
            }
        }
        AnimatedInfraBanner(text = banner, success = false) { banner = null }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            val panelSettingsBodyState: PanelSettingsBodyState = when {
                !canRead -> PanelSettingsBodyState.Forbidden
                loading && settings == null -> PanelSettingsBodyState.Loading
                loadError != null && settings == null ->
                    PanelSettingsBodyState.Error(loadError)
                settings != null -> PanelSettingsBodyState.Content
                else -> PanelSettingsBodyState.None
            }
            val loadingDesc = stringResource(R.string.state_loading)
            DsStateCrossfade(
                state = panelSettingsBodyState,
                modifier = Modifier.fillMaxSize(),
                label = "panelSettingsBody",
                instantWhen = { _, to -> to is PanelSettingsBodyState.Forbidden },
                contentKey = { it::class }
            ) { bodyState ->
            val current = settings
            when (bodyState) {
                PanelSettingsBodyState.Forbidden -> MrmEmptyState(
                    title = stringResource(R.string.err_forbidden_panel),
                    subtitle = stringResource(R.string.common_forbidden_hint),
                    icon = AppIcon.Lock
                )
                PanelSettingsBodyState.Loading -> Box(
                    Modifier.fillMaxWidth().heightIn(min = DsComponent.LoadingBoxMin)
                        .clearAndSetSemantics {
                            contentDescription = loadingDesc
                            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                        },
                    contentAlignment = Alignment.Center
                ) { MrmBusyIndicator(color = theme.accentIconColor, size = DsComponent.SpinnerLarge, strokeWidth = DsBorder.SpinnerStroke) }

                is PanelSettingsBodyState.Error -> MrmErrorState(
                    onRetry = { scope.launch { loading = true; load() } },
                    message = bodyState.message
                )

                PanelSettingsBodyState.None ->
                    androidx.compose.foundation.layout.Spacer(
                        Modifier.height(0.dp)
                    )

                PanelSettingsBodyState.Content -> if (current != null)
                    androidx.compose.runtime.CompositionLocalProvider(
                    LocalSettingsDrafts provides drafts,
                    com.mrm.pgmanager.ui.components.LocalFormEnabled provides !saving
                ) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = (tabIds.size - 1).coerceAtLeast(0),
                        userScrollEnabled = false,
                        key = { tabIds.getOrNull(it) ?: it }
                    ) { page ->
                        androidx.compose.runtime.key(session, tabIds[page]) {
                                when (tabIds[page]) {
                    "general" -> GeneralSettingsTab(
                        section = current.general,
                        canEdit = canEdit && !saving,
                        saving = saving,
                        onSave = { generalDraft, runtimePair ->
                            persistAll(buildList {
                                if (generalDraft != null) add("general" to suspend {
                                    PanelApi.savePanelGeneral(session, current.general, generalDraft)
                                })
                                if (runtimePair != null) add("runtime" to suspend {
                                    PanelApi.savePanelRuntime(session, runtimePair.first, runtimePair.second)
                                })
                            })
                        },
                        runtime = current.runtime
                    )
                    "subscription" -> SubscriptionSettingsTab(
                        section = current.subscription,
                        canEdit = canEdit && !saving,
                        saving = saving,
                        onSave = { subDraft, vars ->
                            persistAll(buildList {
                                if (subDraft != null) add("subscription" to suspend {
                                    PanelApi.savePanelSubscription(session, current.subscription, subDraft)
                                })
                                if (vars != null) add("variables" to suspend {
                                    PanelApi.savePanelGeneral(
                                        session, current.general,
                                        current.general.copy(customVariables = vars)
                                    )
                                })
                            })
                        },
                        variables = current.general.customVariables,
                        hasVariables = true
                    )
                    "hwid" -> HwidSettingsTab(
                        section = current.hwid,
                        canEdit = canEdit && !saving,
                        saving = saving,
                        onSave = { draft -> persist("hwid") { PanelApi.savePanelHwid(session, current.hwid, draft) } }
                    )
                    "notifications" -> NotificationsSettingsTab(
                        section = current.notifications,
                        canEdit = canEdit && !saving,
                        saving = saving,
                        onSave = { notifDraft, enableDraft ->
                            persistAll(buildList {
                                if (notifDraft != null) add("notifications" to suspend {
                                    PanelApi.savePanelNotifications(session, current.notifications, notifDraft)
                                })
                                if (enableDraft != null) add("notificationEnable" to suspend {
                                    PanelApi.savePanelNotificationEnable(session, current.notificationEnable, enableDraft)
                                })
                            })
                        },
                        enableSection = current.notificationEnable
                    )
                    "telegram" -> current.telegramBot?.let { bot ->
                        TelegramBotSettingsTab(
                            section = bot,
                            canEdit = canEdit && !saving,
                            saving = saving,
                            onSave = { draft -> persist("telegramBot") { PanelApi.savePanelTelegramBot(session, bot, draft) } }
                        )
                    }
                    "webhook" -> current.webhook?.let { hook ->
                        WebhookSettingsTab(
                            section = hook,
                            canEdit = canEdit && !saving,
                            saving = saving,
                            onSave = { draft -> persist("webhook") { PanelApi.savePanelWebhook(session, hook, draft) } }
                        )
                    }
                    else -> current.cleanup?.let { cleanup ->
                        CleanupSettingsTab(
                            cleanup = cleanup,
                            canEdit = canEdit && !saving,
                            saving = saving,
                            onSaveCleanup = { base, draft -> persist("cleanup") { PanelApi.savePanelCleanup(session, base, draft) } },
                            session = session,
                            onToolsBusyChange = { toolsBusy = it }
                        )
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
