package com.mrm.pgmanager.utils

import com.mrm.pgmanager.data.model.PanelUser

/** ساخت CSV از فهرست کاربران؛ با BOM تا اکسل فارسی را درست نمایش دهد. */
fun usersToCsv(users: List<PanelUser>): String = buildString {
    append('\uFEFF')
    appendLine("username,status,used_bytes,limit_bytes,used_gb,limit_gb,expire,created_at,note")
    // BUG_AUDIT #9: خط جدید داخل فیلد (مثلاً note) در CSV داخل کوتیشن از نظر RFC
    // مجاز است، اما اکسل/شیتس ردیف را می‌شکنند؛ با فاصله جایگزین می‌شود.
    fun esc(s: String): String {
        val flat = s.replace("\"", "\"\"")
            .replace("\r\n", " ").replace("\n", " ").replace("\r", " ")
        // تزریق فرمول: سلولی که (پس از فاصله‌های اول) با = + - @ شروع شود در
        // اکسل/شیتس فرمول اجرا می‌شود، حتی داخل کوتیشن. آپاستروفِ اول آن را
        // متنِ ساده می‌کند (قرارداد OWASP)؛ بقیهٔ مقدار دست‌نخورده می‌ماند.
        val lead = flat.trimStart(' ', '\t')
        val safe = if (lead.firstOrNull() in listOf('=', '+', '-', '@')) "'$flat" else flat
        return "\"$safe\""
    }
    users.forEach { u ->
        append(esc(u.username)); append(',')
        append(esc(u.status)); append(',')
        append(u.usedTraffic); append(',')
        append(u.dataLimit); append(',')
        append(String.format(java.util.Locale.US, "%.2f", u.usedTraffic / 1073741824.0)); append(',')
        append(String.format(java.util.Locale.US, "%.2f", u.dataLimit / 1073741824.0)); append(',')
        append(esc(u.expire ?: "")); append(',')
        append(esc(u.createdAt ?: "")); append(',')
        appendLine(esc(u.note ?: ""))
    }
}

/**
 * Selected rows come from the paged list, which carries no subscription
 * URL. Merge the links from a `load_sub` fetch (matched by id, chosen
 * order kept); null when any chosen user is missing from the fetch or
 * still has no link — the JSON warning promises links, so an export
 * with empty ones must not be written at all.
 */
fun mergeExportSubscriptionUrls(
    chosen: List<PanelUser>,
    fetched: List<PanelUser>
): List<PanelUser>? {
    val byId = fetched.associateBy { it.id }
    val merged = chosen.map { user ->
        val fresh = byId[user.id] ?: return null
        if (fresh.subUrl.isBlank()) return null
        // Keep the fetched row: it is also the fresher copy of the user.
        fresh
    }
    return merged
}

/** Users whose subscription link is blank; JSON export must refuse these. */
fun usersMissingSubscriptionUrl(users: List<PanelUser>): List<PanelUser> =
    users.filter { it.subUrl.isBlank() }

/** ساخت JSON خوانا از فهرست کاربران؛ ساختار مشابه پاسخ API پنل. */
fun usersToJson(users: List<PanelUser>): String {
    val arr = org.json.JSONArray()
    users.forEach { u ->
        arr.put(org.json.JSONObject().apply {
            put("id", u.id)
            put("username", u.username)
            put("status", u.status)
            put("used_traffic", u.usedTraffic)
            put("data_limit", u.dataLimit)
            put("expire", u.expire ?: "")
            put("created_at", u.createdAt ?: "")
            put("online_at", u.onlineAt ?: "")
            put("is_online", u.isOnline)
            put("note", u.note ?: "")
            if (u.hwidLimit != null) put("hwid_limit", u.hwidLimit)
            put("group_ids", org.json.JSONArray(u.groupIds))
            put("group_names", org.json.JSONArray(u.groupNames))
            put("subscription_url", u.subUrl)
        })
    }
    return arr.toString(2)
}
