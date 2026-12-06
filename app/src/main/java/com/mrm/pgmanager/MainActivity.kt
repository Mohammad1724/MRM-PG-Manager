package com.mrm.pgmanager

import android.os.Bundle
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.ProvideAppFontScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.work.BackupWorker
import com.mrm.pgmanager.work.MonitoringWorker
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.screens.LoginScreen
import com.mrm.pgmanager.ui.screens.UsersScreen
import com.mrm.pgmanager.ui.screens.DashboardScreen
import com.mrm.pgmanager.ui.screens.StatisticsScreen
import com.mrm.pgmanager.ui.screens.GroupsScreen
import com.mrm.pgmanager.ui.screens.TemplatesScreen
import com.mrm.pgmanager.ui.screens.PanelInfraScreen
import com.mrm.pgmanager.ui.screens.PanelScreen
import com.mrm.pgmanager.ui.screens.PanelSettingsScreen
import com.mrm.pgmanager.ui.screens.AdminsRolesScreen
import com.mrm.pgmanager.ui.screens.ApiKeysScreen
import com.mrm.pgmanager.ui.screens.NodeLogsScreen
import com.mrm.pgmanager.ui.screens.SettingsScreen
import com.mrm.pgmanager.ui.components.AppFeedbackHost
import com.mrm.pgmanager.ui.components.NotificationPermissionDialog
import com.mrm.pgmanager.ui.components.rememberNotificationPermissionState
import com.mrm.pgmanager.ui.components.AccountSheet
import com.mrm.pgmanager.ui.components.TAB_COUNT
import com.mrm.pgmanager.ui.components.MrmFloatingNav
import com.mrm.pgmanager.ui.components.TAB_DASHBOARD
import com.mrm.pgmanager.ui.components.TAB_GROUPS
import com.mrm.pgmanager.ui.components.TAB_PANEL
import com.mrm.pgmanager.ui.components.TAB_STATISTICS
import com.mrm.pgmanager.ui.components.TAB_TEMPLATES
import com.mrm.pgmanager.ui.components.TAB_USERS
import com.mrm.pgmanager.utils.NotificationHelper
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.LiquidGlassTheme
import com.mrm.pgmanager.ui.theme.ThemeState

class MainActivity : FragmentActivity() {
    /** دیپ‌لینک دریافتی از اعلان‌ها (مقصد، نام کاربری). توسط MRMApp مصرف و null می‌شود. */
    internal var pendingDeepLink by androidx.compose.runtime.mutableStateOf<com.mrm.pgmanager.utils.NotificationTarget?>(null)

    override fun attachBaseContext(newBase: android.content.Context) {
        val lang = SessionStore(newBase).readAppLanguage()
        val wrapped = com.mrm.pgmanager.utils.LocaleHelper.wrap(newBase, lang)
        val sysLocale = if (android.os.Build.VERSION.SDK_INT >= 24) {
            wrapped.resources.configuration.locales.get(0)
        } else {
            @Suppress("DEPRECATION")
            wrapped.resources.configuration.locale
        }
        java.util.Locale.setDefault(sysLocale)
        super.attachBaseContext(wrapped)
    }

    override fun applyOverrideConfiguration(overrideConfiguration: android.content.res.Configuration?) {
        if (overrideConfiguration != null) {
            // Do not replace the override: it carries font scale, orientation and window metrics.
            runCatching {
                val language = SessionStore(baseContext).readAppLanguage()
                com.mrm.pgmanager.utils.LocaleHelper.applyLanguageToOverride(overrideConfiguration, language)
            }
        }
        super.applyOverrideConfiguration(overrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // لبه‌به‌لبه از همین‌جا روشن می‌شود. قبلاً رنگِ نوارها مستقیم داخل تم ست
        // می‌شد (`window.statusBarColor`) که از اندروید ۱۵ منسوخ است و روی
        // نسخه‌های جدید بی‌اثر می‌شود؛ این API جایگزینِ رسمی‌اش است.
        enableEdgeToEdge()
        // فاز ۸.۳ — مجوزِ اعلان این‌جا خواسته **نمی‌شود**: قبلاً پیش از دیدنِ هر
        // صفحه‌ای، یک دیالوگِ سیستمیِ بی‌زمینه نشان داده می‌شد. حالا بعد از ورود و
        // با توضیحِ درون‌برنامه‌ای (MRMApp) و همچنین در «تنظیمات ← اعلان‌ها».
        readDeepLink(intent)
        setContent { MRMApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readDeepLink(intent)
    }

    /** استخراج یک‌بارمصرفِ مقصد اعلان از Intent و پاک‌کردن extras تا دوباره پردازش نشود. */
    private fun readDeepLink(intent: Intent?) {
        if (intent == null) return
        val dest = intent.getStringExtra(NotificationHelper.EXTRA_DEST) ?: return
        pendingDeepLink = com.mrm.pgmanager.utils.NotificationTarget(
            dest, intent.getStringExtra(NotificationHelper.EXTRA_USERNAME).orEmpty(),
            intent.getStringExtra(NotificationHelper.EXTRA_ACCOUNT),
            if (intent.hasExtra(NotificationHelper.EXTRA_USER_ID)) intent.getLongExtra(NotificationHelper.EXTRA_USER_ID, -1L) else null
        )
        NotificationHelper.consumeDeepLink(intent)
    }
}

fun authenticateBiometric(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_CANCELED && errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                    onError(errString.toString())
                }
            }
        }
    )

    // در اندروید 9 و 10 (API 28-29) ترکیب BIOMETRIC_STRONG با DEVICE_CREDENTIAL پشتیبانی نمی‌شود
    // و کتابخانه IllegalArgumentException پرتاب می‌کند؛ روی آن نسخه‌ها فقط بیومتریک + دکمهٔ انصراف.
    val promptInfo = if (android.os.Build.VERSION.SDK_INT in 28..29) {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(activity.getString(R.string.bio_cancel))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
    } else {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
    }

    prompt.authenticate(promptInfo)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MRMApp() {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val store = remember { SessionStore(context) }
    var session by remember {
        com.mrm.pgmanager.data.AdminAccess.reset()
        com.mrm.pgmanager.data.cache.PanelCache.clear()
        com.mrm.pgmanager.data.PanelSupport.reset()
        mutableStateOf(store.read())
    }
    var accessRetryToken by remember(session) { mutableIntStateOf(0) }
    // نسخهٔ پنل (دروازهٔ قابلیت‌های 5.5) — از کشِ همان پنل خوانده می‌شود؛ با سوییچِ
    // حساب اول پاک می‌شود تا نسخهٔ پنلِ قبلی روی پنلِ جدید نماند.
    androidx.compose.runtime.LaunchedEffect(session) {
        com.mrm.pgmanager.data.PanelSupport.reset()
        session?.let { s ->
            com.mrm.pgmanager.data.PanelSupport.updateFrom(
                com.mrm.pgmanager.data.cache.PanelCache.get<com.mrm.pgmanager.data.model.SystemStats>(
                    com.mrm.pgmanager.data.cache.PanelCache.statsKey(s)
                )
            )
        }
    }
    var themeState by remember { mutableStateOf(store.readTheme()) }
    var appLanguage by remember { mutableStateOf(store.readAppLanguage()) }
    var isAppLockEnabled by remember { mutableStateOf(store.readAppLock()) }
    var monitoringSettings by remember { mutableStateOf(store.readMonitoringSettings()) }
    // ترجیحاتِ دسترس‌پذیری/حریم خصوصی (فاز ۷): هپتیک، کاهش حرکت، FLAG_SECURE.
    var uiPrefs by remember { mutableStateOf(store.readUiPrefs()) }

    // حریمِ خصوصیِ صفحه (فاز ۷، بازبینیِ فاز ۸): پیش‌فرض **خاموش** است تا کاربر
    // بتواند عکس‌گرفتن/ضبطِ صفحه کند (همین جلوی گزارشِ باگ‌دادن را گرفته بود).
    // محافظتِ واقعی حالا فقط جایی است که راز نشان داده می‌شود: هر سطحی با
    // `SecureContent` شمارندهٔ ScreenSecurity را بالا می‌برد و همان لحظه پوشش می‌گیرد.
    // کلیدِ افکت شاملِ `activity` است تا با بازیابیِ اپ هم دوباره اعمال شود.
    val secureScreenNow = uiPrefs.secureScreen ||
        com.mrm.pgmanager.ui.designsystem.ScreenSecurity.holds > 0
    DisposableEffect(activity, secureScreenNow) {
        val window = activity?.window
        if (window != null && secureScreenNow) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }
    var isUnlocked by rememberSaveable { mutableStateOf(false) }
    // مهلت قفل خودکار (ثانیه)؛ 0 یعنی قفل فوری هنگام خروج از برنامه.
    var appLockTimeout by remember { mutableStateOf(store.readAppLockTimeoutSecs()) }
    var lastStoppedAt by remember { mutableStateOf(0L) }
    // حالت «افزودن حساب»: صفحهٔ ورود بدون پاک‌کردن نشست فعلی نمایش داده می‌شود.
    var addingAccount by rememberSaveable { mutableStateOf(false) }
    // فاز ۸.۳ — مجوزِ اعلان حالا **زمینه‌دار** خواسته می‌شود: یک‌بار پس از ورود،
    // همراه با توضیحِ درون‌برنامه‌ای؛ و برای همیشه از «تنظیمات ← اعلان‌ها».
    // (درخواستِ بی‌زمینهٔ onCreate حذف شد.)
    val notifPermission = rememberNotificationPermissionState()
    var notifPromptOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(session?.baseUrl, isUnlocked, notifPermission.granted) {
        if (session != null && !store.readNotifPrompted() && !notifPermission.granted) {
            notifPromptOpen = true
        }
    }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var showDashboardSettings by rememberSaveable { mutableStateOf(false) }
    // صفحهٔ «پنلِ من» — سرور/نسخه/نقش/حساب‌ها/زیرساخت. از ورقهٔ حساب باز می‌شود
    // و کاملاً مستقل از تنظیماتِ اپ است (نسخهٔ ۰٫۱۲: جداسازیِ این دو).
    // صفحهٔ «زیرساختِ پنل» (فاز ۲) — روی «پنلِ من» باز می‌شود.
    var showPanelInfra by rememberSaveable { mutableStateOf(false) }
    // صفحهٔ «تنظیماتِ پنل» (فاز ۵) — چهار بخشِ SettingsSchema که در گوشی معنا دارند.
    var showPanelSettings by rememberSaveable { mutableStateOf(false) }
    // صفحهٔ «کلیدهای API» (فاز ۵.۲) — ساخت/چرخش/غیرفعال‌سازیِ کلیدهای پنل.
    var showApiKeys by rememberSaveable { mutableStateOf(false) }
    // صفحهٔ «اپراتورها و نقش‌ها» (فاز ۶.۲) — فقط خواندنی.
    var showAdminsRoles by rememberSaveable { mutableStateOf(false) }
    // صفحهٔ «لاگِ نود» (فاز ۷) — جریانِ SSE که تا بستنِ صفحه باز می‌ماند.
    var showNodeLogs by rememberSaveable { mutableStateOf(false) }
    // نودِ انتخابی وقتی از کارتِ «آمار» باز می‌شود؛ null = هر نودِ متصل.
    var nodeLogsId by remember { mutableStateOf<Int?>(null) }
    // ورقهٔ هویت/حساب (جایگزین کشوی کناریِ حذف‌شده) — فاز ۱ نقشه راه UX.
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    // دیپ‌لینک اعلان: نام کاربری مقصد برای بازشدن مستقیم جزئیات او در تب کاربران.
    val sessionMemory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    sessionMemory.bind(session)
    var deepLinkTarget by remember { mutableStateOf<com.mrm.pgmanager.utils.NotificationTarget?>(null) }
    var notificationAccountRequest by remember { mutableStateOf<com.mrm.pgmanager.utils.NotificationTarget?>(null) }
    // درخواستِ «ساخت گروهی» از صفحهٔ تنظیمات: تب کاربران باز می‌شود و دیالوگ را
    // همان‌جا نشان می‌دهد تا لیست پس از ساخت رفرش شود.
    var pendingBulkCreate by rememberSaveable { mutableStateOf(false) }

    // تمِ مؤثر: اگر «خودکار» فعّال باشد، از حالتِ روشن/تیرهٔ سیستم پیروی می‌کند.
    val systemDark = isSystemInDarkTheme()
    val effectiveTheme = if (themeState.followSystem) themeState.copy(isDark = systemDark) else themeState

    // پس از خروج اپ از foreground، در بازگشت «با رعایت مهلت» دوباره قفل را نمایش بده.
    // مهلت 0 = قفل فوری (رفتار قبلی)؛ در غیر این صورت فقط اگر از آخرین خروج بیشتر از مهلت گذشته باشد.
    DisposableEffect(activity, isAppLockEnabled, session, appLockTimeout) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> if (isAppLockEnabled) lastStoppedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> if (isAppLockEnabled && session != null) {
                    val elapsedIfStopped = if (lastStoppedAt > 0L) System.currentTimeMillis() - lastStoppedAt else Long.MAX_VALUE
                    if (appLockTimeout <= 0 || elapsedIfStopped > appLockTimeout * 1000L) isUnlocked = false
                }
                else -> {}
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(session, isAppLockEnabled, isUnlocked) {
        if (session != null && isAppLockEnabled && !isUnlocked && activity != null) {
            authenticateBiometric(
                activity = activity,
                title = context.getString(R.string.bio_title),
                subtitle = context.getString(R.string.bio_subtitle),
                onSuccess = { isUnlocked = true },
                onError = { /* stay on lock screen */ }
            )
        } else if (!isAppLockEnabled) {
            isUnlocked = true
        }
    }

    // Permission-dependent controls remain disabled until the panel confirms this account's role.
    LaunchedEffect(session, accessRetryToken) {
        val current = session
        if (current == null) com.mrm.pgmanager.data.AdminAccess.reset()
        else com.mrm.pgmanager.data.AdminAccess.refresh(current, force = accessRetryToken > 0)
    }

    LaunchedEffect(session) {
        if (session != null) {
            // بدونِ این محدودیت، WorkManager بررسی را حتی وقتی گوشی اینترنت
            // ندارد اجرا می‌کرد؛ درخواست شکست می‌خورد و اعلانِ «اتصال به پنل
            // ناموفق» می‌آمد در حالی که پنل سالم بود.
            val networkConstraint = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<MonitoringWorker>(15, TimeUnit.MINUTES)
                .setConstraints(networkConstraint)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("mrm_background_monitoring", ExistingPeriodicWorkPolicy.UPDATE, request)
            // زمان‌بندی پشتیبان‌گیری خودکار (store بیرونی از MRMApp استفاده می‌شود)
            if (store.readBackupEnabled() && !com.mrm.pgmanager.utils.backupDestinationReady(context, store.readBackupUri())) {
                store.saveBackupEnabled(false)
                store.saveLastBackupSuccess(false)
                store.saveLastBackupMessage(context.getString(R.string.ux_backup_not_ready))
            }
            val hours = if (store.readBackupEnabled()) store.readBackupIntervalHours() else 0
            BackupWorker.schedule(context, hours)
        }
    }

    // مصرف دیپ‌لینک اعلان‌ها: مقصد را به تب مربوطه ببر و اگر کاربری همراه بود، جزئیات او را باز کن.
    // کلیدِ effect شامل «بودن نشست» است تا اگر اعلان قبل از ورود رسیده باشد، بعد از ورود پردازش شود.
    val mainActivity = context as? MainActivity
    val pending = mainActivity?.pendingDeepLink
    LaunchedEffect(pending, session != null) {
        // pending غیرنال بودن یعنی mainActivity هم غیرنال است (کامپایلر smart-cast می‌کند).
        if (pending != null && session != null) {
            mainActivity.pendingDeepLink = null
            if (pending.destination == NotificationHelper.DEST_USERS && !pending.belongsTo(session!!)) {
                if (pending.accountKey == null || pending.userId == null) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.info(context.getString(R.string.ux_notification_legacy))
                } else if (store.readAccounts().none { pending.belongsTo(it) }) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.ux_notification_account_missing))
                } else notificationAccountRequest = pending
            } else {
                selectedTab = when (pending.destination) {
                    NotificationHelper.DEST_USERS -> TAB_USERS
                    NotificationHelper.DEST_STATISTICS -> TAB_STATISTICS
                    else -> TAB_DASHBOARD
                }
                deepLinkTarget = pending.takeIf { it.destination == NotificationHelper.DEST_USERS }
            }
        }
    }

    val handleLanguageChange: (String) -> Unit = { lang ->
        store.saveAppLanguage(lang)
        appLanguage = lang
        activity?.recreate()
    }

    ProvideAppFontScale(uiPrefs.fontScalePercent) {
        LiquidGlassTheme(themeState = effectiveTheme) {
      // «کاهش انیمیشن»: قبل از رنگ‌آمیزیِ فریمِ بعد اعمال می‌شود تا هیچ حرکتی جا نماند.
      androidx.compose.runtime.SideEffect {
          com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion = uiPrefs.reduceMotion
      }
        // جعبهٔ ریشه: همه شاخه‌ها (لاگین/قفل/اصلی) + میزبانِ بازخوردِ سراسری
        // را در یک لایهٔ واحد می‌نشاند تا پیامِ بازخورد با عوض‌شدنِ شاخه
        // (مثلاً انقضای نشست ← صفحهٔ ورود) از بین نرود.
        Box(Modifier.fillMaxSize()) {
        // سوئیچ حساب: نشست فعال بدون دست‌خوردن لیست حساب‌ها عوض می‌شود.
        val switchAccount: (com.mrm.pgmanager.data.model.Session) -> Unit = { acc ->
            // کشِ حافظه به پنلِ قبلی تعلق دارد؛ اگر پاک نشود، یک لحظه دادهٔ
            // حسابِ قبلی روی حسابِ جدید دیده می‌شود.
            com.mrm.pgmanager.data.cache.PanelCache.clear()
            com.mrm.pgmanager.data.AdminAccess.reset()
            com.mrm.pgmanager.data.PanelSupport.reset()
            sessionMemory.bind(acc)
            store.setActive(acc); session = acc; isUnlocked = false; addingAccount = false; showDashboardSettings = false; showPanelInfra = false; showPanelSettings = false; showApiKeys = false; showAdminsRoles = false; showNodeLogs = false
        }
        notificationAccountRequest?.let { target ->
            val account = store.readAccounts().firstOrNull { target.belongsTo(it) }
            if (account != null) com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
                title = stringResource(R.string.ux_notification_switch_title),
                message = stringResource(R.string.ux_notification_switch_message, account.username, account.baseUrl),
                onDismiss = { notificationAccountRequest = null },
                onConfirm = {
                    notificationAccountRequest = null
                    switchAccount(account)
                    selectedTab = TAB_USERS
                    deepLinkTarget = target
                }
            )
        }
        // انقضای نشست (۴۰۱): برخلافِ خروجِ دستی، حساب در لیستِ چندحسابی می‌ماند و
        // صفحهٔ ورود با آدرس/نامِ کاربریِ همان حساب پیش‌پر می‌شود.
        val onSessionExpired: (com.mrm.pgmanager.data.model.Session) -> Unit = { expired ->
            if (session == expired) {
                val expiredHere = store.expireActive(expired)
                // A worker may already have expired the same session. Do not clear a
                // different account that was activated while the response was in flight.
                if (expiredHere || store.read() == null) {
                    com.mrm.pgmanager.ui.feedback.AppFeedback.error(context.getString(R.string.us_session_expired))
                    com.mrm.pgmanager.data.cache.PanelCache.clear()
                    com.mrm.pgmanager.data.AdminAccess.reset()
                    com.mrm.pgmanager.data.PanelSupport.reset()
                    session = null; isUnlocked = false; showDashboardSettings = false; showPanelInfra = false; showPanelSettings = false; showApiKeys = false; showAdminsRoles = false; showNodeLogs = false
                }
            }
        }
        if (session == null || addingAccount) {
            val expiredAccount = if (addingAccount) null else store.readExpiredAccount()
            LoginScreen(
                onLoggedIn = { v ->
                    com.mrm.pgmanager.data.AdminAccess.reset()
                    com.mrm.pgmanager.data.cache.PanelCache.clear()
                    com.mrm.pgmanager.data.PanelSupport.reset()
                    store.save(v); session = v; isUnlocked = true; addingAccount = false
                },
                themeState = effectiveTheme,
                appLanguage = appLanguage,
                onLanguageChange = handleLanguageChange,
                prefill = expiredAccount,
                sessionExpired = expiredAccount != null,
                onBack = when {
                    addingAccount && session != null -> { { addingAccount = false } }
                    session == null -> {
                        // «بازگشت» به یکی از حساب‌های دیگر (نه همانی که همین الان منقضی شد).
                        val other = store.readAccounts().firstOrNull { acc ->
                            expiredAccount == null || acc.baseUrl != expiredAccount.baseUrl || acc.username != expiredAccount.username
                        }
                        val switchToOther: (() -> Unit)? = if (other != null) ({
                            com.mrm.pgmanager.data.AdminAccess.reset()
                            com.mrm.pgmanager.data.cache.PanelCache.clear()
                            com.mrm.pgmanager.data.PanelSupport.reset()
                            store.setActive(other); session = other
                        }) else null
                        switchToOther
                    }
                    else -> null
                }
            )
        } else if (isAppLockEnabled && !isUnlocked) {
            AppLockScreen(
                themeState = effectiveTheme,
                onUnlockClick = {
                    if (activity != null) {
                        authenticateBiometric(
                            activity = activity,
                            title = context.getString(R.string.bio_title),
                            subtitle = context.getString(R.string.bio_subtitle),
                            onSuccess = { isUnlocked = true },
                            onError = { Toast.makeText(context, context.getString(R.string.bio_failed), Toast.LENGTH_SHORT).show() }
                        )
                    }
                },
                onLogout = { store.clear(); com.mrm.pgmanager.data.cache.PanelCache.clear(); com.mrm.pgmanager.data.AdminAccess.reset(); session = null; isUnlocked = false }
            )
        } else {
            // فعال‌سازی قفل از هر دو مسیر (تنظیمات داشبورد / کاربران) با تأیید بیومتریک انجام می‌شود.
            val handleAppLockChange: (Boolean) -> Unit = { enabled ->
                if (enabled && activity != null) {
                    authenticateBiometric(
                        activity = activity,
                        title = context.getString(R.string.bio_lock_title),
                        subtitle = context.getString(R.string.bio_lock_subtitle),
                        onSuccess = {
                            store.saveAppLock(true)
                            isAppLockEnabled = true
                        },
                        onError = {
                            Toast.makeText(context, context.getString(R.string.bio_lock_failed), Toast.LENGTH_SHORT).show()
                        }
                    )
                } else {
                    store.saveAppLock(false)
                    isAppLockEnabled = false
                }
            }
            // کشوی کناری در فاز ۱ نقشه راه UX حذف شد: ناوبری با نوار پایین انجام
            // می‌شود و هویت/حساب‌ها (نام ادمین، سوییچ حساب، افزودن، خروج) به
            // ورقهٔ AccountSheet منتقل شده‌اند — نه یک ردیف اضافه در نوار پایین.
            // ── دکمهٔ برگشتِ گوشی.
            //
            // تا امروز هیچ‌جا رهگیری نمی‌شد و هر بار اپ بسته می‌شد؛ حتی وسطِ
            // تنظیمات. یک هندلرِ واحد با ترتیبِ اولویت گذاشته شده تا رفتار
            // قابلِ پیش‌بینی باشد (چند BackHandlerِ پراکنده، ترتیبشان به ترتیبِ
            // composition وابسته می‌شود و دیباگش سخت است).
            //
            // دیالوگ‌ها اینجا نمی‌آیند: هر Dialog پنجرهٔ جداست و خودش back را
            // مصرف می‌کند، پس این هندلر اصلاً صدا زده نمی‌شود.
            var lastBackAt by remember { mutableStateOf(0L) }
            val exitHint = stringResource(R.string.back_exit_hint)
            androidx.activity.compose.BackHandler {
                when {
                    // ۰. صفحه‌های روییِ تبِ پنل بازند → اول خودشان
                    showNodeLogs -> showNodeLogs = false
                    showAdminsRoles -> showAdminsRoles = false
                    showApiKeys -> showApiKeys = false
                    showPanelSettings -> showPanelSettings = false
                    showPanelInfra -> showPanelInfra = false
                    // ۱. تنظیماتِ اپ باز است → ببند
                    showDashboardSettings -> showDashboardSettings = false
                    // ۲. ورقهٔ حساب باز است → ببند
                    showAccountSheet -> showAccountSheet = false
                    // ۳. در بخشی غیر از داشبورد → برگرد به داشبورد
                    selectedTab != TAB_DASHBOARD -> selectedTab = TAB_DASHBOARD
                    // ۴. روی داشبورد → دو بار پشت‌سرهم برای خروج، تا با یک لمسِ
                    //    اتفاقی کلِ اپ بسته نشود.
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackAt < 2000L) activity?.finish()
                        else {
                            lastBackAt = now
                            Toast.makeText(context, exitHint, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            // ── سوایپ بین بخش‌ها: صفحه‌ها روی یک Pager می‌نشینند تا با انگشت
            // هم بشود بینشان جابه‌جا شد. ترتیب صفحه‌ها = همان ایندکس‌های
            // selectedTab (۰ داشبورد … ۴ تمپلت‌ها).
            val pagerState = androidx.compose.foundation.pager.rememberPagerState(
                initialPage = selectedTab,
                pageCount = { TAB_COUNT }
            )
            // کلیک روی نوار پایین → پرش نرم به صفحهٔ متناظر.
            LaunchedEffect(selectedTab) {
                if (pagerState.currentPage != selectedTab) {
                    if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) pagerState.scrollToPage(selectedTab)
                    else pagerState.animateScrollToPage(selectedTab)
                }
            }
            // سوایپِ کاربر → به‌روزرسانیِ آیتمِ فعالِ نوار پایین. settledPage
            // یعنی وقتی حرکت واقعاً تمام شد، نه در میانهٔ کشیدن.
            LaunchedEffect(pagerState.settledPage) {
                if (selectedTab != pagerState.settledPage) selectedTab = pagerState.settledPage
            }

            // ── محو/ظاهر شدنِ کپسولِ ناوبری با جهتِ اسکرول.
            // از nested scroll استفاده می‌شود تا هیچ تغییری در خودِ صفحه‌ها لازم
            // نباشد: هر لیست/اسکرولی که داخلِ Pager باشد رویدادش به اینجا می‌رسد.
            var navVisible by remember { mutableStateOf(true) }
            val navScrollConnection = remember {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPreScroll(
                        available: androidx.compose.ui.geometry.Offset,
                        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                    ): androidx.compose.ui.geometry.Offset {
                        // آستانهٔ کوچک تا لرزشِ انگشت باعثِ پلک‌زدنِ نوار نشود.
                        if (available.y < -6f) navVisible = false
                        else if (available.y > 6f) navVisible = true
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                }
            }
            // با عوض‌شدنِ بخش، نوار دوباره دیده شود؛ وگرنه اگر در صفحهٔ قبل
            // پنهان شده بود، در صفحهٔ جدید هم غایب می‌ماند.
            LaunchedEffect(selectedTab) { navVisible = true }

            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().nestedScroll(navScrollConnection)) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        // یک صفحه از هر طرف از قبل ساخته می‌شود تا سوایپ محتوای
                        // آماده را نشان بدهد، نه صفحه‌ای که وسطِ انیمیشن دارد
                        // ساخته می‌شود. قبلاً صفر بود چون هر صفحه با ساخته‌شدن
                        // یک ریکوئست می‌فرستاد؛ حالا PanelCache جلوی درخواستِ
                        // تکراری را می‌گیرد، پس پیش‌ساختن هزینهٔ شبکه ندارد.
                        beyondViewportPageCount = 1,
                        key = { it }
                    ) { page ->
                        // حرکتِ عمق: صفحهٔ در حالِ رفتن کمی عقب می‌نشیند و محو
                        // می‌شود. بدونِ این، سوایپ حسِ «کاغذِ تخت» داشت.
                        // نکتهٔ کارایی: currentPageOffsetFraction *داخلِ* لامبدای
                        // graphicsLayer خوانده می‌شود، نه در composition؛ وگرنه هر
                        // فریمِ سوایپ، محتوای هر سه صفحهٔ ساخته‌شده را دوباره
                        // می‌ساخت (و همان‌جا انیمیشن می‌پرید). این‌طور فقط لایهٔ
                        // ترسیم به‌روز می‌شود.
                        Box(
                            Modifier.graphicsLayer {
                                val offset = ((pagerState.currentPage - page) +
                                    pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                val distance = kotlin.math.abs(offset)
                                alpha = 1f - distance * 0.35f
                                val scale = 1f - distance * 0.06f
                                scaleX = scale
                                scaleY = scale
                            }
                        ) {
                        // صفحه‌های همسایه ساخته می‌شوند ولی «فعال» نیستند؛ حلقه‌های
                        // رفرشِ دوره‌ای با این مقدار خاموش/روشن می‌شوند.
                        CompositionLocalProvider(
                            com.mrm.pgmanager.ui.components.LocalPageActive provides (pagerState.settledPage == page)
                        ) {
                        val pageSession = session!!
                        when (page) {
                            TAB_DASHBOARD -> DashboardScreen(pageSession, monitoringSettings, onSessionExpired = { onSessionExpired(pageSession) }, onOpenSettings = { showDashboardSettings = true }, onOpenStatistics = { selectedTab = TAB_STATISTICS })
                            TAB_STATISTICS -> StatisticsScreen(
                                pageSession,
                                onOpenSettings = { showDashboardSettings = true },
                                // «لاگ» روی کارتِ هر نود؛ همان نود از پیش انتخاب می‌شود.
                                onOpenNodeLogs = { id -> nodeLogsId = id; showNodeLogs = true }
                            )
                            TAB_GROUPS -> GroupsScreen(pageSession, onOpenSettings = { showDashboardSettings = true })
                            TAB_TEMPLATES -> TemplatesScreen(pageSession, onOpenSettings = { showDashboardSettings = true })
                            TAB_PANEL -> PanelScreen(
                                session = pageSession,
                                onOpenSettings = { showDashboardSettings = true },
                                onOpenInfra = { showPanelInfra = true },
                                onOpenPanelSettings = { showPanelSettings = true },
                                onOpenApiKeys = { showApiKeys = true },
                                onOpenAdmins = { showAdminsRoles = true },
                                onOpenNodeLogs = { nodeLogsId = null; showNodeLogs = true }
                            )
                            else -> UsersScreen(
                                session = pageSession,
                                onSessionExpired = { onSessionExpired(pageSession) },
                                themeState = effectiveTheme,
                                monitoringSettings = monitoringSettings,
                                deepLinkTarget = deepLinkTarget,
                                onDeepLinkHandled = { deepLinkTarget = null },
                                openBulkCreate = pendingBulkCreate,
                                onBulkCreateHandled = { pendingBulkCreate = false },
                                onOpenSettings = { showDashboardSettings = true }
                            )
                        }
                        }
                        }
                    }
                }
                // کپسولِ شناور: روی محتوا و چسبیده به پایینِ صفحه، در ناحیهٔ شست.
                MrmFloatingNav(
                    selectedTab = selectedTab,
                    visible = navVisible,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    accountLabel = session?.username ?: "",
                    onAccount = { showAccountSheet = true }
                )
                // دکمهٔ منو حذف شد: چیپِ آواتار کنارِ نوار ناوبری ورقهٔ AccountSheet را
                // باز می‌کند (هویت، سوییچ حساب، افزودن حساب، تنظیمات، خروج).
                // تنظیمات: صفحهٔ کامل روی محتوا (نه دیالوگ) تا با بقیهٔ اپ یکدست باشد.
                // پس‌زمینهٔ مات جلوی دیده‌شدن صفحهٔ زیرین را می‌گیرد.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showDashboardSettings,
                    enter = com.mrm.pgmanager.ui.designsystem.DsTransition.screenEnter,
                    exit = com.mrm.pgmanager.ui.designsystem.DsTransition.screenExit
                ) {
                    Box(Modifier.fillMaxSize().background(effectiveTheme.backgroundColor)) {
                        SettingsScreen(
                            themeState = effectiveTheme,
                            onThemeChange = { nt -> themeState = nt; store.saveTheme(nt) },
                            onBack = { showDashboardSettings = false },
                            isAppLockEnabled = isAppLockEnabled,
                            onAppLockChange = handleAppLockChange,
                            monitoringSettings = monitoringSettings,
                            onMonitoringChange = { value -> monitoringSettings = value; store.saveMonitoringSettings(value) },
                            uiPrefs = uiPrefs,
                            onUiPrefsChange = { value -> uiPrefs = value; store.saveUiPrefs(value) },
                            appLockTimeout = appLockTimeout,
                            onLockTimeoutChange = { t -> appLockTimeout = t; store.saveAppLockTimeoutSecs(t) },
                            appLanguage = appLanguage,
                            onLanguageChange = handleLanguageChange,
                            appVersion = "${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_SHA}",
                            session = session,
                            store = store,
                            // بخشِ «اتصال» در تنظیمات: سوئیچ/افزودنِ حسابِ پنل.
                            onSwitchAccount = switchAccount,
                            onAddAccount = { addingAccount = true },
                            // ساخت گروهی در صفحهٔ کاربران باز می‌شود تا بعد از پایان،
                            // لیستِ کاربران خودش رفرش شود.
                            onBulkCreate = {
                                showDashboardSettings = false
                                selectedTab = TAB_USERS
                                pendingBulkCreate = true
                            },
                            // بازیابیِ پشتیبان مستقیم prefs را عوض می‌کند؛ stateهای
                            // درون‌حافظه باید همین‌جا تازه شوند وگرنه تا ری‌استارت اپ
                            // تم/تنظیمات/قفلِ قدیمی دیده می‌شد.
                            onDataRestored = {
                                themeState = store.readTheme()
                                monitoringSettings = store.readMonitoringSettings()
                                uiPrefs = store.readUiPrefs()
                                appLockTimeout = store.readAppLockTimeoutSecs()
                                isAppLockEnabled = store.readAppLock()
                                com.mrm.pgmanager.data.cache.PanelCache.clear()
                                // Account restore also changes the active credential in prefs.
                                // Keep the running UI and its authorization state in sync.
                                val restoredSession = store.read()
                                if (restoredSession != session) {
                                    if (restoredSession != null) switchAccount(restoredSession)
                                    else {
                                        com.mrm.pgmanager.data.AdminAccess.reset()
                                        com.mrm.pgmanager.data.PanelSupport.reset()
                                        session = null
                                        isUnlocked = false
                                        showDashboardSettings = false
                                    }
                                }
                            }
                        )
                    }
                }
                // «مدیریتِ پنل» دیگر صفحهٔ رویی نیست: تبِ TAB_PANEL در پیجر است.
                // زیرساختِ پنل: صفحهٔ کاملِ رویی (هم‌سبکِ تنظیمات). بدونِ حساب
                // هرگز باز نمی‌شود؛ در غیرِ این صورت هر درخواستش ۴۰۱ می‌گرفت.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showPanelInfra && session != null,
                    enter = com.mrm.pgmanager.ui.designsystem.DsTransition.screenEnter,
                    exit = com.mrm.pgmanager.ui.designsystem.DsTransition.screenExit
                ) {
                    Box(Modifier.fillMaxSize().background(effectiveTheme.backgroundColor)) {
                        val activeSession = session
                        if (activeSession != null) {
                            PanelInfraScreen(
                                session = activeSession,
                                onBack = { showPanelInfra = false }
                            )
                        }
                    }
                }
                // تنظیماتِ پنل: مثلِ زیرساخت، بدونِ حساب هرگز باز نمی‌شود.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showPanelSettings && session != null,
                    enter = com.mrm.pgmanager.ui.designsystem.DsTransition.screenEnter,
                    exit = com.mrm.pgmanager.ui.designsystem.DsTransition.screenExit
                ) {
                    Box(Modifier.fillMaxSize().background(effectiveTheme.backgroundColor)) {
                        val activeSession = session
                        if (activeSession != null) {
                            PanelSettingsScreen(
                                session = activeSession,
                                onBack = { showPanelSettings = false }
                            )
                        }
                    }
                }
                // کلیدهای API: صفحهٔ کاملِ رویی، فقط با نشستِ فعال.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showApiKeys && session != null,
                    enter = com.mrm.pgmanager.ui.designsystem.DsTransition.screenEnter,
                    exit = com.mrm.pgmanager.ui.designsystem.DsTransition.screenExit
                ) {
                    Box(Modifier.fillMaxSize().background(effectiveTheme.backgroundColor)) {
                        val activeSession = session
                        if (activeSession != null) {
                            ApiKeysScreen(
                                session = activeSession,
                                onBack = { showApiKeys = false }
                            )
                        }
                    }
                }
                // اپراتورها و نقش‌ها: صفحهٔ کاملِ رویی، فقط با نشستِ فعال.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showAdminsRoles && session != null,
                    enter = com.mrm.pgmanager.ui.designsystem.DsTransition.screenEnter,
                    exit = com.mrm.pgmanager.ui.designsystem.DsTransition.screenExit
                ) {
                    Box(Modifier.fillMaxSize().background(effectiveTheme.backgroundColor)) {
                        val activeSession = session
                        if (activeSession != null) {
                            AdminsRolesScreen(
                                session = activeSession,
                                onBack = { showAdminsRoles = false }
                            )
                        }
                    }
                }
                // لاگِ نود: صفحهٔ کاملِ رویی. مثلِ بقیهٔ صفحه‌های نشست‌محور بدونِ
                // حساب باز نمی‌شود، و با بسته‌شدنش جریانِ SSE بسته می‌شود
                // (خودِ صفحه این را با DisposableEffect انجام می‌دهد).
                androidx.compose.animation.AnimatedVisibility(
                    visible = showNodeLogs && session != null,
                    enter = com.mrm.pgmanager.ui.designsystem.DsTransition.screenEnter,
                    exit = com.mrm.pgmanager.ui.designsystem.DsTransition.screenExit
                ) {
                    Box(Modifier.fillMaxSize().background(effectiveTheme.backgroundColor)) {
                        val activeSession = session
                        if (activeSession != null) {
                            NodeLogsScreen(
                                session = activeSession,
                                nodeId = nodeLogsId,
                                onBack = { showNodeLogs = false }
                            )
                        }
                    }
                }
            }
        }
        // ورقهٔ هویت/حساب — مستقیم زیرِ ریشه تا اسنکِ بازخوردِ سراسری رویش بنشیند.
        if (showAccountSheet && session != null) {
            AccountSheet(
                adminName = session?.username ?: "",
                activeBaseUrl = session?.baseUrl ?: "",
                accounts = store.readAccounts(),
                onSwitch = { acc -> showAccountSheet = false; switchAccount(acc) },
                onAddAccount = { showAccountSheet = false; showDashboardSettings = false; addingAccount = true },
                onOpenSettings = { showAccountSheet = false; showDashboardSettings = true },
                onLogout = {
                    showAccountSheet = false
                    // خروج از حساب باید هر دو صفحهٔ وابسته به نشست را هم ببندد،
                    // وگرنه صفحهٔ «پنلِ من» با session=null روی صفحه می‌ماند.
                    showPanelInfra = false
                    showPanelSettings = false
                    showApiKeys = false
                    showAdminsRoles = false
                    showNodeLogs = false
                    store.clear()
                    com.mrm.pgmanager.data.cache.PanelCache.clear()
                    com.mrm.pgmanager.data.AdminAccess.reset()
                    session = null
                    isUnlocked = false
                },
                onDismiss = { showAccountSheet = false }
            )
        }
        // توضیحِ «چرا اعلان؟» پیش از دیالوگِ سیستم — فقط یک‌بار در عمرِ نصب.
        if (notifPromptOpen) {
            NotificationPermissionDialog(
                state = notifPermission,
                onAllow = {
                    store.saveNotifPrompted(true)
                    notifPromptOpen = false
                    notifPermission.request()
                },
                onDismiss = {
                    store.saveNotifPrompted(true)
                    notifPromptOpen = false
                }
            )
        }
        if (session != null && !addingAccount && (!isAppLockEnabled || isUnlocked) &&
            com.mrm.pgmanager.data.AdminAccess.state == com.mrm.pgmanager.data.AdminAccessState.Unavailable) {
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(DsSpacing.Screen)
                    .clip(RoundedCornerShape(16.dp)).background(effectiveTheme.dialogBgColor)
                    .border(BorderStroke(1.dp, effectiveTheme.borderColor), RoundedCornerShape(16.dp))
                    .padding(DsSpacing.Mid),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Text(stringResource(R.string.access_unavailable), color = effectiveTheme.inkColor, fontSize = 13.sp)
                PGPrimaryButton(stringResource(R.string.retry), onClick = { accessRetryToken++ }, icon = AppIcon.Refresh)
            }
        }
        // میزبانِ بازخوردِ سراسری — بالایِ کپسولِ ناوبری، رویِ همه شاخه‌ها.
        AppFeedbackHost(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 96.dp)
        )
        }
        }
    }
}

@Composable
fun AppLockScreen(
    themeState: ThemeState,
    onUnlockClick: () -> Unit,
    onLogout: () -> Unit
) {
    Box(Modifier.fillMaxSize().padding(DsSpacing.X4l), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxxl),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(themeState.cardSurfaceColor).border(BorderStroke(1.dp, themeState.borderColor), RoundedCornerShape(16.dp)).padding(DsSpacing.Xxxl)
        ) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(DsAccent.IconBg).border(BorderStroke(1.dp, DsSemantic.WarningBorder), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                RoundedAppIcon(AppIcon.Lock, tint = themeState.inkColor, size = 38.dp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                Text(stringResource(R.string.lock_title), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = themeState.inkColor)
                Text(stringResource(R.string.lock_subtitle), fontSize = 12.sp, color = themeState.mutedColor, textAlign = TextAlign.Center)
            }
            PGPrimaryButton(stringResource(R.string.unlock_with_biometric), onClick = onUnlockClick, modifier = Modifier.fillMaxWidth(), icon = null, compact = false)
            androidx.compose.material3.TextButton(onClick = onLogout) {
                Text(stringResource(R.string.logout), color = GlassRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
