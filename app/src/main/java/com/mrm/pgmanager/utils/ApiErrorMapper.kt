package com.mrm.pgmanager.utils

import android.content.Context
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.ApiKeyWriteUnconfirmedException
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.PanelWriteUnconfirmedException
import com.mrm.pgmanager.data.api.SessionExpiredException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * دستهٔ خطا — همان هشت خانواده‌ای که فاز ۵ لازم دارد (B1/B2 در سند UX).
 * `LOCAL_*` برای خرابی‌های محلی (فایل/SAF) است تا پیامِ «پنل در دسترس نیست»
 * برای خطای ذخیره‌سازی به کاربر نشان داده نشود.
 */
enum class ApiErrorKind {
    OFFLINE, TIMEOUT, TLS, UNAUTHORIZED, FORBIDDEN, NOT_FOUND, VALIDATION, SERVER,
    WRITE_UNCONFIRMED, LOCAL_PERMISSION, LOCAL_STORAGE, UNKNOWN
}

/**
 * The panel answered a template apply (or the follow-up usage reset)
 * with an affected count below the selection: not everyone picked
 * was renewed/reset. [usageReset] distinguishes the two calls —
 * when true the template itself already landed, so the message must
 * warn against blindly applying again (that would renew twice).
 */
class TemplateApplyCountException(
    val reportedCount: Int,
    val selectedCount: Int,
    val usageReset: Boolean
) : IllegalStateException(
    "Template ${if (usageReset) "usage reset" else "apply"} " +
        "covered $reportedCount of $selectedCount selected users"
)

/** منشأ خطا — تعیین می‌کند «IOException» را شبکه بفهمیم یا فایل. */
enum class ErrorOrigin { NETWORK, LOCAL }

/**
 * **نگاشتِ مرکزیِ خطا → پیامِ انسانی (فاز ۵.۱)**
 *
 * چرا: پیش از این ۲۶ محل در ۹ فایل، `it.message` خام را در UI می‌ریختند و
 * کاربرِ فارسی‌زبان پیام‌های `Failed to connect to /10.0.0.5:8000` یا
 * `Request failed: 403 {"detail":"Not enough permissions"}` را می‌دید.
 *
 * قاعده‌ها:
 *  - هرگز متنِ خام به‌عنوانِ *پیام اصلی* نمایش داده نمی‌شود؛ متنِ خام فقط در
 *    «جزئیات فنی» (نگه‌داشتنِ اسنک) دیده می‌شود.
 *  - برای ۴xx اعتبارسنجی، پیامِ خودِ پنل (فیلد `detail`) **حفظ** می‌شود چون
 *    دقیق و قابل‌اقدام است («حجم باید عدد باشد» …).
 *  - ۴۰۱ نشست، پیامِ خودش را دارد تا مسیرِ «ورود دوباره» روشن بماند.
 *
 * کدهای HTTP از پیامِ PanelApi استخراج می‌شوند: الگوی ثابتِ `«… : <code> <detail>»`
 * (مثلاً `Request failed: 403 {"detail":"…"}`) — پس تغییرِ پیام‌ها در PanelApi
 * نباید این قرارداد را بشکند.
 */
object ApiErrorMapper {

    private val httpCode = Regex("""^(?:[^:\r\n]*:\s*)?(\d{3})(?:\s|$)""")
    private val jsonDetail = Regex("""\{\s*"detail"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    // شکلِ دومِ پیامِ پنل: PanelApi بدنهٔ خطا را با errorDetail باز می‌کند و متنِ
    // detail به‌صورت ساده بعد از کد می‌نشیند («… failed: 400 Start and end …»).
    private val plainDetail = Regex("""^(?:[^:\r\n]*:\s*)?(\d{3})\s+(.+)$""", RegexOption.DOT_MATCHES_ALL)

    // ── تشخیص (تابعِ خالص — قابلِ تست روی JVM) ───────────────────────────

    /** کدِ HTTP اگر خطا از پاسخِ پنل آمده باشد؛ در غیرِ این صورت `null`. */
    fun httpCodeOf(e: Throwable?): Int? {
        val message = e?.message ?: return null
        return httpCode.find(message)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 400..599 }
    }

    fun kindOf(e: Throwable?, origin: ErrorOrigin = ErrorOrigin.NETWORK): ApiErrorKind {
        if (e == null) return ApiErrorKind.UNKNOWN
        if (e is SessionExpiredException) return ApiErrorKind.UNAUTHORIZED

        if (origin == ErrorOrigin.LOCAL) {
            return when (e) {
                is SecurityException -> ApiErrorKind.LOCAL_PERMISSION
                is FileNotFoundException, is IOException -> ApiErrorKind.LOCAL_STORAGE
                else -> ApiErrorKind.UNKNOWN
            }
        }

        when (e) {
            is PanelWriteUnconfirmedException -> return ApiErrorKind.WRITE_UNCONFIRMED
            // Same write-blocked semantics: the key write may have landed.
            is ApiKeyWriteUnconfirmedException -> return ApiErrorKind.WRITE_UNCONFIRMED
            is UnknownHostException -> return ApiErrorKind.OFFLINE
            is SocketTimeoutException -> return ApiErrorKind.TIMEOUT
            is SSLException -> return ApiErrorKind.TLS
        }

        // OkHttp خطاهای شبکه را IOException عمومی می‌دهد (مثل «retry exhausted» یعنی
        // هیچ نودی پاسخ نداد). این‌ها به کاربر «دوباره تلاش کن» می‌گویند، نه «خطای سرور».
        if (e is IOException) {
            val message = e.message.orEmpty()
            return if (message.contains("timeout", true)) ApiErrorKind.TIMEOUT else ApiErrorKind.OFFLINE
        }

        if (PanelApi.isUnauthorized(e)) return ApiErrorKind.UNAUTHORIZED
        val code = httpCodeOf(e) ?: return ApiErrorKind.UNKNOWN
        return when (code) {
            401 -> ApiErrorKind.UNAUTHORIZED
            403 -> ApiErrorKind.FORBIDDEN
            404 -> ApiErrorKind.NOT_FOUND
            in 400..499 -> ApiErrorKind.VALIDATION
            else -> ApiErrorKind.SERVER
        }
    }

    /** خطاهای گذرا «تلاش دوباره» می‌گیرند؛ بقیه باید کاربر را به اقدامِ درست ببرند. */
    fun isTransient(kind: ApiErrorKind): Boolean =
        kind == ApiErrorKind.OFFLINE || kind == ApiErrorKind.TIMEOUT || kind == ApiErrorKind.SERVER

    // ── متن‌ها ───────────────────────────────────────────────────────────

    /** متنِ خام + نوعِ استثنا — فقط برای «جزئیات فنی»، هرگز به‌عنوانِ پیامِ اصلی. */
    fun technical(e: Throwable?): String? {
        val message = e?.message?.trim().orEmpty()
        if (message.isEmpty()) return null
        return (e?.javaClass?.simpleName?.let { "$it: " } ?: "") + message.take(300)
    }

    /**
     * پیامِ خودِ پنل برای خطاهای اعتبارسنجی. دو شکل دارد: JSON خام
     * (`{"detail":"…"}`) و متنِ ساده بعد از کد («… failed: 400 …») که
     * PanelApi بعد از بازکردنِ بدنه با `errorDetail` می‌سازد — شکلِ دوم قبلاً
     * گم می‌شد و کاربر به‌جای علتِ دقیقِ پنل فقط «Something went wrong» می‌دید.
     * با regex استخراج می‌شود (نه JSONObject) تا این تابع روی JVM ساده هم تست‌پذیر بماند.
     *
     * متنِ ساده فقط برای ۴xx پذیرفته می‌شود و اگر با `{` یا `<` شروع شود
     * (JSON/HTMLِ بازنشده) برگردانده نمی‌شود تا متنِ خام به کاربر نرسد.
     */
    fun panelDetail(e: Throwable?): String? {
        val message = e?.message ?: return null
        jsonDetail.find(message)?.groupValues?.get(1)?.let { raw ->
            return raw.replace("\\\"", "\"").replace("\\n", " ").trim().takeIf { it.isNotBlank() }
        }
        val match = plainDetail.find(message.trim()) ?: return null
        val code = match.groupValues[1].toIntOrNull() ?: return null
        if (code !in 400..499) return null
        return match.groupValues[2].trim()
            .takeIf { it.isNotBlank() && !it.startsWith("{") && !it.startsWith("<") }
    }

    /**
     * ریزِ علتِ شکستِ TLS — چهار حالتی که در عمل پیش می‌آید و **هرکدام درمانِ
     * جداگانه‌ای دارند**. پیامِ کلیِ «گواهی یا پروتکل را بررسی کنید» کاربر را
     * سرگردان می‌کرد؛ حالا اپ خودش می‌گوید کدام‌یک است.
     *
     * نکتهٔ عملی: پیامِ خودِ اندروید برای بعضی حالت‌ها در `cause` می‌نشیند، نه در
     * پیامِ استثنای اصلی؛ پس هر دو را می‌خوانیم.
     */
    enum class TlsReason { CHAIN, PROTOCOL, HOSTNAME, EXPIRED, UNKNOWN }

    fun tlsReason(e: Throwable?): TlsReason {
        val text = listOfNotNull(e?.message, e?.cause?.message, e?.cause?.cause?.message).joinToString(" ")
        return when {
            // گواهی درست است ولی سرور کلِ زنجیره را نمی‌فرستد — شایع‌ترین حالت بعد از
            // تمدیدِ گواهی یا تغییرِ پروکسی. مرورگرها واسطِ گم‌شده را خودشان دانلود
            // می‌کنند (AIA)، اندروید این کار را نمی‌کند.
            text.contains("Trust anchor", true) || text.contains("CertPathValidator", true) -> TlsReason.CHAIN
            // سرور روی این پورت TLS صحبت نمی‌کند (پنلِ http، پورتِ اشتباه، یا واسطِ شبکه).
            text.contains("wrong version number", true) || text.contains("protocol error", true) ||
                text.contains("protocol_version", true) || text.contains("handshake failure", true) -> TlsReason.PROTOCOL
            text.contains("No subject alternative", true) ||
                text.contains("Hostname", true) && text.contains("verif", true) -> TlsReason.HOSTNAME
            text.contains("expired", true) || text.contains("NotYetValid", true) ||
                text.contains("CertificateExpired", true) -> TlsReason.EXPIRED
            else -> TlsReason.UNKNOWN
        }
    }

    /** پیامِ نهاییِ کاربر — هرگز متنِ خام نیست. */
    fun friendly(context: Context, e: Throwable?, origin: ErrorOrigin = ErrorOrigin.NETWORK): String =
        if (e is TemplateApplyCountException) context.getString(
            if (e.usageReset) R.string.bt_reset_count_mismatch
            else R.string.bt_apply_count_mismatch,
            e.reportedCount, e.selectedCount
        ) else if (e is BackupFileException) context.getString(when (e.reason) {
            BackupFileError.TOO_LARGE -> R.string.bk_too_large
            BackupFileError.PASSWORD_REQUIRED -> R.string.bk_need_password
            BackupFileError.AUTHENTICATION -> R.string.bk_auth_failed
            BackupFileError.INVALID -> R.string.bk_invalid
            BackupFileError.UNSUPPORTED -> R.string.bk_unsupported
        }) else when (kindOf(e, origin)) {
            ApiErrorKind.OFFLINE -> context.getString(R.string.err_offline_panel)
            ApiErrorKind.TIMEOUT -> context.getString(R.string.err_timeout_panel)
            ApiErrorKind.TLS -> when (tlsReason(e)) {
                TlsReason.CHAIN -> context.getString(R.string.err_tls_chain)
                TlsReason.PROTOCOL -> context.getString(R.string.err_tls_protocol)
                TlsReason.HOSTNAME -> context.getString(R.string.err_tls_hostname)
                TlsReason.EXPIRED -> context.getString(R.string.err_tls_expired)
                TlsReason.UNKNOWN -> context.getString(R.string.err_tls_panel)
            }
            ApiErrorKind.UNAUTHORIZED -> context.getString(R.string.us_session_expired)
            // ۴۰۳ پنل دو طعم دارد: «نقش/کلید API این مجوز را ندارد» و «دامنهٔ مجوز کافی
            // نیست» (scope=own در برابر ALL). از PasarGuard v5.5 سخت‌گیریِ RBAC روی
            // کلیدهای API و bulkها بیشتر شده، پس متنِ خودِ پنل (اگر آمده باشد) به پیام
            // اضافه می‌شود تا ادمین بداند دقیقاً چه چیزی کم است، نه فقط «اجازه ندارید».
            ApiErrorKind.FORBIDDEN -> panelDetail(e)
                ?.takeIf { it.isNotBlank() }
                ?.let { context.getString(R.string.err_forbidden_detail_fmt, it) }
                ?: context.getString(R.string.err_forbidden_panel)
            ApiErrorKind.NOT_FOUND -> context.getString(R.string.err_not_found_panel)
            ApiErrorKind.SERVER -> context.getString(R.string.err_server_fmt, httpCodeOf(e) ?: 500)
            ApiErrorKind.VALIDATION -> panelDetail(e)
                ?.let { context.getString(R.string.err_validation_fmt, it) }
                ?: context.getString(R.string.err_generic)
            ApiErrorKind.WRITE_UNCONFIRMED -> context.getString(R.string.err_write_unconfirmed)
            ApiErrorKind.LOCAL_PERMISSION -> context.getString(R.string.err_local_permission)
            ApiErrorKind.LOCAL_STORAGE -> context.getString(R.string.err_local_storage)
            ApiErrorKind.UNKNOWN -> context.getString(R.string.err_generic)
        }
}
