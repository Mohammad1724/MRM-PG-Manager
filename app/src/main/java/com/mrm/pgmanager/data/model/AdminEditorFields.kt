package com.mrm.pgmanager.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * فیلدهای ویرایشگرِ ادمین که داشبوردِ پنل دارد و اپ نداشت (مرحله ۴):
 * `sub_template`، `custom_variables`، `notification_enable` و
 * `permission_overrides` — هر چهارتا در `AdminCreate`/`AdminModify`
 * (`app/models/admin.py`) هستند و داشبورد در ساخت و ویرایش هر چهارتا را
 * همیشه می‌فرستد (`admin-modal.tsx`)؛ اینجا هم همان قرارداد است.
 *
 * قاعدهٔ مشترک: آبجکت‌های خامِ پاسخِ پنل نقطهٔ شروع‌اند تا کلیدهای ناشناختهٔ
 * نسخه‌های تازه‌تر پنل در ذخیره گم نشوند؛ فقط کلیدهایی که فرم مدیریت می‌کند
 * رویشان نوشته می‌شود.
 */

/**
 * `notification_enable` ادمین — `UserNotificationEnable` پنل
 * (`app/models/notification_enable.py`): هفت پرچم، همه پیش‌فرض `true`.
 * نبودنِ آبجکت (null در پنل) یعنی همان پیش‌فرض‌ها؛ داشبورد هم فرم را با
 * همه‌روشن شروع می‌کند و آبجکت کامل را می‌فرستد.
 */
data class AdminNotificationToggles(
    val create: Boolean = true,
    val modify: Boolean = true,
    val delete: Boolean = true,
    val statusChange: Boolean = true,
    val resetDataUsage: Boolean = true,
    val dataResetByNext: Boolean = true,
    val subscriptionRevoked: Boolean = true
) {
    val enabledCount: Int
        get() = listOf(
            create, modify, delete, statusChange,
            resetDataUsage, dataResetByNext, subscriptionRevoked
        ).count { it }

    /** آبجکتِ ارسالی: از خامِ پنل شروع می‌شود تا کلید ناشناخته بماند. */
    fun toJson(raw: JSONObject?): JSONObject {
        val out = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        out.put("create", create)
        out.put("modify", modify)
        out.put("delete", delete)
        out.put("status_change", statusChange)
        out.put("reset_data_usage", resetDataUsage)
        out.put("data_reset_by_next", dataResetByNext)
        out.put("subscription_revoked", subscriptionRevoked)
        return out
    }

    companion object {
        fun fromJson(o: JSONObject?): AdminNotificationToggles {
            if (o == null) return AdminNotificationToggles()
            fun flag(key: String): Boolean = o.opt(key) as? Boolean ?: true
            return AdminNotificationToggles(
                create = flag("create"),
                modify = flag("modify"),
                delete = flag("delete"),
                statusChange = flag("status_change"),
                resetDataUsage = flag("reset_data_usage"),
                dataResetByNext = flag("data_reset_by_next"),
                subscriptionRevoked = flag("subscription_revoked")
            )
        }
    }
}

/**
 * یک ردیفِ متغیر سفارشیِ ادمین. [rawJson] آیتمِ خامِ پنل است تا کلید
 * ناشناختهٔ داخل آیتم (فراتر از `key`/`value`) در ذخیره بماند.
 */
data class AdminCustomVariableRow(
    val key: String = "",
    val value: String = "",
    val rawJson: String? = null
) {
    fun normalizedKey(): String = PanelCustomVariable(key).normalizedKey()

    fun toJson(): JSONObject {
        val out = rawJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        out.put("key", normalizedKey())
        // داشبورد مقدار را trim می‌کند (`normalizeCustomVariablesForPayload`).
        out.put("value", value.trim())
        return out
    }
}

object AdminEditorFields {

    /**
     * وضعیتِ ارسالیِ ادمین — `null` یعنی کلید اصلاً فرستاده نشود.
     *
     * پنل (`AdminStatusModify`) فقط `active`/`disabled` می‌پذیرد و در
     * `crud.update_admin` مقدارِ `None` یعنی «دست نزن». ادمینِ `limited`
     * (سقفِ مصرف پر شده) با کلیدِ روشنِ فرم نشان داده می‌شود؛ اگر مثل قبل
     * همیشه `active` فرستاده شود، محدودیت بی‌صدا برداشته می‌شود (مخصوصاً
     * وقتی `data_limit` خالی است و پنل بازمحاسبه‌ای نمی‌کند). پس وضعیت فقط
     * وقتی فرستاده می‌شود که کاربر واقعاً نسبت به وضعیتِ اولیه جابه‌جا کرده
     * باشد؛ تغییرِ سقفِ مصرف را خودِ پنل به `limited`/`active` بازمحاسبه
     * می‌کند.
     */
    fun statusPayload(isCreate: Boolean, initialStatus: String?, active: Boolean): String? = when {
        isCreate -> if (active) "active" else "disabled"
        initialStatus == "disabled" && active -> "active"
        initialStatus != "disabled" && !active -> "disabled"
        else -> null
    }

    /**
     * `data_limit` ارسالی — `null` یعنی کلید فرستاده نشود، `0` یعنی پاک‌کردن.
     *
     * پنل در ویرایش `null` را نادیده می‌گیرد (سقفِ قبلی می‌ماند) ولی `0` را
     * به `None` تبدیل و وضعیت را بازمحاسبه می‌کند (`crud.update_admin`)؛
     * داشبورد هم دقیقاً همین را می‌فرستد (`normalizeDataLimit`). سقفِ
     * دست‌نخورده اصلاً فرستاده نمی‌شود تا بازمحاسبهٔ بی‌دلیل و گردکردنِ
     * نمایشِ گیگابایتی، سقفِ واقعی را جابه‌جا نکند.
     */
    fun dataLimitPayload(isCreate: Boolean, changed: Boolean, parsedBytes: Long?): Long? = when {
        isCreate -> parsedBytes?.takeIf { it > 0L }
        !changed -> null
        else -> parsedBytes ?: 0L
    }

    /**
     * پاک‌کردنِ شناسهٔ تلگرام در پنل ممکن نیست: `null` نادیده گرفته می‌شود و
     * `0` عیناً ذخیره می‌شود (نه پاک‌شدن). پس خالی‌کردنِ فیلدِ پر باید در
     * فرم رد شود، نه اینکه ذخیرهٔ موفقِ دروغین نشان داده شود.
     */
    fun telegramClearBlocked(initialTelegramId: Long?, text: String): Boolean =
        initialTelegramId != null && text.isBlank()

    /**
     * شناسه‌های مجازِ نقش — `null` یعنی «همه مجاز» و `[]` یعنی «هیچ‌کدام»
     * (`operation/permissions.py`: فقط `None` یعنی بدونِ محدودیت). این دو
     * نباید در فرم یکی شوند: ذخیرهٔ `null` برای نقشی که `[]` بوده دسترسی را
     * بی‌صدا باز می‌کند.
     */
    fun accessIdsJson(ids: Set<Int>?): Any =
        if (ids == null) JSONObject.NULL else JSONArray(ids.sorted())

    /** تأیید رمز فقط وقتی معنا دارد که رمز تازه‌ای در کار است (ساخت یا تغییر). */
    fun passwordConfirmRequired(isCreate: Boolean, password: String): Boolean =
        isCreate || password.isNotBlank()

    fun passwordConfirmMatches(password: String, confirm: String): Boolean =
        password == confirm

    /**
     * اعتبارسنجیِ محلیِ متغیرها؛ `null` یعنی معتبر. ردیفِ کلیدخالی مثل
     * داشبورد نادیده گرفته می‌شود (در ارسال حذف می‌شود)، بقیه با همان
     * قواعدِ `CustomVariable` پنل سنجیده می‌شوند.
     */
    fun customVariablesError(rows: List<AdminCustomVariableRow>): String? =
        PanelCustomVariable.validateAll(
            rows.filter { it.key.isNotBlank() }
                .map { PanelCustomVariable(it.key, it.value) }
        )

    fun customVariablesJson(rows: List<AdminCustomVariableRow>): JSONArray =
        JSONArray().apply {
            rows.filter { it.key.isNotBlank() }.forEach { put(it.toJson()) }
        }

    /**
     * `permission_overrides` — همان `RoleLimits` نقش، ولی روی خودِ ادمین.
     * خالی یعنی `null` (ارث‌بری از نقش)؛ داشبورد آبجکتِ کامل با nullها را
     * می‌فرستد و بک‌اند فقط وقتی آبجکت هست ذخیره‌اش می‌کند
     * (`crud/admin.py`)، پس آبجکت همیشه فرستاده می‌شود.
     */
    fun permissionOverridesJson(limits: PanelRoleLimits, raw: JSONObject?): JSONObject {
        val out = raw?.let { runCatching { JSONObject(it.toString()) }.getOrNull() } ?: JSONObject()
        fun putOpt(key: String, value: Long?) {
            if (value == null) out.put(key, JSONObject.NULL) else out.put(key, value)
        }
        fun putOptI(key: String, value: Int?) {
            if (value == null) out.put(key, JSONObject.NULL) else out.put(key, value)
        }
        putOptI("max_users", limits.maxUsers)
        putOpt("data_limit_min", limits.dataLimitMin)
        putOpt("data_limit_max", limits.dataLimitMax)
        putOpt("expire_min", limits.expireMin)
        putOpt("expire_max", limits.expireMax)
        putOptI("min_hwid_per_user", limits.minHwidPerUser)
        putOptI("max_hwid_per_user", limits.maxHwidPerUser)
        putOpt("on_hold_timeout_min", limits.onHoldTimeoutMin)
        putOpt("on_hold_timeout_max", limits.onHoldTimeoutMax)
        return out
    }

    /**
     * چهار فیلد را روی بدنهٔ ساخت/ویرایش می‌نشاند. [initialRawJson] پاسخِ
     * خامِ ادمین است تا آبجکت‌های تو در تو از همان شروع شوند.
     *
     * `sub_template` همیشه رشته فرستاده می‌شود (خالی = پاک‌کردن): بک‌اند در
     * ویرایش `None` را نادیده می‌گیرد، پس `null` مسیر قبلی را پاک نمی‌کند؛
     * داشبورد هم دقیقاً رشتهٔ فرم را می‌فرستد.
     */
    fun applyExtras(
        body: JSONObject,
        subTemplate: String,
        customVariables: List<AdminCustomVariableRow>,
        notifications: AdminNotificationToggles,
        permissionOverrides: PanelRoleLimits,
        initialRawJson: String?
    ): JSONObject {
        val initial = initialRawJson?.let {
            runCatching { JSONObject(it) }.getOrNull()
        }
        body.put("sub_template", subTemplate.trim())
        body.put("custom_variables", customVariablesJson(customVariables))
        body.put(
            "notification_enable",
            notifications.toJson(initial?.optJSONObject("notification_enable"))
        )
        body.put(
            "permission_overrides",
            permissionOverridesJson(
                permissionOverrides,
                initial?.optJSONObject("permission_overrides")
            )
        )
        return body
    }
}
