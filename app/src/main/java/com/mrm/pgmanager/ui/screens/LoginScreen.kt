package com.mrm.pgmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.autofill.Autofill
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.BuildConfig
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.dialogs.SegmentedControl
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.ThemeState
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoggedIn: (Session) -> Unit,
    themeState: ThemeState,
    appLanguage: String = "system",
    onLanguageChange: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    /** حسابی که نشستش منقضی شده؛ آدرس و نامِ کاربری‌اش پیش‌پر می‌شود تا فقط رمز لازم باشد. */
    prefill: Session? = null,
    /** نمایشِ بنرِ «نشست منقضی شده» بالای فرم. */
    sessionExpired: Boolean = false,
    /** پس از بازیابیِ پشتیبان از همین صفحه؛ میزبان stateها را تازه می‌کند. */
    onRestored: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    // آدرس و نام کاربری راز نیستند و با چرخش صفحه/مرگ پردازش باید بمانند (B3)؛
    // رمز و کلید API عمداً فقط remember هستند تا در Bundle ذخیره نشوند.
    // Prefill identity keys the form state: rememberSaveable otherwise
    // restores the previous login's url/username/mode over a new
    // expired-account prefill (e.g. a pg_key_ account expiring while
    // the form still showed the password mode of the last login), and
    // a typed password/key must never carry into a different prefill.
    val prefillKey = prefill?.let { "${it.baseUrl}|${it.username}|${it.isApiKey}" }
    var url by rememberSaveable(prefillKey) { mutableStateOf(prefill?.baseUrl.orEmpty()) }
    var username by rememberSaveable(prefillKey) { mutableStateOf(prefill?.username.orEmpty()) }
    var password by remember(prefillKey) { mutableStateOf("") }
    // ورود با کلید API (`pg_key_…`): برای کسانی که نمی‌خواهند هر ۲۴ ساعت دوباره رمز بزنند.
    var useApiKey by rememberSaveable(prefillKey) { mutableStateOf(prefill?.isApiKey == true) }
    var apiKey by remember(prefillKey) { mutableStateOf("") }
    // Restore-from-backup entry on the login screen: a fresh install /
    // logged-out user must be able to restore without signing in first.
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val pickRestoreFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? -> uri?.let { restoreUri = it } }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // خطاهای میدانی (فاز ۲.۴): زیر همان فیلد نمایش داده می‌شوند، نه در بنر سراسری.
    var urlError by remember { mutableStateOf<String?>(null) }
    var userError by remember { mutableStateOf<String?>(null) }
    var passError by remember { mutableStateOf<String?>(null) }
    var keyError by remember { mutableStateOf<String?>(null) }
    // متنِ خامِ خطا (کدِ وضعیت + پاسخِ پنل) — فقط پشتِ «جزئیاتِ فنی» نشان داده می‌شود.
    // برای پنلِ self-hosted این تنها راهِ تشخیصِ سریع است: مثلاً تفاوتِ ۴۰۱ پنل با
    // ۴۰۳ پروکسی یا گواهیِ نادرست، در پیامِ دسته‌بندی‌شده دیده نمی‌شود.
    var errorDetail by remember { mutableStateOf<String?>(null) }
    var showDetail by remember { mutableStateOf(false) }
    // گزارشِ «تستِ اتصال» — از روی همان گوشی؛ علتِ واقعیِ شکست را قدم‌به‌قدم می‌گوید.
    var diagReport by remember { mutableStateOf<List<com.mrm.pgmanager.utils.PanelDiagnostics.Step>?>(null) }
    var diagRunning by remember { mutableStateOf(false) }
    val theme = themeState
    val context = androidx.compose.ui.platform.LocalContext.current

    // پیام‌های خطا باید *قبل از* لامبدای کلیک خوانده شوند؛ stringResource فقط در
    // بدنهٔ کامپوزبل قابل فراخوانی است، نه داخلِ coroutine.
    val errCredentials = stringResource(R.string.login_err_credentials)
    val errUrl = stringResource(R.string.login_err_url)
    val errHttps = stringResource(R.string.login_err_https)
    val errHost = stringResource(R.string.login_err_host)
    val errTimeout = stringResource(R.string.login_err_timeout)
    val errAuth = stringResource(R.string.login_err_auth)
    val errNotFound = stringResource(R.string.login_err_not_found)
    val errApiKey = stringResource(R.string.login_err_api_key)
    val errApiKeyFormat = stringResource(R.string.login_err_api_key_format)
    val errDisabled = stringResource(R.string.login_err_admin_disabled)
    val errForbidden = stringResource(R.string.login_err_forbidden)
    val techDetails = stringResource(R.string.login_tech_details)
    val diagLabel = stringResource(R.string.login_diagnose)
    val diagRunningLabel = stringResource(R.string.login_diagnose_busy)
    val techDetailsHide = stringResource(R.string.login_tech_details_hide)
    val errRequired = stringResource(R.string.login_field_required)
    val stepConnecting = stringResource(R.string.login_step_connecting)

    // در حالتِ «افزودن حساب» (یا وقتی حسابِ ذخیره‌شده‌ای هست) دکمهٔ برگشتِ گوشی
    // باید همان کارِ دکمهٔ «بازگشت» را بکند، نه اینکه اپ را ببندد.
    if (onBack != null) androidx.activity.compose.BackHandler { onBack() }

    Box(Modifier.fillMaxSize().background(theme.backgroundColor).statusBarsPadding()) {
        LoginFormViewport {
            // نوار بالا: فقط سوییچِ زبان. دکمهٔ تنظیمات حذف شد چون تنظیماتِ کامل
            // پس از ورود در دسترس است و اینجا فقط باعث شلوغی و ورودِ اتفاقی به
            // دیالوگِ قدیمی می‌شد.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                LanguageToggle(appLanguage = appLanguage, onLanguageChange = onLanguageChange, theme = theme)
            }

            Spacer(Modifier.height(DsSpacing.Lg))

            // Logo centered
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                AppLogo(height = 56.dp)
                Text("PasarGuard", fontSize = DsFont.Display, fontWeight = FontWeight.Bold, color = theme.inkColor)
                Text("MRM Manager", fontSize = DsFont.Body, color = theme.mutedColor, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.login_subtitle), fontSize = DsFont.Caption, color = theme.mutedColor)
            }

            // Card — white, subtle border, same as PG
            Column(
                Modifier.fillMaxWidth().clip(DsRadius.Lg).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg).padding(DsSpacing.Xl),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Screen)
            ) {
                if (sessionExpired) {
                    Row(Modifier.fillMaxWidth().clip(DsRadius.Md).background(DsSemantic.WarningBg).border(BorderStroke(DsBorder.Hairline, DsSemantic.WarningBorder), DsRadius.Md).padding(DsSpacing.Mid),
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
                        RoundedAppIcon(AppIcon.Timer, tint = DsSemantic.OnWarning, size = 16.dp)
                        Text(stringResource(R.string.login_session_expired_banner), color = DsSemantic.OnWarning, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                }

                // Authentication modes remain available while idle and expose their selected state.
                SegmentedControl(
                    options = listOf(stringResource(R.string.login_mode_password), stringResource(R.string.login_mode_api_key)),
                    selectedIndex = if (useApiKey) 1 else 0,
                    enabled = !loading,
                    onSelect = { index ->
                        useApiKey = index == 1
                        error = null; urlError = null; userError = null; passError = null; keyError = null
                    }
                )

                // منطقِ ورود اینجا تعریف می‌شود چون فیلدهای فرم (کلید Done) و دکمه هر دو به آن نیاز دارند (B1).
                val submitLogin: () -> Unit = submit@{
                    if (loading) return@submit
                    // مرحلهٔ ۱ — اعتبارسنجی محلی: خطا بلافاصله زیر همان فیلد، بدونِ اتصال.
                    error = null; errorDetail = null; showDetail = false; diagReport = null
                    urlError = null; userError = null; passError = null; keyError = null
                    var blocked = false
                    // همان قاعدهٔ لایهٔ شبکه (PanelAddress): HTTPS:// بزرگ‌حروف،
                    // IPv6 بدون کروشه و زیرمسیر پنل اینجا هم معتبرند.
                    val parsedAddress = com.mrm.pgmanager.utils.parsePanelAddress(url)
                    when (parsedAddress) {
                        is com.mrm.pgmanager.utils.PanelAddressResult.Err -> {
                            urlError = errUrl; blocked = true
                        }
                        is com.mrm.pgmanager.utils.PanelAddressResult.Ok -> {
                            val address = parsedAddress.address
                            // L2: در تولید همه‌ی http رد می‌شود (usesCleartextTraffic=false و
                            // لایه شبکه هم رد می‌کند). استثنا فقط پشت فلگ تست است تا تست‌های
                            // رفتاری بتوانند جریان کامل را با MockWebServer لوکال برانند.
                            if (address.isHttp &&
                                !(PanelApi.allowCleartextLoopbackForTests && address.isLoopback)
                            ) {
                                urlError = errHttps; blocked = true
                            }
                        }
                    }
                    if (useApiKey) {
                        val key = apiKey.trim()
                        when {
                            key.isEmpty() -> { keyError = errRequired; blocked = true }
                            !key.startsWith(Session.API_KEY_PREFIX) || key.length <= Session.API_KEY_PREFIX.length -> { keyError = errApiKeyFormat; blocked = true }
                        }
                    } else {
                        if (username.isBlank()) { userError = errRequired; blocked = true }
                        if (password.isBlank()) { passError = errRequired; blocked = true }
                    }
                    if (blocked) return@submit
                    // مرحلهٔ ۲ — اتصال: فقط خطاهای شبکه/سرور در بنر سراسری؛ بقیه زیر فیلدِ مربوط.
                    loading = true
                    scope.launch {
                        runCatching {
                            // L4: نام کاربری پیش از ارسال trim می‌شود (فاصلهٔ paste/اتوفیل
                            // باعث ۴۰۱ گمراه‌کننده می‌شد)؛ رمز دست نمی‌خورد چون فاصله در رمز قانونی است.
                            if (useApiKey) PanelApi.loginWithApiKey(url, apiKey)
                            else PanelApi.login(url, username.trim(), password)
                        }.onSuccess(onLoggedIn).onFailure { e ->
                            // زنجیرهٔ علت را هم نگه می‌داریم: پیامِ اصلیِ OkHttp
                            // («Read error…») بدونِ cause («Trust anchor…» یا
                            // «Connection reset») کاربر را به نتیجه نمی‌رساند.
                            errorDetail = buildString {
                                append(e.message ?: e::class.java.simpleName)
                                var cause = e.cause
                                var depth = 0
                                while (cause != null && depth < 3) {
                                    append("\n← ").append(cause.message ?: cause::class.java.simpleName)
                                    cause = cause.cause
                                    depth++
                                }
                            }
                            val mapper = com.mrm.pgmanager.utils.ApiErrorMapper
                            val detail = mapper.panelDetail(e)
                            when {
                                e.message?.contains("Credentials required", true) == true -> passError = errCredentials
                                // L1: ۴۰۱ باید قبل از تطبیق متن «Invalid API key» بررسی شود؛
                                // وگرنه کلیدِ سالم از نظر فرمت اما باطل/غیرفعال، پیامِ خطای
                                // فرمت می‌گرفت در حالی که پیام درست «نامعتبر/غیرفعال/منقضی» است.
                                PanelApi.isUnauthorized(e) -> if (useApiKey) keyError = errApiKey else passError = errAuth
                                // عملاً فقط مسیر دفاعی require() داخلی؛ UI پیش از این کلید
                                // بدفرم را به‌صورت محلی رد می‌کند و هیچ درخواستی نمی‌فرستد.
                                e.message?.contains("Invalid API key", true) == true -> keyError = errApiKeyFormat
                                e.message?.contains("Invalid URL", true) == true || e.message?.contains("Panel address is required", true) == true -> urlError = errUrl
                                e.message?.contains("Cleartext http", true) == true -> urlError = errHttps
                                // پنل برای ادمینِ **غیرفعال** صریحاً ۴۰۳ با متنِ
                                // «your account has been disabled» می‌دهد؛ پیامِ
                                // عمومیِ «دسترسی ندارید» کاربر را به مسیرِ غلط می‌فرستاد.
                                detail?.contains("disabled", true) == true -> error = errDisabled
                                mapper.kindOf(e) == com.mrm.pgmanager.utils.ApiErrorKind.FORBIDDEN -> error =
                                    detail?.let { context.getString(R.string.login_err_panel_said, it) } ?: errForbidden
                                e is java.net.UnknownHostException -> error = errHost
                                e is java.net.SocketTimeoutException -> error = errTimeout
                                e.message?.contains("404", true) == true -> error = errNotFound
                                // متنِ خام فقط در لاگ می‌ماند؛ کاربر پیامِ دسته‌بندی‌شده می‌بیند.
                                else -> error = com.mrm.pgmanager.utils.ApiErrorMapper.friendly(context, e)
                            }
                        }
                        loading = false
                    }
                }

                // B2: فیلد آدرس کیبورد URI می‌گیرد (کلیدهای / و .com در دسترس باشد).
                PGField(enabled = !loading, label = stringResource(R.string.panel_address), value = url, onValueChange = { url = it; urlError = null }, placeholder = stringResource(R.string.panel_hint), icon = AppIcon.Link, keyboardType = KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Next, testTag = "login_url", error = urlError)
                if (useApiKey) {
                    // C1: کلید API برای مدیر رمز عبور یک «رمز» است → contentType=Password.
                    PGField(enabled = !loading, label = stringResource(R.string.login_api_key), value = apiKey, onValueChange = { apiKey = it.trim(); keyError = null }, placeholder = stringResource(R.string.login_api_key_hint), icon = AppIcon.Lock, isPassword = true, imeAction = androidx.compose.ui.text.input.ImeAction.Done, onSubmit = submitLogin, autofillType = FieldAutofill.Password, testTag = "login_api_key", error = keyError)
                    Text(stringResource(R.string.login_api_key_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
                } else {
                    // C1: نام کاربری و رمز با contentType معرفی می‌شوند تا Google Password
                    // Manager/مدیرهای رمز دیگر بتوانند پیشنهاد پرکردن بدهند.
                    PGField(enabled = !loading, label = stringResource(R.string.username), value = username, onValueChange = { input -> if (input.trim().startsWith(Session.API_KEY_PREFIX)) { username = ""; apiKey = input.trim(); useApiKey = true } else { username = input }; userError = null }, placeholder = stringResource(R.string.username), icon = AppIcon.User, imeAction = androidx.compose.ui.text.input.ImeAction.Next, autofillType = FieldAutofill.Username, testTag = "login_username", error = userError)
                    PGField(enabled = !loading, label = stringResource(R.string.password), value = password, onValueChange = { input -> if (input.trim().startsWith(Session.API_KEY_PREFIX)) { password = ""; apiKey = input.trim(); useApiKey = true } else { password = input }; passError = null }, placeholder = stringResource(R.string.password), icon = AppIcon.Lock, isPassword = true, imeAction = androidx.compose.ui.text.input.ImeAction.Done, onSubmit = submitLogin, autofillType = FieldAutofill.Password, testTag = "login_password", error = passError)
                }

                if (loading) {
                    // بازخوردِ مرحلهٔ اتصال (فاز ۲.۴): تا رسیدن پاسخ، وضعیتِ جاری زیرِ فرم نشان داده می‌شود.
                    Text(stepConnecting, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.mutedColor, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                if (error != null) {
                    Row(Modifier.fillMaxWidth().clip(DsRadius.Md).background(DsSemantic.DangerBg).border(BorderStroke(DsBorder.Hairline, DsSemantic.DangerBorder), DsRadius.Md).padding(DsSpacing.Mid),
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
                        RoundedAppIcon(AppIcon.Warning, tint = theme.dangerTextColor, size = 16.dp)
                        Text(error!!, color = theme.dangerTextColor, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                    // «چرا؟» — متنِ خامِ خطا برای پنلِ self-hosted: کدِ وضعیت و پاسخِ سرور.
                    // پیش‌فرض بسته است تا رابط شلوغ نشود و متنِ خام به‌عنوانِ پیامِ اصلی دیده نشود.
                    androidx.compose.material3.TextButton(
                        onClick = { showDetail = !showDetail },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = DsSpacing.Md, vertical = 0.dp)
                    ) {
                        Text(
                            if (showDetail) techDetailsHide else techDetails,
                            fontSize = DsFont.Caption,
                            color = theme.mutedColor
                        )
                    }
                    androidx.compose.material3.TextButton(
                        onClick = {
                            if (diagRunning) return@TextButton
                            diagRunning = true
                            diagReport = null
                            scope.launch {
                                diagReport = com.mrm.pgmanager.utils.PanelDiagnostics.run(url)
                                diagRunning = false
                            }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = DsSpacing.Md, vertical = 0.dp)
                    ) {
                        Text(
                            if (diagRunning) diagRunningLabel else diagLabel,
                            fontSize = DsFont.Caption,
                            color = theme.inkColor
                        )
                    }
                    diagReport?.let { report ->
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
                                .padding(DsSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
                        ) {
                            report.forEach { step ->
                                // متنِ گزارش قابلِ انتخاب است تا کاربر بتواند آن را
                                // کپی کند و برای پشتیبانی بفرستد (SelectionContainer).
                                androidx.compose.foundation.text.selection.SelectionContainer {
                                    Text(
                                        "${if (step.ok) "✅" else "❌"} ${step.label}: ${step.detail}",
                                        fontSize = DsFont.Small,
                                        color = if (step.ok) theme.inkColor else theme.dangerTextColor,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                    if (showDetail && errorDetail != null) {
                        Box(
                            Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
                                .padding(DsSpacing.Md)
                        ) {
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(
                                    errorDetail!!,
                                    fontSize = DsFont.Small,
                                    color = theme.mutedColor,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // دکمهٔ ورود — کپسولِ شیشه‌ایِ اصلی؛ اسپینر داخلِ سکهٔ آیکون می‌چرخد.
                PGPrimaryButton(
                    text = stringResource(R.string.sign_in),
                    onClick = submitLogin,
                    modifier = Modifier.fillMaxWidth(),
                    loading = loading,
                    icon = AppIcon.Lock,
                    compact = false
                )

                // info row
                Row(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderSubtle), DsRadius.Md).padding(DsSpacing.Mid),
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
                    RoundedAppIcon(AppIcon.Lock, tint = theme.mutedColor, size = 14.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.login_biometric_title), fontSize = DsFont.Caption, color = theme.inkColor, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.login_biometric_desc), fontSize = DsFont.Caption, color = theme.mutedColor)
                    }
                }
            }

            if (onBack != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.TextButton(onClick = onBack, enabled = !loading) { Text(stringResource(R.string.login_back), color = theme.mutedColor, fontSize = DsFont.Body, fontWeight = FontWeight.Medium) }
                }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                androidx.compose.material3.TextButton(
                    onClick = { pickRestoreFile.launch(arrayOf("*/*")) },
                    enabled = !loading
                ) {
                    Text(
                        stringResource(R.string.set_bk_restore_file),
                        color = theme.mutedColor, fontSize = DsFont.Body, fontWeight = FontWeight.Medium
                    )
                }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("v${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_SHA}", fontSize = DsFont.Caption, color = theme.mutedColor)
            }
        }
        restoreUri?.let { uri ->
            RestoreBackupDialog(
                uri = uri,
                scope = scope,
                onDismiss = { restoreUri = null },
                onRestored = {
                    restoreUri = null
                    onRestored()
                }
            )
        }
    }
}

/** The scrollable login viewport applies the keyboard inset once, before scrolling. */
@Composable
internal fun LoginFormViewport(
    keyboardInsets: WindowInsets = WindowInsets.ime,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(keyboardInsets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("login_form_viewport")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DsSpacing.Screen)
                .padding(top = DsSpacing.Lg, bottom = DsSpacing.Xxxl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xl),
            content = content
        )
    }
}

/**
 * سوییچِ زبان در صفحهٔ ورود.
 *
 * سه حالتِ اپ («سیستم»/فارسی/انگلیسی) اینجا به یک دکمهٔ ساده خلاصه شده: با هر
 * کلیک بین فارسی و انگلیسی جابه‌جا می‌شود. اگر زبان روی «سیستم» باشد، زبانِ
 * *مؤثرِ* فعلی از locale خوانده می‌شود تا کلیکِ اول دقیقاً همان چیزی را بدهد
 * که کاربر انتظار دارد (نه اینکه بی‌اثر به‌نظر برسد). انتخابِ «پیروی از سیستم»
 * همچنان در تنظیمات → ظاهر در دسترس است.
 */
@Composable
private fun LanguageToggle(
    appLanguage: String,
    onLanguageChange: (String) -> Unit,
    theme: ThemeState
) {
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val currentIsFa = when (appLanguage) {
        "fa" -> true
        "en" -> false
        else -> isRtl
    }
    // برچسبِ دکمه = زبانی که با کلیک به آن سوییچ می‌کنیم.
    val nextLabel = if (currentIsFa) stringResource(R.string.language_en) else stringResource(R.string.language_fa)
    val switchLabel = stringResource(R.string.cd_change_language)
    Row(
        Modifier.heightIn(min = 48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) { onLanguageChange(if (currentIsFa) "en" else "fa") }
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
            .semantics { contentDescription = switchLabel }
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(AppIcon.Language, tint = theme.mutedColor, size = 15.dp)
        Text(nextLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
    }
}

/**
 * C1: نوع فیلد برای Autofill/مدیر رمز عبور.
 *
 * لایه‌ی نازک روی [AutofillType] آزمایشی Compose است تا API آزمایشی فقط داخل
 * [PGField] مصرف شود و call siteها opt-in نخواهند. (در Compose UI 1.7.x مسیر
 * جدیدِ semantics.contentType هنوز internal است و قابل استفاده نیست.)
 */
private enum class FieldAutofill { Username, Password }

/**
 * درخواستِ پیشنهادِ Autofill «تا حدِ امکان» — نه شرطی برای ورود.
 *
 * چارچوبِ Autofill اندروید در حالت‌های واقعی استثنا می‌اندازد (مدیرِ رمزِ خراب،
 * ویویی که هنوز چیده نشده) و در محیطِ تست همیشه:
 * `IllegalStateException: requestAutofill called before onChildPositioned()`.
 * پرکردنِ خودکار یک همراهیِ اختیاری است؛ اگر نیامد فیلد باید مثلِ همیشه کار کند،
 * پس استثنا همین‌جا خورده می‌شود و به فرم نمی‌رسد.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Autofill?.requestAutofillSafely(node: AutofillNode) {
    runCatching { this?.requestAutofillForNode(node) }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PGField(
    enabled: Boolean = true,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    icon: AppIcon,
    isPassword: Boolean = false,
    imeAction: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Next,
    onNext: (() -> Unit)? = null,
    /** B1: اگر داده شود، کلید Done به‌جای بستن کیبورد فرم را submit می‌کند. */
    onSubmit: (() -> Unit)? = null,
    /** B2: نوع کیبورد غیررمزی (مثلاً Uri برای آدرس پنل). */
    keyboardType: KeyboardType = KeyboardType.Text,
    /** C1: نوع محتوا برای Autofill/مدیر رمز عبور. null یعنی بدون پیشنهاد. */
    autofillType: FieldAutofill? = null,
    /** تگ پایدار برای تست‌های رفتاری (روی خود فیلد متنی). */
    testTag: String? = null,
    error: String? = null
) {
    val theme = LocalThemeState.current
    var visible by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    // C1: گره‌ی Autofill عمومیِ Compose 1.7 — با focus/click از چارچوب Autofill
    // اندروید (و مدیرهای رمز عبور) درخواست پیشنهاد پرکردن می‌کنیم. onFill همیشه
    // تازه‌ترین onValueChange را صدا می‌زند تا گره، لامبدای منقضی نگه ندارد.
    val currentOnFill by rememberUpdatedState(onValueChange)
    val autofillModifier = if (autofillType != null) {
        val platformType = when (autofillType) {
            FieldAutofill.Username -> AutofillType.Username
            FieldAutofill.Password -> AutofillType.Password
        }
        val autofill: Autofill? = LocalAutofill.current
        val autofillNode = remember(platformType) {
            AutofillNode(autofillTypes = listOf(platformType), onFill = { currentOnFill(it) })
        }
        LocalAutofillTree.current += autofillNode
        Modifier
            .onFocusChanged { if (it.isFocused) autofill.requestAutofillSafely(autofillNode) }
            .clickable(enabled = enabled, role = Role.Button) { autofill.requestAutofillSafely(autofillNode) }
    } else Modifier
    // یک استایلِ مشترک برای متنِ واقعی و متنِ راهنما.
    //
    // ⚠️ چرا مهم است: `Text(placeholder, fontSize = DsFont.BodyLg)` فقط اندازهٔ فونت را
    // عوض می‌کرد ولی `lineHeight` را از LocalTextStyle (bodyLarge = 24.sp) ارث
    // می‌برد؛ در حالی که TextStyle خودِ فیلد lineHeight تعریف‌نشده داشت (~۱۵.۶.sp
    // طبیعیِ فونت). یعنی جعبهٔ خطِ متنِ راهنما بلندتر از جعبهٔ خطِ فیلد بود و
    // کِرسر نسبت به متنِ راهنما بالاتر می‌نشست. با استایلِ واحد، هر دو دقیقاً
    // یک ارتفاعِ خط دارند.
    val fieldStyle = TextStyle(fontSize = DsFont.BodyLg, lineHeight = 16.sp, color = theme.inkColor)
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = if (error != null) theme.dangerTextColor else theme.inkColor)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md).background(theme.searchBgColor)
                .border(
                    BorderStroke(
                        if (focused) DsBorder.Focus else DsBorder.Hairline,
                        if (error != null) GlassRed else if (focused) theme.accentTextColor else theme.controlBorderColor
                    ),
                    DsRadius.Md
                )
                .padding(horizontal = DsSpacing.FieldHorizontal, vertical = DsSpacing.Xs),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                RoundedAppIcon(icon, tint = theme.mutedColor, size = 16.dp)
                androidx.compose.foundation.text.BasicTextField(
                    value = value, onValueChange = onValueChange, singleLine = true, enabled = enabled,
                    interactionSource = interaction,
                    visualTransformation = if (isPassword && !visible) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType, imeAction = imeAction),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onNext = { if (onNext != null) onNext() else focusManager.moveFocus(FocusDirection.Down) },
                        // B1: Done در فیلدِ نهایی فرم را submit می‌کند؛ اگر onSubmit نبود مثل قبل کیبورد بسته شود.
                        onDone = { if (onSubmit != null) onSubmit() else focusManager.clearFocus() }
                    ),
                    textStyle = fieldStyle,
                    cursorBrush = SolidColor(theme.accentPrimary),
                    // C1: اتصال گره‌ی Autofill به فیلد (جایگزین semantics.contentType
                    // که در Compose 1.7 هنوز internal است).
                    modifier = Modifier
                        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                        .weight(1f)
                        .then(autofillModifier)
                        .semantics { contentDescription = label },
                    // متنِ راهنما و متنِ ورودی روی هم و هر دو وسط‌چینِ عمودی؛
                    // قبلاً بدونِ Box کنارِ هم رها شده بودند و هم‌تراز نبودند.
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text(
                                placeholder,
                                style = fieldStyle.copy(color = theme.mutedColor),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            inner()
                        }
                    }
                )
                if (isPassword) {
                    Box(Modifier.size(48.dp).clip(DsRadius.Sm).clickable(enabled = enabled, role = Role.Button) { visible = !visible }.background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm), contentAlignment = Alignment.Center) {
                        PasswordEyeIcon(visible = visible)
                    }
                }
            }
        }
        if (error != null) {
            Text(error, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.dangerTextColor)
        }
    }
}
