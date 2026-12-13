package com.mrm.pgmanager.data.model

import com.mrm.pgmanager.utils.normalizePersianDigits
import org.json.JSONArray
import org.json.JSONObject

/**
 * «تنظیماتِ پنل» — آینهٔ `SettingsSchema` پنل (`GET/PUT /api/settings`).
 *
 * ### چرا این مدل‌ها جدا از بقیه‌اند
 * پنل تنظیماتش را در **هشت بخشِ مستقل** نگه می‌دارد (`general`, `subscription`,
 * `hwid`, `notification_settings`, `notification_enable`, `telegram`, `webhook`,
 * `cleanup`). اپ همهٔ بخش‌ها را ویرایش می‌کند؛ فقط ماتریسِ کانال‌های هر موجودیت
 * (`channels` در `notification_settings`) ویرایش نمی‌شود و از نسخهٔ خام حفظ می‌شود.
 *
 * ### قاعدهٔ نوشتن: «همان بخش، کامل»
 * `PUT /api/settings` بدنه را با `model_dump(exclude_none=True)` روی دیتابیس
 * می‌نویسد؛ یعنی **بخشِ فرستاده‌شده کامل جایگزین می‌شود** و فیلدی که در بدنه نباشد
 * به پیش‌فرضِ pydantic برمی‌گردد. پس هر [toJson] باید بخشِ کامل بسازد و برای
 * فیلدهایی که این فرم نمی‌شناسد (مثلِ `rules` یا `applications`ِ اشتراک) مقدارِ
 * خامِ همان بخش را از پاسخِ قبلی نگه دارد — همان قاعدهٔ «ویرایش روی بدنهٔ خام»
 * که در فازِ ۲ برای هاست‌ها گذاشتیم.
 */
class PanelSettings(
    val general: PanelGeneralSection,
    val subscription: PanelSubscriptionSection,
    val hwid: PanelHwidSection,
    val notifications: PanelNotificationSection,
    val runtime: PanelRuntimeSettings? = null,
    val cleanup: PanelCleanupSettings? = null,
    val notificationEnable: PanelNotificationEnableSection = PanelNotificationEnableSection.from(null),
    val telegramBot: PanelTelegramBotSection? = null,
    val webhook: PanelWebhookSection? = null
) {
    companion object {
        /**
         * از پاسخِ `GET /api/settings`.
         *
         * نکتهٔ قرارداد: `general.custom_variables` در دیتابیس **نیست**؛ پنل آن را
         * در `subscription.custom_variables` نگه می‌دارد و فقط در
         * `GET /api/settings/general` با `general` ادغام می‌کند. برای اینکه صفحه
         * به مجوزِ باریک‌ترِ `settings.read_general` نیاز نداشته باشد، همان ادغام
         * را اینجا هم انجام می‌دهیم.
         */
        fun from(raw: JSONObject): PanelSettings {
            val subscriptionRaw = raw.optJSONObject("subscription")
            return PanelSettings(
                general = PanelGeneralSection.from(
                    raw.optJSONObject("general"),
                    fallbackVariables = subscriptionRaw?.optJSONArray("custom_variables")
                ),
                subscription = PanelSubscriptionSection.from(subscriptionRaw),
                hwid = PanelHwidSection.from(raw.optJSONObject("hwid")),
                notifications = PanelNotificationSection.from(raw.optJSONObject("notification_settings")),
                runtime = PanelRuntimeSettings.from(raw.optJSONObject("general")),
                cleanup = PanelCleanupSettings.from(raw.optJSONObject("cleanup")),
                notificationEnable = PanelNotificationEnableSection.from(raw.optJSONObject("notification_enable")),
                telegramBot = PanelTelegramBotSection.from(raw.optJSONObject("telegram")),
                webhook = PanelWebhookSection.from(raw.optJSONObject("webhook"))
            )
        }
    }
}

/** یک متغیرِ سفارشی در متنِ اشتراک — `CustomVariable` پنل. */
data class PanelCustomVariable(val key: String, val value: String = "") {

    /** کلید همان‌طور که پنل ذخیره می‌کند: بدونِ `{}` و با حروفِ بزرگ. */
    fun normalizedKey(): String = key.trim().removePrefix("{").removeSuffix("}").trim().uppercase()

    fun toJson(): JSONObject = JSONObject().put("key", normalizedKey()).put("value", value)

    companion object {
        /** `CustomVariable.validate_key`: حرفِ بزرگ + حروفِ بزرگ/رقم/آندرلاین. */
        private val KEY = Regex("^[A-Z][A-Z0-9_]{0,63}$")

        /**
         * متغیرهای درونیِ پنل؛ کلیدِ سفارشی با این‌ها تضاد دارد و پنل ۴۲۲ می‌دهد.
         * عیناً `BUILTIN_CUSTOM_VARIABLE_KEYS` (حروفِ بزرگ).
         */
        val BUILTIN_KEYS = setOf(
            "SERVER_IP", "SERVER_IPV6", "USERNAME", "DATA_USAGE", "DATA_LIMIT", "DATA_LEFT",
            "DAYS_LEFT", "EXPIRE_DATE", "JALALI_EXPIRE_DATE", "TIME_LEFT", "STATUS_EMOJI",
            "USAGE_PERCENTAGE", "ADMIN_USERNAME", "PROFILE_TITLE", "PROTOCOL", "TRANSPORT",
            "URL", "FORMAT"
        )

        fun from(o: JSONObject?): PanelCustomVariable =
            PanelCustomVariable(
                key = o?.optString("key").orEmpty(),
                value = o?.optString("value").orEmpty()
            )

        fun listFrom(arr: JSONArray?): List<PanelCustomVariable> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { from(it) } }
        }

        /**
         * بررسیِ محلیِ یک فهرست؛ `null` یعنی معتبر. حرفِ آخر را پنل می‌زند
         * (۴۲۲ با `detail`)، ولی این‌ها ارزان‌اند و جلوی رفت‌وبرگشتِ بی‌فایده را می‌گیرند.
         */
        fun validateAll(list: List<PanelCustomVariable>): String? {
            val seen = HashSet<String>()
            for (v in list) {
                val key = v.normalizedKey()
                if (!KEY.matches(key)) return PanelSettingsErrors.VAR_KEY
                if (key in BUILTIN_KEYS) return PanelSettingsErrors.VAR_BUILTIN
                if (!seen.add(key)) return PanelSettingsErrors.VAR_DUP
            }
            return null
        }
    }
}

/** مقادیرِ مجازِ رویهٔ Shadowsocks — `ShadowsocksMethods` پنل. */
object ShadowsocksMethod {
    const val AES_128_GCM = "aes-128-gcm"
    const val AES_256_GCM = "aes-256-gcm"
    const val CHACHA20_POLY1305 = "chacha20-ietf-poly1305"
    const val XCHACHA20_POLY1305 = "xchacha20-poly1305"

    val all = listOf(AES_128_GCM, AES_256_GCM, CHACHA20_POLY1305, XCHACHA20_POLY1305)
}

/** جایگاهِ هدرهای سفارشی در پاسخِ اشتراک — `HeaderPlacement` پنل. */
object HeaderPlacement {
    const val HEADER = "header"
    const val BODY_START = "body_start"
    const val BODY_END = "body_end"

    val all = listOf(HEADER, BODY_START, BODY_END)
}

/** کدهای خطای محلیِ فرمِ تنظیمات (نگاشت به رشته در UI). */
object PanelSettingsErrors {
    const val VAR_KEY = "settings_err_var_key"
    const val VAR_DUP = "settings_err_var_dup"
    const val VAR_BUILTIN = "settings_err_var_builtin"
    const val TELEGRAM_TOKEN = "settings_err_telegram_token"
    const val TELEGRAM_NEEDS_TOKEN = "settings_err_telegram_token_required"
    const val TELEGRAM_NEEDS_CHAT = "settings_err_telegram_chat_required"
    const val DISCORD_NEEDS_URL = "settings_err_discord_required"
    const val TELEGRAM_BOT_NEEDS_TOKEN = "settings_err_telegram_bot_token_required"
    const val TELEGRAM_BOT_NEEDS_WEBHOOK = "settings_err_telegram_bot_webhook_required"
    const val WEBHOOK_NEEDS_ENTRY = "settings_err_webhook_entry_required"
    const val WEBHOOK_NEEDS_URL = "settings_err_webhook_url_required"
    const val WEBHOOK_TIMING = "settings_err_webhook_timing"
    const val SUB_RULE_PATTERN = "settings_err_sub_rule_pattern"
    const val SUB_APP_NAME = "settings_err_sub_app_name"
    const val SUB_APP_IMPORT_URL = "settings_err_sub_app_import_url"
    const val ANNOUNCE_TOO_LONG = "settings_err_announce_long"
    const val URL_INVALID = "settings_err_url"
    const val LIMITS_ORDER = "settings_err_limits"
    const val HEADER_EMPTY = "settings_err_header_empty"
    const val HEADER_DUP = "settings_err_header_dup"
    const val RETRIES_RANGE = "settings_err_retries"
}

/**
 * بخشِ `general` — پیش‌فرض‌های سطحِ پنل.
 *
 * `custom_variables` در این بخش «مجازی» است: خواندنش از اشتراک می‌آید و نوشتنش را
 * خودِ پنل به `subscription.custom_variables` منتقل می‌کند (نگاه کنید به
 * `SettingsOperation.modify_settings`). پس از نوشتن، مقدارِ همین بخش هم عوض می‌شود
 * و پاسخِ PUT را دوباره پارس می‌کنیم.
 */
data class PanelGeneralSection(
    val defaultMethod: String = ShadowsocksMethod.CHACHA20_POLY1305,
    val onHoldTimeoutAction: String = OnHoldAction.ACTIVATE,
    val customVariables: List<PanelCustomVariable> = emptyList(),
    val raw: JSONObject? = null
) {
    fun toJson(): JSONObject = (raw?.let { JSONObject(it.toString()) } ?: JSONObject())
        .put("default_method", defaultMethod)
        .put("on_hold_timeout_action", onHoldTimeoutAction)
        .put(
            "custom_variables",
            JSONArray().apply { customVariables.forEach { put(it.toJson()) } }
        )

    fun validate(): String? = PanelCustomVariable.validateAll(customVariables)

    companion object {
        fun from(o: JSONObject?, fallbackVariables: JSONArray? = null): PanelGeneralSection {
            val method = o?.optString("default_method").orEmpty()
            val action = o?.optString("on_hold_timeout_action").orEmpty()
            val vars = o?.optJSONArray("custom_variables") ?: fallbackVariables
            return PanelGeneralSection(
                defaultMethod = method.ifBlank { ShadowsocksMethod.CHACHA20_POLY1305 },
                onHoldTimeoutAction = if (action in ON_HOLD_ACTIONS) action else OnHoldAction.ACTIVATE,
                customVariables = PanelCustomVariable.listFrom(vars),
                raw = o
            )
        }

        private val ON_HOLD_ACTIONS =
            setOf(OnHoldAction.ACTIVATE, OnHoldAction.DISABLE, OnHoldAction.DELETE)
    }
}

/**
 * بخشِ `subscription` — چیزی که کاربرِ نهایی در لینکِ اشتراک می‌بیند.
 *
 * فیلدهای سنگین/آرایه‌ای (`rules`، `applications`، `response_headers`،
 * `custom_variables`) فقط **خوانده** می‌شوند و در [toJson] عیناً از [raw] برمی‌گردند؛
 * ویرایششان کارِ پنلِ وب است و ساختنِ فرم برایشان در گوشی فقط خطا می‌سازد.
 */
/** یک جفتِ کلید/مقدارِ متنی — هدرهای پاسخِ اشتراک و قانون‌ها. */
data class PanelKeyValue(
    val key: String = "",
    val value: String = "",
    /**
     * Original JSON text when the panel stored a non-string header
     * value (number/boolean/object). Round-tripped verbatim while the
     * displayed [value] is untouched; editing the value clears it.
     */
    val rawJson: String? = null
) {
    /** JSON value to write: the preserved raw value, else the text. */
    fun jsonValue(): Any {
        val raw = rawJson ?: return value
        return runCatching { org.json.JSONTokener(raw).nextValue() }.getOrDefault(value)
    }
}

/** یک قانونِ جداسازیِ کلاینت (`SubRule` پنل). */
data class PanelSubRule(
    val pattern: String = "",
    val target: String = "links",
    val headers: List<PanelKeyValue> = emptyList()
)

/**
 * یک اپِ پیشنهادی (`Application` پنل). فیلدهای اصلی ویرایش می‌شوند؛
 * `description` و `download_links` داخلِ [rawEntry] خام می‌مانند.
 */
data class PanelApplicationEntry(
    val name: String = "",
    val platform: String = "android",
    val iconUrl: String = "",
    val importUrl: String = "",
    val recommended: Boolean = false,
    val showWhenHwid: Boolean = false,
    val downloadLinksCount: Int = 0,
    val rawEntry: JSONObject? = null
)

data class PanelSubscriptionSection(
    val urlPrefix: String = "",
    val updateInterval: Int = 12,
    val supportUrl: String = "https://t.me/",
    val profileTitle: String = "Subscription",
    val announce: String = "",
    val announceUrl: String = "",
    val headerPlacement: String = HeaderPlacement.HEADER,
    val allowBrowserConfig: Boolean = true,
    val disableSubTemplate: Boolean = false,
    val randomizeOrder: Boolean = false,
    val clientsLimit: Int? = null,
    /** کلید = نامِ فیلدِ `SubFormatEnable` (`links`, `xray`, …)، مقدار = فعال بودن. */
    val manualFormats: Map<String, Boolean> = defaultFormats(),
    /** هدرهای پاسخِ سراسری (`response_headers`) — کلید/مقدارِ متنی مثلِ خودِ پنل. */
    val responseHeaders: List<PanelKeyValue> = emptyList(),
    /** قانون‌های جداسازیِ کلاینت (`rules`) — ترتیبشان معنادار است (اولین تطابق). */
    val rules: List<PanelSubRule> = emptyList(),
    /** اپ‌های پیشنهادی (`applications`) — توضیحات و لینک‌های دانلود خام می‌مانند. */
    val applications: List<PanelApplicationEntry> = emptyList(),
    val customVariablesCount: Int = 0,
    /** بخشِ خام — پایهٔ merge در [toJson]. */
    val raw: JSONObject? = null
) {
    val rulesCount: Int get() = rules.size
    val applicationsCount: Int get() = applications.size
    fun toJson(): JSONObject {
        // کپیِ خام تا rules/applications/response_headers گم نشوند.
        val body = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        body.put("url_prefix", urlPrefix.trim().trim('/'))
        body.put("update_interval", updateInterval)
        body.put("support_url", supportUrl.trim())
        body.put("profile_title", profileTitle.trim())
        body.put("announce", announce.trim())
        body.put("announce_url", announceUrl.trim())
        body.put("header_placement", headerPlacement)
        body.put("allow_browser_config", allowBrowserConfig)
        body.put("disable_sub_template", disableSubTemplate)
        body.put("randomize_order", randomizeOrder)
        if (raw?.has("clients_limit") == true && clientsLimit != null) body.put("clients_limit", clientsLimit)
        // `rules` در پنل الزامی است و پیش‌فرض ندارد؛ اگر پاسخِ قبلی نداشت، آرایهٔ خالی.
        if (!body.has("rules")) body.put("rules", JSONArray())
        val formats = if (body.optJSONObject("manual_sub_request") != null) {
            JSONObject(body.getJSONObject("manual_sub_request").toString())
        } else {
            JSONObject()
        }
        // همهٔ هشت کلید همیشه نوشته می‌شوند: `SubFormatEnable` پنل برای هر کلیدِ
        // نبوده «true» می‌گذارد، پس اگر فرم فقط کلیدهای عوض‌شده را بفرستد، کلیدِ
        // جاافتاده بی‌صدا روشن می‌شود. مقدارِ نیامده از بدنهٔ قبلی (یا پیش‌فرضِ
        // خودِ پنل) گرفته می‌شود.
        FORMAT_KEYS.forEach { key ->
            formats.put(key, manualFormats[key] ?: formats.optBoolean(key, true))
        }
        body.put("manual_sub_request", formats)
        val headers = JSONObject()
        responseHeaders.forEach { entry ->
            val key = entry.key.trim()
            if (key.isNotEmpty()) headers.put(key, entry.jsonValue())
        }
        body.put("response_headers", headers)
        val ruleArray = JSONArray()
        rules.forEach { rule ->
            val ruleHeaders = JSONObject()
            rule.headers.forEach { entry ->
                val key = entry.key.trim()
                if (key.isNotEmpty()) ruleHeaders.put(key, entry.jsonValue())
            }
            ruleArray.put(
                JSONObject()
                    .put("pattern", rule.pattern.trim())
                    .put("target", rule.target)
                    .put("response_headers", ruleHeaders)
            )
        }
        body.put("rules", ruleArray)
        val appArray = JSONArray()
        applications.forEach { app ->
            // از رویِ نسخهٔ خام شروع می‌کنیم تا `description` و `download_links`
            // که اینجا ویرایش نمی‌شوند دست‌نخورده بمانند.
            val entry = app.rawEntry?.let { runCatching { JSONObject(it.toString()) }.getOrNull() }
                ?: JSONObject().put("description", JSONObject()).put("download_links", JSONArray())
            entry.put("name", app.name.trim())
            entry.put("platform", app.platform)
            entry.put("icon_url", app.iconUrl.trim())
            entry.put("import_url", app.importUrl.trim())
            entry.put("recommended", app.recommended)
            entry.put("show_when_hwid_enabled", app.showWhenHwid)
            appArray.put(entry)
        }
        body.put("applications", appArray)
        return body
    }

    fun validate(): String? {
        if (announce.trim().length > 128) return PanelSettingsErrors.ANNOUNCE_TOO_LONG
        if (!isHttpUrl(supportUrl)) return PanelSettingsErrors.URL_INVALID
        if (!isHttpUrl(announceUrl)) return PanelSettingsErrors.URL_INVALID
        // Duplicate/empty header keys were silently dropped by toJson's
        // JSONObject (last wins / blank skipped); reject them instead.
        for (headers in listOf(responseHeaders) + rules.map { it.headers }) {
            if (headers.any { it.key.isBlank() && it.value.isNotBlank() }) {
                return PanelSettingsErrors.HEADER_EMPTY
            }
            val keys = headers.map { it.key.trim().lowercase() }.filter { it.isNotEmpty() }
            if (keys.size != keys.toSet().size) return PanelSettingsErrors.HEADER_DUP
            if (headers.any { it.key.isBlank() && it.value.isBlank() }) {
                return PanelSettingsErrors.HEADER_EMPTY
            }
        }
        if (rules.any { it.pattern.isBlank() }) return PanelSettingsErrors.SUB_RULE_PATTERN
        if (rules.any { it.target !in RULE_TARGETS }) return PanelSettingsErrors.SUB_RULE_PATTERN
        for (app in applications) {
            if (app.name.isBlank() || app.name.trim().length > 32) return PanelSettingsErrors.SUB_APP_NAME
            if (app.platform !in APP_PLATFORMS) return PanelSettingsErrors.SUB_APP_NAME
            val import = app.importUrl.trim()
            if (import.isNotEmpty() && "{url}" !in import) return PanelSettingsErrors.SUB_APP_IMPORT_URL
        }
        return null
    }

    companion object {
        /** ترتیبش همان ترتیبِ `SubFormatEnable` پنل است. */
        val FORMAT_KEYS = listOf(
            "links", "links_base64", "xray", "wireguard", "sing_box",
            "clash", "clash_meta", "outline"
        )

        /** هدف‌های مجازِ قانون (`ConfigFormat` پنل = فرمت‌ها + `block`). */
        val RULE_TARGETS = FORMAT_KEYS + "block"

        /** پلتفرم‌های مجازِ اپ (`Platform` پنل). */
        val APP_PLATFORMS = listOf(
            "android", "ios", "windows", "macos", "linux", "appletv", "androidtv"
        )

        private fun keyValues(o: JSONObject?): List<PanelKeyValue> {
            if (o == null) return emptyList()
            val out = mutableListOf<PanelKeyValue>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = o.opt(key)
                out += if (value is String || value == null) {
                    PanelKeyValue(key, value as? String ?: "")
                } else {
                    // Preserve the stored type instead of silently
                    // converting 42 / true / {...} to a string on save.
                    PanelKeyValue(key, value.toString(), rawJson = value.toString())
                }
            }
            return out
        }

        fun defaultFormats(): Map<String, Boolean> = FORMAT_KEYS.associateWith { true }

        private fun isHttpUrl(value: String): Boolean {
            val v = value.trim()
            if (v.isEmpty()) return true
            // پنل فقط طرحِ http/https را می‌پذیرد؛ `URLValidator` بقیه را رد می‌کند.
            return v.startsWith("https://", ignoreCase = true) || v.startsWith("http://", ignoreCase = true)
        }

        fun from(o: JSONObject?): PanelSubscriptionSection {
            val formats = o?.optJSONObject("manual_sub_request")
            val manual = FORMAT_KEYS.associateWith { key -> formats?.optBoolean(key, true) ?: true }
            val placement = o?.optString("header_placement").orEmpty()
            return PanelSubscriptionSection(
                urlPrefix = o?.optString("url_prefix").orEmpty(),
                updateInterval = o?.optInt("update_interval", 12) ?: 12,
                supportUrl = o?.optString("support_url").orEmpty().ifBlank { "https://t.me/" },
                profileTitle = o?.optString("profile_title").orEmpty().ifBlank { "Subscription" },
                announce = o?.optString("announce").orEmpty(),
                announceUrl = o?.optString("announce_url").orEmpty(),
                headerPlacement = if (placement in HeaderPlacement.all) placement else HeaderPlacement.HEADER,
                allowBrowserConfig = o?.optBoolean("allow_browser_config", true) ?: true,
                disableSubTemplate = o?.optBoolean("disable_sub_template", false) ?: false,
                randomizeOrder = o?.optBoolean("randomize_order", false) ?: false,
                clientsLimit = if (o != null && o.has("clients_limit") && !o.isNull("clients_limit")) o.optInt("clients_limit") else null,
                manualFormats = manual,
                responseHeaders = keyValues(o?.optJSONObject("response_headers")),
                rules = buildList {
                    val array = o?.optJSONArray("rules")
                    if (array != null) for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        add(
                            PanelSubRule(
                                pattern = item.optString("pattern").orEmpty(),
                                target = item.optString("target").orEmpty()
                                    .takeIf { it in RULE_TARGETS } ?: "links",
                                headers = keyValues(item.optJSONObject("response_headers"))
                            )
                        )
                    }
                },
                applications = buildList {
                    val array = o?.optJSONArray("applications")
                    if (array != null) for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        add(
                            PanelApplicationEntry(
                                name = item.optString("name").orEmpty(),
                                platform = item.optString("platform").orEmpty()
                                    .takeIf { it in APP_PLATFORMS } ?: "android",
                                iconUrl = item.optString("icon_url").orEmpty(),
                                importUrl = item.optString("import_url").orEmpty(),
                                recommended = item.optBoolean("recommended", false),
                                showWhenHwid = item.optBoolean("show_when_hwid_enabled", false),
                                downloadLinksCount = item.optJSONArray("download_links")?.length() ?: 0,
                                rawEntry = item
                            )
                        )
                    }
                },
                customVariablesCount = o?.optJSONArray("custom_variables")?.length() ?: 0,
                raw = o
            )
        }
    }
}

/** بخشِ `hwid` — قیدِ تعدادِ دستگاه (`HWIDSettings` پنل). */
data class PanelHwidSection(
    val enabled: Boolean = true,
    val forced: Boolean = false,
    val requireHwidForManualSub: Boolean = false,
    val fallbackLimit: Int? = null,
    val minLimit: Int? = null,
    val maxLimit: Int? = null,
    val raw: JSONObject? = null
) {
    fun toJson(): JSONObject = (raw?.let { JSONObject(it.toString()) } ?: JSONObject())
        .put("enabled", enabled)
        .put("forced", forced)
        .put("require_hwid_for_manual_sub", requireHwidForManualSub)
        .put("fallback_limit", fallbackLimit ?: JSONObject.NULL)
        .put("min_limit", minLimit ?: JSONObject.NULL)
        .put("max_limit", maxLimit ?: JSONObject.NULL)

    /** حدِ کم نباید از حدِ زیاد بزرگ‌تر باشد؛ وگرنه پنل هم رد می‌کند ولی دیر. */
    fun validate(): String? {
        val lo = minLimit
        val hi = maxLimit
        if (lo != null && hi != null && lo > hi) return PanelSettingsErrors.LIMITS_ORDER
        return null
    }

    companion object {
        private fun nullableInt(o: JSONObject?, key: String): Int? =
            if (o == null || o.isNull(key)) null else o.optInt(key)

        /**
         * Parse one limit field: blank = unlimited (null), Persian/Arabic
         * digits are accepted, anything else invalid returns [INVALID]
         * instead of silently becoming unlimited.
         */
        const val INVALID = -1
        fun parseLimit(text: String): Int? {
            val normalized = normalizePersianDigits(text.trim())
            if (normalized.isEmpty()) return null
            if (normalized.length > 4 || !normalized.all { it in '0'..'9' }) return INVALID
            return normalized.toInt()
        }

        fun from(o: JSONObject?): PanelHwidSection = PanelHwidSection(
            enabled = o?.optBoolean("enabled", true) ?: true,
            forced = o?.optBoolean("forced", false) ?: false,
            requireHwidForManualSub = o?.optBoolean("require_hwid_for_manual_sub", false) ?: false,
            fallbackLimit = nullableInt(o, "fallback_limit"),
            minLimit = nullableInt(o, "min_limit"),
            maxLimit = nullableInt(o, "max_limit"),
            raw = o
        )
    }
}

/**
 * بخشِ `notification_settings` — کانالِ اعلان‌های پنل.
 *
 * `channels` (کانالِ هر موجودیت) عمداً اینجا نیست: در [toJson] از بخشِ خام کپی
 * می‌شود و دست‌نخورده می‌ماند. فیلترِ رویدادها (`notification_enable`) بخشِ
 * جداگانه‌ای است و در [PanelNotificationEnableSection] ویرایش می‌شود.
 */
data class PanelNotificationSection(
    val notifyTelegram: Boolean = false,
    val notifyDiscord: Boolean = false,
    val telegramApiToken: String = "",
    val telegramChatId: Long? = null,
    val telegramTopicId: Long? = null,
    val discordWebhookUrl: String = "",
    val maxRetries: Int = 3,
    /**
     * پنل توکن را برای ادمینِ غیرمالک ماسک می‌کند (`********`). در آن حالت مقدارِ
     * خالی در فرم یعنی «همان توکنِ قبلی را نگه دار»، نه «توکن را پاک کن»؛ وگرنه یک
     * ذخیرهٔ سادهٔ `max_retries` توکن را پاک می‌کرد و پنل با ۴۲۲ پاسخ می‌داد.
     * این پرچم فقط «ماسک‌شده‌بودنِ مقدارِ خام» است و گاردِ ذخیره در PanelApi
     * رویش سوار است؛ برای «اصلاً توکنی هست یا نه» [tokenStored] را ببین.
     */
    val tokenMasked: Boolean = false,
    /**
     * روی پنل توکنی ذخیره شده است (ماسک‌شده یا کامل). اپ توکنِ ذخیره‌شده را در
     * هیچ حالتی نمایش نمی‌دهد و وارد فرم نمی‌کند؛ فیلد خالی می‌ماند و ذخیره،
     * مقدارِ خام را دست‌نخورده نگه می‌دارد. پاک‌کردنِ عمدی فقط با [tokenCleared].
     */
    val tokenStored: Boolean = false,
    /** کاربر صریحاً خواسته توکنِ ذخیره‌شده پاک شود؛ در ذخیره `null` فرستاده می‌شود. */
    val tokenCleared: Boolean = false,
    val raw: JSONObject? = null
) {
    fun toJson(): JSONObject {
        val body = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        body.put("notify_telegram", notifyTelegram)
        body.put("notify_discord", notifyDiscord)
        val token = telegramApiToken.trim()
        if (tokenCleared) body.put("telegram_api_token", JSONObject.NULL)
        else if (token.isNotEmpty()) body.put("telegram_api_token", token)
        else if (!tokenStored) body.put("telegram_api_token", JSONObject.NULL)
        // توکنِ ذخیره‌شده + فیلدِ خالی: کلید از نسخهٔ خام دست‌نخورده می‌ماند.
        body.put("telegram_chat_id", telegramChatId ?: JSONObject.NULL)
        body.put("telegram_topic_id", telegramTopicId ?: JSONObject.NULL)
        body.put("discord_webhook_url", discordWebhookUrl.trim().ifBlank { JSONObject.NULL })
        body.put("max_retries", maxRetries)
        return body
    }

    fun validate(): String? {
        val token = telegramApiToken.trim()
        if (token.isNotEmpty() && !TELEGRAM_TOKEN.matches(token)) return PanelSettingsErrors.TELEGRAM_TOKEN
        if (notifyTelegram && token.isEmpty() && (!tokenStored || tokenCleared)) return PanelSettingsErrors.TELEGRAM_NEEDS_TOKEN
        if (notifyTelegram && telegramChatId == null) return PanelSettingsErrors.TELEGRAM_NEEDS_CHAT
        if (notifyDiscord && discordWebhookUrl.isBlank()) return PanelSettingsErrors.DISCORD_NEEDS_URL
        // پنل `max_retries` را `gt=1` می‌خواهد.
        if (maxRetries < 2) return PanelSettingsErrors.RETRIES_RANGE
        return null
    }

    companion object {
        /** `TELEGRAM_TOKEN_PATTERN` پنل. */
        val TELEGRAM_TOKEN = Regex("^\\d{8,12}:[A-Za-z0-9_-]{35}$")

        private fun nullableLong(o: JSONObject?, key: String): Long? =
            if (o == null || o.isNull(key)) null else o.optLong(key)

        /**
         * خواندنِ امنِ رشته از JSON: مقدارِ `null` جیسون در `optString` به رشتهٔ
         * `"null"` تبدیل می‌شود و همان وارد فرم می‌شد (باگِ وب‌هوکِ دیسکورد).
         */
        private fun jsonString(o: JSONObject?, key: String): String {
            if (o == null || o.isNull(key)) return ""
            return o.optString(key).takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        }

        fun from(o: JSONObject?): PanelNotificationSection {
            val storedToken = jsonString(o, "telegram_api_token")
            return PanelNotificationSection(
                notifyTelegram = o?.optBoolean("notify_telegram", false) ?: false,
                notifyDiscord = o?.optBoolean("notify_discord", false) ?: false,
                // توکنِ ذخیره‌شده (ماسک‌شده یا کامل) هرگز وارد فرم نمی‌شود؛ فقط
                // بودنش ثبت می‌شود تا ذخیرهٔ بعدی آن را دست‌نخورده نگه دارد.
                telegramApiToken = "",
                telegramChatId = nullableLong(o, "telegram_chat_id"),
                telegramTopicId = nullableLong(o, "telegram_topic_id"),
                discordWebhookUrl = jsonString(o, "discord_webhook_url"),
                maxRetries = o?.optInt("max_retries", 3) ?: 3,
                tokenMasked = storedToken.contains('*'),
                tokenStored = storedToken.isNotEmpty(),
                raw = o
            )
        }
    }
}

/**
 * بخشِ `notification_enable` — فیلترِ رویدادهای اعلان، به‌ازای هر موجودیت.
 *
 * کاتالوگِ رویدادها عینِ مدلِ پنل است (`app/models/notification_enable.py`).
 * رویداد یا موجودیتِ ناشناخته از نسخهٔ خام حفظ می‌شود و دست نمی‌خورد؛ مقدارِ
 * پیش‌فرضِ پنل برای همهٔ رویدادها `true` است.
 */
data class PanelNotificationEnableSection(
    val entities: Map<String, Map<String, Boolean>> = emptyMap(),
    val adminWarningPercentages: List<Int> = emptyList(),
    val raw: JSONObject? = null
) {
    fun isEnabled(entity: String, event: String): Boolean = entities[entity]?.get(event) ?: true

    fun withEvent(entity: String, event: String, enabled: Boolean): PanelNotificationEnableSection {
        val current = entities[entity] ?: EVENTS[entity]?.associateWith { true } ?: emptyMap()
        return copy(entities = entities + (entity to (current + (event to enabled))))
    }

    fun toJson(): JSONObject {
        val body = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        for ((entity, events) in ENTITIES) {
            val obj = body.optJSONObject(entity) ?: JSONObject()
            for (event in events) obj.put(event, isEnabled(entity, event))
            // Unknown/newer-panel events of a known entity round-trip too.
            entities[entity]?.forEach { (event, enabled) ->
                if (event !in events) obj.put(event, enabled)
            }
            if (entity == "admin") {
                obj.put("usage_limit_warning_percentages", JSONArray(adminWarningPercentages))
            }
            body.put(entity, obj)
        }
        // Entities this build does not know: preserved and toggleable
        // in the UI instead of invisible-but-kept.
        for ((entity, events) in entities) {
            if (entity in EVENTS) continue
            val obj = body.optJSONObject(entity) ?: JSONObject()
            events.forEach { (event, enabled) -> obj.put(event, enabled) }
            body.put(entity, obj)
        }
        return body
    }

    companion object {
        /** موجودیت‌ها و رویدادهایشان، به ترتیبِ نمایشِ پنل. */
        val ENTITIES: List<Pair<String, List<String>>> = listOf(
            "admin" to listOf("create", "modify", "delete", "reset_usage", "login", "usage_limit_warning"),
            "admin_role" to listOf("create", "modify", "delete"),
            "core" to listOf("create", "modify", "delete"),
            "group" to listOf("create", "modify", "delete"),
            "host" to listOf("create", "modify", "delete", "modify_hosts"),
            "node" to listOf("create", "modify", "delete", "connect", "recovered", "error", "limited", "reset_usage"),
            "user" to listOf(
                "create", "modify", "delete", "status_change", "reset_data_usage",
                "data_reset_by_next", "subscription_revoked"
            ),
            "user_template" to listOf("create", "modify", "delete")
        )
        val EVENTS: Map<String, List<String>> = ENTITIES.toMap()

        fun from(o: JSONObject?): PanelNotificationEnableSection {
            val known = ENTITIES.associate { (entity, events) ->
                val obj = o?.optJSONObject(entity)
                val catalog = events.associateWith { event -> obj?.optBoolean(event, true) ?: true }
                // Boolean keys beyond the catalog are newer-panel events:
                // keep them toggleable instead of hiding them.
                val extras = buildMap {
                    obj?.keys()?.forEach { key ->
                        if (key !in events && obj.opt(key) is Boolean) {
                            put(key, obj.optBoolean(key, true))
                        }
                    }
                }
                entity to (catalog + extras)
            }
            val unknownEntities = buildMap {
                o?.keys()?.forEach { entity ->
                    if (entity !in EVENTS) {
                        val obj = o.optJSONObject(entity) ?: return@forEach
                        val events = buildMap {
                            obj.keys().forEach { key ->
                                if (obj.opt(key) is Boolean) put(key, obj.optBoolean(key, true))
                            }
                        }
                        if (events.isNotEmpty()) put(entity, events)
                    }
                }
            }
            val entities = known + unknownEntities
            val percentages = mutableListOf<Int>()
            val arr = o?.optJSONObject("admin")?.optJSONArray("usage_limit_warning_percentages")
            if (arr != null) for (i in 0 until arr.length()) percentages += arr.optInt(i)
            return PanelNotificationEnableSection(entities, percentages, raw = o)
        }
    }
}

/**
 * بخشِ `telegram` — رباتِ تلگرامِ پنل (ورود و مینی‌اپ)، جدا از اعلانِ تلگرام.
 *
 * توکن و سکرتِ وبهوک راز هستند: مثلِ توکنِ اعلان، مقدارِ ذخیره‌شده هرگز وارد
 * فرم نمی‌شود؛ فیلدِ خالی یعنی «همان قبلی»، و پاک‌کردن فقط صریح و با پرچم است.
 */
data class PanelTelegramBotSection(
    val enable: Boolean = false,
    val token: String = "",
    val tokenStored: Boolean = false,
    val tokenCleared: Boolean = false,
    val webhookUrl: String = "",
    val webhookSecret: String = "",
    val secretStored: Boolean = false,
    val secretCleared: Boolean = false,
    val proxyUrl: String = "",
    val method: String = METHOD_WEBHOOK,
    val miniAppLogin: Boolean = true,
    val miniAppWebUrl: String = "",
    val forAdminsOnly: Boolean = true,
    val raw: JSONObject? = null
) {
    fun toJson(): JSONObject {
        val body = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        body.put("enable", enable)
        val newToken = token.trim()
        if (tokenCleared) body.put("token", JSONObject.NULL)
        else if (newToken.isNotEmpty()) body.put("token", newToken)
        else if (!tokenStored) body.put("token", JSONObject.NULL)
        body.put("webhook_url", webhookUrl.trim().ifBlank { JSONObject.NULL })
        val newSecret = webhookSecret.trim()
        if (secretCleared) body.put("webhook_secret", JSONObject.NULL)
        else if (newSecret.isNotEmpty()) body.put("webhook_secret", newSecret)
        else if (!secretStored) body.put("webhook_secret", JSONObject.NULL)
        body.put("proxy_url", proxyUrl.trim().ifBlank { JSONObject.NULL })
        body.put("method", method)
        body.put("mini_app_login", miniAppLogin)
        body.put("mini_app_web_url", miniAppWebUrl.trim().ifBlank { JSONObject.NULL })
        body.put("for_admins_only", forAdminsOnly)
        return body
    }

    /** آینهٔ اعتبارسنجیِ مدلِ `Telegram` پنل. */
    fun validate(): String? {
        val newToken = token.trim()
        if (newToken.isNotEmpty() && !PanelNotificationSection.TELEGRAM_TOKEN.matches(newToken)) {
            return PanelSettingsErrors.TELEGRAM_TOKEN
        }
        if (enable) {
            val hasToken = newToken.isNotEmpty() || (tokenStored && !tokenCleared)
            if (!hasToken) return PanelSettingsErrors.TELEGRAM_BOT_NEEDS_TOKEN
            if (method == METHOD_WEBHOOK) {
                if (webhookUrl.isBlank()) return PanelSettingsErrors.TELEGRAM_BOT_NEEDS_WEBHOOK
                val hasSecret = webhookSecret.isNotBlank() || (secretStored && !secretCleared)
                if (!hasSecret) return PanelSettingsErrors.TELEGRAM_BOT_NEEDS_WEBHOOK
            }
        }
        return null
    }

    companion object {
        const val METHOD_WEBHOOK = "webhook"
        const val METHOD_LONG_POLLING = "long-polling"

        private fun stored(o: JSONObject?, key: String): String {
            if (o == null || o.isNull(key)) return ""
            return o.optString(key).takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        }

        fun from(o: JSONObject?): PanelTelegramBotSection? {
            if (o == null) return null
            return PanelTelegramBotSection(
                enable = o.optBoolean("enable", false),
                tokenStored = stored(o, "token").isNotEmpty(),
                webhookUrl = stored(o, "webhook_url"),
                secretStored = stored(o, "webhook_secret").isNotEmpty(),
                proxyUrl = stored(o, "proxy_url"),
                method = stored(o, "method").ifBlank { METHOD_WEBHOOK },
                miniAppLogin = o.optBoolean("mini_app_login", true),
                miniAppWebUrl = stored(o, "mini_app_web_url"),
                forAdminsOnly = o.optBoolean("for_admins_only", true),
                raw = o
            )
        }
    }
}

/** یک مقصدِ وبهوکِ سیستمی؛ سکرتش فقط برای جایگزینی وارد فرم می‌شود. */
data class PanelWebhookEntry(
    val url: String = "",
    val secret: String = "",
    val secretStored: Boolean = false,
    // The stored secret travels with its own draft entry (stable identity),
    // never re-attached by list index: deleting an earlier entry must not
    // shift another entry's secret onto this one. Redacted from toString.
    val storedSecret: String = ""
) {
    override fun toString(): String =
        "PanelWebhookEntry(url=$url, secretStored=$secretStored)"
}

/**
 * بخشِ `webhook` — وبهوکِ سیستمیِ پنل (رویدادهای مصرف/انقضا به URLهای بیرونی).
 * سکرتِ ذخیره‌شدهٔ هر مقصد با خودِ همان ورودیِ پیش‌نویس سفر می‌کند
 * ([PanelWebhookEntry.storedSecret])، نه با اندیسِ فهرست.
 */
data class PanelWebhookSection(
    val enable: Boolean = false,
    val entries: List<PanelWebhookEntry> = emptyList(),
    val daysLeft: List<Int> = emptyList(),
    val usagePercent: List<Int> = emptyList(),
    val timeoutSeconds: Int = 10,
    val recurrentSeconds: Int = 60,
    val proxyUrl: String = "",
    val raw: JSONObject? = null
) {
    fun toJson(): JSONObject {
        val body = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        body.put("enable", enable)
        // Fallback for entries built without a carried secret: match raw
        // entries by URL (consuming duplicates in order), never by index.
        val rawByUrl = mutableMapOf<String, MutableList<String>>()
        val rawEntries = raw?.optJSONArray("webhooks")
        if (rawEntries != null) for (i in 0 until rawEntries.length()) {
            val item = rawEntries.optJSONObject(i) ?: continue
            val rawUrl = if (item.isNull("url")) "" else item.optString("url").trim()
            val rawSecret = if (item.isNull("secret")) "" else item.optString("secret")
            rawByUrl.getOrPut(rawUrl) { mutableListOf() }.add(rawSecret)
        }
        val array = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject().put("url", entry.url.trim())
            // Consume the URL match either way so duplicate URLs stay aligned.
            val rawMatch = rawByUrl[entry.url.trim()]?.let { queue ->
                if (queue.isEmpty()) "" else queue.removeAt(0)
            }.orEmpty()
            val carried = entry.storedSecret.ifBlank { rawMatch }
            val secret = entry.secret.trim().ifBlank { carried }
            obj.put("secret", secret.ifBlank { JSONObject.NULL })
            array.put(obj)
        }
        body.put("webhooks", array)
        body.put("days_left", JSONArray(daysLeft))
        body.put("usage_percent", JSONArray(usagePercent))
        body.put("timeout", timeoutSeconds)
        body.put("recurrent", recurrentSeconds)
        body.put("proxy_url", proxyUrl.trim().ifBlank { JSONObject.NULL })
        return body
    }

    /** آینهٔ اعتبارسنجیِ مدلِ `Webhook` پنل: فعال‌بودن حداقل یک مقصد می‌خواهد. */
    fun validate(): String? {
        if (timeoutSeconds <= 0 || recurrentSeconds <= 0) return PanelSettingsErrors.WEBHOOK_TIMING
        if (entries.any { it.url.isBlank() }) return PanelSettingsErrors.WEBHOOK_NEEDS_URL
        if (enable && entries.isEmpty()) return PanelSettingsErrors.WEBHOOK_NEEDS_ENTRY
        return null
    }

    companion object {
        fun from(o: JSONObject?): PanelWebhookSection? {
            if (o == null) return null
            val entries = mutableListOf<PanelWebhookEntry>()
            val arr = o.optJSONArray("webhooks")
            if (arr != null) for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val stored = if (item.isNull("secret")) "" else item.optString("secret")
                entries += PanelWebhookEntry(
                    url = if (item.isNull("url")) "" else item.optString("url"),
                    secretStored = stored.isNotBlank(),
                    storedSecret = stored
                )
            }
            fun ints(key: String): List<Int> {
                val list = mutableListOf<Int>()
                val values = o.optJSONArray(key)
                if (values != null) for (i in 0 until values.length()) list += values.optInt(i)
                return list
            }
            return PanelWebhookSection(
                enable = o.optBoolean("enable", false),
                entries = entries,
                daysLeft = ints("days_left"),
                usagePercent = ints("usage_percent"),
                timeoutSeconds = o.optInt("timeout", 10),
                recurrentSeconds = o.optInt("recurrent", 60),
                proxyUrl = if (o.isNull("proxy_url")) "" else o.optString("proxy_url"),
                raw = o
            )
        }
    }
}
