package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.AppFontScale
import com.mrm.pgmanager.data.model.MonitoringSettings
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.PGPageHeader
import com.mrm.pgmanager.ui.components.PGTabBar
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.NotificationPermissionCard
import com.mrm.pgmanager.ui.components.rememberNotificationPermissionState
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.dialogs.SegmentedControl
import com.mrm.pgmanager.ui.dialogs.ConfirmActionDialog
import com.mrm.pgmanager.ui.dialogs.SettingsActionRow
import com.mrm.pgmanager.ui.dialogs.SettingsCard
import com.mrm.pgmanager.ui.dialogs.SettingsStepper
import com.mrm.pgmanager.ui.dialogs.SettingsSwitchRow
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.LampColor
import kotlinx.coroutines.launch
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.primarySurface
import com.mrm.pgmanager.ui.theme.ThemeState

/**
 * شناسهٔ پایدارِ هر بخشِ تنظیمات.
 *
 * ⚠️ چرا enum و نه رشته: نسخهٔ قبلی بخشِ فعال را به‌صورتِ **متنِ ترجمه‌شده**
 * نگه می‌داشت (`section = context.getString(...)`) و با `stringResource(...)`
 * مقایسه می‌کرد. با عوض‌کردنِ زبان، مقایسه شکست می‌خورد و تبِ فعال گم می‌شد.
 * شناسهٔ پایدار این کلاسِ باگ را ریشه‌کن می‌کند.
 */
//  ترتیبِ تب‌ها = ترتیبِ پیمایش. دو تغییرِ نسخهٔ ۰٫۱۲:
//   • «اتصال و حساب‌ها» حذف شد → هویتِ سرور/نسخه/نقش/حساب‌ها به «پنلِ من» رفت و
//     قفلِ برنامه اینجا ماند؛
//   • «پیشرفته» شکست: چهار قابلیت زیرِ یک نامِ مبهم پنهان بود. حالا دو تبِ روشن
//     دارد: «پیش‌فرض‌های کاربر» (کاربران) و «داده و پشتیبان».
enum class SettingsSection { CONNECTION, APPEARANCE, MONITORING, USERS, DATA, SECURITY }

/**
 * صفحهٔ تنظیمات — بازطراحی‌شده به‌صورتِ صفحهٔ کامل، هم‌سبک با بقیهٔ صفحه‌ها.
 *
 * سه ایرادی که این بازنویسی رفع می‌کند:
 *
 *  ۱. **قاطی‌شدنِ زبان.** نسخهٔ قبلی ۲۱۳ رشتهٔ فارسی را مستقیم در کد داشت و
 *     ۲۶ شرطِ `if (isFa)` برای ترجمهٔ دستی. بدتر اینکه `isFa` را از *جهتِ
 *     چیدمان* حساب می‌کرد (`LayoutDirection.Rtl`) نه از زبانِ انتخابی؛ پس
 *     روی گوشیِ فارسی با زبانِ انگلیسی، این خط‌ها فارسی می‌ماندند در حالی که
 *     `R.string`ها انگلیسی می‌شدند. حالا **همه‌چیز از `R.string` می‌آید**.
 *
 *  ۲. **ناهماهنگی با اپ.** دیالوگِ شناور با تب‌های افقی بود؛ حالا صفحهٔ کامل
 *     با همان سربرگِ کارتی، دکمهٔ بازگشت و فاصله‌گذاریِ گروه‌ها/تمپلت‌ها.
 *
 *  ۳. **گم‌شدنِ تبِ فعال** هنگام تغییر زبان — با [SettingsSection] حل شد.
 */
@Composable
fun SettingsScreen(
    themeState: ThemeState,
    onThemeChange: (ThemeState) -> Unit,
    onBack: () -> Unit,
    isAppLockEnabled: Boolean = false,
    onAppLockChange: (Boolean) -> Unit = {},
    monitoringSettings: MonitoringSettings = MonitoringSettings(),
    onMonitoringChange: (MonitoringSettings) -> Unit = {},
    // ترجیحاتِ دسترس‌پذیری/حریم خصوصی (فاز ۷)
    uiPrefs: com.mrm.pgmanager.data.model.UiPrefs = com.mrm.pgmanager.data.model.UiPrefs(),
    onUiPrefsChange: (com.mrm.pgmanager.data.model.UiPrefs) -> Unit = {},
    appLockTimeout: Int = 0,
    onLockTimeoutChange: (Int) -> Unit = {},
    appLanguage: String = "system",
    onLanguageChange: (String) -> Unit = {},
    appVersion: String = "",
    // ── وابستگی‌های بخشِ «پیشرفته» (کاربران/پشتیبان)
    //  نکته: `session`/`store` لازم‌اند چون بخشِ «اتصال» (هویتِ سرور و حساب‌ها)،
    //  پیش‌فرض‌های فرم (گروه/تمپلت) و پشتیبان‌گیری از دادهٔ پنل/دیسک
    //  می‌خوانند.
    session: Session? = null,
    store: SessionStore? = null,
    onBulkCreate: () -> Unit = {},
    /** پس از بازیابیِ موفقِ پشتیبان، stateهای درون‌حافظه‌ای از روی prefs تازه شوند. */
    onDataRestored: () -> Unit = {},
    // ── بخشِ «اتصال»: سوئیچ/افزودنِ حسابِ پنل (از صفحهٔ «مدیریتِ پنل» آمد).
    restoreGeneration: Int = 0,
    initialSection: SettingsSection = SettingsSection.CONNECTION,
    entryNonce: Int = 0,
    onSwitchAccount: (Session) -> Unit = {},
    onAddAccount: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val theme = LocalThemeState.current
    // بخش‌ها: «اتصال ← ظاهر ← اعلان‌ها و مانیتورینگ ← پیشرفته ← قفلِ برنامه».
    // «اتصال و حساب‌ها» اول در «پنلِ من» بود و به خواستِ کاربر برگشت اینجا.
    var section by rememberSaveable { mutableStateOf(initialSection) }
    val sections = SettingsSection.entries
    val scope = rememberCoroutineScope()
    // بخش‌ها حالا با انگشت هم عوض می‌شوند، نه فقط با زدنِ تب. پیجر و نوارِ تب
    // دوطرفه همگام‌اند: کلیک روی تب صفحه را می‌لغزاند و سوایپ، تبِ فعال را
    // عوض می‌کند.
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = sections.indexOf(section)
    ) { sections.size }
    LaunchedEffect(pagerState.currentPage) { section = sections[pagerState.currentPage] }
    var handledEntryNonce by rememberSaveable { mutableIntStateOf(entryNonce) }
    LaunchedEffect(entryNonce) {
        if (entryNonce != handledEntryNonce) {
            handledEntryNonce = entryNonce
            section = initialSection
            pagerState.scrollToPage(sections.indexOf(initialSection))
        }
    }

    Column(
        Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding().navigationBarsPadding()
            .padding(start = DsSpacing.Screen, end = DsSpacing.Screen, top = DsSpacing.Mid, bottom = DsSpacing.Mid),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // ── سربرگ: دکمهٔ بازگشت + عنوان (هم‌سبکِ سربرگِ گروه‌ها و تمپلت‌ها)
        // زیرعنوان از صفحهٔ «نشسته» می‌آید، نه currentPage/section: وسطِ سوایپ
        // عوض نمی‌شود تا متن و قدِ سربرگ نپرند؛ فقط وقتی پیجر آرام گرفت.
        PGPageHeader(
            title = stringResource(R.string.settings_title),
            subtitle = stringResource(when (sections[pagerState.settledPage.coerceIn(sections.indices)]) {
                SettingsSection.CONNECTION -> R.string.settings_connection_hint
                SettingsSection.APPEARANCE -> R.string.settings_appearance_hint
                SettingsSection.MONITORING -> R.string.settings_monitoring_hint
                SettingsSection.USERS -> R.string.settings_users_hint
                SettingsSection.DATA -> R.string.settings_data_hint
                SettingsSection.SECURITY -> R.string.settings_security_hint
            }),
            onBack = onBack, compact = true
        )

        // ── نوار بخش‌ها
        val tabs = listOf(
            SettingsSection.CONNECTION to stringResource(R.string.set_tab_connection),
            SettingsSection.APPEARANCE to stringResource(R.string.appearance),
            SettingsSection.MONITORING to stringResource(R.string.set_tab_monitoring),
            SettingsSection.USERS to stringResource(R.string.set_tab_users),
            SettingsSection.DATA to stringResource(R.string.set_tab_data),
            SettingsSection.SECURITY to stringResource(R.string.set_tab_security)
        )
        PGTabBar(
            labels = tabs.map { it.second },
            selectedIndex = sections.indexOf(section),
            onSelect = { index -> scope.launch {
                if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) pagerState.scrollToPage(index)
                else pagerState.animateScrollToPage(index)
            } },
            // تک‌ردیفهٔ اسکرول‌خور، مثلِ تب‌های تنظیماتِ پنل و زیرساخت؛ در حالتِ
            // wrap شش بخشِ تنظیمات به دو ردیفِ ناهموار می‌شکستند و تبِ انتخابی
            // از بقیه بلندتر دیده می‌شد.
            compact = true, singleRow = true,
            pagerFraction = { pagerState.currentPage + pagerState.currentPageOffsetFraction }
        )

        // ── محتوای بخشِ انتخاب‌شده
        //
        // قبلاً AnimatedContent بود: فقط با زدنِ تب عوض می‌شد. حالا پیجر است، پس
        // با انگشت هم می‌شود بینِ بخش‌ها رفت — مثل خودِ صفحه‌های اصلیِ اپ.
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = 1,
            key = { it }
        ) { page ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.CardGap)
        ) {
            when (sections[page]) {
                // «اتصال و حساب‌ها»: هویتِ سرور، حساب‌های پنل و تستِ اتصال —
                // به خواستِ کاربر از تبِ «مدیریتِ پنل» به تنظیماتِ اپ آمد.
                SettingsSection.CONNECTION -> if (store != null) {
                    key(session, restoreGeneration) { ConnectionSection(
                        session = session,
                        store = store,
                        scope = scope,
                        onSwitchAccount = onSwitchAccount,
                        onAddAccount = onAddAccount
                    ) }
                }

                SettingsSection.APPEARANCE -> AppearanceSection(
                    themeState = themeState,
                    onThemeChange = onThemeChange,
                    appLanguage = appLanguage,
                    onLanguageChange = onLanguageChange,
                    uiPrefs = uiPrefs,
                    onUiPrefsChange = onUiPrefsChange
                )

                // ── اعلان‌ها و مانیتورینگ: دو بخشِ سابق روی یک صفحه (فاز ۱.۴).
                SettingsSection.MONITORING -> {
                    MonitoringSection(
                        monitoringSettings = monitoringSettings,
                        onMonitoringChange = onMonitoringChange
                    )
                    NotificationsSection(
                        monitoringSettings = monitoringSettings,
                        onMonitoringChange = onMonitoringChange
                    )
                }

                // دو تبِ زیر فقط وقتی معنا دارند که SessionStore پاس داده شده باشد
                // (در MainActivity همیشه پاس می‌شود؛ مقدار پیش‌فرضِ null فقط برای
                // پیش‌نمایش‌ها و تست‌هاست).
                //
                // «پیش‌فرض‌های کاربر»: پیشوندِ نامِ کاربری، بدهکار/قطعِ خودکار،
                // ساختِ گروهی و خروجیِ فهرست — هر چیزی که فرمِ «ساختِ کاربر» را
                // شکل می‌دهد.
                SettingsSection.USERS -> if (store != null) {
                    key(session, restoreGeneration) { UsersSettingsTab(
                        session = session,
                        store = store,
                        monitoringSettings = monitoringSettings,
                        onMonitoringChange = onMonitoringChange,
                        uiPrefs = uiPrefs,
                        onUiPrefsChange = onUiPrefsChange,
                        onBulkCreate = onBulkCreate
                    ) }
                }

                // «داده و پشتیبان»: پشتیبان‌گیری/بازیابی — با *فایل* کار می‌کند.
                SettingsSection.DATA -> if (store != null) {
                    DataSettingsTab(
                        store = store,
                        appVersion = appVersion,
                        restoreGeneration = restoreGeneration,
                        onDataRestored = onDataRestored
                    )
                }

                // قفلِ برنامه و خروج از حساب: ورقهٔ حساب به خواستِ کاربر حذف شد،
                // پس خروج حالا در تنظیمات ← امنیت است.
                SettingsSection.SECURITY -> SecuritySection(
                    isAppLockEnabled = isAppLockEnabled,
                    onAppLockChange = onAppLockChange,
                    appLockTimeout = appLockTimeout,
                    onLockTimeoutChange = onLockTimeoutChange,
                    uiPrefs = uiPrefs,
                    onUiPrefsChange = onUiPrefsChange,
                    onLogout = onLogout
                )
            }
            if (sections[page] == SettingsSection.SECURITY) AboutFooter(appVersion = appVersion)
            Spacer(Modifier.height(DsSpacing.Sm))
        }
        }
    }
}

/**
 * تبِ **«پیش‌فرض‌های کاربر»** — هر چیزی که فرمِ ساخت/ویرایشِ کاربر را شکل می‌دهد:
 * الگوی نامِ کاربری، آستانهٔ بدهکار و قطعِ خودکار، ساختِ گروهی و خروجیِ فهرست.
 *
 * قبلاً یکی از سه زیربخشِ آکاردئونِ «پیشرفته» بود؛ حالا که تبِ خودش را دارد،
 * بدونِ یک لایهٔ کلیکِ اضافه مستقیم نمایش داده می‌شود (همان محتوا، همان کارت‌ها).
 */
@Composable
private fun UsersSettingsTab(
    session: Session?,
    store: SessionStore,
    monitoringSettings: MonitoringSettings,
    onMonitoringChange: (MonitoringSettings) -> Unit,
    uiPrefs: com.mrm.pgmanager.data.model.UiPrefs,
    onUiPrefsChange: (com.mrm.pgmanager.data.model.UiPrefs) -> Unit,
    onBulkCreate: () -> Unit
) {
    val scope = rememberCoroutineScope()
    UsersSettingsSection(
        session = session,
        store = store,
        scope = scope,
        monitoringSettings = monitoringSettings,
        onMonitoringChange = onMonitoringChange,
        uiPrefs = uiPrefs,
        onUiPrefsChange = onUiPrefsChange,
        onBulkCreate = onBulkCreate
    )
}

/**
 * تبِ **«داده و پشتیبان»** — پشتیبان‌گیری/بازیابی.
 *
 * چرا این‌جا: با *فایل* کار می‌کند (ذخیره/بازیابیِ
 * فایلِ بکاپ) و همان جایی هستند که کاربر سراغِ «نگهداری از داده‌هایم» می‌رود.
 *
 * داخلِ تب، گروه‌ها جمع‌شونده‌اند و فقط یکی هم‌زمان باز است — نه برای پنهان‌کاری،
 * بلکه چون هر کدام چند کارتِ بلند دارند و صفحه نباید یک ستونِ بی‌پایان شود. عنوان و
 * زیرعنوانِ هر گروه همیشه دیده می‌شود، پس کشف‌پذیری از دست نمی‌رود.
 */
@Composable
private fun DataSettingsTab(
    store: SessionStore,
    appVersion: String,
    restoreGeneration: Int = 0,
    onDataRestored: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var openGroup by rememberSaveable { mutableStateOf(1) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    ExpandableSettingsGroup(
        title = stringResource(R.string.backup_title),
        subtitle = stringResource(R.string.advanced_backup_desc),
        icon = AppIcon.Backup,
        accent = LocalThemeState.current.accentPrimary,
        expanded = openGroup == 1,
        onToggle = { openGroup = if (openGroup == 1) -1 else 1 }
    ) {
        key(restoreGeneration) { BackupSection(
            store = store,
            scope = scope,
            appVersion = appVersion,
            onRequestRestore = { uri -> restoreUri = uri }
        ) }
    }

    // دیالوگِ بازیابی در سطحِ تب میزبانی می‌شود، نه داخلِ [BackupSection]، چون آن
    // داخلِ ستونِ اسکرول‌شونده است و دیالوگ باید مستقل از اسکرول بماند.
    restoreUri?.let { uri ->
        RestoreBackupDialog(
            uri = uri,
            scope = scope,
            onDismiss = { restoreUri = null },
            onRestored = onDataRestored
        )
    }
}

/**
 * گروهِ جمع‌شوندهٔ تبِ داده: سربرگِ همیشه‌دیده + کارت‌های تمام‌عرض.
 *
 * قبلاً یک کارتِ بیرونی (Xxl + پدینگ) دورِ کارت‌های داخلی بود و تبِ داده
 * یک لایهٔ تودرتوی اضافه و تورفتگیِ ناهم‌تراز با بقیهٔ تب‌ها داشت. حالا
 * سربرگ خودش یک ردیفِ کارتی است و کارت‌های محتوا دقیقاً مثلِ تب‌های دیگر
 * با پدینگِ استانداردِ کارت (12dp) می‌نشینند.
 */
@Composable
private fun ExpandableSettingsGroup(
    title: String,
    subtitle: String,
    icon: AppIcon,
    accent: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    val theme = LocalThemeState.current
    val toggleLabel = stringResource(if (expanded) R.string.cd_collapse else R.string.cd_expand)
    val stateLabel = stringResource(if (expanded) R.string.a11y_expanded else R.string.a11y_collapsed)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.SectionGap)
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).fillMaxWidth().clip(DsRadius.Lg)
                .background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
                .semantics(mergeDescendants = true) { stateDescription = stateLabel }
                .clickable(onClickLabel = toggleLabel, role = Role.Button) { onToggle() }
                .pressScale(0.985f)
                .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
        ) {
            Box(
                Modifier.size(28.dp).clip(DsRadius.Sm).background(accent.copy(.12f)),
                contentAlignment = Alignment.Center
            ) { RoundedAppIcon(icon, tint = theme.accentTextColor, size = 16.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, fontSize = DsFont.Base, fontWeight = FontWeight.ExtraBold, color = theme.inkColor, modifier = Modifier.semantics { heading() })
                Text(subtitle, fontSize = DsFont.Caption, color = theme.mutedColor)
            }
            // به‌جای عوض‌کردنِ آیکون (که پرش داشت) خودِ شِوران می‌چرخد.
            RoundedAppIcon(
                AppIcon.ChevronDown,
                tint = theme.mutedColor, size = 16.dp,
                modifier = Modifier.dsChevronRotation(expanded)
            )
        }
        DsAccordionContent(expanded = expanded) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.SectionGap)
            ) { content() }
        }
    }
}

/** پاورقیِ «درباره»: نسخهٔ برنامه و لینکِ مخزن. */
@Composable
private fun AboutFooter(appVersion: String) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(top = DsSpacing.Xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        Text(
            stringResource(R.string.set_version, appVersion.ifBlank { "—" }),
            fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
            color = theme.mutedColor, modifier = Modifier.weight(1f)
        )
        Row(
            Modifier.heightIn(min = 48.dp).padding(vertical = DsSpacing.Sm).heightIn(min = 36.dp)
                .clip(DsRadius.Md).background(theme.searchBgColor)
                .clickable(role = Role.Button) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/Mohammad1724/MRM-PG-Manager")
                            )
                        )
                    }
                }
                .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            RoundedAppIcon(AppIcon.OpenNew, tint = theme.mutedColor, size = 11.dp)
            Text(
                stringResource(R.string.set_github), fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold, color = theme.mutedColor
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  ظاهر
// ─────────────────────────────────────────────────────────────

@Composable
private fun AppearanceSection(
    themeState: ThemeState,
    onThemeChange: (ThemeState) -> Unit,
    appLanguage: String,
    onLanguageChange: (String) -> Unit,
    uiPrefs: com.mrm.pgmanager.data.model.UiPrefs,
    onUiPrefsChange: (com.mrm.pgmanager.data.model.UiPrefs) -> Unit
) {
    val theme = LocalThemeState.current

    SettingsCard(stringResource(R.string.language), AppIcon.Language) {
        SegmentedControl(
            options = listOf(
                stringResource(R.string.language_system),
                stringResource(R.string.language_fa),
                stringResource(R.string.language_en)
            ),
            selectedIndex = when (appLanguage) { "fa" -> 1; "en" -> 2; else -> 0 },
            onSelect = { idx ->
                onLanguageChange(when (idx) { 1 -> "fa"; 2 -> "en"; else -> "system" })
            }
        )
    }

    FontSizeSettings(
        percent = uiPrefs.fontScalePercent,
        onChange = { onUiPrefsChange(uiPrefs.copy(fontScalePercent = it)) }
    )

    // ── دسترس‌پذیری (فاز ۷): کاهش حرکت و هپتیکِ اختیاری. مسدودسازیِ
    // اسکرین‌شات حریم خصوصی است و به تبِ امنیت رفت (همان تنظیم/ذخیره‌سازی).
    SettingsCard(stringResource(R.string.set_a11y_title), AppIcon.Accessibility) {
        SettingsSwitchRow(
            stringResource(R.string.set_a11y_haptics),
            stringResource(R.string.set_a11y_haptics_desc),
            uiPrefs.hapticsEnabled, divider = true
        ) { onUiPrefsChange(uiPrefs.copy(hapticsEnabled = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_a11y_reduce_motion),
            stringResource(R.string.set_a11y_reduce_motion_desc),
            uiPrefs.reduceMotion
        ) { onUiPrefsChange(uiPrefs.copy(reduceMotion = it)) }
    }

    SettingsCard(stringResource(R.string.set_display_mode), AppIcon.DisplayMode) {
        SegmentedControl(
            options = listOf(
                stringResource(R.string.set_mode_light),
                stringResource(R.string.set_mode_dark),
                stringResource(R.string.set_mode_auto)
            ),
            selectedIndex = if (themeState.followSystem) 2 else if (themeState.isDark) 1 else 0,
            onSelect = { index ->
                when (index) {
                    0 -> onThemeChange(themeState.copy(followSystem = false, isDark = false))
                    1 -> onThemeChange(themeState.copy(followSystem = false, isDark = true))
                    else -> onThemeChange(themeState.copy(followSystem = true))
                }
            },
            icons = listOf(AppIcon.LightMode, AppIcon.DarkMode, AppIcon.AutoMode)
        )
        // AMOLED داخلِ همان کارتِ حالتِ نمایش است؛ در حالتِ روشن هم
        // پیش‌تنظیمش قابلِ تغییر است و با فعال‌شدنِ تیره اثر می‌کند.
        SettingsSwitchRow(
            stringResource(R.string.set_amoled_switch),
            stringResource(R.string.set_amoled_desc),
            themeState.amoledDark
        ) { onThemeChange(themeState.copy(amoledDark = it)) }
    }

    SettingsCard(stringResource(R.string.set_primary_color), AppIcon.Palette) {
      Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        LampColor.values().toList().chunked(2).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                rowItems.forEach { lamp ->
                    val selected = themeState.customColor == null && themeState.lamp == lamp
                    LampSwatch(lamp = lamp, selected = selected, modifier = Modifier.weight(1f)) {
                        onThemeChange(themeState.copy(lamp = lamp, customColor = null))
                    }
                }
                if (rowItems.size < 2) Spacer(Modifier.weight(1f))
            }
        }
      }
    }

    CustomColorCard(themeState = themeState, onThemeChange = onThemeChange)

    ThemePreviewCard(themeState = themeState)
}

/** Text-size controls apply immediately and can return to the app default. */
@Composable
internal fun FontSizeSettings(percent: Int, onChange: (Int) -> Unit) {
    val theme = LocalThemeState.current
    val current = AppFontScale.normalize(percent)
    SettingsCard(stringResource(R.string.set_font_size_title), AppIcon.TextSize) {
        SettingsStepper(
            label = stringResource(R.string.set_font_size_value),
            value = current,
            unit = stringResource(R.string.set_unit_percent).replace("%%", "%"),
            range = AppFontScale.MIN_PERCENT..AppFontScale.MAX_PERCENT,
            step = AppFontScale.STEP_PERCENT,
            onChange = onChange
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.set_font_size_sample), fontSize = DsFont.Base,
                color = theme.inkColor, modifier = Modifier.weight(1f)
            )
            com.mrm.pgmanager.ui.components.PGTextButton(
                text = stringResource(R.string.set_font_size_reset),
                onClick = { onChange(AppFontScale.DEFAULT_PERCENT) },
                enabled = current != AppFontScale.DEFAULT_PERCENT
            )
        }
    }
}

/** یک خانهٔ انتخابِ رنگِ آماده. */
@Composable
private fun LampSwatch(
    lamp: LampColor,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        modifier.heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton) { onClick() }
            .padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
            .clip(DsRadius.Md)
            .background(dsAnimateColor(if (selected) lamp.primary.copy(.14f) else theme.searchBgColor, "lampSelectionBackground"))
            .border(
                BorderStroke(
                    if (selected) 1.2.dp else DsBorder.Hairline,
                    dsAnimateColor(if (selected) lamp.primary.copy(.55f) else theme.borderColor, "lampSelectionBorder")
                ),
                DsRadius.Md
            )
            .padding(horizontal = DsSpacing.Mid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        Box(
            Modifier.size(20.dp).clip(DsRadius.Xs)
                .background(Brush.linearGradient(listOf(lamp.primary, lamp.light))),
            contentAlignment = Alignment.Center
        ) {
            if (selected) RoundedAppIcon(AppIcon.Check, tint = Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.contentOnAccent(lamp.primary.toArgb(), com.mrm.pgmanager.ui.designsystem.DsAccent.OnAccentInk.toArgb())), size = 12.dp)
        }
        // نامِ رنگ از منابع می‌آید، نه از فیلدهای label/labelFa؛ نسخهٔ قبلی
        // بینشان با LayoutDirection انتخاب می‌کرد که با زبان یکی نیست.
        Text(
            stringResource(
                when (lamp) {
                    LampColor.GOLD -> R.string.lamp_gold
                    LampColor.MAGENTA -> R.string.lamp_magenta
                    LampColor.TURQUOISE -> R.string.lamp_turquoise
                    LampColor.SKY_BLUE -> R.string.lamp_sky_blue
                    LampColor.VIOLET -> R.string.lamp_violet
                    LampColor.EMERALD -> R.string.lamp_emerald
                }
            ),
            fontSize = DsFont.Caption,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = dsAnimateColor(if (selected) theme.inkColor else theme.mutedColor, "lampSelectionContent"),
            maxLines = 1
        )
    }
}

/** انتخابِ رنگِ دلخواه با اسلایدرهای HSV و پیش‌نمایشِ زنده. */
@Composable
private fun CustomColorCard(themeState: ThemeState, onThemeChange: (ThemeState) -> Unit) {
    val theme = LocalThemeState.current
    val activeCustom = themeState.customColor

    val seed = remember(activeCustom) {
        val out = FloatArray(3)
        if (activeCustom != null) android.graphics.Color.colorToHSV(activeCustom.toArgb(), out)
        else { out[0] = 42f; out[1] = 0.85f; out[2] = 0.96f }
        out
    }
    var hue by remember(activeCustom) { mutableStateOf(seed[0]) }
    var sat by remember(activeCustom) { mutableStateOf(seed[1].coerceIn(0.25f, 1f)) }
    var bright by remember(activeCustom) { mutableStateOf(seed[2].coerceIn(0.45f, 1f)) }
    val preview = Color.hsv(hue, sat, bright)

    SettingsCard(
        stringResource(R.string.set_custom_color),
        AppIcon.CustomColor,
        accent = activeCustom ?: theme.accentPrimary
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
        ) {
            Box(
                Modifier.size(38.dp).clip(DsRadius.Md)
                    .background(Brush.linearGradient(listOf(preview, preview.copy(alpha = .6f))))
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md),
                contentAlignment = Alignment.Center
            ) {
                if (activeCustom != null) RoundedAppIcon(AppIcon.Check, tint = Color(com.mrm.pgmanager.ui.designsystem.WcagContrast.contentOnAccent(preview.toArgb(), com.mrm.pgmanager.ui.designsystem.DsAccent.OnAccentInk.toArgb())), size = 15.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (activeCustom != null) R.string.set_custom_active else R.string.set_custom_hint
                    ),
                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor
                )
                Text(stringResource(R.string.set_custom_applied), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
        }

        ColorSlider(stringResource(R.string.set_hue), hue, 0f..360f, preview, { hue = it }) {
            onThemeChange(themeState.copy(customColor = Color.hsv(hue, sat, bright)))
        }
        ColorSlider(stringResource(R.string.set_saturation), sat, 0.25f..1f, preview, { sat = it }) {
            onThemeChange(themeState.copy(customColor = Color.hsv(hue, sat, bright)))
        }
        ColorSlider(stringResource(R.string.set_value), bright, 0.45f..1f, preview, { bright = it }) {
            onThemeChange(themeState.copy(customColor = Color.hsv(hue, sat, bright)))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
                    .clip(DsRadius.Md).background(preview.copy(.18f))
                    .clickable(role = Role.Button) { onThemeChange(themeState.copy(customColor = preview)) }
                    .border(BorderStroke(1.dp, preview.copy(.4f)), DsRadius.Md)
                    ,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.set_apply_color), fontSize = DsFont.Caption,
                    fontWeight = FontWeight.Bold, color = theme.inkColor
                )
            }
            if (activeCustom != null) {
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
                        .clip(DsRadius.Md).background(GlassRed.copy(.10f))
                        .clickable(role = Role.Button) { onThemeChange(themeState.copy(customColor = null)) }
                        .border(BorderStroke(1.dp, GlassRed.copy(.3f)), DsRadius.Md)
                        ,
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.set_remove_color), fontSize = DsFont.Caption,
                        fontWeight = FontWeight.Bold, color = theme.dangerTextColor
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit,
    onDone: () -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Text(label, fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.width(56.dp))
        Slider(
            value = value, onValueChange = onChange, valueRange = range,
            onValueChangeFinished = onDone,
            colors = SliderDefaults.colors(
                thumbColor = accent, activeTrackColor = accent,
                inactiveTrackColor = theme.searchBgColor
            ),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = label }
        )
    }
}

@Composable
private fun ThemePreviewCard(themeState: ThemeState) {
    val theme = LocalThemeState.current
    SettingsCard(
        stringResource(R.string.set_theme_preview),
        AppIcon.Preview,
        accent = themeState.accentPrimary
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
            Column(
                Modifier.weight(1f).clip(DsRadius.Md).background(theme.cardSurfaceColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
                    .padding(DsSpacing.Mid),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(22.dp).clip(DsRadius.Sm)
                            .background(theme.accentPrimary.copy(if (theme.isDark) 0.18f else 0.12f))
                            .border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.25f)), DsRadius.Sm),
                        contentAlignment = Alignment.Center
                    ) { RoundedAppIcon(AppIcon.Gauge, tint = theme.accentIconColor, size = 12.dp) }
                    Text(
                        stringResource(R.string.set_sample_card), fontSize = DsFont.Caption,
                        color = theme.inkColor, fontWeight = FontWeight.Medium
                    )
                }
                Text(stringResource(R.string.set_preview_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(DsRadius.Md).background(theme.searchBgColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.search), fontSize = DsFont.Caption, color = theme.mutedColor)
            }
        }
        // نمونهٔ دکمه‌ها — تا اثرِ «سبکِ دکمه» بدون رفتن به صفحه‌های دیگر دیده شود.
        // دکمه‌ها فقط نمونه‌اند (تم زنده اعمال می‌شود): نه کلیک، نه اعلام TalkBack.
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            PGSecondaryButton(
                text = stringResource(R.string.cancel), onClick = {}, modifier = Modifier.weight(1f),
                interactive = false
            )
            PGPrimaryButton(
                text = stringResource(R.string.save_changes), onClick = {}, modifier = Modifier.weight(1f),
                icon = AppIcon.Check, interactive = false
            )
        }
        Text(stringResource(R.string.set_preview_hint), fontSize = DsFont.Caption, color = theme.mutedColor)
    }
}

// ─────────────────────────────────────────────────────────────
//  پایش
// ─────────────────────────────────────────────────────────────

@Composable
private fun MonitoringSection(
    monitoringSettings: MonitoringSettings,
    onMonitoringChange: (MonitoringSettings) -> Unit
) {
    val theme = LocalThemeState.current

    SettingsCard(stringResource(R.string.set_auto_monitor), AppIcon.Tune) {
        SettingsSwitchRow(
            stringResource(R.string.set_auto_refresh),
            stringResource(R.string.set_auto_refresh_desc),
            monitoringSettings.autoRefreshEnabled, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(autoRefreshEnabled = it)) }

        SettingsStepper(
            stringResource(R.string.set_interval),
            monitoringSettings.refreshIntervalSeconds,
            stringResource(R.string.set_unit_seconds),
            5..3600, step = 5,
            enabled = monitoringSettings.autoRefreshEnabled
        ) { onMonitoringChange(monitoringSettings.copy(refreshIntervalSeconds = it)) }

        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(
                stringResource(R.string.set_scope), fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold, color = theme.inkColor
            )
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.set_scope_dashboard),
                    stringResource(R.string.set_scope_app)
                ),
                selectedIndex = if (monitoringSettings.refreshWhileAppOpen) 1 else 0,
                enabled = monitoringSettings.autoRefreshEnabled
            ) { index -> onMonitoringChange(monitoringSettings.copy(refreshWhileAppOpen = index == 1)) }
        }

        SettingsSwitchRow(
            stringResource(R.string.set_offline_cache),
            stringResource(R.string.set_offline_desc),
            monitoringSettings.offlineCacheEnabled
        ) { onMonitoringChange(monitoringSettings.copy(offlineCacheEnabled = it)) }
    }

    run {
        var showResetConfirm by remember { mutableStateOf(false) }
        SettingsActionRow(
            stringResource(R.string.set_reset_defaults),
            stringResource(R.string.set_reset_desc),
            AppIcon.Reset,
            GlassAmber
        ) { showResetConfirm = true }
        if (showResetConfirm) {
            ConfirmActionDialog(
                title = stringResource(R.string.set_reset_confirm_title),
                message = stringResource(R.string.set_reset_confirm_msg),
                confirmLabel = stringResource(R.string.set_reset_defaults),
                danger = true,
                onDismiss = { showResetConfirm = false },
                onConfirm = {
                    showResetConfirm = false
                    // فقط دامنهٔ پایش/اعلان؛ قطع خودکار بدهکار و واحد پول
                    // (تب پیش‌فرض‌های کاربر) دست‌نخورده می‌مانند.
                    onMonitoringChange(monitoringSettings.resetMonitoringAndNotifications())
                }
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  اعلان‌ها
// ─────────────────────────────────────────────────────────────

@Composable
private fun NotificationsSection(
    monitoringSettings: MonitoringSettings,
    onMonitoringChange: (MonitoringSettings) -> Unit
) {
    val theme = LocalThemeState.current
    val master = monitoringSettings.notificationsEnabled
    // EN resource is "%%" (format-escaped); as a raw unit it showed two
    // percent signs. FA "٪" is unaffected by the replace.
    val pct = stringResource(R.string.set_unit_percent).replace("%%", "%")
    // فاز ۸.۳ — اگر مجوزِ سیستم داده نشده باشد، وضعیت و راهِ رفعش همین‌جا هست
    // (پیش‌تر فقط در سطحِ سیستم معلوم می‌شد و کاربر فکر می‌کرد اپ خراب است).
    val notifPermission = rememberNotificationPermissionState()
    NotificationPermissionCard(notifPermission)

    SettingsCard(stringResource(R.string.set_general), AppIcon.Bell) {
        SettingsSwitchRow(
            stringResource(R.string.set_notif_enable),
            stringResource(R.string.set_notif_enable_desc),
            master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notificationsEnabled = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_user_ops),
            stringResource(R.string.set_notif_user_ops_desc),
            monitoringSettings.notifyUserActions, enabled = master
        ) { onMonitoringChange(monitoringSettings.copy(notifyUserActions = it)) }
    }

    SettingsCard(stringResource(R.string.set_sub_alerts), AppIcon.Users) {
        SettingsSwitchRow(
            stringResource(R.string.set_notif_limited),
            checked = monitoringSettings.notifyLimited, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifyLimited = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_expired),
            checked = monitoringSettings.notifyExpired, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifyExpired = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_near_limit),
            checked = monitoringSettings.notifyNearLimit, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifyNearLimit = it)) }

        SettingsStepper(
            stringResource(R.string.set_near_limit_threshold),
            monitoringSettings.nearLimitPercent, pct, 10..100, step = 5
        ) { onMonitoringChange(monitoringSettings.copy(nearLimitPercent = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_near_expiry),
            checked = monitoringSettings.notifyNearExpiry, enabled = master
        ) { onMonitoringChange(monitoringSettings.copy(notifyNearExpiry = it)) }

        SettingsStepper(
            stringResource(R.string.set_expiry_warn_from),
            monitoringSettings.nearExpiryDays,
            stringResource(R.string.set_unit_days_before), 1..30
        ) { onMonitoringChange(monitoringSettings.copy(nearExpiryDays = it)) }
    }

    SettingsCard(stringResource(R.string.set_debtors), AppIcon.Money, accent = GlassAmber) {
        SettingsSwitchRow(
            stringResource(R.string.set_notif_debtor),
            stringResource(R.string.set_notif_debtor_desc),
            checked = monitoringSettings.notifyDebtor, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifyDebtor = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_debtor_overdue),
            stringResource(R.string.set_notif_debtor_overdue_desc),
            checked = monitoringSettings.notifyDebtorOverdue, enabled = master
        ) { onMonitoringChange(monitoringSettings.copy(notifyDebtorOverdue = it)) }

    }

    SettingsCard(stringResource(R.string.set_health), AppIcon.Heart, accent = GlassAmber) {
        val healthEnabled = master && monitoringSettings.notifySystemHealth

        SettingsSwitchRow(
            stringResource(R.string.set_notif_health),
            stringResource(R.string.set_notif_health_desc),
            monitoringSettings.notifySystemHealth, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifySystemHealth = it)) }

        SettingsStepper(
            stringResource(R.string.set_cpu_threshold),
            monitoringSettings.cpuThreshold, pct, 50..100, step = 5, enabled = healthEnabled
        ) { onMonitoringChange(monitoringSettings.copy(cpuThreshold = it)) }

        SettingsStepper(
            stringResource(R.string.set_ram_threshold),
            monitoringSettings.ramThreshold, pct, 50..100, step = 5, enabled = healthEnabled
        ) { onMonitoringChange(monitoringSettings.copy(ramThreshold = it)) }

        SettingsStepper(
            stringResource(R.string.set_disk_threshold),
            monitoringSettings.diskThreshold, pct, 50..100, step = 5, enabled = healthEnabled
        ) { onMonitoringChange(monitoringSettings.copy(diskThreshold = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_panel_offline),
            checked = monitoringSettings.notifyPanelOffline, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifyPanelOffline = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_node_offline),
            checked = monitoringSettings.notifyNodeOffline, enabled = master, divider = true
        ) { onMonitoringChange(monitoringSettings.copy(notifyNodeOffline = it)) }

        SettingsSwitchRow(
            stringResource(R.string.set_notif_capacity),
            stringResource(R.string.set_notif_capacity_desc),
            checked = monitoringSettings.notifyCapacity, enabled = master
        ) { onMonitoringChange(monitoringSettings.copy(notifyCapacity = it)) }

        SettingsStepper(
            stringResource(R.string.set_capacity_limit),
            monitoringSettings.capacityOnlineLimit,
            stringResource(R.string.set_unit_users), 10..10000, step = 10,
            enabled = master && monitoringSettings.notifyCapacity
        ) { onMonitoringChange(monitoringSettings.copy(capacityOnlineLimit = it)) }
    }
}

// ─────────────────────────────────────────────────────────────
//  امنیت
// ─────────────────────────────────────────────────────────────

@Composable
private fun SecuritySection(
    isAppLockEnabled: Boolean,
    onAppLockChange: (Boolean) -> Unit,
    appLockTimeout: Int,
    onLockTimeoutChange: (Int) -> Unit,
    uiPrefs: com.mrm.pgmanager.data.model.UiPrefs,
    onUiPrefsChange: (com.mrm.pgmanager.data.model.UiPrefs) -> Unit,
    onLogout: (() -> Unit)?
) {
    val theme = LocalThemeState.current
    val timeouts = listOf(0, 60, 300, 900)

    // سبز فقط «موفق/روشن» است؛ کارتِ قفل خنثی/اکسنت می‌ماند.
    SettingsCard(stringResource(R.string.set_app_lock), AppIcon.Lock) {
        SettingsSwitchRow(
            stringResource(R.string.set_app_lock_switch),
            stringResource(R.string.set_app_lock_desc),
            isAppLockEnabled
        ) { onAppLockChange(it) }

        Text(
            stringResource(if (isAppLockEnabled) R.string.set_app_lock_on else R.string.set_app_lock_off),
            fontSize = DsFont.Caption, color = theme.mutedColor
        )

        Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            Text(
                stringResource(R.string.set_lock_timeout), fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold,
                color = if (isAppLockEnabled) theme.inkColor else theme.mutedColor
            )
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.set_timeout_instant),
                    stringResource(R.string.set_timeout_1m),
                    stringResource(R.string.set_timeout_5m),
                    stringResource(R.string.set_timeout_15m)
                ),
                selectedIndex = timeouts.indexOf(appLockTimeout).coerceAtLeast(0),
                enabled = isAppLockEnabled
            ) { index -> onLockTimeoutChange(timeouts[index]) }

            if (isAppLockEnabled) {
                Text(
                    stringResource(R.string.set_lock_timeout_hint),
                    fontSize = DsFont.Caption, color = theme.mutedColor
                )
            }
        }
    }

    // مسدودسازیِ اسکرین‌شات از «دسترس‌پذیری و حریم خصوصی» به اینجا آمد؛
    // همان UiPrefs.secureScreen و همان ذخیره‌سازی، فقط جای درستش امنیت است.
    SettingsCard(stringResource(R.string.set_privacy_title), AppIcon.Privacy) {
        SettingsSwitchRow(
            stringResource(R.string.set_a11y_secure_screen),
            stringResource(R.string.set_a11y_secure_screen_desc),
            uiPrefs.secureScreen
        ) { onUiPrefsChange(uiPrefs.copy(secureScreen = it)) }
    }

    if (onLogout != null) {
        run {
            var showLogoutConfirm by remember { mutableStateOf(false) }
            SettingsActionRow(
                stringResource(R.string.set_logout),
                stringResource(R.string.set_logout_desc),
                AppIcon.Logout,
                GlassRed
            ) { showLogoutConfirm = true }
            if (showLogoutConfirm) {
                ConfirmActionDialog(
                    title = stringResource(R.string.set_logout_confirm_title),
                    message = stringResource(R.string.set_logout_confirm_msg),
                    confirmLabel = stringResource(R.string.set_logout),
                    danger = true,
                    onDismiss = { showLogoutConfirm = false },
                    onConfirm = {
                        showLogoutConfirm = false
                        onLogout()
                    }
                )
            }
        }
    }
}
