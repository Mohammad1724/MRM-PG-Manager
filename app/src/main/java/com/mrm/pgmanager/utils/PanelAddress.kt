package com.mrm.pgmanager.utils

import java.net.URI
import java.util.Locale

/**
 * تجزیهٔ آدرس پنل در صفحهٔ ورود — یک قاعده برای اعتبارسنجی فرم و خودِ
 * درخواست، تا فرم چیزی را قبول نکند که لایهٔ شبکه رد می‌کند (یا برعکس).
 *
 * قواعد:
 *  - طرح (scheme) نسبت به بزرگی حروف حساس نیست: `HTTPS://…` همان https است.
 *  - بدون طرح، https فرض می‌شود.
 *  - IPv6 بدون کروشه (`2001:db8::1`) پذیرفته و کروشه‌دار می‌شود؛ درگاه
 *    برای IPv6 فقط با کروشه معنا دارد (`[2001:db8::1]:8443`).
 *  - مسیر پنل حفظ می‌شود (پنل پشت reverse-proxy روی زیرمسیر مثل
 *    `example.com/panel`)؛ فقط پسوندهای شناخته‌شده برداشته می‌شوند:
 *    مسیر API چسبانده‌شده (`/panel/api/users` ← `/panel`) و مسیر داشبورد
 *    (`/panel/dashboard` ← `/panel`، `/dashboard` ← ریشه).
 *  - query/fragment و userinfo بی‌صدا دور انداخته نمی‌شوند؛ آدرس نامعتبر است.
 */
internal data class PanelAddress(
    val baseUrl: String,
    val scheme: String,
    val host: String
) {
    val isHttp: Boolean get() = scheme == "http"
    val isLoopback: Boolean get() = host == "localhost" || host == "127.0.0.1" || host == "[::1]"
}

internal enum class PanelAddressError { EMPTY, INVALID }

internal sealed interface PanelAddressResult {
    data class Ok(val address: PanelAddress) : PanelAddressResult
    data class Err(val error: PanelAddressError) : PanelAddressResult
}

internal fun parsePanelAddress(input: String): PanelAddressResult {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return PanelAddressResult.Err(PanelAddressError.EMPTY)
    if (trimmed.any { it.isWhitespace() }) return PanelAddressResult.Err(PanelAddressError.INVALID)

    val schemeMatch = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://(.*)$").matchEntire(trimmed)
    val scheme: String
    val rest: String
    if (schemeMatch != null) {
        scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return PanelAddressResult.Err(PanelAddressError.INVALID)
        }
        rest = schemeMatch.groupValues[2]
    } else {
        // «example.com:8443» طرح ندارد؛ دونقطهٔ درگاه نباید طرح پنداشته شود.
        scheme = "https"
        rest = trimmed
    }
    if (rest.isEmpty() || rest.contains('?') || rest.contains('#')) {
        return PanelAddressResult.Err(PanelAddressError.INVALID)
    }
    val slash = rest.indexOf('/')
    val authority = if (slash >= 0) rest.substring(0, slash) else rest
    val rawPath = if (slash >= 0) rest.substring(slash) else ""
    if (authority.isEmpty() || authority.contains('@')) {
        return PanelAddressResult.Err(PanelAddressError.INVALID)
    }
    // IPv6 بدون کروشه: کل authority خودِ نشانی است (درگاه ندارد).
    val normalizedAuthority = if (!authority.startsWith("[") && authority.count { it == ':' } >= 2) {
        "[$authority]"
    } else {
        authority
    }
    val uri = runCatching { URI("$scheme://$normalizedAuthority$rawPath") }.getOrNull()
        ?: return PanelAddressResult.Err(PanelAddressError.INVALID)
    val host = uri.host?.lowercase(Locale.ROOT)
    if (host.isNullOrBlank()) return PanelAddressResult.Err(PanelAddressError.INVALID)
    if (uri.port != -1 && uri.port !in 1..65535) {
        return PanelAddressResult.Err(PanelAddressError.INVALID)
    }
    val basePath = panelBasePath(uri.rawPath.orEmpty())
    val baseUrl = buildString {
        append(scheme); append("://"); append(host)
        if (uri.port != -1) append(":${uri.port}")
        append(basePath)
    }
    return PanelAddressResult.Ok(PanelAddress(baseUrl, scheme, host))
}

/** زیرمسیر پنل از مسیر چسبانده‌شده؛ فقط پسوند API/داشبورد برداشته می‌شود. */
internal fun panelBasePath(rawPath: String): String {
    var path = rawPath.trimEnd('/')
    when {
        path.contains("/api/") -> path = path.substring(0, path.indexOf("/api/"))
        path.endsWith("/api") -> path = path.dropLast("/api".length)
        path.contains("/dashboard/") -> path = path.substring(0, path.indexOf("/dashboard/"))
        path.endsWith("/dashboard") -> path = path.dropLast("/dashboard".length)
    }
    return path.trimEnd('/')
}
