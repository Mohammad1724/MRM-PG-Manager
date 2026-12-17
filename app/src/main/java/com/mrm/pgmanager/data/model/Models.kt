package com.mrm.pgmanager.data.model

import androidx.compose.runtime.Immutable
import com.mrm.pgmanager.R

data class Session(val baseUrl: String, val token: String, val username: String) {
    /**
     * آیا «توکن» در واقع کلید API پنل است؟ (پیشوندِ `pg_key_`)
     * کلید API با هدرِ `X-Api-Key` فرستاده می‌شود و برخلافِ JWT (پیش‌فرض ۲۴ ساعته)
     * تا وقتی ادمین آن را باطل نکند معتبر می‌ماند — برای مانیتورینگِ پس‌زمینه ایده‌آل است.
     */
    val isApiKey: Boolean get() = token.startsWith(API_KEY_PREFIX)

    /**
     * Saved-account identity. The same admin name on the same panel can be
     * saved twice — once with a password (JWT) and once with an API key —
     * and those are different accounts with different lifetimes; keying by
     * (baseUrl, username) alone silently overwrote one with the other.
     */
    fun sameAccountAs(other: Session): Boolean =
        baseUrl == other.baseUrl && username == other.username && isApiKey == other.isApiKey

    companion object {
        const val API_KEY_PREFIX = "pg_key_"
    }
}

/** دامنهٔ یک مجوزِ کاربری در نقشِ ادمین — همان `PermissionScope` پنل. */
object PermissionScope {
    const val NONE = 0
    const val OWN = 1
    const val ALL = 2
}

/**
 * ادمینِ واردشده و مجوزهایش — پاسخِ `GET /api/admin`.
 *
 * `permissions` نگاشتِ `resource → action → scope` است؛ در پنل مقدارِ هر action یا
 * `true` (مجاز، بدون scope → اینجا [PermissionScope.ALL]) یا `{"scope": N}` است و
 * نبودنش یعنی ممنوع. مالک (`role.is_owner`) از همهٔ بررسی‌ها معاف است.
 */
data class AdminSelf(
    val id: Int,
    val username: String,
    val isOwner: Boolean = false,
    val roleName: String = "",
    val permissions: Map<String, Map<String, Int>> = emptyMap(),
    /** `role.access.require_template`: ساختِ کاربر فقط از روی قالب مجاز است. */
    val requireTemplate: Boolean = false,
    val allowedTemplateIds: List<Int>? = null,
    val allowedGroupIds: List<Int>? = null,
    val canUseResetStrategy: Boolean = true,
    val canUseNextPlan: Boolean = true,
    val maxUsers: Int? = null,
    val totalUsers: Int = 0
) {
    /** بیشترین scope مجاز برای `resource.action`؛ مالک همیشه [PermissionScope.ALL]. */
    fun scope(resource: String, action: String): Int =
        if (isOwner) PermissionScope.ALL else permissions[resource]?.get(action) ?: PermissionScope.NONE

    fun can(resource: String, action: String): Boolean = scope(resource, action) > PermissionScope.NONE
}

/**
 * `@Immutable`: به کامپایلرِ Compose قول می‌دهد این کلاس بعد از ساخت عوض
 * نمی‌شود (همهٔ فیلدها `val`اند و فهرست‌ها هم جای دیگری دست‌کاری نمی‌شوند).
 * بدونِ این، `List` فیلدها کلاس را «ناپایدار» می‌کرد و هر رفرشِ خودکار،
 * تمامِ کارت‌های فهرستِ کاربران را — حتی بدونِ تغییرِ داده — دوباره می‌ساخت.
 * حالا کارتِ هر کاربر فقط وقتی دوباره ساخته می‌شود که خودِ داده‌اش فرق کند.
 */
@Immutable
data class PanelUser(
    val id: Long,
    val username: String,
    val status: String,
    val usedTraffic: Long,
    val dataLimit: Long,
    val expire: String?,
    val createdAt: String?,
    /** Panel `edit_at`: last modify/template/next-plan activation; a witness, never proof alone. */
    val editAt: String? = null,
    val subUrl: String = "",
    val onlineAt: String? = null,
    val isOnline: Boolean = false,
    val note: String? = null,
    val hwidLimit: Int? = null,
    val groupIds: List<Int> = emptyList(),
    val groupNames: List<String> = emptyList(),
    /** مصرفِ کل از ابتدا — با ریستِ مصرف صفر نمی‌شود. */
    val lifetimeUsedTraffic: Long = 0L,
    /** ادمینِ مالکِ کاربر (در پنل‌های چندادمینی). */
    val ownerAdmin: String? = null,
    /** پلنی که پس از تمام‌شدنِ پلنِ فعلی خودکار اعمال می‌شود. */
    val nextPlan: NextPlan? = null,
    /** فقط برای `on_hold`: مدت اعتبار (ثانیه) که با اولین اتصال کاربر شروع می‌شود. */
    val onHoldExpireDuration: Long? = null,
    /** فقط برای `on_hold`: اگر تا این زمان وصل نشود، پنل خودش فعالش می‌کند (اختیاری). */
    val onHoldTimeout: String? = null,
    /**
     * راهبردِ ریستِ مصرف (`no_reset`/`day`/`week`/`month`/`year`) — همان چیزی که
     * پنل در پاسخ می‌دهد؛ null یعنی پنل چیزی نفرستاده. ویرایشگر از همین پیش‌پر
     * می‌شود تا ذخیرهٔ یک ویرایشِ ساده راهبردِ کاربر را بی‌صدا به no_reset برنگرداند.
     */
    val dataLimitResetStrategy: String? = null,
    /** Auto-delete offset; null inherits the panel setting, a negative value disables cleanup. */
    val autoDeleteDays: Int? = null,
    /**
     * تعداد دستگاه‌های ثبت‌شده (HWID) — از **PasarGuard v5.5** در پاسخِ `/api/users`
     * به‌صورتِ `hwid_count` می‌آید.
     *
     * `null` یعنی پنل عدد را نداده است (نسخهٔ قدیمی‌تر، یا نقشِ بدونِ مجوزِ
     * `hwids.read`) — در این حالت هیچ بجی نشان داده نمی‌شود؛ عددِ صفر معنا‌دار است
     * («دستگاهی ثبت نشده») و از `null` جدا نگه داشته می‌شود.
     */
    val hwidCount: Int? = null
) {
    /** مدت اعتبارِ on_hold به روز (گِرد به بالا)؛ null اگر کاربر on_hold نیست. */
    val onHoldDays: Int?
        get() = onHoldExpireDuration?.takeIf { status == "on_hold" && it > 0 }
            ?.let { ((it + 86_399L) / 86_400L).toInt() }
}

/**
 * Explicit local record of a period this app started (reset time, template
 * apply, or an editor renewal that moved expiry forward). The panel has no
 * total-duration field, so this is the only first-class local witness; it is
 * invalidated whenever the live expiry/limit no longer matches it.
 */
data class UserPeriodRecord(
    val start: String,
    val totalDays: Int,
    val expectedExpire: String,
    val dataLimit: Long
)

/**
 * ادمینِ پنل — برای بخشِ «ادمین‌ها» در داشبورد.
 * فقط ادمینی که دسترسیِ `admins:read` دارد می‌تواند این فهرست را بگیرد؛
 * برای بقیه پنل ۴۰۳ برمی‌گرداند و بخش پنهان می‌شود.
 */
data class PanelAdmin(
    val id: Int,
    val username: String,
    val totalUsers: Int = 0,
    val usedTraffic: Long = 0L,
    val dataLimit: Long? = null,
    val status: String = "active",
    val isOwner: Boolean = false,
    /** نامِ نقش (`role.name`) — پنل آن را درونِ همان آبجکتِ `role` می‌دهد. */
    val roleName: String = "",
    /**
     * `is_disabled` / `is_limited` فیلدهای محاسبه‌شدهٔ پنل‌اند.
     *
     * چرا از `status` تنها کافی نیست: `status` فقط `active | disabled | limited`
     * است، ولی پنل این دو پرچم را جدا هم می‌فرستد و بعضی نسخه‌ها یکی را
     * به‌روز نمی‌کنند؛ خواندنِ پرچم‌ها همان چیزی است که خودِ پنل در احرازِ
     * هویت بررسی می‌کند (ادمینِ `disabled` حتی با رمزِ درست ۴۰۳ می‌گیرد).
     */
    val isDisabled: Boolean = false,
    val isLimited: Boolean = false,
    /** `role.id` — برای پر کردنِ انتخاب‌گرِ نقش در ویرایشگر. */
    val roleId: Int? = null,
    val telegramId: Long? = null,
    val discordWebhook: String = "",
    val note: String = "",
    val profileTitle: String = "",
    val supportUrl: String = "",
    val subDomain: String = "",
    /** `sub_template` — مسیر قالب صفحهٔ اشتراکِ کاربران این ادمین؛ خالی یعنی قالب سراسری. */
    val subTemplate: String = "",
    /** `custom_variables` — بازنویسی متغیرهای سفارشی سراسری برای کاربران این ادمین. */
    val customVariables: List<PanelCustomVariable> = emptyList(),
    /** `notification_enable` — هفت پرچم اعلان کاربر (`UserNotificationEnable`). */
    val notificationEnable: AdminNotificationToggles = AdminNotificationToggles(),
    /** `permission_overrides` — سقف‌های اختصاصی ادمین روی محدودیت‌های نقش. */
    val permissionOverrides: PanelRoleLimits = PanelRoleLimits(),
    /** JSON خامِ ادمین — ویرایشگر از همین شروع می‌کند تا کلیدهای ناشناخته دست نخورند. */
    val rawJson: String? = null
)

/**
 * یک نقشِ ادمین — `GET /api/admin-roles` (مجوزِ `admin_roles.read`).
 *
 * نگاشتِ [permissions] همان `resource → action → scope` است که پنل برای
 * تصمیم‌گیری استفاده می‌کند ([PermissionScope]): نبودنِ یک action یعنی ممنوع،
 * `1` یعنی «فقط کاربرانِ خودش» و `2` یعنی «همه». داشتنِ همین جدول در اپ دو
 * کار می‌کند: ادمین می‌فهمد چرا یک دکمه برای همکارش پنهان است، و می‌شود
 * نقش‌ها را بدونِ باز کردنِ پنلِ وب مقایسه کرد.
 */
/** `limits` نقش — همه اختیاری؛ `null` یعنی «بدونِ سقف/ارث‌بری از پیش‌فرض». زمان‌ها ثانیه ذخیره می‌شوند. */
data class PanelRoleLimits(
    val maxUsers: Int? = null,
    val dataLimitMin: Long? = null,
    val dataLimitMax: Long? = null,
    val expireMin: Long? = null,
    val expireMax: Long? = null,
    val minHwidPerUser: Int? = null,
    val maxHwidPerUser: Int? = null,
    val onHoldTimeoutMin: Long? = null,
    val onHoldTimeoutMax: Long? = null
)

/** `features` نقش — پرچم‌های قابلیت. */
data class PanelRoleFeatures(
    val canUseResetStrategy: Boolean = true,
    val canUseNextPlan: Boolean = true
)

/** `access` نقش — قالب/گروهِ مجاز؛ فهرستِ `null` یعنی «همه مجازند». */
data class PanelRoleAccess(
    val requireTemplate: Boolean = false,
    val allowedTemplateIds: List<Int>? = null,
    val allowedGroupIds: List<Int>? = null
)

/** `hwid` نقش — حالت (`disabled` | `use_global` | `override`) به‌همراهِ سقف‌های HWID. */
data class PanelRoleHwid(
    val mode: String = "use_global",
    val enabled: Boolean = true,
    val forced: Boolean = false,
    val requireHwidForManualSub: Boolean = false,
    val fallbackLimit: Int? = null,
    val minLimit: Int? = null,
    val maxLimit: Int? = null
)

data class PanelAdminRole(
    val id: Int,
    val name: String,
    val isOwner: Boolean = false,
    val createdAt: String? = null,
    val permissions: Map<String, Map<String, Int>> = emptyMap(),
    /** `limits.max_users` — سقفِ کاربرانِ این نقش، `null` یعنی بی‌سقف. */
    val maxUsers: Int? = null,
    /** `hwid.mode` — `disabled` | `use_global` | `override` (نقش‌ها می‌توانند سراسری را رد کنند). */
    val hwidMode: String? = null,
    val limits: PanelRoleLimits = PanelRoleLimits(),
    val features: PanelRoleFeatures = PanelRoleFeatures(),
    val access: PanelRoleAccess = PanelRoleAccess(),
    val hwid: PanelRoleHwid = PanelRoleHwid(),
    val disabledWhenLimited: Boolean = false,
    val disconnectUsersWhenLimited: Boolean = true,
    val disconnectUsersWhenDisabled: Boolean = true,
    /** JSON خامِ نقش — ویرایشگر از همین شروع می‌کند تا کلیدهای ناشناخته دست نخورند. */
    val rawJson: String? = null
) {
    /** شمارِ اکشن‌های مجاز — برای خلاصهٔ ردیف، بدونِ باز کردنِ جزئیات. */
    val allowedActionCount: Int get() = permissions.values.sumOf { it.size }
}

/** پاسخِ فهرستِ نقش‌ها؛ `total` کلِ رکوردهای پنل است نه فقط همین صفحه. */
data class AdminRoleList(val roles: List<PanelAdminRole>, val total: Int)

/** Admin list plus the panel total, so a capped/incomplete list is never silent. */
data class AdminList(val admins: List<PanelAdmin>, val total: Int)

data class SystemStats(
    val uptimeSeconds: Long = 0L,
    val memTotal: Long = 0L,
    val memUsed: Long = 0L,
    val diskTotal: Long = 0L,
    val diskUsed: Long = 0L,
    val cpuCores: Int = 0,
    val cpuUsage: Float = 0f,
    val totalUsers: Int = 0,
    val onlineUsers: Int = 0,
    val activeUsers: Int = 0,
    val expiredUsers: Int = 0,
    val limitedUsers: Int = 0,
    val disabledUsers: Int = 0,
    val onHoldUsers: Int = 0,
    val incomingBandwidth: Long = 0L,
    val outgoingBandwidth: Long = 0L,
    /** نسخهٔ پنل (`version` در `GET /api/system`) — برای نمایش در تنظیمات و عیب‌یابی. */
    val version: String = ""
)

data class TrafficPoint(val timestamp: String, val totalTraffic: Long)

/**
 * پاسخِ `GET /api/users/counts/{metric}`: سریِ زمانی + فیلدِ بالاسطحیِ
 * `count_during_period` پنل (همان عددی که پنل زیر برچسبِ «Count During
 * Period» نشان می‌دهد). null یعنی پنل این فیلد را نفرستاده؛ در آن حالت
 * نباید قلهٔ سری جای آن عدد جا زده شود.
 */
data class UserCountMetricResult(
    val points: List<TrafficPoint>,
    val countDuringPeriod: Long?
)

/** یک نقطهٔ نمودارِ ترافیکِ نود — `NodeUsageStat` پنل (uplink/downlink جدا). */
data class NodeTrafficPoint(val timestamp: String, val uplink: Long, val downlink: Long) {
    val total: Long get() = uplink + downlink
}

/**
 * ترافیکِ یک نود در بازهٔ انتخابی — از `GET /api/node/usage?group_by_node=true`.
 * برخلافِ `/api/users/usage` که فقط مصرفِ کاربران را می‌شمارد، این همان چیزی است که
 * خودِ نود گزارش کرده (شاملِ سربارِ پروتکل). نودِ شمارهٔ 0 یعنی «نامشخص» (رکوردهای بدونِ نود).
 */
data class NodeUsage(val nodeId: Int, val points: List<NodeTrafficPoint>) {
    val uplink: Long get() = points.sumOf { it.uplink }
    val downlink: Long get() = points.sumOf { it.downlink }
    val total: Long get() = uplink + downlink

    companion object {
        /** جمعِ چند نود روی محورِ زمان — برای نمودارِ کلی. */
        fun merge(usage: List<NodeUsage>): List<TrafficPoint> {
            val totals = sortedMapOf<String, Long>()
            usage.forEach { node -> node.points.forEach { p -> totals[p.timestamp] = (totals[p.timestamp] ?: 0L) + p.total } }
            return totals.map { TrafficPoint(it.key, it.value) }
        }
    }
}

/**
 * ارجاعِ سبک به یک کاربر — پاسخِ `GET /api/users/simple` (فقط `id` و `username`).
 *
 * چرا جدا از [PanelUser]: این اندپوینت برای «پیدا کردنِ یک نام» ساخته شده
 * (مثلاً یافتنِ کاربرِ بدهکار در ورکر پس‌زمینه) و پنل عمداً هیچ فیلدِ سنگینی
 * برنمی‌گرداند؛ مدلِ سنگین‌تر فقط پارسِ بی‌مصرف بود.
 */
data class UserRef(val id: Long, val username: String)

/**
 * پیش‌نمایشِ منجمدِ پاک‌سازی: نام‌هایی که کاربر دیده و شناسه‌های دقیقِ همان‌ها.
 *
 * حذف فقط با همین شناسه‌ها انجام می‌شود، نه با ارزیابیِ دوبارهٔ هدف در پنل
 * (`DELETE /api/users/expired`) — وگرنه کاربری که بین پیش‌نمایش و تأیید
 * منقضی/محدود شده بی‌آنکه دیده شود حذف می‌شد.
 */
data class CleanupPreview(val names: List<String>, val ids: List<Long>)

/**
 * تنظیماتِ عمومیِ پنل — `GET /api/settings/general` (مجوزِ `settings.read_general`).
 *
 * تنها فیلدی که اپ لازم دارد `on_hold_timeout_action` است: از **PasarGuard v5.5**
 * پنل هنگامِ پایانِ مهلتِ کاربرِ on_hold خودش یکی از سه کار را می‌کند
 * (`activate` / `disable` / `delete`). متنِ راهنمای فرمِ کاربر باید همان را بگوید،
 * وگرنه ادمین فکر می‌کند پنل همیشه «فعال» می‌کند.
 */
data class PanelGeneralSettings(
    val defaultMethod: String = "",
    val onHoldTimeoutAction: String = OnHoldAction.ACTIVATE
)

/** مقادیرِ مجازِ `on_hold_timeout_action` در پنل (`OnHoldTimeoutAction`). */
object OnHoldAction {
    const val ACTIVATE = "activate"
    const val DISABLE = "disable"
    const val DELETE = "delete"
}

data class Group(val id: Int, val name: String)

/**
 * گروهِ کامل — برای صفحهٔ مدیریت گروه‌ها.
 * `Group` سبک (id+name) دست‌نخورده می‌ماند چون در انتخابگرِ گروهِ کاربران استفاده می‌شود.
 * پنل نام را بین ۳ تا ۶۴ کاراکتر می‌پذیرد و برای ساخت، حداقل یک inbound tag لازم است.
 */
data class GroupDetail(
    val id: Int,
    val name: String,
    val inboundTags: List<String> = emptyList(),
    val isDisabled: Boolean = false,
    val totalUsers: Int = 0
) {
    companion object {
        const val NAME_MIN = 3
        const val NAME_MAX = 64
    }
}

/** نتیجهٔ اعتبارسنجیِ فرمِ گروه — پیام خطا یا null اگر معتبر باشد. */
/**
 * قواعدِ نامِ کاربری — عیناً `UsernameValidatorMixin.validate_username` پنل:
 * ۳ تا ۱۲۸ کاراکتر، فقط `a-z A-Z 0-9 - _ @ .`، بدونِ دو کاراکترِ خاصِ پشتِ‌سرِ‌هم.
 * بررسیِ محلی فقط برای بازخوردِ فوری است؛ حرفِ آخر را پنل می‌زند (۴۲۲).
 */
object UsernameValidation {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 128
    const val ERR_LENGTH = "username_length"
    const val ERR_CHARS = "username_chars"
    const val ERR_CONSECUTIVE = "username_consecutive"

    private val allowed = Regex("^[a-zA-Z0-9\\-_@.]+$")
    private val consecutiveSpecials = Regex("[\\-_@.]{2,}")

    /** کلیدِ خطا یا null اگر معتبر باشد. */
    fun validate(raw: String): String? {
        val username = raw.trim()
        if (username.length !in MIN_LENGTH..MAX_LENGTH) return ERR_LENGTH
        if (!allowed.matches(username)) return ERR_CHARS
        if (consecutiveSpecials.containsMatchIn(username)) return ERR_CONSECUTIVE
        return null
    }

    fun isValid(raw: String): Boolean = validate(raw) == null
}

object GroupValidation {
    /** کلیدهای خطا؛ ترجمه در لایهٔ UI انجام می‌شود تا منطق قابل تست بماند. */
    const val ERR_NAME_SHORT = "name_short"
    const val ERR_NAME_LONG = "name_long"
    const val ERR_NO_INBOUND = "no_inbound"

    /** نامِ گروه را طبق قواعدِ پنل بررسی می‌کند (۳..۶۴ کاراکتر پس از trim). */
    fun validateName(raw: String): String? {
        val name = raw.trim()
        return when {
            name.length < GroupDetail.NAME_MIN -> ERR_NAME_SHORT
            name.length > GroupDetail.NAME_MAX -> ERR_NAME_LONG
            else -> null
        }
    }

    /** هنگام ساخت، پنل حداقل یک inbound tag می‌خواهد (GroupCreate). */
    fun validateInbounds(tags: List<String>, isCreate: Boolean): String? =
        if (isCreate && tags.isEmpty()) ERR_NO_INBOUND else null

    /** اعتبارسنجی کاملِ فرم؛ اولین خطا برگردانده می‌شود. */
    fun validate(name: String, tags: List<String>, isCreate: Boolean): String? =
        validateName(name) ?: validateInbounds(tags, isCreate)
}

/** نودِ پنل — برای فیلترِ نمودارهای آمار. */
/**
 * نودِ پنل.
 *
 * `status` یکی از مقادیرِ پنل است: connected / connecting / error / disabled /
 * limited. رشته نگه داشته شده تا اگر پنل حالتِ تازه‌ای اضافه کرد، اپ نترکد.
 */
data class PanelNode(
    val id: Int,
    val name: String,
    val address: String = "",
    val status: String = "",
    val message: String? = null,
    val xrayVersion: String? = null,
    val nodeVersion: String? = null,
    /**
     * ترتیبِ نمایش در پنل (v5.5+، `sort_order`). پنل نودها را با همین عدد مرتب
     * می‌کند و `PUT /api/nodes/order` عوضش می‌کند؛ اپ هم همان ترتیب را نشان
     * می‌دهد تا فهرستِ نودها با پنل یکی بماند. پیش‌فرض `0` = ترتیبِ خودِ پاسخ.
     */
    val sortOrder: Int = 0,
    val uplink: Long = 0L,
    val downlink: Long = 0L,
    /** سقفِ مصرفِ نود (بایت)؛ ۰ یعنی نامحدود — برای ستونِ «مصرف» پنل. */
    val dataLimit: Long = 0L,
    /** کورِ متصل (`core_config_id`)؛ برای فیلترِ کور و نمایشِ نامِ کور. */
    val coreConfigId: Int? = null,
    /** مصرفِ کلِ عمرِ نود (از `lifetime_uplink/downlink` پاسخِ پنل). */
    val lifetimeUplink: Long = 0L,
    val lifetimeDownlink: Long = 0L
) {
    val isConnected: Boolean get() = status == "connected"
    val isDisabled: Boolean get() = status == "disabled"
}

/** نتیجهٔ اسکنِ یک هدفِ Reality — `POST /api/core/reality-scan` (مدلِ `RealityScanResult` پنل). */
data class RealityScanResult(
    val target: String,
    val host: String = "",
    val ip: String? = null,
    val port: Int = 443,
    val sni: String? = null,
    val sniDiscovered: Boolean = false,
    val feasible: Boolean = false,
    val tls13: Boolean = false,
    val tlsVersion: String? = null,
    val h2: Boolean = false,
    val alpn: String? = null,
    val x25519: Boolean? = null,
    val postQuantum: Boolean? = null,
    val curve: String? = null,
    val h3: Boolean = false,
    val certValid: Boolean = false,
    val certSubject: String? = null,
    val certIssuer: String? = null,
    val notAfter: String? = null,
    val serverNames: List<String> = emptyList(),
    val latencyMs: Int? = null,
    val reason: String? = null
)

/** آمارِ لحظه‌ایِ یک نود — `GET /api/nodes/realtime_stats`. */
data class NodeRealtime(
    val memTotal: Long = 0L,
    val memUsed: Long = 0L,
    val cpuCores: Int = 0,
    val cpuUsage: Float = 0f,
    val incomingSpeed: Long = 0L,
    val outgoingSpeed: Long = 0L,
    val uptimeSeconds: Long = 0L
)

/** یک دستگاهِ ثبت‌شدهٔ کاربر (HWID). */
/** یک IPِ فعالِ کاربر روی یک نود — `GET /api/node/online_stats/{user_id}/ip` (پاسخِ `UserIPListAll`). */
data class OnlineIp(val nodeId: Int, val ip: String, val connections: Int)

/** یک بارِ گرفتنِ لینکِ اشتراک — `UserSubscriptionUpdateSchema` پنل. */
data class SubUpdate(val createdAt: String, val userAgent: String, val ip: String? = null, val hwid: String? = null) {
    /** نامِ کوتاهِ کلاینت از روی user-agent (قبل از اسلش/فاصله). */
    val client: String
        get() = userAgent.trim().substringBefore('/').substringBefore(' ').ifBlank { userAgent.trim() }
}

/** فهرستِ صفحه‌بندی‌شدهٔ به‌روزرسانی‌های اشتراک؛ `count` کلِ رکوردهاست نه فقط همین صفحه. */
data class SubUpdateList(val updates: List<SubUpdate>, val count: Int)

data class UserDevice(
    val id: Int,
    val hwid: String,
    val deviceOs: String? = null,
    val osVersion: String? = null,
    val deviceModel: String? = null,
    val createdAt: String? = null,
    val lastUsedAt: String? = null
)

/**
 * «پلنِ بعدی» — وقتی حجم یا زمانِ کاربر تمام شود، پنل خودش این پلن را اعمال
 * می‌کند. یا از روی یک قالب، یا با حجم/مدتِ دستی.
 */
data class NextPlan(
    val templateId: Int? = null,
    val dataLimit: Long? = null,
    val expireSeconds: Long? = null,
    val addRemainingTraffic: Boolean = false
)

/** نتیجهٔ ساخت گروهیِ سمت‌سرور. */
data class BulkCreateResult(val created: Int, val subscriptionUrls: List<String> = emptyList())

/**
 * بازهٔ زمانیِ نمودارهای آمار.
 * `period` باید یکی از مقادیرِ مجازِ پنل باشد: minute | hour | day | month
 */
enum class StatsRange(
    val label: String,
    val period: String,
    private val seconds: Long,
    @androidx.annotation.StringRes val labelRes: Int
) {
    LAST_1H("1h", "minute", 3_600L, R.string.chart_range_1h),
    LAST_6H("6h", "hour", 21_600L, R.string.chart_range_6h),
    LAST_24H("24h", "hour", 86_400L, R.string.chart_range_24h),
    LAST_3D("3d", "hour", 259_200L, R.string.chart_range_3d),
    LAST_7D("7d", "day", 604_800L, R.string.chart_range_7d),
    LAST_30D("30d", "day", 2_592_000L, R.string.chart_range_30d);

    /**
     * بازهٔ `[start, end]` به‌صورت ISO-8601 با offsetِ منطقهٔ زمانیِ دستگاه،
     * هر دو از یک لحظه و یک منطقه ساخته می‌شوند.
     *
     * `end` حتماً باید همراهِ `start` فرستاده شود: پنل اگر `end` نگیرد خودش
     * «الآن UTC» می‌گذارد و بعد در `validate_dates` چون timezoneِ شروع
     * (مثلاً `+03:30` تهران) با UTC یکی نیست، کل درخواست را با ۴۰۰
     * «Start and end dates must have the same timezone» رد می‌کند — همین
     * باعث می‌شد همهٔ نمودارهای آمار «Something went wrong» نشان بدهند.
     * برای همین این تابع فقط جفت برمی‌گرداند و شروعِ تنها اصلاً ساخته نمی‌شود.
     *
     * هر دو کران offsetِ لحظهٔ `now` را دارند (نه offsetِ تاریخیِ لحظهٔ شروع):
     * اگر بازه از مرزِ DST بگذرد offsetِ شروع و پایانِ محلی فرق می‌کند و پنل
     * باز هم رد می‌کند. حساب در offsetِ ثابتِ فعلی انجام می‌شود؛ پنل هم سطل‌ها
     * را با همان offset می‌سازد، پس مرزِ سطل‌ها دقیقاً روی ساعتِ دیواریِ فعلی
     * می‌نشیند.
     *
     * پنل سطل‌های کاملِ [period] را برمی‌گرداند و سطلی که شروعش پیش از
     * `start` باشد حذف می‌شود؛ پس شروعِ خامِ «الآن منهای بازه» (UTC) سطلِ
     * اول را می‌انداخت و مثلاً «۷ روز» عملاً کمتر از هفت روز می‌شد، با
     * مرزهای UTC به‌جای مرزِ روزِ محلی (تهران). شروع به ابتدای سطلِ
     * محلیِ حاویِ (الآن − بازه) گرد می‌شود تا بازهٔ کامل پوشش داده شود
     * و سطل‌ها روی مرزِ محلی بنشینند. چون شروع حداکثر «الآن − بازه» است و
     * پایان خودِ الآن، همیشه `end > start` برقرار است.
     */
    fun startEndIso(
        now: java.time.Instant = java.time.Instant.now(),
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): Pair<String, String> {
        val end = now.atZone(zone).toOffsetDateTime()
            .truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
        val rawStart = now.minusSeconds(seconds).atOffset(end.offset)
        val start = when (period) {
            "minute" -> rawStart.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
            "hour" -> rawStart.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
            else -> rawStart.toLocalDate().atStartOfDay().atOffset(end.offset)
        }
        val formatter = java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME
        return start.format(formatter) to end.format(formatter)
    }
}

/** متریکِ نمودار «تعداد کاربران» — مطابق `UserCountMetric` در پنل. */
enum class CountMetric(val apiName: String, @androidx.annotation.StringRes val labelRes: Int) {
    ONLINE("online", R.string.metric_online),
    EXPIRED("expired", R.string.metric_expired),
    LIMITED("limited", R.string.metric_limited)
}
data class UserTemplateItem(
    val id: Int,
    val name: String,
    val dataLimit: Long? = null,
    /** مدت انقضای تمپلت بر حسب ثانیه */
    val expireDuration: Long? = null,
    /** سقفِ تعداد دستگاه (HWID). null یعنی نامحدود. */
    val hwidLimit: Int? = null,
    /** پیشوندِ نامِ کاربری که پنل هنگام ساخت اضافه می‌کند. */
    val usernamePrefix: String? = null,
    /** پسوندِ نامِ کاربری. */
    val usernameSuffix: String? = null,
    /** گروه‌هایی که کاربرِ ساخته‌شده از این تمپلت به آن‌ها می‌پیوندد. */
    val groupIds: List<Int> = emptyList(),
    /** وضعیتِ اولیهٔ کاربر: active یا on_hold. */
    val status: String? = null,
    /** استراتژیِ ریستِ حجم: no_reset / day / week / month / year. */
    val dataLimitResetStrategy: String = TemplateOptions.RESET_NO_RESET,
    /** مهلتِ فعال‌سازی برای وضعیتِ on_hold، بر حسب ثانیه. */
    val onHoldTimeout: Long? = null,
    /** ریستِ مصرف هنگام اعمالِ تمپلت. */
    val resetUsages: Boolean? = null,
    val isDisabled: Boolean? = null,
    /** روشِ رمزنگاریِ Shadowsocks در extra_settings. */
    val ssMethod: String? = null,
    /**
     * False for `read_simple` picker entries (id+name only): their null
     * limit/duration means "unknown", not "unlimited". Pickers must not
     * present those nulls as the template's real values.
     */
    val detailsKnown: Boolean = true
) {
    companion object {
        const val NAME_MAX = 64
        /** پنل `max_length=20` روی پیشوند و پسوند می‌گذارد. */
        const val AFFIX_MAX = 20
        /** سقفِ expire_duration در پنل (MAX_ON_HOLD_EXPIRE_DURATION_SECONDS). */
        const val MAX_EXPIRE_SECONDS = 2_147_483_647L
    }
}

/**
 * مقادیرِ مجازِ enumهای تمپلت — دقیقاً مطابقِ پنل.
 * رشته‌ای نگه داشته شده‌اند تا افزوده‌شدنِ مقدارِ جدید در پنل باعثِ crash نشود.
 */
object TemplateOptions {
    const val STATUS_ACTIVE = "active"
    const val STATUS_ON_HOLD = "on_hold"
    val STATUSES = listOf(STATUS_ACTIVE, STATUS_ON_HOLD)

    const val RESET_NO_RESET = "no_reset"
    val RESET_STRATEGIES = listOf(RESET_NO_RESET, "day", "week", "month", "year")

    val SS_METHODS = listOf(
        "aes-128-gcm",
        "aes-256-gcm",
        "chacha20-ietf-poly1305",
        "xchacha20-poly1305"
    )
}

/**
 * اعتبارسنجیِ فرمِ تمپلت — آینهٔ قواعدِ پنل (`app/models/user_template.py`
 * و `UserValidator.validate_username`). کلیدِ خطا برمی‌گرداند؛ ترجمه در UI.
 */
object TemplateValidation {
    const val ERR_NAME_EMPTY = "tpl_name_empty"
    const val ERR_NAME_LONG = "tpl_name_long"
    const val ERR_NO_GROUP = "tpl_no_group"
    const val ERR_AFFIX_LONG = "tpl_affix_long"
    const val ERR_AFFIX_CHARS = "tpl_affix_chars"
    const val ERR_AFFIX_CONSECUTIVE = "tpl_affix_consecutive"
    const val ERR_EXPIRE_RANGE = "tpl_expire_range"
    const val ERR_DATA_NEGATIVE = "tpl_data_negative"
    const val ERR_ON_HOLD_NO_DURATION = "tpl_on_hold_no_duration"

    /** پنل نامِ خالی را رد می‌کند و ستونِ دیتابیس `String(64)` است. */
    fun validateName(raw: String): String? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> ERR_NAME_EMPTY
            name.length > UserTemplateItem.NAME_MAX -> ERR_NAME_LONG
            else -> null
        }
    }

    /**
     * پیشوند/پسوندِ نامِ کاربری. پنل با `len_check=false, accept_null=true`
     * صدا می‌زند: خالی مجاز است، ولی اگر مقدار داشته باشد باید
     * `^[a-zA-Z0-9-_@.]+$` باشد و دو کاراکترِ خاصِ پشت‌سرهم نداشته باشد.
     */
    fun validateAffix(raw: String?): String? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return null
        if (v.length > UserTemplateItem.AFFIX_MAX) return ERR_AFFIX_LONG
        if (!v.all { it.isLetterOrDigit() && it.code < 128 || it in "-_@." }) return ERR_AFFIX_CHARS
        val special = "-_@."
        for (i in 0 until v.length - 1) {
            if (v[i] in special && v[i + 1] in special) return ERR_AFFIX_CONSECUTIVE
        }
        return null
    }

    /**
     * At least one group is always required: on create the panel demands it
     * (`ListValidator.not_null_list`), and on modify it cannot clear groups
     * either — `modify_user_template` applies `group_ids` only when truthy,
     * so an empty list would silently keep the old groups.
     */
    fun validateGroups(groupIds: List<Int>): String? =
        if (groupIds.isEmpty()) ERR_NO_GROUP else null

    /** `expire_duration` باید بینِ ۰ و MAX باشد. */
    fun validateExpire(seconds: Long?): String? {
        if (seconds == null) return null
        return if (seconds < 0 || seconds > UserTemplateItem.MAX_EXPIRE_SECONDS) ERR_EXPIRE_RANGE else null
    }

    /** `data_limit` باید ≥ ۰ باشد. */
    fun validateDataLimit(bytes: Long?): String? {
        if (bytes == null) return null
        return if (bytes < 0) ERR_DATA_NEGATIVE else null
    }

    /**
     * Full form validation. Groups are required on create AND edit (the
     * panel cannot clear them, see [validateGroups]). An on_hold template
     * must carry a positive validity period: the panel's status validator
     * rejects on_hold with a missing/zero expire_duration (422), so the
     * form blocks it instead of surfacing a raw server error.
     */
    fun validateAll(
        name: String,
        groupIds: List<Int>,
        prefix: String?,
        suffix: String?,
        dataLimit: Long?,
        expireSeconds: Long?,
        requireGroup: Boolean = true,
        status: String? = null
    ): String? = validateName(name)
        ?: (if (requireGroup) validateGroups(groupIds) else null)
        ?: validateAffix(prefix)
        ?: validateAffix(suffix)
        ?: validateDataLimit(dataLimit)
        ?: validateExpire(expireSeconds)
        ?: if (status == TemplateOptions.STATUS_ON_HOLD &&
            (expireSeconds == null || expireSeconds <= 0L)
        ) ERR_ON_HOLD_NO_DURATION else null
}

/**
 * فیلترهای فهرستِ کاربران.
 *
 * پنج‌تای اول را **پنل** فیلتر می‌کند (`status` روی `/api/users`)، پس فقط همان
 * کاربرها از شبکه می‌آیند. دوتای آخر مفهومِ محلی‌اند: «نزدیک به سقف» با درصدِ
 * دلخواهِ کاربر حساب می‌شود و «بدهکار» اصلاً در پنل وجود ندارد؛ برای آن دو،
 * فهرستِ کامل گرفته و در گوشی فیلتر می‌شود.
 */
enum class UserFilter(val panelStatus: String?, private val local: Boolean = false) {
    ALL(null),
    ACTIVE("active"),
    /** کاربرانِ آنلاین — پنل خودش با `online=true` (پنجرهٔ ۲ دقیقه‌ای) فیلتر می‌کند. */
    ONLINE(null),
    EXPIRED("expired"),
    LIMITED("limited"),
    ON_HOLD("on_hold"),
    DISABLED("disabled"),
    /** در آستانهٔ انقضا — پنل با `expire_after=now&expire_before=now+N` فیلتر می‌کند (N = [UserQuery.expiringWindowDays]). */
    EXPIRING_SOON(null),
    /** بدون سقفِ حجم — `no_data_limit=true`. */
    NO_LIMIT(null),
    /** بدون تاریخِ انقضا — `no_expire=true` (پنل کاربرانِ on_hold را خودش کنار می‌گذارد). */
    NO_EXPIRE(null),
    /** بدون هیچ گروهی — `no_group=true`؛ این‌ها عملاً هیچ اینباندی ندارند. */
    NO_GROUP(null),
    /** محلی: درصدِ مصرف از آستانهٔ تنظیمات گذشته. */
    NEAR_LIMIT(null, local = true),
    /** محلی: در دفترِ بدهکارانِ خودِ برنامه است. */
    DEBTOR(null, local = true);

    /** پارامترِ `online` پنل؛ فقط برای فیلترِ آنلاین `true` است. */
    val panelOnline: Boolean? get() = if (this == ONLINE) true else null
    val panelNoDataLimit: Boolean? get() = if (this == NO_LIMIT) true else null
    val panelNoExpire: Boolean? get() = if (this == NO_EXPIRE) true else null
    val panelNoGroup: Boolean? get() = if (this == NO_GROUP) true else null

    /** آیا پنل می‌تواند این فیلتر را خودش اعمال کند؟ (فقط بدهکار و لبِ مرز محلی‌اند) */
    val serverSide: Boolean get() = !local
}

/**
 * پارامترهای جست‌وجوی سمتِ سرور — `GET /api/users`.
 * نام‌ها دقیقاً مطابقِ `UserListQuery` پنل‌اند.
 */
data class UserQuery(
    val search: String? = null,
    val status: String? = null,
    /** `online=true` → فقط کاربرانی که در پنجرهٔ آنلاینِ پنل (۲ دقیقه) فعال بوده‌اند. */
    val online: Boolean? = null,
    val groupId: Int? = null,
    /** مقدارهای مجاز پنل: `username`, `used_traffic`, `expire`, `created_at`… با `-` برای نزولی. */
    val sort: String? = null,
    /** بازهٔ انقضا (ISO-8601 با ناحیهٔ زمانی؛ پنل `OptionalAwareDatetime` می‌خواهد). */
    val expireAfter: String? = null,
    val expireBefore: String? = null,
    /** `no_data_limit` / `no_expire` / `no_group` پنل — فقط وقتی true فرستاده می‌شوند. */
    val noDataLimit: Boolean? = null,
    val noExpire: Boolean? = null,
    val noGroup: Boolean? = null,
    /** نامِ ادمینِ مالک (`admin=`) — برای پنل‌های چندادمینی. */
    val admin: String? = null,
    val offset: Int = 0,
    val limit: Int = 60
) {
    companion object {
        /** کفِ بازهٔ «در آستانهٔ انقضا»؛ اگر آستانهٔ اعلانِ تنظیمات بزرگ‌تر باشد همان ملاک است. */
        const val MIN_EXPIRING_WINDOW_DAYS = 7

        fun expiringWindowDays(nearExpiryDays: Int): Int = maxOf(MIN_EXPIRING_WINDOW_DAYS, nearExpiryDays)

        /**
         * بازهٔ [now, now + days] به‌صورتِ ISO-8601 (UTC) برای `expire_after`/`expire_before`.
         * `expire_after=now` کاربرانِ از قبل منقضی را کنار می‌گذارد.
         */
        fun expiringWindow(days: Int, now: java.time.Instant = java.time.Instant.now()): Pair<String, String> {
            val start = now.truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
            val end = start.plus(days.toLong(), java.time.temporal.ChronoUnit.DAYS)
            return start.toString() to end.toString()
        }
    }
}

/** یک صفحه از فهرستِ کاربران به‌همراه تعدادِ کلِ نتیجه. */
data class UsersPage(val users: List<PanelUser>, val total: Int)
/** ترتیبِ فهرست — به کلیدهای `sort` پنل نگاشت می‌شود. */
enum class UserSort(val panelSort: String) {
    NAME("username"),
    USAGE("-used_traffic"),
    EXPIRY("expire"),
    CREATED("-created_at"),
    /** آخرین فعالیت — تازه‌ترین `online_at` اول. */
    LAST_ONLINE("-online_at")
}
enum class ViewMode { GRID, COMPACT_LIST, MICRO_LIST }

/** الگوی ساخت نام کاربری خودکار؛ هم برای دکمهٔ تصادفی فرم و هم برای ساخت گروهی. */
data class UsernamePattern(
    val prefix: String = "user",
    /** تعداد ارقام بخش تصادفی (۳ تا ۶). */
    val randomDigits: Int = 4,
    /** شروع شمارش در حالت ترتیبی. */
    val sequentialStart: Int = 1,
    /** true = ترتیبی (user-001)، false = تصادفی (user-4821). */
    val sequential: Boolean = false
) {
    val effectivePrefix: String get() = prefix.ifBlank { "user" }
    fun sequentialName(index: Int): String = "$effectivePrefix-${(sequentialStart + index).toString().padStart(3, '0')}"
    fun randomName(): String {
        val d = randomDigits.coerceIn(1, 6)
        var lo = 1; for (i in 1 until d) lo *= 10
        var hi = lo * 10
        if (d == 1) { lo = 0; hi = 10 }
        val n = (lo until hi).random()
        val minLen = if (d == 1) 1 else d
        return "$effectivePrefix-${n.toString().padStart(minLen, '0')}"
    }
    fun nextName(): String = if (sequential) sequentialName(0) else randomName()
}

data class UserEditorValues(
    val username: String,
    val value: Double,
    val note: String = "",
    val hwidLimit: Int? = null,
    val groupIds: List<Int> = emptyList(),
    /**
     * پلنی که پس از تمام‌شدنِ این پلن خودکار جایش می‌نشیند.
     * `null` یعنی دست نزن؛ [NextPlan] با همهٔ فیلدهای خالی یعنی پاکش کن.
     */
    val nextPlan: NextPlan? = null,
    /** no_reset / day / week / month / year؛ null یعنی «دست نزن» (ویرایش بدونِ تغییرِ این گزینه). */
    val resetStrategy: String? = TemplateOptions.RESET_NO_RESET,
    /** Creation offset; panel 5.5.1 does not apply edits to this field. */
    val autoDeleteDays: Int? = null,
    /**
     * در ویرایش: اگر ادمین به فیلدِ زمان دست نزده، `expire` اصلاً فرستاده نمی‌شود.
     * وگرنه ویرایشِ یک یادداشت روی کاربرِ منقضی، او را تا آخرِ امشب دوباره فعال می‌کرد
     * (روزهای باقی‌مانده به ۰ گِرد می‌شد و «۰ روز» یعنی «تا پایانِ امروز»).
     */
    val keepExpire: Boolean = false,
    /**
     * وضعیتی که باید به پنل فرستاده شود: `on_hold` (با [onHoldExpireSeconds]) یا
     * `active` (برای بیرون‌آوردن از on_hold). null یعنی وضعیت را دست نزن؛
     * غیرفعال/فعال‌کردن همچنان از مسیر `/disabled` می‌رود.
     */
    val status: String? = null,
    /** مدت اعتبار پس از اولین اتصال (ثانیه) — فقط وقتی [status] برابر `on_hold` است. */
    val onHoldExpireSeconds: Long? = null,
    /** Activation deadline relative to now; null leaves it untouched on edits. */
    val onHoldTimeoutSeconds: Long? = null,
    /** Exact bytes for an explicitly entered limit; display rounding is never used for untouched limits. */
    val dataLimitBytes: Long? = null,
    /** Omit data_limit from an edit unless the field was deliberately changed. */
    val keepDataLimit: Boolean = false,
    /** Explicit JSON null restores the panel's default device-limit policy. */
    val clearHwidLimit: Boolean = false,
    /** Leave unedited note and groups untouched instead of resending stale list snapshots. */
    val keepNote: Boolean = false,
    val keepGroupIds: Boolean = false
)

// ─────────────────────────── زیرساختِ پنل — PasarGuard v5 ───────────────────────────
//
// سه مفهومِ «سطحِ سرور» که تا امروز فقط در پنلِ وب قابلِ مدیریت بودند و اپ فقط
// به‌صورتِ غیرمستقیم (از طریقِ گروه‌ها/کاربران/اشتراک) با آن‌ها کار می‌کرد:
//
//  • **host** — همان چیزی که لینکِ اشتراک را می‌سازد (آدرس/پورت/SNI/امنیت/ALPN).
//  • **core** — کانفیگِ هستهٔ اجراییِ نود (Xray / WireGuard / MTProto / sing-box).
//  • **client template** — قالبِ خروجیِ اشتراک برای کلاینت‌ها (Clash/Xray/sing-box…).
//
// مدل‌ها عمداً **کم‌فیلد** هستند: فقط چیزهایی که در یک صفحهٔ گوشی جا می‌شوند.
// هر جا بدنهٔ اصلیِ JSON لازم است (ویرایشِ هاست/کور)، رشتهٔ خامش نگه داشته
// می‌شود تا فیلدهای پیشرفته‌ای که فرمِ موبایل نمی‌شناسد (transport/mux/fragment/
// ECH/…) با یک «ذخیره» بی‌سروصدا پاک نشوند. این مهم‌ترین تصمیمِ طراحیِ این بخش است.

/**
 * یک هاستِ اشتراک — `GET /api/hosts` (مجوزِ `hosts.read`).
 *
 * [raw] بدنهٔ کاملِ همان ردیف است؛ ویرایش با merge روی همین JSON انجام می‌شود،
 * پس فرمِ موبایل لازم نیست (و نباید) همهٔ فیلدهای پنل را بشناسد.
 */
data class PanelHost(
    val id: Int,
    val remark: String,
    val addresses: List<String> = emptyList(),
    val inboundTag: String? = null,
    val port: Int? = null,
    val sni: List<String> = emptyList(),
    val host: List<String> = emptyList(),
    val path: String? = null,
    /** `inbound_default` | `none` | `tls` — مقدارِ خامِ پنل (پیش‌فرض: پیش‌فرضِ inbound). */
    val security: String = HostSecurity.INBOUND_DEFAULT,
    val alpn: List<String> = emptyList(),
    val fingerprint: String = "none",
    val isDisabled: Boolean = false,
    val priority: Int? = null,
    /** وضعیت‌هایی که این هاست برایشان ساخته می‌شود (`active`/`disabled`/…). */
    val status: List<String> = emptyList(),
    val useSniAsHost: Boolean = false,
    val randomUserAgent: Boolean = false,
    val raw: String = "{}"
)

/**
 * مقادیرِ مجازِ `security` — عیناً `ProxyHostSecurity` در `app/db/models.py` پنل:
 * فقط `inbound_default`، `none` و `tls`.
 *
 * نکته: `reality` اینجا **نیست**؛ در PasarGuard، Reality در کانفیگِ inbound/core
 * تعریف می‌شود نه روی هاست. فرستادنش ۴۲۲ می‌گیرد، پس عمداً در فهرست نیست.
 */
object HostSecurity {
    const val INBOUND_DEFAULT = "inbound_default"
    const val NONE = "none"
    const val TLS = "tls"
    val ALL = listOf(INBOUND_DEFAULT, NONE, TLS)
}

/**
 * اعتبارسنجیِ فرمِ هاست، جدا از UI تا قابلِ تست باشد.
 *
 * قواعد از پنل (`CreateHost`): `remark` خالی مجاز نیست و پورت باید ۰..۶۵۵۳۵
 * باشد؛ `address` هم حداقل یک مقدارِ غیرخالی می‌خواهد چون بدونِ آدرس، هاست
 * هیچ لینکی تولید نمی‌کند و در پنل هم بی‌فایده است.
 */
object HostValidation {
    const val ERR_REMARK = "remark"
    const val ERR_ADDRESS = "address"
    const val ERR_PORT = "port"

    /** پیامِ خطای فرم، یا null اگر همه‌چیز درست است. `port` خالی = «پیش‌فرضِ inbound». */
    fun validate(remark: String, addresses: List<String>, port: String): String? {
        if (remark.trim().isEmpty()) return ERR_REMARK
        if (addresses.none { it.isNotBlank() }) return ERR_ADDRESS
        val p = port.trim()
        if (p.isNotEmpty()) {
            val n = p.toIntOrNull() ?: return ERR_PORT
            if (n !in 0..65535) return ERR_PORT
        }
        return null
    }
}

/** A core snapshot; config can contain credentials and must not be logged. */
data class PanelCore(
    val id: Int,
    val name: String,
    /** Known type or null; the v5.5.1 panel treats null as Xray. */
    val type: String? = null,
    val excludeInboundTags: List<String> = emptyList(),
    val fallbacksInboundTags: List<String> = emptyList(),
    val sortOrder: Int = 0,
    val config: String = "{}"
) {
    override fun toString(): String = "PanelCore(id=$id, config=[redacted])"
}

/** Known v5.5.1 values; unknown future types are preserved in the editor. */
object CoreType {
    const val XRAY = "xray"
    const val WG = "wg"
    const val MTPROTO = "mtproto"
    const val SING_BOX = "singbox"
    val ALL = listOf(XRAY, WG, MTPROTO, SING_BOX)
}

/**
 * قالبِ کلاینت — `GET /api/client_templates` (مجوزِ `client_templates.read`).
 * برخلافِ «قالبِ کاربر» ([UserTemplateItem]) این یکی *محتوای* خروجیِ اشتراک است.
 */
data class ClientTemplate(
    val id: Int,
    val name: String,
    /** `clash_subscription` | `xray_subscription` | `singbox_subscription` | `user_agent` | `grpc_user_agent`. */
    val templateType: String,
    val content: String,
    val isDefault: Boolean = false,
    /** قالبِ سیستمی را پنل اجازهٔ حذف نمی‌دهد (۴۰۳/۴۰۰) — دکمه‌اش را نشان نمی‌دهیم. */
    val isSystem: Boolean = false
)

/** انواعِ قالبِ کلاینت (`ClientTemplateType`) با ترتیبِ نمایش. */
object ClientTemplateType {
    const val CLASH = "clash_subscription"
    const val XRAY = "xray_subscription"
    const val SING_BOX = "singbox_subscription"
    const val USER_AGENT = "user_agent"
    const val GRPC_USER_AGENT = "grpc_user_agent"
    val ALL = listOf(CLASH, XRAY, SING_BOX, USER_AGENT, GRPC_USER_AGENT)
}

/**
 * اعتبارسنجیِ قالبِ کلاینت — همان قواعدِ پنل (`ClientTemplateBase`):
 * نام ≤ ۶۴ کاراکتر و غیرخالی، محتوا غیرخالی.
 */
object ClientTemplateValidation {
    const val MAX_NAME = 64
    const val ERR_NAME = "name"
    const val ERR_NAME_LONG = "name_long"
    const val ERR_CONTENT = "content"
    const val ERR_CONTENT_JSON = "content_json"
    const val ERR_CONTENT_UA = "content_ua"

    fun validate(name: String, content: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return ERR_NAME
        if (n.length > MAX_NAME) return ERR_NAME_LONG
        if (content.isBlank()) return ERR_CONTENT
        return null
    }

    /** فقط نوعِ Clash محتوای YAML دارد؛ بقیه JSON‌اند (قاعدهٔ مودالِ پنل). */
    fun isYamlType(type: String): Boolean = type == ClientTemplateType.CLASH

    /**
     * Content validation. The panel backend only checks non-empty, but the
     * subscription renderer parses the JSON types as objects — an array or
     * scalar saves fine and then breaks rendering. User-Agent types are
     * read as `{"list": [strings]}` and a random entry is picked, so an
     * empty/missing/non-string list must be blocked here, not saved.
     * YAML (Clash) is only checked non-empty, like the panel.
     */
    fun validateContent(type: String, content: String): String? {
        if (content.isBlank()) return ERR_CONTENT
        if (isYamlType(type)) return null
        val obj = runCatching { org.json.JSONObject(content.trim()) }.getOrNull()
            ?: return ERR_CONTENT_JSON
        if (type == ClientTemplateType.USER_AGENT ||
            type == ClientTemplateType.GRPC_USER_AGENT
        ) {
            val list = obj.optJSONArray("list") ?: return ERR_CONTENT_UA
            if (list.length() == 0) return ERR_CONTENT_UA
            for (i in 0 until list.length()) {
                val entry = list.opt(i)
                if (entry !is String || entry.isBlank()) return ERR_CONTENT_UA
            }
        }
        return null
    }

    /**
     * Content is sent byte-for-byte as typed: the panel stores the raw
     * string, and rewriting through org.json reordered keys, dropped
     * duplicate keys and reformatted numbers on every save.
     */
    fun normalizeContent(type: String, content: String): String = content

}
