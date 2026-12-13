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
import androidx.compose.foundation.layout.ime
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
import androidx.compose.ui.semantics.invisibleToUser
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
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.work.BackupWorker
import com.mrm.pgmanager.work.MonitoringWorker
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
import com.mrm.pgmanager.ui.screens.PanelScreen
import com.mrm.pgmanager.ui.screens.SettingsScreen
import com.mrm.pgmanager.ui.components.AppFeedbackHost
import com.mrm.pgmanager.ui.components.NotificationPermissionDialog
import com.mrm.pgmanager.ui.components.rememberNotificationPermissionState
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

    override fun onPause() {
        super.onPause()
        // Recents snapshot: taken as the activity backgrounds, before any
        // recomposition could react. With the app lock on, cover the
        // window synchronously here so the snapshot never shows account
        // content to whoever opens Recents. Dialog/sheet windows read
        // ScreenSecurity.globalSecure, so mirror it too.
        if (SessionStore(this).readAppLock()) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            com.mrm.pgmanager.ui.designsystem.ScreenSecurity.globalSecure = true
        }
    }

    override fun onResume() {
        super.onResume()
        // Undo the onPause cover unless something still requires it:
        // the user's global switch or a visible secret (ScreenSecurity
        // .active covers both). MRMApp's effect re-applies the locked
        // state; clearing here only affects the unlocked foreground.
        val store = SessionStore(this)
        val lockCoverOnly = store.readAppLock() && !store.readUiPrefs().secureScreen &&
            com.mrm.pgmanager.ui.designsystem.ScreenSecurity.holds == 0 &&
            com.mrm.pgmanager.ui.designsystem.AppLockSession.unlockedState.value
        if (lockCoverOnly) {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            com.mrm.pgmanager.ui.designsystem.ScreenSecurity.globalSecure = false
        }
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
            if (intent.hasExtra(NotificationHelper.EXTRA_USER_ID)) intent.getLongExtra(NotificationHelper.EXTRA_USER_ID, -1L) else null,
            intent.getStringExtra(NotificationHelper.EXTRA_KIND)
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
    // Process-scoped, never rememberSaveable: saved instance state
    // survives process death and would restore unlocked=true past the
    // lock with no authentication (see AppLockSession).
    var isUnlocked by com.mrm.pgmanager.ui.designsystem.AppLockSession.unlockedState
    val secureScreenNow = com.mrm.pgmanager.ui.designsystem.appWindowSecure(
        globalSecurePref = uiPrefs.secureScreen,
        secretHolds = com.mrm.pgmanager.ui.designsystem.ScreenSecurity.holds,
        appLockEnabled = isAppLockEnabled,
        unlocked = isUnlocked,
        obscured = false
    )
    // Dialog/sheet windows read this to apply FLAG_SECURE to their own
    // window; the activity flag alone does not cover them. While locked
    // they are covered too, not only under the global switch.
    SideEffect {
        com.mrm.pgmanager.ui.designsystem.ScreenSecurity.globalSecure =
            uiPrefs.secureScreen || (isAppLockEnabled && !isUnlocked)
    }
    DisposableEffect(activity, secureScreenNow) {
        val window = activity?.window
        if (window != null && secureScreenNow) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }
    // مهلت قفل خودکار (ثانیه)؛ 0 یعنی قفل فوری هنگام خروج از برنامه.
    var appLockTimeout by remember { mutableStateOf(store.readAppLockTimeoutSecs()) }
    // حالت «افزودن حساب»: صفحهٔ ورود بدون پاک‌کردن نشست فعلی نمایش داده می‌شود.
    var addingAccount by rememberSaveable { mutableStateOf(false) }
    // فاز ۸.۳ — مجوزِ اعلان حالا **زمینه‌دار** خواسته می‌شود: یک‌بار پس از ورود،
    // همراه با توضیحِ درون‌برنامه‌ای؛ و برای همیشه از «تنظیمات ← اعلان‌ها».
    // (درخواستِ بی‌زمینهٔ onCreate حذف شد.)
    val notifPermission = rememberNotificationPermissionState()
    var notifPromptOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(session?.baseUrl, isUnlocked, isAppLockEnabled, notifPermission.granted) {
        // Nothing actionable/sensitive before unlock: the permission prompt
        // waits until the lock screen is passed.
        if (session != null && (!isAppLockEnabled || isUnlocked) &&
            !store.readNotifPrompted() && !notifPermission.granted
        ) {
            notifPromptOpen = true
        }
    }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var showDashboardSettings by rememberSaveable { mutableStateOf(false) }
    var dataRestoreGeneration by remember { mutableIntStateOf(0) }
    var settingsEntryNonce by rememberSaveable { mutableIntStateOf(0) }
    var settingsInitialSection by rememberSaveable {
        mutableStateOf(com.mrm.pgmanager.ui.screens.SettingsSection.CONNECTION)
    }
    fun openSettings(section: com.mrm.pgmanager.ui.screens.SettingsSection =
        com.mrm.pgmanager.ui.screens.SettingsSection.CONNECTION) {
        settingsInitialSection = section
        settingsEntryNonce++
        showDashboardSettings = true
    }
    // «مدیریتِ پنل» شلِ پیجریِ پنج ورودی است (PanelScreen)؛ صفحهٔ روییِ جدا
    // ندارد. دیپ‌لینک (لاگ از آمار) با درخواست + شمارهٔ نوبت به شل می‌رسد.
    var panelEntryRequest by remember { mutableStateOf<String?>(null) }
    var panelEntryRequestNonce by remember { mutableStateOf(0) }
    // قفلِ ناوبریِ شل: ویرایشگرِ درختیِ باز یا پیش‌نویسِ کثیفِ تنظیماتِ پنل.
    var panelNavigationLocked by remember { mutableStateOf(false) }
    // اکشنِ تنظیمات که پیش‌نویسِ قفل‌شدهٔ پنل را دور می‌ریزد، اول تأیید می‌گیرد.
    var pendingDiscardAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var userModalOpen by remember { mutableStateOf(false) }
    var editorPageOpen by remember { mutableStateOf(false) }
    // نودِ انتخابی وقتی از کارتِ «آمار» باز می‌شود؛ null = هر نودِ متصل.
    var nodeLogsId by remember { mutableStateOf<Int?>(null) }
    var nodeLogsRequestNonce by remember { mutableStateOf(0) }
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
                Lifecycle.Event.ON_STOP -> if (isAppLockEnabled) {
                    com.mrm.pgmanager.ui.designsystem.AppLockSession.lastStoppedAt =
                        System.currentTimeMillis()
                }
                Lifecycle.Event.ON_START -> if (isAppLockEnabled && session != null) {
                    if (com.mrm.pgmanager.ui.designsystem.appLockMustRelock(
                            appLockTimeout,
                            com.mrm.pgmanager.ui.designsystem.AppLockSession.lastStoppedAt,
                            System.currentTimeMillis()
                        )
                    ) isUnlocked = false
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
            MonitoringWorker.schedule(context)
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
    LaunchedEffect(pending, session != null, editorPageOpen, panelNavigationLocked, userModalOpen, isUnlocked, isAppLockEnabled) {
        // pending غیرنال بودن یعنی mainActivity هم غیرنال است (کامپایلر smart-cast می‌کند).
        // While locked the link is neither consumed nor shown: the account
        // switch confirm would leak the account name/address pre-unlock.
        if (pending != null && session != null && (!isAppLockEnabled || isUnlocked) &&
            !editorPageOpen && !panelNavigationLocked && !userModalOpen
        ) {
            mainActivity.pendingDeepLink = null
            // Every destination is account-scoped, not just user details:
            // a statistics/dashboard alert from another panel must not
            // silently open the active account's numbers. The
            // session-expired notice is exempt — its account's token is
            // dead, so switching to it would only re-expire.
            if (pending.kind != "session_expired" && !pending.belongsTo(session!!)) {
                if (pending.accountKey == null ||
                    (pending.destination == NotificationHelper.DEST_USERS && pending.userId == null)) {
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
        // پس‌زمینهٔ تم زیرِ لایهٔ مقیاس‌پذیر: وقتی شیت باز می‌شود محتوا
        // کمی کوچک و گوشه‌گرد می‌شود (عمق از SheetBackdrop، خوانده‌شده در
        // فاز ترسیم تا فریم‌های انیمیشن شیت، صفحه‌های پشت را recompose نکنند).
        // رنگ از تم می‌آید نه سیاهِ ثابت — وگرنه در تمِ روشن، بخش‌هایی که
        // پس‌زمینهٔ خودشان را نمی‌کشند (شکافِ بین کارت‌های لیست) سیاه دیده می‌شوند.
        Box(Modifier.fillMaxSize().background(effectiveTheme.backdropColor)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val depth = com.mrm.pgmanager.ui.designsystem.SheetBackdrop.depth
                val scale = com.mrm.pgmanager.ui.designsystem.appSheetBackdropScale(depth)
                scaleX = scale
                scaleY = scale
                this.shape = com.mrm.pgmanager.ui.designsystem.dsBackdropShape(depth)
                clip = depth > 0.001f
            }
        ) {
        // سوئیچ حساب: نشست فعال بدون دست‌خوردن لیست حساب‌ها عوض می‌شود.
        val switchAccount: (com.mrm.pgmanager.data.model.Session) -> Unit = { acc ->
            // کشِ حافظه به پنلِ قبلی تعلق دارد؛ اگر پاک نشود، یک لحظه دادهٔ
            // حسابِ قبلی روی حسابِ جدید دیده می‌شود.
            com.mrm.pgmanager.data.cache.PanelCache.clear()
            com.mrm.pgmanager.data.AdminAccess.reset()
            com.mrm.pgmanager.data.PanelSupport.reset()
            sessionMemory.bind(acc)
            store.setActive(acc); session = acc; isUnlocked = false; addingAccount = false; showDashboardSettings = false; panelEntryRequest = null; panelNavigationLocked = false
        }
        notificationAccountRequest?.let { target ->
            val account = store.readAccounts().firstOrNull { target.belongsTo(it) }
            if (account != null && (!isAppLockEnabled || isUnlocked)) com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
                title = stringResource(R.string.ux_notification_switch_title),
                message = stringResource(R.string.ux_notification_switch_message, account.username, account.baseUrl),
                onDismiss = { notificationAccountRequest = null },
                onConfirm = {
                    notificationAccountRequest = null
                    switchAccount(account)
                    selectedTab = when (target.destination) {
                        NotificationHelper.DEST_USERS -> TAB_USERS
                        NotificationHelper.DEST_STATISTICS -> TAB_STATISTICS
                        else -> TAB_DASHBOARD
                    }
                    deepLinkTarget = target.takeIf { it.destination == NotificationHelper.DEST_USERS }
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
                    // Cache/widget/notifications/jobs of the dead session go too.
                    com.mrm.pgmanager.utils.SessionCleanup.afterExpiry(context, store, expired)
                    com.mrm.pgmanager.data.AdminAccess.reset()
                    com.mrm.pgmanager.data.PanelSupport.reset()
                    session = null; isUnlocked = false; showDashboardSettings = false; panelEntryRequest = null; panelNavigationLocked = false
                }
            }
        }
        // Central 401 handling: any screen's rejected request expires the
        // session here, not only Dashboard/Statistics/Users.
        val currentOnSessionExpired by rememberUpdatedState(onSessionExpired)
        LaunchedEffect(Unit) {
            com.mrm.pgmanager.data.SessionExpiry.pending.collect { events ->
                events.forEach { event ->
                    currentOnSessionExpired(event.session)
                    com.mrm.pgmanager.data.SessionExpiry.consume(event.id)
                }
            }
        }
        // Branch enter animation (login/lock/main/account switch):
        // leaving branch vanishes instantly, entering branch fades
        // in. No account content ever fades out after lock/logout/
        // expiry/switch, and unlock-gated dialogs/deep links above
        // keep their existing checks.
        val branchKey = when {
            session == null || addingAccount -> "login:$addingAccount"
            isAppLockEnabled && !isUnlocked -> "locked"
            else -> "main:${session?.baseUrl}:${session?.username}"
        }
        com.mrm.pgmanager.ui.designsystem.DsBranchEnter(branchKey) {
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
                onRestored = {
                    // Restore from the login screen replaces prefs
                    // directly; refresh every in-memory copy, then enter
                    // the restored session (through the lock if enabled).
                    val restoredLanguage = store.readAppLanguage()
                    if (restoredLanguage != appLanguage) {
                        appLanguage = restoredLanguage
                        activity?.recreate()
                    }
                    themeState = store.readTheme()
                    monitoringSettings = store.readMonitoringSettings()
                    uiPrefs = store.readUiPrefs()
                    appLockTimeout = store.readAppLockTimeoutSecs()
                    isAppLockEnabled = store.readAppLock()
                    com.mrm.pgmanager.data.cache.PanelCache.clear()
                    com.mrm.pgmanager.data.AdminAccess.reset()
                    com.mrm.pgmanager.data.PanelSupport.reset()
                    val restoredSession = store.read()
                    val previousSession = session
                    if (previousSession != null && restoredSession != null &&
                        store.readAccounts().none { it.sameAccountAs(previousSession) }
                    ) {
                        com.mrm.pgmanager.utils.SessionCleanup.afterAccountDeleted(context, store, previousSession)
                    }
                    session = restoredSession
                    addingAccount = false
                    isUnlocked = restoredSession != null && !isAppLockEnabled
                    if (restoredSession == null) {
                        com.mrm.pgmanager.utils.SessionCleanup.afterNoSession(context)
                    } else {
                        com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(context)
                    }
                },
                onBack = when {
                    addingAccount && session != null -> { { addingAccount = false } }
                    session == null -> {
                        // «بازگشت» به یکی از حساب‌های دیگر (نه همانی که همین الان منقضی شد).
                        val other = store.readAccounts().firstOrNull { acc ->
                            expiredAccount == null || !acc.sameAccountAs(expiredAccount)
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
                onLogout = {
                    val removed = store.clear()
                    com.mrm.pgmanager.utils.SessionCleanup.afterLogout(context, store, removed)
                    com.mrm.pgmanager.data.AdminAccess.reset(); session = null; isUnlocked = false
                }
            )
        } else {
            // روشن/خاموش‌کردن قفل و تغییر مهلتش هر سه با تأیید بیومتریک
            // انجام می‌شوند: گوشیِ بازِ دستِ غریبه نباید قفل را بردارد یا
            // مهلتش را آن‌قدر زیاد کند که عملاً بی‌اثر شود. لغو/خطا = بدون تغییر.
            val handleAppLockChange: (Boolean) -> Unit = { enabled ->
                if (enabled == isAppLockEnabled) {
                    // بدون تغییر واقعی، احراز هویت لازم نیست.
                } else if (activity != null) {
                    authenticateBiometric(
                        activity = activity,
                        title = context.getString(R.string.bio_lock_title),
                        subtitle = context.getString(
                            if (enabled) R.string.bio_lock_subtitle else R.string.bio_lock_off_subtitle
                        ),
                        onSuccess = {
                            store.saveAppLock(enabled)
                            isAppLockEnabled = enabled
                        },
                        onError = {
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (enabled) R.string.bio_lock_failed else R.string.bio_lock_change_failed
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                } else {
                    Toast.makeText(context, context.getString(R.string.bio_lock_change_failed), Toast.LENGTH_SHORT).show()
                }
            }
            val handleLockTimeoutChange: (Int) -> Unit = { timeout ->
                if (timeout == appLockTimeout) {
                    // همان مقدار قبلی؛ کاری لازم نیست.
                } else if (!isAppLockEnabled) {
                    // قفل خاموش است و سگمنت هم غیرفعال؛ مقداری ذخیره نمی‌شود.
                } else if (activity != null) {
                    authenticateBiometric(
                        activity = activity,
                        title = context.getString(R.string.bio_lock_title),
                        subtitle = context.getString(R.string.bio_lock_timeout_subtitle),
                        onSuccess = {
                            appLockTimeout = timeout
                            store.saveAppLockTimeoutSecs(timeout)
                        },
                        onError = {
                            Toast.makeText(context, context.getString(R.string.bio_lock_change_failed), Toast.LENGTH_SHORT).show()
                        }
                    )
                } else {
                    Toast.makeText(context, context.getString(R.string.bio_lock_change_failed), Toast.LENGTH_SHORT).show()
                }
            }
            // کشوی کناری و چیپِ آواتار حذف شده‌اند: ناوبری فقط با تب‌های نوار پایین
            // انجام می‌شود و حساب‌ها/خروج در تنظیماتِ اپ هستند.
            // ساختِ گروهی/سوئیچِ حساب/خروج از تنظیمات، پیش‌نویسِ ذخیره‌نشدهٔ
            // «مدیریتِ پنل» را بی‌صدا دور نمی‌ریزد: وقتی قفل فعال است اول
            // تأییدِ دورریختن گرفته می‌شود (چرخ‌دندهٔ خودِ پنل هم قفل است، ولی
            // تنظیمات از تب‌های دیگر هم باز می‌شود).
            val guardPanelDraft: (() -> Unit) -> Unit = { action ->
                if (panelNavigationLocked) pendingDiscardAction = action else action()
            }
            pendingDiscardAction?.let { action ->
                com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
                    title = stringResource(R.string.ue_discard_title),
                    message = stringResource(R.string.ue_discard_msg),
                    confirmLabel = stringResource(R.string.ue_discard_confirm),
                    danger = true,
                    onDismiss = { pendingDiscardAction = null },
                    onConfirm = { pendingDiscardAction = null; action() }
                )
            }
            val handleLogout: () -> Unit = {
                // خروج از حساب باید صفحه‌های وابسته به نشست را هم ببندد،
                // وگرنه با ورودِ دوباره روی صفحه می‌مانند.
                showDashboardSettings = false
                panelEntryRequest = null
                panelNavigationLocked = false
                val removed = store.clear()
                com.mrm.pgmanager.utils.SessionCleanup.afterLogout(context, store, removed)
                com.mrm.pgmanager.data.AdminAccess.reset()
                session = null
                isUnlocked = false
            }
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
            // وقتی صفحهٔ ویرایش فعال است، handler ریشه حتی با تغییر ترتیب
            // ثبت callbackها نباید Back آن را به جابه‌جایی تب/خروج تبدیل کند.
            androidx.activity.compose.BackHandler(enabled = !editorPageOpen) {
                when {
                    // ویرایشگرها و گاردِ پیش‌نویسِ داخلِ شلِ مدیریتِ پنل
                    // BackHandlerِ خودشان را دارند و وقتی فعال‌اند اول آن‌ها
                    // مصرفش می‌کنند؛ اینجا فقط رفتارِ تبِ اصلی می‌ماند.
                    // ۱. تنظیماتِ اپ باز است → ببند
                    showDashboardSettings -> showDashboardSettings = false
                    // ۲. در بخشی غیر از داشبورد → برگرد به داشبورد
                    selectedTab != TAB_DASHBOARD -> selectedTab = TAB_DASHBOARD
                    // ۳. روی داشبورد → دو بار پشت‌سرهم برای خروج، تا با یک لمسِ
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
                // Always honour the latest tab request, even if currentPage
                // still equals it halfway through an interrupted animation.
                if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) pagerState.scrollToPage(selectedTab)
                else pagerState.animateScrollToPage(selectedTab)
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
            val navDensity = androidx.compose.ui.platform.LocalDensity.current
            val navTracker = remember(navDensity) {
                com.mrm.pgmanager.ui.components.FloatingNavScrollTracker(
                    hideThresholdPx = with(navDensity) {
                        com.mrm.pgmanager.ui.components.FloatingNavHideDistance.toPx()
                    },
                    showThresholdPx = with(navDensity) {
                        com.mrm.pgmanager.ui.components.FloatingNavShowDistance.toPx()
                    }
                )
            }
            val navScrollConnection = remember(navTracker) {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: androidx.compose.ui.geometry.Offset,
                        available: androidx.compose.ui.geometry.Offset,
                        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                    ): androidx.compose.ui.geometry.Offset {
                        // Only distance the content actually scrolled counts,
                        // accumulated with hysteresis: small touches and
                        // jitter never hide the capsule. Leftover downward
                        // travel means the content is at its top (or cannot
                        // scroll), so the capsule comes back immediately.
                        navVisible = navTracker.onScroll(
                            deltaYPx = consumed.y,
                            atTop = available.y > 0.5f
                        )
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                }
            }
            // با عوض‌شدنِ بخش، نوار دوباره دیده شود؛ وگرنه اگر در صفحهٔ قبل
            // پنهان شده بود، در صفحهٔ جدید هم غایب می‌ماند.
            LaunchedEffect(selectedTab) {
                navTracker.forceShow()
                navVisible = true
            }

            // Editors replace the shell in the activity tree, but keep the
            // underlying pager/list composed. Never keep pages across accounts.
            androidx.compose.runtime.key(session) {
            com.mrm.pgmanager.ui.components.EditorPageHost(onOpenChange = { editorPageOpen = it }) {
            Box(Modifier.fillMaxSize()) {
                // Settings is a full-screen layer over this pager + nav.
                // While it is open the covered tree must leave hit
                // testing and the semantics tree (same pattern as
                // EditorPageHost): an opaque background alone let taps
                // on empty settings areas reach the page underneath
                // and TalkBack kept traversing the covered tabs/pages.
                Box(
                    Modifier.fillMaxSize().nestedScroll(navScrollConnection)
                        .graphicsLayer {
                            translationX = if (showDashboardSettings) 100_000f else 0f
                        }
                        .then(
                            if (showDashboardSettings) Modifier.semantics { invisibleToUser() }
                            else Modifier
                        )
                ) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        // Swipe always moves between main menus, Manage
                        // Panel included; only the editor/dirty-draft
                        // navigation lock disables it.
                        userScrollEnabled = com.mrm.pgmanager.ui.components.mainPagerSwipeEnabled(
                            selectedTab == TAB_PANEL && panelNavigationLocked
                        ),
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
                            TAB_DASHBOARD -> DashboardScreen(pageSession, monitoringSettings, onSessionExpired = { onSessionExpired(pageSession) }, onOpenSettings = { openSettings() }, onOpenStatistics = { selectedTab = TAB_STATISTICS })
                            TAB_STATISTICS -> StatisticsScreen(
                                pageSession,
                                settings = monitoringSettings,
                                onSessionExpired = { onSessionExpired(pageSession) },
                                onOpenSettings = { openSettings() },
                                // «لاگ» روی کارتِ هر نود؛ همان نود از پیش انتخاب می‌شود.
                                onOpenNodeLogs = { id ->
                                    nodeLogsId = id
                                    nodeLogsRequestNonce++
                                    panelEntryRequest = "logs"
                                    panelEntryRequestNonce++
                                    selectedTab = TAB_PANEL
                                }
                            )
                            TAB_GROUPS -> GroupsScreen(pageSession, onOpenSettings = { openSettings() })
                            TAB_TEMPLATES -> TemplatesScreen(pageSession, onOpenSettings = { openSettings() })
                            TAB_PANEL -> PanelScreen(
                                session = pageSession,
                                onOpenSettings = { if (!panelNavigationLocked) openSettings() },
                                entryRequest = panelEntryRequest,
                                entryRequestNonce = panelEntryRequestNonce,
                                onEntryRequestHandled = { panelEntryRequest = null },
                                nodeLogsId = nodeLogsId,
                                nodeLogsRequestNonce = nodeLogsRequestNonce,
                                onExitToDashboard = { selectedTab = TAB_DASHBOARD },
                                onNavigationLockChange = { panelNavigationLocked = it }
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
                                onOpenSettings = { openSettings() },
                                onUserModalChange = { userModalOpen = it }
                            )
                        }
                        }
                        }
                    }
                }
                // کپسولِ شناور: روی محتوا و چسبیده به پایینِ صفحه، در ناحیهٔ شست.
                // TalkBack: پنهان‌شدن با اسکرول، تب‌ها را از درختِ سمنتیک حذف
                // می‌کرد و کاربرِ صفحه‌خوان راهی برای جابه‌جایی نداشت؛ با
                // touch exploration کپسول همیشه می‌ماند. کیبوردِ جستجو: کپسول
                // روی نتایج می‌نشست؛ تا کیبورد باز است کنار می‌رود (مگر برای
                // کاربرِ صفحه‌خوان که به تب‌ها نیاز دارد).
                val navContext = androidx.compose.ui.platform.LocalContext.current
                val touchExploration = remember(navContext) {
                    val am = navContext.getSystemService(
                        android.content.Context.ACCESSIBILITY_SERVICE
                    ) as? android.view.accessibility.AccessibilityManager
                    am?.isTouchExplorationEnabled == true
                }
                // IME height read through derivedStateOf: the boolean
                // flips once when the keyboard opens/closes, instead
                // of recomposing the shell on every IME animation frame.
                val imeDensity = androidx.compose.ui.platform.LocalDensity.current
                val imeInsets = WindowInsets.ime
                val imeOpen by remember(imeDensity, imeInsets) {
                    androidx.compose.runtime.derivedStateOf {
                        imeInsets.getBottom(imeDensity) > 0
                    }
                }
                MrmFloatingNav(
                    selectedTab = selectedTab,
                    visible = touchExploration || (navVisible && !imeOpen),
                    onSelect = {
                        // قفلِ شلِ مدیریتِ پنل: از تبِ پنل با ویرایشگرِ باز
                        // یا پیش‌نویسِ کثیف نمی‌شود با نوارِ پایین رفت.
                        if (!editorPageOpen && !(selectedTab == TAB_PANEL && panelNavigationLocked)) selectedTab = it
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .graphicsLayer {
                            translationX = if (showDashboardSettings) 100_000f else 0f
                        }
                        .then(
                            if (showDashboardSettings) Modifier.semantics { invisibleToUser() }
                            else Modifier
                        ),
                    // Fractional page provider: read in the nav's draw
                    // phase only, so swiping never recomposes the chips
                    // and the pill tracks the pager 1:1.
                    pageFraction = {
                        pagerState.currentPage +
                            pagerState.currentPageOffsetFraction
                    }
                )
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
                            onMonitoringChange = { value ->
                                // ادغام روی آخرین ذخیره‌شده تا بی‌صداکردن از اعلان برنگردد.
                                // Atomic: a mute racing this save cannot be resurrected.
                                val merged = store.updateMonitoringSettings { stored ->
                                    stored.mergeChangesFrom(monitoringSettings, value)
                                }
                                monitoringSettings = merged
                                if (!merged.offlineCacheEnabled) {
                                    store.clearOfflineCaches()
                                    com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(context)
                                }
                            },
                            uiPrefs = uiPrefs,
                            onUiPrefsChange = { value -> uiPrefs = value; store.saveUiPrefs(value) },
                            appLockTimeout = appLockTimeout,
                            onLockTimeoutChange = handleLockTimeoutChange,
                            appLanguage = appLanguage,
                            onLanguageChange = handleLanguageChange,
                            appVersion = "${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_SHA}",
                            session = session,
                            store = store,
                            restoreGeneration = dataRestoreGeneration,
                            initialSection = settingsInitialSection,
                            entryNonce = settingsEntryNonce,
                            // بخشِ «اتصال» در تنظیمات: سوئیچ/افزودنِ حسابِ پنل.
                            onSwitchAccount = { acc -> guardPanelDraft { switchAccount(acc) } },
                            onAddAccount = { guardPanelDraft { addingAccount = true } },
                            onLogout = { guardPanelDraft(handleLogout) },
                            // ساخت گروهی در صفحهٔ کاربران باز می‌شود تا بعد از پایان،
                            // لیستِ کاربران خودش رفرش شود.
                            onBulkCreate = {
                                guardPanelDraft {
                                    showDashboardSettings = false
                                    selectedTab = TAB_USERS
                                    pendingBulkCreate = true
                                }
                            },
                            // بازیابیِ پشتیبان مستقیم prefs را عوض می‌کند؛ stateهای
                            // درون‌حافظه باید همین‌جا تازه شوند وگرنه تا ری‌استارت اپ
                            // تم/تنظیمات/قفلِ قدیمی دیده می‌شد.
                            onDataRestored = {
                                dataRestoreGeneration++
                                val restoredLanguage = store.readAppLanguage()
                                if (restoredLanguage != appLanguage) {
                                    appLanguage = restoredLanguage
                                    activity?.recreate()
                                }
                                themeState = store.readTheme()
                                monitoringSettings = store.readMonitoringSettings()
                                if (!monitoringSettings.offlineCacheEnabled) {
                                    store.clearOfflineCaches()
                                    com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(context)
                                }
                                uiPrefs = store.readUiPrefs()
                                appLockTimeout = store.readAppLockTimeoutSecs()
                                isAppLockEnabled = store.readAppLock()
                                com.mrm.pgmanager.data.cache.PanelCache.clear()
                                // Account restore also changes the active credential in prefs.
                                // Keep the running UI and its authorization state in sync.
                                val restoredSession = store.read()
                                val previousSession = session
                                if (previousSession != null &&
                                    store.readAccounts().none { it.sameAccountAs(previousSession) }
                                ) {
                                    com.mrm.pgmanager.utils.SessionCleanup.afterAccountDeleted(context, store, previousSession)
                                }
                                if (restoredSession != session) {
                                    if (restoredSession != null) switchAccount(restoredSession)
                                    else {
                                        com.mrm.pgmanager.utils.SessionCleanup.afterNoSession(context)
                                        com.mrm.pgmanager.data.AdminAccess.reset()
                                        com.mrm.pgmanager.data.PanelSupport.reset()
                                        session = null
                                        isUnlocked = false
                                        showDashboardSettings = false
                                    }
                                }
                                com.mrm.pgmanager.widget.PanelWidgetProvider.updateAll(context)
                            }
                        )
                    }
                }
            }
            } // EditorPageHost
            } // session key
        }
        } // DsBranchEnter
        // توضیحِ «چرا اعلان؟» پیش از دیالوگِ سیستم — فقط یک‌بار در عمرِ نصب.
        if (notifPromptOpen && session != null && !addingAccount && (!isAppLockEnabled || isUnlocked)) {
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
        // تیرگیِ روی محتوا هم‌زمان با کوچک‌شدنِ پس‌زمینه زیر شیت؛ فقط
        // بصری است (بدون ورودی لمسی) و آلفا در فاز ترسیم خوانده می‌شود.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 0.18f *
                    com.mrm.pgmanager.ui.designsystem.SheetBackdrop.depth
            }.background(Color.Black)
        )
        // میزبانِ بازخوردِ سراسری — بالایِ کپسولِ ناوبری، رویِ همه شاخه‌ها.
        // روی صفحهٔ قفل چیزی نشان داده نمی‌شود: پیام‌ها می‌توانند نامِ کاربر/
        // حساب داشته باشند و پیش از بازکردن قفل نباید دیده شوند.
        if (session == null || addingAccount || !isAppLockEnabled || isUnlocked) AppFeedbackHost(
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
            // Logout here deletes the saved account + token; it must confirm
            // first (a stray tap on the lock screen must not destroy it).
            var logoutConfirm by remember { mutableStateOf(false) }
            androidx.compose.material3.TextButton(onClick = { logoutConfirm = true }) {
                Text(stringResource(R.string.logout), color = themeState.dangerTextColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (logoutConfirm) {
                com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog(
                    title = stringResource(R.string.set_logout_confirm_title),
                    message = stringResource(R.string.set_logout_confirm_msg),
                    confirmLabel = stringResource(R.string.logout),
                    danger = true,
                    onDismiss = { logoutConfirm = false },
                    onConfirm = { logoutConfirm = false; onLogout() }
                )
            }
        }
    }
}
