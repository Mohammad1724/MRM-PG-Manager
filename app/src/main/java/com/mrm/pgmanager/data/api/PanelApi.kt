package com.mrm.pgmanager.data.api

import com.mrm.pgmanager.utils.DateLogic
import com.mrm.pgmanager.utils.PanelAddressError
import com.mrm.pgmanager.utils.PanelAddressResult
import com.mrm.pgmanager.utils.parsePanelAddress
import com.mrm.pgmanager.data.model.AdminSelf
import com.mrm.pgmanager.data.model.PermissionScope
import com.mrm.pgmanager.data.model.BulkCreateResult
import com.mrm.pgmanager.data.model.CountMetric
import com.mrm.pgmanager.data.model.Group
import com.mrm.pgmanager.data.model.GroupDetail
import com.mrm.pgmanager.data.model.AdminList
import com.mrm.pgmanager.data.model.AdminRoleList
import com.mrm.pgmanager.data.model.AdminNotificationToggles
import com.mrm.pgmanager.data.model.PanelAdmin
import com.mrm.pgmanager.data.model.PanelAdminRole
import com.mrm.pgmanager.data.model.PanelCustomVariable
import com.mrm.pgmanager.data.model.PanelRoleAccess
import com.mrm.pgmanager.data.model.PanelRoleFeatures
import com.mrm.pgmanager.data.model.PanelRoleHwid
import com.mrm.pgmanager.data.model.PanelRoleLimits
import com.mrm.pgmanager.data.model.NextPlan
import com.mrm.pgmanager.data.model.NodeRealtime
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.UserDevice
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.UserQuery
import com.mrm.pgmanager.data.model.UsersPage
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.StatsRange
import com.mrm.pgmanager.data.model.SystemStats
import com.mrm.pgmanager.data.model.TemplateOptions
import com.mrm.pgmanager.data.model.TrafficPoint
import com.mrm.pgmanager.data.model.NodeUsage
import com.mrm.pgmanager.data.model.OutboundUsage
import com.mrm.pgmanager.data.model.NodeTrafficPoint
import com.mrm.pgmanager.data.model.OnlineIp
import com.mrm.pgmanager.data.model.SubUpdate
import com.mrm.pgmanager.data.model.SubUpdateList
import com.mrm.pgmanager.data.model.UserRef
import com.mrm.pgmanager.data.model.CleanupPreview
import com.mrm.pgmanager.data.model.PanelGeneralSettings
import com.mrm.pgmanager.data.model.OnHoldAction
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.PanelSettings
import com.mrm.pgmanager.data.model.ApiKeyList
import com.mrm.pgmanager.data.model.PanelApiKey
import com.mrm.pgmanager.data.model.CreatedApiKey
import com.mrm.pgmanager.data.model.ApiKeyQuota
import com.mrm.pgmanager.data.model.PanelGeneralSection
import com.mrm.pgmanager.data.model.PanelSubscriptionSection
import com.mrm.pgmanager.data.model.PanelHwidSection
import com.mrm.pgmanager.data.model.PanelNotificationSection
import com.mrm.pgmanager.data.model.PanelNotificationEnableSection
import com.mrm.pgmanager.data.model.PanelTelegramBotSection
import com.mrm.pgmanager.data.model.PanelWebhookSection
import com.mrm.pgmanager.data.model.PanelRuntimeSettings
import com.mrm.pgmanager.data.model.PanelCleanupSettings
import com.mrm.pgmanager.data.storage.offlineCacheOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * پنل به درخواستِ احرازهویت‌شده ۴۰۱ داده: JWT منقضی/باطل شده (مثلاً پس از تغییرِ رمز)
 * یا کلید API غیرفعال/حذف شده است. پیام عمداً «401» را دارد تا کدهای قدیمی‌ای که
 * `message.contains("401")` می‌کنند هم همچنان درست کار کنند.
 */
class SessionExpiredException(message: String = "401 Unauthorized: session expired") : RuntimeException(message)

/** The server may have applied a mutation even though its result could not be confirmed. */
class PanelWriteUnconfirmedException(cause: java.io.IOException? = null) :
    java.io.IOException("The panel operation could not be confirmed", cause)

/** Cleanup delete partially succeeded: [deleted] of [total] are gone. */
internal class CleanupDeleteException(
    val deleted: Int,
    val total: Int,
    cause: Throwable? = null
) : IllegalStateException("Deleted $deleted of $total cleanup users", cause)

/** Role bulk delete partially succeeded: [deleted] of [total] are gone. */
internal class BulkRoleDeleteException(
    val deleted: Int,
    val total: Int,
    cause: Throwable
) : IllegalStateException("Deleted $deleted of $total roles", cause)

object PanelApi {
    private val unauthorizedCode = Regex("""^(?:[^:\r\n]*:\s*)?401(?:\s|$)""")

    /** Recognize typed session expiry and the legacy `...: 401 ...` login error. */
    fun isUnauthorized(e: Throwable?): Boolean =
        e is SessionExpiredException || e?.message?.let(unauthorizedCode::containsMatchIn) == true

    /**
     * کلاینتی که **فقط TLS 1.2** حرف می‌زند.
     *
     * چرا لازم است: روی برخی پنل‌های self-hosted (و برخی واسط‌های شبکه) هندشیکِ
     * TLS 1.3 پاسخ نمی‌گیرد یا نیمه‌کاره رها می‌شود، در حالی که همان سرور با 1.2
     * بی‌مشکل جواب می‌دهد. تلاشِ آخرِ ورود با این کلاینت انجام می‌شود — بدونِ
     * اینکه امنیتِ مسیرِ عادی کم شود (پیش‌فرض همان TLS 1.3 می‌ماند).
     */
    private val clientTls12: OkHttpClient by lazy {
        client.newBuilder()
            // فقط TLS؛ CLEARTEXT عمداً نیست: این کلاینت فقط برای آخرین تلاشِ ورودِ
            // https به‌کار می‌رود و مبادلهٔ توکن روی متنِ ساده هرگز نباید ممکن باشد.
            // MODERN_TLS (TLS 1.3+) و COMPATIBLE_TLS (TLS 1.2 با رمزهای قدیمی‌تر)
            // با هم هندشیکِ سازگار با پنل‌های self-hosted را پوشش می‌دهند.
            .connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS, okhttp3.ConnectionSpec.COMPATIBLE_TLS))
            .build()
    }

    /** آدرسِ نرمال‌شده با همان قاعده‌ای که خودِ اپ استفاده می‌کند (برای ابزارِ تشخیصی). */
    internal fun normalizedBaseForDiagnostics(address: String): String = baseUrl(address)

    private object CoreWriteMarker
    private object NodeWriteMarker
    private object NodeLogMarker
    private object ReadOnlyPostMarker
    /** Login probe: its 401 means "bad key", not an expired saved session. */
    private object SuppressSessionExpiryMarker

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        // Keep-alive ۵ دقیقه‌ای: پولینگ و ورکر ۱۵دقیقه‌ای اتصال TLS را
        // دوباره استفاده می‌کنند و هندشیک تکراری نمی‌زنند.
        .connectionPool(okhttp3.ConnectionPool(5, 5, TimeUnit.MINUTES))
        .addInterceptor { chain ->
            // ۴۰۱ برای درخواست‌های احرازهویت‌شده در یک نقطه به استثنای تایپ‌دار تبدیل می‌شود.
            // درخواستِ لاگین (بدون هدرِ auth) مستثناست تا «رمز اشتباه» با «نشست منقضی» قاطی نشود.
            val request = chain.request()
            val response = chain.proceed(request)
            val authenticated = request.header("Authorization") != null || request.header("X-Api-Key") != null
            if (response.code == 401 && authenticated) {
                response.close()
                // Central expiry: whichever screen/worker issued this
                // request, the app shell hears about it and expires the
                // session (it ignores sessions no longer active).
                if (request.tag(SuppressSessionExpiryMarker::class.java) == null) {
                    request.tag(Session::class.java)?.let {
                        com.mrm.pgmanager.data.SessionExpiry.publish(it)
                    }
                }
                throw SessionExpiredException()
            }
            response
        }
        .addInterceptor { chain ->
            val request = chain.request()
            val isRead = request.method == "GET" || request.method == "HEAD"
            if (!isRead) {
                // An IO failure or a 503 can arrive after a mutation was applied. Do not
                // repeat it, including OkHttp's own Retry-After: 0 follow-up. DELETE's
                // usual empty body is wrapped too; some endpoints mutate without a body.
                val body = request.body ?: "".toRequestBody()
                val singleAttempt = request.newBuilder()
                    .method(request.method, if (body.isOneShot()) body else oneShot(body))
                    .build()
                val authenticated = request.header("Authorization") != null || request.header("X-Api-Key") != null
                val isMutation = authenticated && request.tag(ReadOnlyPostMarker::class.java) == null
                try {
                    val response = chain.proceed(singleAttempt)
                    if (isMutation && response.code >= 500) {
                        response.close()
                        throw PanelWriteUnconfirmedException()
                    }
                    return@addInterceptor response
                } catch (error: java.io.IOException) {
                    if (!isMutation || chain.call().isCanceled() || error is PanelWriteUnconfirmedException) throw error
                    throw PanelWriteUnconfirmedException(error)
                }
            }
            // A log connection has its own bounded reconnect policy, not the read retry loop.
            if (request.tag(NodeLogMarker::class.java) != null) return@addInterceptor chain.proceed(request)
            var lastError: java.io.IOException? = null
            for (attempt in 0 until 3) {
                try {
                    return@addInterceptor chain.proceed(request)
                } catch (e: java.io.IOException) {
                    if (chain.call().isCanceled()) throw e
                    lastError = e
                    if (attempt < 2) Thread.sleep(400)
                }
            }
            throw lastError ?: java.io.IOException("retry exhausted")
        }
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            if (!response.isRedirect) return@addNetworkInterceptor response
            val target = response.header("Location")?.let { request.url.resolve(it) }
            val sameOrigin = target != null && target.scheme == request.url.scheme &&
                target.host == request.url.host && target.port == request.url.port
            val isRead = request.method == "GET" || request.method == "HEAD"
            // OkHttp strips Authorization on cross-origin redirects, but not X-Api-Key.
            // Keep same-origin read redirects for compatibility; never redirect a write.
            if (!isRead || !sameOrigin) response.newBuilder().removeHeader("Location").build()
            else response
        }
        .build()
    // Sensitive infrastructure requests do not forward custom API-key headers through redirects.
    private val infrastructureReadClient: OkHttpClient by lazy {
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }
    private val infrastructureWriteClient: OkHttpClient by lazy {
        infrastructureReadClient.newBuilder().retryOnConnectionFailure(false).build()
    }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    /** OkHttp can retry a 503 with Retry-After: 0 even when connection retries are disabled. */
    private fun oneShot(body: RequestBody): RequestBody = object : RequestBody() {
        override fun contentType() = body.contentType()
        override fun contentLength() = body.contentLength()
        override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
        override fun isOneShot() = true
    }

    /** A quiet SSE connection has no read timeout, redirects or network/503 handshake replay. */
    private val streamClient: OkHttpClient by lazy {
        infrastructureReadClient.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                // OkHttp follows 503 Retry-After: 0 even when connection retries are disabled.
                if (response.code == 503 && response.header("Retry-After")?.toLongOrNull() == 0L) {
                    response.newBuilder().removeHeader("Retry-After").build()
                } else response
            }
            .build()
    }

    /** بدنهٔ خالیِ JSON برای POSTهایی که پارامتر ندارند (مثلِ چرخشِ کلیدِ API). */
    private const val EMPTY_JSON = "{}"

    /**
     * هدفِ «کاربرانِ بی‌فعال» — از PasarGuard **v5.5** به `ExpiredUsersQuery.target`
     * اضافه شد و برخلافِ بقیه، فیلترِ `expired_before` را **الزامی** می‌کند.
     *
     * عمداً **قبل از** [CLEANUP_TARGETS] تعریف شده: در Kotlin ارجاعِ رو‌به‌جلو در
     * مقداردهیِ اولیهٔ property مجاز نیست («Variable must be initialized») و
     * همین ترتیب یک بار CI را سرخ کرد.
     */
    internal const val CLEANUP_INACTIVE = "inactive"

    /** مقادیرِ مجازِ `target` برای پاک‌سازی — همان `ExpiredUsersQuery.target` پنل. */
    internal val CLEANUP_TARGETS = listOf("expired", "limited", "on_hold", "disabled", CLEANUP_INACTIVE)

    /** جدول‌های مصرفی که پنل اجازهٔ پاک‌کردنشان را می‌دهد (`UsageTable`). */
    internal val USAGE_TABLES = listOf("node_user_usages", "node_usages")

    /** اکشن‌های مجازِ `POST /api/nodes/bulk/{action}` — همان شش‌تای پنل. */
    internal val BULK_NODE_ACTIONS = listOf("delete", "disable", "enable", "reset", "reconnect", "update")

    /** مقادیرِ مجازِ `on_hold_timeout_action` در پنل (`OnHoldTimeoutAction`، v5.5). */
    internal val ON_HOLD_ACTIONS = listOf(OnHoldAction.ACTIVATE, OnHoldAction.DISABLE, OnHoldAction.DELETE)

    /**
     * سقفِ ثانیه‌ایِ پنل برای `next_plan.expire` و `on_hold_expire_duration`
     * (`MAX_ON_HOLD_EXPIRE_DURATION_SECONDS = 2_147_483_647` در `app/models/validators.py`).
     *
     * از PasarGuard **v5.5** پنل این سقف را برای `next_plan` هم اعمال می‌کند
     * (`UserWithValidator.validate_next_plan`). بدونِ کلمپ، یک ورودیِ بزرگ (مثلاً
     * «۳۰۰۰۰۰ روز») به‌جای پیامِ روشن، ۴۲۲ خامِ pydantic می‌گرفت.
     */
    internal const val MAX_PLAN_SECONDS = 2_147_483_647L

    /**
     * فقط برای تست‌های واحد: MockWebServer روی `http://localhost` بالا می‌آید و مسیرِ
     * ورود (`login`/`loginWithApiKey`) از [baseUrl] می‌گذرد که http را رد می‌کند.
     * در اپ همیشه false است؛ حتی برای loopback، چون manifest cleartext را بسته است.
     */
    @androidx.annotation.VisibleForTesting
    internal var allowCleartextLoopbackForTests = false

    private fun baseUrl(input: String): String {
        // یک قاعدهٔ مشترک با فرم ورود (PanelAddress): طرحِ بزرگ‌حروف، IPv6
        // بدون کروشه و زیرمسیر پنل همان‌جا حل می‌شوند؛ اینجا فقط http رد می‌شود.
        val address = when (val parsed = parsePanelAddress(input)) {
            is PanelAddressResult.Ok -> parsed.address
            is PanelAddressResult.Err -> when (parsed.error) {
                PanelAddressError.EMPTY -> error("Panel address is required")
                PanelAddressError.INVALID -> error("Invalid URL")
            }
        }
        // اپ با usesCleartextTraffic=false ساخته شده؛ http بدونِ پیامِ واضح در لایهٔ شبکه fail می‌شد.
        require(!address.isHttp || (allowCleartextLoopbackForTests && address.isLoopback)) {
            "Cleartext http is not supported, use https"
        }
        return address.baseUrl
    }

    /**
     * مسیرِ پایهٔ یک کاربر.
     *
     * پنل از v3.2 مسیرهای `/api/user/by-id/{id}` را دارد و مسیرهای `/api/user/{username}`
     * را deprecated کرده (طبق docstring پنل در v6 حذف می‌شوند). چون اپ همین حالا هم به
     * مسیرهای v5 (`/disabled`، `users/counts`) وابسته است، by-id همیشه در دسترس است.
     * مسیرِ username فقط برای رکوردهای بدونِ id (مثلاً کشِ قدیمی) به‌عنوانِ پشتیبان می‌ماند.
     */
    /**
     * The panel search is a SQL LIKE: a literal % or _ typed by the
     * admin must not act as a wildcard matching everyone. Backslash is
     * LIKE's default escape in Postgres/SQLite.
     */
    internal fun escapeSearchWildcards(raw: String): String =
        raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun userUrl(session: Session, user: PanelUser): String =
        if (user.id > 0L) "${session.baseUrl}/api/user/by-id/${user.id}"
        else "${session.baseUrl}/api/user/${URLEncoder.encode(user.username, "UTF-8")}"

    /** هدرِ احراز هویت: کلید API با `X-Api-Key` (روشِ توصیه‌شدهٔ پنل)، JWT با `Bearer`. */
    private fun requestBuilder(session: Session, url: String): Request.Builder {
        val builder = Request.Builder().url(url).tag(Session::class.java, session)
        return if (session.isApiKey) builder.header("X-Api-Key", session.token)
        else builder.header("Authorization", "Bearer ${session.token}")
    }

    /**
     * `&start=…&end=…` برای درخواست‌های آمار — همیشه هر دو با هم و با یک offset.
     * شروعِ تنها پنل را به پیش‌فرضِ UTC برای `end` می‌رساند و `validate_dates`
     * درخواست را با ۴۰۰ رد می‌کند (جزئیات در [StatsRange.startEndIso]).
     */
    private fun StringBuilder.appendStatsRange(range: StatsRange) {
        val (startIso, endIso) = range.startEndIso()
        append("&start="); append(URLEncoder.encode(startIso, "UTF-8"))
        append("&end="); append(URLEncoder.encode(endIso, "UTF-8"))
    }

    /**
     * پیامِ خطای خوانا از بدنهٔ پاسخ: پنل خطاها را به‌شکلِ `{"detail": "..."}` می‌دهد
     * (یا برای ۴۲۲ آرایه‌ای از `{loc, msg}`). به‌جای نشان‌دادنِ JSON خام، همان متن را برمی‌داریم.
     */
    internal fun errorDetail(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return runCatching {
            val detail = JSONObject(body).opt("detail") ?: return@runCatching body.take(250)
            when (detail) {
                is String -> detail
                is org.json.JSONArray -> (0 until detail.length()).mapNotNull { i ->
                    val item = detail.optJSONObject(i) ?: return@mapNotNull detail.optString(i).takeIf { it.isNotBlank() }
                    val loc = item.optJSONArray("loc")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }
                        ?.filterNot { it == "body" || it == "query" || it == "path" }?.joinToString(".")
                    listOfNotNull(loc?.takeIf { it.isNotBlank() }, item.optString("msg").takeIf { it.isNotBlank() }).joinToString(": ")
                }.joinToString("; ")
                is JSONObject -> detail.toString()
                else -> detail.toString()
            }
        }.getOrDefault(body.take(250)).take(300)
    }

    suspend fun login(address: String, username: String, password: String): Session = withContext(Dispatchers.IO) {
        require(username.isNotBlank() && password.isNotBlank()) { "Credentials required" }
        val base = baseUrl(address)
        val body = FormBody.Builder().add("username", username).add("password", password).build()
        val request = Request.Builder().url("$base/api/admin/token").post(body).build()
        // ورود idempotent است، پس تکرار بی‌خطر است — و خطای هندشیکِ TLS در عمل
        // گذرا است (فیلتر/واسطِ شبکه/مشکلِ 1.3). سه تلاش، بدونِ دو منبعِ حقیقت:
        //  ۱) کلاینتِ پیش‌فرض   ۲) دوباره بعد از ۴۰۰ms   ۳) با TLS 1.2
        // فقط `SSLException` را دوباره می‌کوشیم؛ ۴۰۱/۴۰۳ یعنی سرور جواب داده و
        // تکرار بی‌معناست.
        var lastTlsError: Throwable? = null
        val attempts = listOf(client to 0L, client to 400L, clientTls12 to 0L)
        for ((httpClient, delayMs) in attempts) {
            if (delayMs > 0) Thread.sleep(delayMs)
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Login failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
                    val token = JSONObject(response.body?.string() ?: error("Empty login response")).getString("access_token")
                    return@withContext Session(base, token, username)
                }
            } catch (e: javax.net.ssl.SSLException) {
                lastTlsError = e
            }
        }
        throw lastTlsError ?: IllegalStateException("Login failed")
    }

    /**
     * `GET /api/admin` با همان الگوی تلاشِ TLS که [login] دارد: کلاینت پیش‌فرض،
     * یک بار تکرار پس از ۴۰۰ms و در پایان کلاینت TLS 1.2. فقط `SSLException` تکرار
     * می‌شود؛ ۴۰۱ (که اینترسپتور آن را به [SessionExpiredException] تبدیل می‌کند)
     * فوراً بالا می‌رود چون تکرارش بی‌معناست.
     *
     * چرا لازم است: ورود با کلید API قبلاً فقط یک تلاش با کلاینت پیش‌فرض داشت،
     * پس روی پنل‌های self-hosted ای که هندشیک TLS 1.3 نیمه‌کاره می‌ماند، ورود
     * رمزی موفق می‌شد ولی ورود با کلید شکست می‌خورد (عدم تقارن L3 ممیزی لاگین).
     */
    private fun fetchAdminWithTlsFallback(
        session: Session,
        suppressSessionExpiry: Boolean = false
    ): AdminSelf {
        var lastTlsError: Throwable? = null
        val attempts = listOf(client to 0L, client to 400L, clientTls12 to 0L)
        for ((httpClient, delayMs) in attempts) {
            if (delayMs > 0) Thread.sleep(delayMs)
            try {
                val request = requestBuilder(session, "${session.baseUrl}/api/admin").get()
                    .apply {
                        if (suppressSessionExpiry) {
                            tag(SuppressSessionExpiryMarker::class.java, SuppressSessionExpiryMarker)
                        }
                    }
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Admin fetch failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
                    return parseAdminSelf(JSONObject(response.body?.string() ?: error("Empty admin response")))
                }
            } catch (e: javax.net.ssl.SSLException) {
                lastTlsError = e
            }
        }
        throw lastTlsError ?: IllegalStateException("Admin fetch failed")
    }

    /**
     * ورود با کلید API پنل (`pg_key_<uuid4>`؛ Settings → API Keys).
     *
     * پنل endpoint جداگانه‌ای برای اعتبارسنجیِ کلید ندارد؛ `GET /api/admin` را با
     * `X-Api-Key` می‌زنیم: اگر کلید معتبر باشد ادمینِ صاحبِ کلید برمی‌گردد و
     * نامِ او را برای نمایش در نشست نگه می‌داریم. کلیدِ نامعتبر/غیرفعال → ۴۰۱.
     */
    suspend fun loginWithApiKey(address: String, apiKey: String): Session = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        require(
            Regex("^" + Regex.escape(Session.API_KEY_PREFIX) +
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
                .matches(key)
        ) { "Invalid API key" }
        val base = baseUrl(address)
        val probe = Session(base, key, "")
        val admin = try {
            fetchAdminWithTlsFallback(probe, suppressSessionExpiry = true)
        } catch (e: SessionExpiredException) {
            error("Login failed: 401 invalid API key")
        }
        Session(base, key, admin.username)
    }

    /** ادمینِ فعلی و مجوزهایش — `GET /api/admin` (برای همهٔ ادمین‌ها مجاز است). */
    suspend fun currentAdmin(session: Session): AdminSelf = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admin").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Admin fetch failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            parseAdminSelf(JSONObject(response.body?.string() ?: error("Empty admin response")))
        }
    }

    internal fun parseAdminSelf(a: JSONObject): AdminSelf {
        val role = a.optJSONObject("role")
        // همان پارسرِ نقش‌ها: یک نگاشت، یک شکل — تفاوتِ دو پیاده‌سازی اینجا
        // یعنی «چرا دکمه‌ام پنهان است» با «چرا برای همکارم پنهان است» یکی نباشد.
        val permissions = parsePermissionMap(role?.optJSONObject("permissions"))
        val access = role?.optJSONObject("access")
        val features = role?.optJSONObject("features")
        val limits = role?.optJSONObject("limits")
        fun intList(arr: org.json.JSONArray?): List<Int>? = arr?.let { (0 until it.length()).map { i -> it.optInt(i) } }
        return AdminSelf(
            id = a.optInt("id"),
            username = a.optString("username"),
            isOwner = role?.optBoolean("is_owner", false) ?: false,
            roleName = role?.optString("name").orEmpty(),
            permissions = permissions,
            requireTemplate = access?.optBoolean("require_template", false) ?: false,
            allowedTemplateIds = intList(access?.optJSONArray("allowed_template_ids")),
            allowedGroupIds = intList(access?.optJSONArray("allowed_group_ids")),
            canUseResetStrategy = features?.optBoolean("can_use_reset_strategy", true) ?: true,
            canUseNextPlan = features?.optBoolean("can_use_next_plan", true) ?: true,
            maxUsers = limits?.takeIf { !it.isNull("max_users") }?.optInt("max_users"),
            totalUsers = a.optInt("total_users", 0)
        )
    }

    suspend fun systemStats(session: Session): SystemStats = coroutineScope {
        val request = requestBuilder(session, "${session.baseUrl}/api/system").get().build()
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            launch(Dispatchers.IO) {
                try {
                    val stats = call.execute().use { response ->
                        if (!response.isSuccessful) error("System stats failed: ${response.code}")
                        val o = JSONObject(response.body?.string() ?: "{}")
                        SystemStats(
                            uptimeSeconds = o.optLong("uptime_seconds"), memTotal = o.optLong("mem_total"), memUsed = o.optLong("mem_used"),
                            diskTotal = o.optLong("disk_total"), diskUsed = o.optLong("disk_used"), cpuCores = o.optInt("cpu_cores"), cpuUsage = o.optDouble("cpu_usage").toFloat(),
                            totalUsers = o.optInt("total_user"), onlineUsers = o.optInt("online_users"), activeUsers = o.optInt("active_users"),
                            expiredUsers = o.optInt("expired_users"), limitedUsers = o.optInt("limited_users"), disabledUsers = o.optInt("disabled_users"), onHoldUsers = o.optInt("on_hold_users"),
                            incomingBandwidth = o.optLong("incoming_bandwidth"), outgoingBandwidth = o.optLong("outgoing_bandwidth"),
                            version = o.optString("version").takeIf { it != "null" }.orEmpty()
                        )
                    }
                    if (continuation.isActive) continuation.resume(stats)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
        }
    }

    /** null بودن مقدار هر node در API یعنی نود در دسترس نیست. */
    suspend fun nodeOnlineStates(session: Session): Map<Int, Boolean> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/nodes/realtime_stats").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Node stats failed: ${response.code}")
            val root = JSONObject(response.body?.string() ?: "{}")
            root.keys().asSequence().associate { key -> (key.toIntOrNull() ?: -1) to !root.isNull(key) }.filterKeys { it > 0 }
        }
    }

    /**
     * مصرفِ ترافیکِ **یک کاربرِ مشخص** در یک بازهٔ زمانی.
     * اندپوینت: `GET /api/user/{username}/usage` (پیشوندِ روتر مفرد است).
     * پاسخ همان ساختارِ usageِ گروهی است: `{stats: {user_id: [{period_start, total_traffic}]}}`
     * ولی چون فقط یک کاربر است، معمولاً یک کلید بیشتر ندارد.
     *
     * برخلافِ [trafficUsage] اینجا کلیدها را جمع نمی‌کنیم بلکه همه را در یک سری ادغام
     * می‌کنیم تا اگر پنل به تفکیکِ نود پاسخ داد هم درست کار کند.
     */
    suspend fun userTrafficUsage(
        session: Session,
        user: PanelUser,
        range: StatsRange = StatsRange.LAST_7D
    ): List<TrafficPoint> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(userUrl(session, user)); append("/usage")
            append("?period="); append(range.period)
            appendStatsRange(range)
        }
        val request = requestBuilder(session, url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("User usage failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val root = JSONObject(response.body?.string() ?: "{}")
            val stats = root.optJSONObject("stats") ?: return@use emptyList()
            val totals = linkedMapOf<String, Long>()
            stats.keys().forEach { key ->
                val arr = stats.optJSONArray(key) ?: return@forEach
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val time = p.optString("period_start")
                    totals[time] = (totals[time] ?: 0L) + p.optLong("total_traffic")
                }
            }
            totals.entries.sortedBy { it.key }.map { TrafficPoint(it.key, it.value) }
        }
    }

    /**
     * مصرفِ ترافیک همهٔ کاربران در یک بازهٔ زمانی.
     * پنل `period` را از میان minute/hour/day/month می‌پذیرد و `start`/`end` را
     * به‌صورت ISO-8601 آگاه از timezone. اگر `nodeId` بدهیم فقط همان نود لحاظ می‌شود.
     */
    suspend fun trafficUsage(
        session: Session,
        range: StatsRange = StatsRange.LAST_24H,
        nodeId: Int? = null
    ): List<TrafficPoint> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(session.baseUrl); append("/api/users/usage")
            append("?period="); append(range.period)
            appendStatsRange(range)
            if (nodeId != null) { append("&node_id="); append(nodeId) }
        }
        val request = requestBuilder(session, url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Traffic usage failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val root = JSONObject(response.body?.string() ?: "{}")
            val stats = root.optJSONObject("stats") ?: return@use emptyList()
            val totals = linkedMapOf<String, Long>()
            stats.keys().forEach { key ->
                val arr = stats.optJSONArray(key) ?: return@forEach
                for (i in 0 until arr.length()) { val p = arr.optJSONObject(i) ?: continue; val time = p.optString("period_start"); totals[time] = (totals[time] ?: 0L) + p.optLong("total_traffic") }
            }
            totals.entries.sortedBy { it.key }.map { TrafficPoint(it.key, it.value) }
        }
    }

    /**
     * ترافیکِ نودها به تفکیکِ نود — `GET /api/node/usage?group_by_node=true` (مجوزِ `nodes.stats`).
     * پاسخ: `{"stats": {"<node_id>": [{"period_start", "uplink", "downlink"}, …]}}`.
     * با `nodeId` فقط همان نود می‌آید؛ پنل فقط سطل‌های کاملِ زمانی را برمی‌گرداند.
     */
    suspend fun nodeUsage(
        session: Session,
        range: StatsRange = StatsRange.LAST_24H,
        nodeId: Int? = null
    ): List<NodeUsage> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(session.baseUrl); append("/api/node/usage")
            append("?period="); append(range.period)
            appendStatsRange(range)
            append("&group_by_node=true")
            if (nodeId != null) { append("&node_id="); append(nodeId) }
        }
        val request = requestBuilder(session, url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Node usage failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val root = JSONObject(response.body?.string() ?: "{}")
            val stats = root.optJSONObject("stats") ?: return@use emptyList()
            stats.keys().asSequence().mapNotNull { key ->
                val id = key.toIntOrNull() ?: return@mapNotNull null
                val arr = stats.optJSONArray(key) ?: return@mapNotNull null
                val points = (0 until arr.length()).mapNotNull { i ->
                    val p = arr.optJSONObject(i) ?: return@mapNotNull null
                    NodeTrafficPoint(p.optString("period_start"), p.optLong("uplink"), p.optLong("downlink"))
                }.sortedBy { it.timestamp }
                NodeUsage(id, points)
            }.sortedByDescending { it.total }.toList()
        }
    }

    /** PasarGuard 5.6: usage per outbound tag, for all nodes or a selected node. */
    suspend fun outboundUsage(
        session: Session,
        range: StatsRange = StatsRange.LAST_24H,
        nodeId: Int? = null
    ): List<OutboundUsage> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(session.baseUrl); append("/api/node/usage/outbounds")
            append("?period="); append(range.period)
            appendStatsRange(range)
            if (nodeId != null) { append("&node_id="); append(nodeId) }
        }
        val request = requestBuilder(session, url).get().build()
        OutboundUsage.fromResponse(executeCancellableInfrastructureJson(request))
    }

    /**
     * نمودارِ تعدادِ کاربران بر اساس یک متریک (online / expired / limited).
     * اندپوینت: `GET /api/users/counts/{metric}` — پاسخ همان ساختارِ usage است
     * ولی به‌جای total_traffic فیلدِ count دارد.
     */
    suspend fun userCountMetric(
        session: Session,
        metric: CountMetric = CountMetric.ONLINE,
        range: StatsRange = StatsRange.LAST_24H
    ): com.mrm.pgmanager.data.model.UserCountMetricResult = withContext(Dispatchers.IO) {
        val url = buildString {
            append(session.baseUrl); append("/api/users/counts/"); append(metric.apiName)
            append("?period="); append(range.period)
            appendStatsRange(range)
        }
        val request = requestBuilder(session, url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("User count failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val root = JSONObject(response.body?.string() ?: "{}")
            // عددِ رسمیِ پنل برای برچسبِ «Count During Period»؛ قلهٔ سری نیست.
            val countDuringPeriod = if (root.has("count_during_period") && !root.isNull("count_during_period"))
                root.optLong("count_during_period") else null
            val stats = root.optJSONObject("stats")
                ?: return@use com.mrm.pgmanager.data.model.UserCountMetricResult(emptyList(), countDuringPeriod)
            val totals = linkedMapOf<String, Long>()
            stats.keys().forEach { key ->
                val arr = stats.optJSONArray(key) ?: return@forEach
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val time = p.optString("period_start")
                    // پنل بسته به متریک ممکن است count یا total را برگرداند.
                    val v = if (p.has("count")) p.optLong("count") else p.optLong("total")
                    // راستی‌آزمایی با سورسِ پنل v5.4.1 (`crud/user.py:get_user_count_metric_stats`):
                    // بدونِ group_by_node/node_id پاسخ فقط یک کلیدِ تجمیعی (`-1`) دارد،
                    // پس در عمل یک مقدار در هر بازهٔ زمانی هست و maxOf با sum برابر است.
                    // اگر روزی group_by_node اضافه شد، شمارشِ کاربرانِ متمایز در چند نود
                    // نه با max درست می‌شود نه با sum (هم‌پوشانی دارد)؛ باید سراغ فیلدِ
                    // بالاسطحیِ `count_during_period` رفت. maxOf عمداً برای شکلِ فعلی نگه داشته شد.
                    totals[time] = maxOf(totals[time] ?: 0L, v)
                }
            }
            com.mrm.pgmanager.data.model.UserCountMetricResult(
                totals.entries.sortedBy { it.key }.map { TrafficPoint(it.key, it.value) },
                countDuringPeriod
            )
        }
    }

    /**
     * فهرست نودها برای فیلترِ نمودارها — `GET /api/nodes` (مجوز `nodes.read`).
     *
     * ۴۰۳ عمداً به «لیست خالی» تبدیل می‌شود (نقش بدونِ مجوز، نودی برای دیدن ندارد)؛
     * ولی خطای گذرای شبکه باید پرتاب شود تا فراخوان لیستِ کش‌شده‌اش را نگه دارد و
     * صفحه «این پنل نودی ندارد»ِ دروغ نشان ندهد (هم‌راستا با رفع D3 داشبورد).
     */
    suspend fun nodes(session: Session): List<PanelNode> = fetchNodes(session, strict = false)

    /** Management and logs must distinguish forbidden or malformed responses from an empty list. */
    internal suspend fun nodesStrict(session: Session): List<PanelNode> = fetchNodes(session, strict = true)

    /**
     * Lightweight node list — `GET /api/nodes/simple` (`nodes.read_simple`):
     * id/name/status only, enough for the log picker without `nodes.read`.
     */
    internal suspend fun nodesSimple(session: Session): List<PanelNode> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/nodes/simple?all=true").get().build()
        val body = executeJsonForBody(request)
        val arr = body.optJSONArray("nodes") ?: throw IllegalArgumentException("Invalid nodes response")
        List(arr.length()) { i ->
            val n = arr.getJSONObject(i)
            require(n.optInt("id") > 0 && n.opt("name") is String && n.opt("status") is String) {
                "Invalid nodes response"
            }
            PanelNode(
                id = n.optInt("id"),
                name = n.optString("name"),
                status = n.optString("status"),
                coreConfigId = if (n.isNull("core_config_id")) null else n.optInt("core_config_id").takeIf { it > 0 }
            )
        }
    }

    private suspend fun fetchNodes(session: Session, strict: Boolean): List<PanelNode> = withContext(Dispatchers.IO) {
        val req = requestBuilder(session, "${session.baseUrl}/api/nodes").get().build()
        val httpClient = if (strict) infrastructureReadClient else client
        httpClient.newCall(req).execute().use { res ->
            if (res.code == 403 && !strict) return@withContext emptyList()
            if (!res.isSuccessful) error("Nodes request failed: ${res.code} ${errorDetail(res.body?.string())}".trim())
            val body = res.body?.string() ?: "{}"
            val arr = runCatching { JSONObject(body).optJSONArray("nodes") }.getOrNull()
                ?: runCatching { org.json.JSONArray(body) }.getOrNull()
                ?: if (strict) throw IllegalArgumentException("Invalid nodes response") else return@withContext emptyList<PanelNode>()
            // `sortedBy` پایدار است: نودهای بدونِ `sort_order` (همه `0`) ترتیبِ خودِ
            // پاسخ را نگه می‌دارند و بقیه همان‌جای پنل می‌نشینند.
            val seenIds = mutableSetOf<Int>()
            List(arr.length()) { i ->
                val n = arr.getJSONObject(i)
                val id = n.optInt("id")
                if (strict) {
                    val rawId = n.opt("id") as? Number
                    require(rawId != null && id > 0 && rawId.toDouble() == id.toDouble() && seenIds.add(id) &&
                        n.opt("name") is String && n.opt("address") is String && n.opt("status") is String) {
                        "Invalid nodes response"
                    }
                }
                PanelNode(
                    id = id,
                    name = n.optString("name", "Node #${n.optInt("id")}"),
                    address = n.optString("address", ""),
                    status = n.optString("status", ""),
                    message = if (n.isNull("message")) null else n.optString("message").takeIf { it.isNotBlank() },
                    xrayVersion = if (n.isNull("xray_version")) null else n.optString("xray_version").takeIf { it.isNotBlank() },
                    nodeVersion = if (n.isNull("node_version")) null else n.optString("node_version").takeIf { it.isNotBlank() },
                    sortOrder = n.optInt("sort_order", 0),
                    uplink = n.optLong("uplink", 0L),
                    downlink = n.optLong("downlink", 0L),
                    dataLimit = n.optLong("data_limit", 0L),
                    coreConfigId = if (n.isNull("core_config_id")) null else n.optInt("core_config_id").takeIf { it > 0 },
                    lifetimeUplink = if (n.isNull("lifetime_uplink")) 0L else n.optLong("lifetime_uplink", 0L),
                    lifetimeDownlink = if (n.isNull("lifetime_downlink")) 0L else n.optLong("lifetime_downlink", 0L)
                )
            }.sortedBy { it.sortOrder }
        }
    }

    /**
     * آمارِ لحظه‌ایِ نودها — `GET /api/nodes/realtime_stats`.
     * کلیدِ null یعنی نود در دسترس نیست (همان چیزی که [nodeOnlineStates] هم
     * از رویش تصمیم می‌گیرد).
     */
    suspend fun nodeRealtimeStats(session: Session): Map<Int, NodeRealtime> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/nodes/realtime_stats").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Node stats failed: ${response.code}")
            val root = JSONObject(response.body?.string() ?: "{}")
            buildMap {
                root.keys().forEach { key ->
                    val id = key.toIntOrNull() ?: return@forEach
                    val o = root.optJSONObject(key) ?: return@forEach
                    put(
                        id,
                        NodeRealtime(
                            memTotal = o.optLong("mem_total"),
                            memUsed = o.optLong("mem_used"),
                            cpuCores = o.optInt("cpu_cores"),
                            cpuUsage = o.optDouble("cpu_usage", 0.0).toFloat(),
                            incomingSpeed = o.optLong("incoming_bandwidth_speed"),
                            outgoingSpeed = o.optLong("outgoing_bandwidth_speed"),
                            uptimeSeconds = o.optLong("uptime")
                        )
                    )
                }
            }
        }
    }

    /** Read-only infrastructure endpoints; HTTP errors are not converted to empty lists. */
    internal suspend fun inboundDetails(session: Session): List<InboundDetail> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/inbounds/details").get().build()
        infrastructureReadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Inbounds request failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            parseInboundDetails(response.body?.string() ?: throw IllegalArgumentException("Empty inbounds response"))
        }
    }

    /**
     * موجودیِ کاملِ اینباندها مثلِ تبِ Inbounds پنل: اندپوینتِ details اینباندِ
     * داخلیِ `api` و پورت‌ها را ندارد، پس با اینباندهایِ کانفیگِ کورها کامل
     * می‌شود. اگر خواندنِ کورها نشد (مثلاً بدونِ مجوزِ cores.read)، همان
     * دادهٔ اندپوینت برمی‌گردد — ناقص، ولی نه خطا.
     */
    internal suspend fun inboundInventory(session: Session): List<InboundDetail> {
        val details = inboundDetails(session)
        val fromCores = try {
            cores(session)
                .filter { it.type == null || it.type == com.mrm.pgmanager.data.model.CoreType.XRAY }
                .flatMap { parseCoreInbounds(it.config, it.id, it.name) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        return mergeInboundInventory(details, fromCores)
    }

    internal suspend fun wireGuardSubnets(session: Session): List<WireGuardSubnet> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/wireguard/subnets").get().build()
        infrastructureReadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("WireGuard request failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            parseWireGuardSubnets(response.body?.string() ?: throw IllegalArgumentException("Empty WireGuard response"))
        }
    }

    /** The returned snapshot holds credentials in memory only and never enters the shared cache. */
    internal suspend fun nodeSnapshot(session: Session, nodeId: Int): NodeSnapshot = withContext(Dispatchers.IO) {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId").get().build()
        infrastructureReadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Node read failed: ${response.code}")
            parseNodeSnapshot(response.body?.string() ?: throw IllegalArgumentException("Empty node response"), nodeId)
        }
    }

    /** Never replay a side-effecting node request; a lost response has an uncertain outcome. */
    private fun executeNodeWrite(request: Request, expectedId: Int? = null, requireResponseId: Boolean = false) {
        try {
            infrastructureWriteClient.newCall(request).execute().use { response ->
                if (response.code >= 500) throw NodeWriteUnconfirmedException()
                // Validation bodies can echo credentials, so never copy them into an exception.
                if (!response.isSuccessful) error("Node request failed: ${response.code}")
                if (requireResponseId) {
                    val id = runCatching {
                        (JSONObject(response.body?.string().orEmpty()).opt("id") as? Number)?.toString()?.toIntOrNull()
                    }.getOrNull()
                    if (id == null || id <= 0 || (expectedId != null && id != expectedId)) throw NodeWriteUnconfirmedException()
                }
            }
        } catch (_: java.io.IOException) {
            throw NodeWriteUnconfirmedException()
        }
    }

    internal suspend fun createNode(session: Session, draft: NodeDraft) = withContext(Dispatchers.IO) {
        val body = oneShot(NodeEditMerge.create(draft).toString().toRequestBody(jsonType))
        val request = requestBuilder(session, "${session.baseUrl}/api/node")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(body).build()
        executeNodeWrite(request, requireResponseId = true)
    }

    internal suspend fun modifyNode(session: Session, initial: NodeSnapshot, draft: NodeDraft) = withContext(Dispatchers.IO) {
        val latest = nodeSnapshot(session, initial.id)
        val changes = NodeEditMerge.update(initial, latest, draft)
        // A PUT restarts an enabled node, so an already-satisfied edit must not send one.
        if (changes.length() == 1 && changes.optInt("api_port", -1) == latest.apiPort) return@withContext
        val body = oneShot(changes.toString().toRequestBody(jsonType))
        val request = requestBuilder(session, "${session.baseUrl}/api/node/${initial.id}")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).put(body).build()
        executeNodeWrite(request, expectedId = initial.id, requireResponseId = true)
    }

    internal suspend fun deleteNode(session: Session, nodeId: Int) = withContext(Dispatchers.IO) {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).delete(oneShot("".toRequestBody())).build()
        executeNodeWrite(request)
    }

    /** This synchronizes users, not the node software. The panel defaults flush_users to true. */
    internal suspend fun syncNodeUsers(session: Session, nodeId: Int) = withContext(Dispatchers.IO) {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/sync?flush_users=true")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).put(oneShot("".toRequestBody(jsonType))).build()
        executeNodeWrite(request, expectedId = nodeId, requireResponseId = true)
    }

    /** Request a node reconnection without replaying an uncertain result. */
    suspend fun reconnectNode(session: Session, nodeId: Int) = withContext(Dispatchers.IO) {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/reconnect")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(oneShot("".toRequestBody(jsonType))).build()
        executeNodeWrite(request)
    }

    /** Reconnect every node (optionally only one core's): POST /api/nodes/reconnect. */
    suspend fun reconnectAllNodes(session: Session) = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/nodes/reconnect")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(oneShot("".toRequestBody(jsonType))).build()
        executeNodeWrite(request)
    }

    /**
     * فعال/غیرفعال‌کردنِ یک نود، همان‌طور که پنل انجام می‌دهد: PUT کامل با
     * `status` برگردانده. از همان ماشینِ ادیتِ ویرایشگر می‌رود (اسنپ‌شات ←
     * درفت با [NodeStatusEdit] ← [modifyNode]) تا چکِ تداخل و قواعدِ نوشتن
     * دقیقاً یکی باشد.
     */
    internal suspend fun setNodeEnabled(session: Session, nodeId: Int, enabled: Boolean) {
        val snapshot = nodeSnapshot(session, nodeId)
        val draft = NodeDraft.from(snapshot).copy(
            statusEdit = if (enabled) NodeStatusEdit.ENABLE else NodeStatusEdit.DISABLE
        )
        modifyNode(session, snapshot, draft)
    }

    /** عملیاتِ گروهیِ نودها — `POST /api/nodes/bulk/{action}` با بدنهٔ `{"ids":[…]}` (مجوزها per-action در پنل). */
    internal suspend fun bulkNodes(session: Session, action: String, ids: List<Int>) = withContext(Dispatchers.IO) {
        require(action in BULK_NODE_ACTIONS) { "Unknown bulk node action" }
        require(ids.isNotEmpty()) { "No nodes selected" }
        val body = JSONObject().put("ids", org.json.JSONArray(ids.distinct())).toString().toRequestBody(jsonType)
        val request = requestBuilder(session, "${session.baseUrl}/api/nodes/bulk/$action")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(oneShot(body)).build()
        executeNodeWrite(request)
    }

    /**
     * آمارِ آنلاینِ یک کاربر روی یک نود — `GET /api/node/{node_id}/online_stats/{user_id}`
     * (مجوزِ `nodes.stats`). پاسخ نقشهٔ «پروتکل/اینباند ← تعداد اتصال» است.
     */
    suspend fun nodeOnlineStats(session: Session, nodeId: Int, userId: Long): Map<String, Int> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/online_stats/$userId").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Node online stats failed: ${response.code}")
            val root = JSONObject(response.body?.string() ?: "{}")
            buildMap {
                root.keys().forEach { key -> put(key, root.optInt(key)) }
            }
        }
    }

    /** IPهای فعالِ یک کاربر روی یک نود — `GET /api/node/{node_id}/online_stats/{user_id}/ip` → `{"ips": {ip: count}}`. */
    suspend fun nodeOnlineIps(session: Session, nodeId: Int, userId: Long): List<OnlineIp> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/online_stats/$userId/ip").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Node online IPs failed: ${response.code}")
            val ips = JSONObject(response.body?.string() ?: "{}").optJSONObject("ips") ?: return@use emptyList()
            ips.keys().asSequence().map { ip -> OnlineIp(nodeId, ip, ips.optInt(ip)) }
                .sortedWith(compareByDescending<OnlineIp> { it.connections }.thenBy { it.ip }).toList()
        }
    }

    /** Reset every user's data usage (the panel also restarts all nodes): POST /api/users/reset. */
    suspend fun resetAllUsersUsage(session: Session) = withContext(Dispatchers.IO) {
        executeCoreForBody(
            requestBuilder(session, "${session.baseUrl}/api/users/reset")
                .tag(CoreWriteMarker::class.java, CoreWriteMarker)
                .post(oneShot("".toRequestBody(jsonType))).build(),
            infrastructureWriteClient, unconfirmedOnServerError = true
        )
        Unit
    }

    /** Clear a node usage table: DELETE /api/nodes/clear_usage_data/{table}. */
    suspend fun clearUsageData(session: Session, table: String) = withContext(Dispatchers.IO) {
        require(table in USAGE_TABLES) { "Unknown usage table" }
        executeCoreForBody(
            requestBuilder(session, "${session.baseUrl}/api/nodes/clear_usage_data/$table")
                .tag(CoreWriteMarker::class.java, CoreWriteMarker).delete().build(),
            infrastructureWriteClient, unconfirmedOnServerError = true
        )
        Unit
    }

    /** Node maintenance is side-effecting and is never automatically replayed. */
    internal suspend fun resetNodeUsage(session: Session, nodeId: Int) = withContext(Dispatchers.IO) {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/reset")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(oneShot("".toRequestBody(jsonType))).build()
        executeNodeWrite(request, expectedId = nodeId, requireResponseId = true)
    }

    internal suspend fun updateNodeSoftware(session: Session, nodeId: Int) = withContext(Dispatchers.IO) {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/update")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(oneShot("".toRequestBody(jsonType))).build()
        executeNodeWrite(request)
    }

    internal suspend fun updateNodeCore(session: Session, nodeId: Int, version: String) = withContext(Dispatchers.IO) {
        require(nodeId > 0 && Regex("^(latest|v?\\d+\\.\\d+\\.\\d+)$").matches(version))
        val body = oneShot(JSONObject().put("core_version", version).toString().toRequestBody(jsonType))
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/core_update")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(body).build()
        executeNodeWrite(request)
    }

    internal suspend fun updateNodeGeofiles(session: Session, nodeId: Int, region: String) = withContext(Dispatchers.IO) {
        require(nodeId > 0 && region in setOf("iran", "china", "russia"))
        val body = oneShot(JSONObject().put("region", region).toString().toRequestBody(jsonType))
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/geofiles")
            .tag(NodeWriteMarker::class.java, NodeWriteMarker).post(body).build()
        executeNodeWrite(request)
    }

    // ── جریانِ لاگِ نود (SSE) ──────────────────────────────────────────────
    //
    // پنل لاگ را با `EventSourceResponse` می‌دهد (`GET /api/node/{id}/logs`،
    // مجوزِ `nodes.logs`)؛ خودِ نود ایجنتِ Go است و پنل لاگ را از آن می‌گیرد، پس
    // اپ هرگز مستقیم با نود حرف نمی‌زند. چون پاسخ «جریان» است نه JSON، این مسیر
    // کلاینتِ جدا و عمرِ مشخصی می‌خواهد (شرحش در `NodeLogStream.kt`).

    /**
     * بازکردنِ جریانِ لاگ — تا رسیدنِ پاسخ باز می‌ماند و بعد خواندنِ خط‌ها با
     * [NodeLogConnection.nextEvent] انجام می‌شود.
     *
     * `Accept: text/event-stream` عمداً فرستاده می‌شود: sse-starlette بدونِ آن هم
     * کار می‌کند، ولی با آن مطمئن می‌شویم هیچ واسطه‌ای (پروکسی/CDN) بدنه را
     * buffer نمی‌کند. `Cache-Control: no-cache` همان کار را برای واسطه‌های
     * بدجنس‌تر می‌کند — لاگِ کش‌شده یعنی دیدنِ دیروز به‌جای امروز.
     *
     * خطاها مثلِ بقیهٔ مسیرها `detail`ِ پنل را در message نگه می‌دارند تا
     * `ApiErrorMapper` بتواند ۴۰۳ «مجوزِ nodes.logs نداری» را خوانا نشان بدهد.
     */
    internal suspend fun openNodeLogs(session: Session, nodeId: Int): NodeLogConnection {
        require(nodeId > 0)
        val request = requestBuilder(session, "${session.baseUrl}/api/node/$nodeId/logs")
            .tag(NodeLogMarker::class.java, NodeLogMarker)
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .get().build()
        return connectNodeLog(streamClient.newCall(request), ::errorDetail)
    }

    /** دستگاه‌های ثبت‌شدهٔ کاربر — `GET /api/user/{user_id}/hwids`. */
    /**
     * IPهای فعالِ کاربر روی همهٔ نودهای سالم — `GET /api/node/online_stats/{user_id}/ip` (مجوزِ `nodes.stats`).
     * پاسخ: `{"nodes": {"<node_id>": {"ips": {"1.2.3.4": 2}} | null}}`؛ نودهای بی‌پاسخ null می‌آیند و رد می‌شوند.
     */
    suspend fun userOnlineIps(session: Session, userId: Long): List<OnlineIp> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/node/online_stats/$userId/ip").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Online IPs failed: ${response.code}")
            val root = JSONObject(response.body?.string() ?: "{}")
            val nodes = root.optJSONObject("nodes") ?: return@use emptyList()
            nodes.keys().asSequence().flatMap { key ->
                val nodeId = key.toIntOrNull() ?: return@flatMap emptySequence()
                val ips = nodes.optJSONObject(key)?.optJSONObject("ips") ?: return@flatMap emptySequence()
                ips.keys().asSequence().map { ip -> OnlineIp(nodeId, ip, ips.optInt(ip)) }
            }.sortedWith(compareByDescending<OnlineIp> { it.connections }.thenBy { it.nodeId }.thenBy { it.ip }).toList()
        }
    }

    /**
     * تاریخچهٔ گرفتنِ لینکِ اشتراک — `GET /api/user/by-id/{user_id}/sub_update?offset=&limit=` (مجوزِ `users.read`).
     * پاسخ: `{"updates": [{"created_at", "user_agent", "ip", "hwid"}], "count": N}`.
     */
    suspend fun userSubUpdates(session: Session, userId: Long, limit: Int = 5, offset: Int = 0): SubUpdateList = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/user/by-id/$userId/sub_update?offset=$offset&limit=$limit").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Sub updates failed: ${response.code}")
            val root = JSONObject(response.body?.string() ?: "{}")
            val arr = root.optJSONArray("updates")
            val updates = if (arr == null) emptyList() else List(arr.length()) { i ->
                val u = arr.getJSONObject(i)
                SubUpdate(
                    createdAt = u.optString("created_at"),
                    userAgent = u.optString("user_agent"),
                    ip = if (u.isNull("ip")) null else u.optString("ip").takeIf { it.isNotBlank() },
                    hwid = if (u.isNull("hwid")) null else u.optString("hwid").takeIf { it.isNotBlank() }
                )
            }
            SubUpdateList(updates, root.optInt("count", updates.size))
        }
    }

    suspend fun userDevices(session: Session, userId: Long): List<UserDevice> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/user/$userId/hwids").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HWID list failed: ${response.code}")
            val root = JSONObject(response.body?.string() ?: "{}")
            val arr = root.optJSONArray("hwids") ?: return@use emptyList()
            List(arr.length()) { i ->
                val d = arr.getJSONObject(i)
                UserDevice(
                    id = d.optInt("id"),
                    hwid = d.optString("hwid"),
                    deviceOs = d.optString("device_os").takeIf { it.isNotBlank() && it != "null" },
                    osVersion = d.optString("os_version").takeIf { it.isNotBlank() && it != "null" },
                    deviceModel = d.optString("device_model").takeIf { it.isNotBlank() && it != "null" },
                    createdAt = d.optString("created_at").takeIf { it.isNotBlank() && it != "null" },
                    lastUsedAt = d.optString("last_used_at").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        }
    }

    /** حذفِ یک دستگاه — `DELETE /api/user/{user_id}/hwids/{hwid}`. */
    suspend fun deleteUserDevice(session: Session, userId: Long, hwid: String) = withContext(Dispatchers.IO) {
        executeJson(
            requestBuilder(
                session,
                "${session.baseUrl}/api/user/$userId/hwids/${URLEncoder.encode(hwid, "UTF-8").replace("+", "%20")}"
            ).delete().build()
        )
    }

    /** پاک‌کردنِ همهٔ دستگاه‌ها — `POST /api/user/{user_id}/hwids/reset`. */
    suspend fun resetUserDevices(session: Session, userId: Long) = withContext(Dispatchers.IO) {
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/user/$userId/hwids/reset")
                .post("".toRequestBody(jsonType)).build()
        )
    }

    /** فعال‌کردنِ فوریِ پلنِ بعدی — `POST /api/user/{username}/active_next`. */
    suspend fun activateNextPlan(session: Session, user: PanelUser) = withContext(Dispatchers.IO) {
        executeJson(
            requestBuilder(session, "${userUrl(session, user)}/active_next")
                .post("".toRequestBody(jsonType)).build()
        )
    }

    suspend fun users(session: Session, loadSub: Boolean = false): List<PanelUser> = withContext(Dispatchers.IO) {
        // صفحه‌بندی: تا زمانی که یک صفحه کامل (limitتایی) برنگردد ادامه می‌دهیم.
        // بدون load_sub (سنگین: پنل برای هر کاربر subscription URL می‌سازد)؛ لینک اشتراک فقط در صورت نیاز lazy واکشی می‌شود.
        // خروجی JSON استثناست: هشدارش می‌گوید لینک اشتراک دارد، پس واقعاً باید داشته باشد.
        val all = mutableListOf<PanelUser>()
        var offset = 0
        val limit = 1000
        while (true) {
            val request = requestBuilder(session, "${session.baseUrl}/api/users?offset=$offset&limit=$limit" + if (loadSub) "&load_sub=true" else "").get().build()
            val chunk = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Request failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
                val obj = JSONObject(response.body?.string() ?: error("Empty users response"))
                val arr = obj.getJSONArray("users")
                List(arr.length()) { i -> parseUser(arr.getJSONObject(i), session.baseUrl) }
            }
            all.addAll(chunk)
            if (chunk.size < limit) break
            offset += limit
            // محافظ: اگر پنل total را برگرداند و به آن رسیدیم، متوقف شو (جلوگیری از حلقهٔ بی‌نهایت)
            if (offset > 1_000_000) break
        }
        // نام گروه‌ها در پاسخ لیست کاربران نیست (پنل group_names را exclude می‌کند)؛
        // پس با یک واکشی سبک از /api/groups/simple نگاشت id→name انجام می‌دهیم.
        attachGroupNames(session, all)
    }

    /**
     * یک صفحه از فهرستِ کاربران با فیلترِ سمتِ سرور — `GET /api/users`.
     *
     * چرا مهم است: تا امروز اپ **همهٔ** کاربران را می‌گرفت و بعد در گوشی
     * جست‌وجو/فیلتر/مرتب می‌کرد. روی پنلی با چند هزار کاربر یعنی چند مگابایت
     * دانلود در هر رفرش و کندیِ محسوس. پنل خودش `search`, `status`, `group`,
     * `sort` و صفحه‌بندی دارد؛ حالا از همان‌ها استفاده می‌شود و فقط همان چند ده
     * کاربری که روی صفحه دیده می‌شوند از شبکه می‌آیند.
     *
     * نام‌ها دقیقاً مطابق `UserListQuery` پنل‌اند: `group` نامِ مستعارِ
     * `group_ids` است و `sort` با پیشوندِ `-` نزولی می‌شود.
     */
    suspend fun usersPage(session: Session, query: UserQuery): UsersPage = withContext(Dispatchers.IO) {
        val url = buildString {
            append(session.baseUrl); append("/api/users")
            append("?offset="); append(query.offset)
            append("&limit="); append(query.limit)
            query.search?.takeIf { it.isNotBlank() }?.let {
                append("&search="); append(URLEncoder.encode(escapeSearchWildcards(it), "UTF-8"))
            }
            query.status?.let { append("&status="); append(it) }
            query.online?.let { append("&online="); append(it) }
            query.groupId?.let { append("&group="); append(it) }
            query.sort?.let { append("&sort="); append(URLEncoder.encode(it, "UTF-8")) }
            query.expireAfter?.let { append("&expire_after="); append(URLEncoder.encode(it, "UTF-8")) }
            query.expireBefore?.let { append("&expire_before="); append(URLEncoder.encode(it, "UTF-8")) }
            // پرچم‌های بولی فقط وقتی true معنا دارند؛ false همان پیش‌فرضِ پنل است.
            if (query.noDataLimit == true) append("&no_data_limit=true")
            if (query.noExpire == true) append("&no_expire=true")
            if (query.noGroup == true) append("&no_group=true")
            query.admin?.takeIf { it.isNotBlank() }?.let { append("&admin="); append(URLEncoder.encode(it, "UTF-8")) }
        }
        val request = requestBuilder(session, url).get().build()
        val page = client.newCall(request).execute().use { response ->
            // ۴۰۳ (نقشِ بدونِ users.read) و ۴۲۲ (پارامترِ نامعتبر) با پیامِ خودِ پنل، نه فقط عدد.
            if (!response.isSuccessful) error("Request failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val obj = JSONObject(response.body?.string() ?: error("Empty users response"))
            val arr = obj.getJSONArray("users")
            UsersPage(List(arr.length()) { i -> parseUser(arr.getJSONObject(i), session.baseUrl) }, obj.optInt("total", arr.length()))
        }
        page.copy(users = attachGroupNames(session, page.users))
    }

    /**
     * پاسخِ فهرستِ کاربران `group_names` ندارد (پنل عمداً حذفش می‌کند)، پس نگاشتِ
     * id→name را از یک واکشیِ سبک می‌گیریم و روی کاربرها می‌نشانیم.
     */
    private suspend fun attachGroupNames(session: Session, users: List<PanelUser>): List<PanelUser> {
        if (users.none { it.groupNames.isEmpty() && it.groupIds.isNotEmpty() }) return users
        val groupMap = groupNameMap(session)
        if (groupMap.isEmpty()) return users
        // `PanelUser` تغییرناپذیر است (برای اینکه Compose بتواند کارت‌ها را رد کند)،
        // پس به‌جای دست‌کاریِ درجا، نسخهٔ کپی با نامِ گروه‌ها می‌سازیم.
        return users.map { u ->
            if (u.groupNames.isEmpty() && u.groupIds.isNotEmpty()) u.copy(groupNames = u.groupIds.mapNotNull { groupMap[it] })
            else u
        }
    }

    /** Cache group labels per exact credential; two accounts can see different groups. */
    private data class CachedGroupNames(val baseUrl: String, val at: Long, val names: Map<Int, String>)
    private val groupNameLock = Any()
    private val groupNameCache = mutableMapOf<String, CachedGroupNames>()
    private var groupNameGeneration = 0L
    private const val GROUP_NAME_CACHE_MS = 60_000L

    private suspend fun groupNameMap(session: Session): Map<Int, String> {
        val now = System.nanoTime() / 1_000_000L
        val key = offlineCacheOwner(session)
        val generation = synchronized(groupNameLock) {
            // Expired credentials should not accumulate across repeated logins.
            groupNameCache.entries.removeAll { now - it.value.at >= GROUP_NAME_CACHE_MS }
            groupNameCache[key]?.let { return it.names }
            groupNameGeneration
        }
        val groups = try {
            groups(session)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: SessionExpiredException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
        val map = groups.associate { it.id to it.name }
        return synchronized(groupNameLock) {
            // Do not reinstall a response after a permission refresh or group change.
            if (generation != groupNameGeneration) return@synchronized emptyMap()
            if (map.isNotEmpty()) groupNameCache[key] = CachedGroupNames(session.baseUrl, now, map)
            map
        }
    }

    /** A group change can affect every account connected to the same panel. */
    private fun invalidateGroupNames(session: Session) = synchronized(groupNameLock) {
        groupNameGeneration++
        groupNameCache.entries.removeAll { it.value.baseUrl == session.baseUrl }
        Unit
    }

    /** Refreshing permissions also invalidates in-flight and cached group labels. */
    internal fun invalidateGroupNameAccess(session: Session) = synchronized(groupNameLock) {
        groupNameGeneration++
        groupNameCache.remove(offlineCacheOwner(session))
        Unit
    }

    /**
     * افزودن یا برداشتنِ گروه برای چند کاربر یک‌جا —
     * `POST /api/groups/bulk/add` و `POST /api/groups/bulk/remove`.
     *
     * هشدارِ مهم: اگر `users` خالی بماند پنل عملیات را روی **همهٔ کاربران**
     * اجرا می‌کند؛ برای همین اینجا فهرستِ خالی اصلاً درخواست نمی‌فرستد.
     */
    suspend fun bulkGroupMembership(
        session: Session,
        groupIds: Set<Int>,
        userIds: Set<Long>,
        add: Boolean
    ) = withContext(Dispatchers.IO) {
        if (groupIds.isEmpty() || userIds.isEmpty()) return@withContext null
        val body = JSONObject().apply {
            put("group_ids", org.json.JSONArray(groupIds.toList()))
            put("users", org.json.JSONArray(userIds.toList()))
        }
        val path = if (add) "add" else "remove"
        val affected = executeBulkCount(
            requestBuilder(session, "${session.baseUrl}/api/groups/bulk/$path")
                .post(body.toString().toRequestBody(jsonType)).build()
        )
        // عضویتِ گروهی هم نگاشت id→name روی کاربرها را عوض می‌کند؛ وگرنه بجِ گروه
        // روی کارت‌ها تا انقضای ۶۰ثانیه‌ای کش کهنه می‌ماند (همان رفتارِ CRUD گروه).
        invalidateGroupNames(session)
        affected
    }

    /** واکشی تکی یک کاربر (با subscription_url) — برای دریافت لینک اشتراک فقط در صورت نیاز. */
    suspend fun user(session: Session, user: PanelUser): PanelUser = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, userUrl(session, user)).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("User fetch failed: ${response.code}")
            parseUser(JSONObject(response.body?.string() ?: error("Empty user response")), session.baseUrl)
        }
    }

    /**
     * ساخت کاربر. اگر `status == "on_hold"` باشد، طبق قاعدهٔ پنل (`UserValidator.validate_status`)
     * به‌جای `expire` فقط `on_hold_expire_duration` (ثانیه، > 0) فرستاده می‌شود؛ شمارش اعتبار
     * با اولین اتصال کاربر شروع می‌شود.
     */
    suspend fun createUser(session: Session, username: String, limitGb: Double, expireIso: String, note: String = "", hwidLimit: Int? = null, groupIds: List<Int> = emptyList(), nextPlan: NextPlan? = null, resetStrategy: String? = null, autoDeleteDays: Int? = null, status: String? = null, onHoldExpireSeconds: Long? = null, onHoldTimeoutSeconds: Long? = null, dataLimitBytes: Long? = null) = withContext(Dispatchers.IO) {
        validateOnHold(status, onHoldExpireSeconds, onHoldTimeoutSeconds)
        val onHold = isOnHoldRequest(status, onHoldExpireSeconds)
        val body = JSONObject().put("username", username).put("status", if (onHold) "on_hold" else "active").put("data_limit", dataLimitBytes ?: gbToBytes(limitGb))
        if (onHold) {
            body.put("on_hold_expire_duration", (onHoldExpireSeconds ?: 0L).coerceIn(0L, MAX_PLAN_SECONDS))
            // پنل عددِ صحیح را «ثانیه از الان» تعبیر می‌کند.
            if (onHoldTimeoutSeconds != null && onHoldTimeoutSeconds > 0L) body.put("on_hold_timeout", onHoldTimeoutSeconds)
        } else body.put("expire", expireValue(expireIso))
        if (note.isNotBlank()) body.put("note", note)
        if (hwidLimit != null) body.put("hwid_limit", hwidLimit)
        if (groupIds.isNotEmpty()) body.put("group_ids", org.json.JSONArray(groupIds))
        nextPlanJson(nextPlan)?.let { body.put("next_plan", it) }
        resetStrategy?.let { body.put("data_limit_reset_strategy", it) }
        autoDeleteDays?.let { body.put("auto_delete_in_days", it) }
        executeJson(requestBuilder(session, "${session.baseUrl}/api/user").post(body.toString().toRequestBody(jsonType)).build())
    }

    /**
     * ویرایش کاربر. `status` فقط در دو حالت فرستاده می‌شود:
     *  - `on_hold` → همراه `on_hold_expire_duration` و بدون `expire` (پنل خودش expire را پاک می‌کند)؛
     *  - `active` → برای بیرون‌آوردن کاربر از on_hold، همراه `expire` تازه.
     * در بقیهٔ حالت‌ها وضعیت دست نمی‌خورد تا وضعیت‌های محاسبه‌شدهٔ پنل (expired/limited) خراب نشود.
     *
     * قواعدِ «دست‌نزدن» (همه بر اساسِ `crud.modify_user` پنل v5.4.1):
     *  - `expireIso == null` → کلیدِ `expire` اصلاً فرستاده نمی‌شود (پنل تاریخِ فعلی را نگه می‌دارد).
     *    `""` همچنان یعنی «نامحدود» (expire = 0).
     *  - `note`: null omits it; an explicitly edited empty string clears it.
     *  - `next_plan`: panel 5.5.1 checks model_fields_set; omission preserves the current plan,
     *    while an explicit null clears it. Do not re-send a potentially stale snapshot.
     */
    suspend fun modifyUser(session: Session, user: PanelUser, limitGb: Double, expireIso: String?, note: String? = null, hwidLimit: Int? = null, groupIds: List<Int>? = null, nextPlan: NextPlan? = null, resetStrategy: String? = null, autoDeleteDays: Int? = null, status: String? = null, onHoldExpireSeconds: Long? = null, onHoldTimeoutSeconds: Long? = null, dataLimitBytes: Long? = null, keepDataLimit: Boolean = false, clearHwidLimit: Boolean = false) = withContext(Dispatchers.IO) {
        require(autoDeleteDays == null || autoDeleteDays == user.autoDeleteDays) {
            "Panel 5.5.1 ignores auto-delete changes on user updates"
        }
        require(!(status == "active" && (user.status == "on_hold" ||
            (user.status == "disabled" && user.onHoldExpireDuration != null)))) {
            "Panel 5.5.1 cannot clear the stored on-hold duration through this endpoint"
        }
        validateOnHold(status, onHoldExpireSeconds, onHoldTimeoutSeconds)
        require(!(user.onHoldTimeout != null && onHoldTimeoutSeconds == 0L)) {
            "Panel 5.5.1 cannot clear an existing on-hold deadline through this endpoint"
        }
        val onHold = isOnHoldRequest(status, onHoldExpireSeconds)
        val body = JSONObject()
        if (!keepDataLimit) body.put("data_limit", dataLimitBytes ?: gbToBytes(limitGb))
        if (onHold) {
            body.put("status", "on_hold").put("on_hold_expire_duration", (onHoldExpireSeconds ?: 0L).coerceIn(0L, MAX_PLAN_SECONDS))
        } else {
            if (expireIso != null) body.put("expire", expireValue(expireIso))
            if (status == "active" || status == "disabled") body.put("status", status)
        }
        // Timeout edits do not require resending an unchanged on-hold duration.
        onHoldTimeoutSeconds?.let { body.put("on_hold_timeout", it) }
        note?.let { body.put("note", it.trim()) }
        if (clearHwidLimit) body.put("hwid_limit", JSONObject.NULL)
        else if (hwidLimit != null) body.put("hwid_limit", hwidLimit)
        if (groupIds != null) body.put("group_ids", org.json.JSONArray(groupIds))
        // A null argument omits the field; an explicitly empty plan clears it.
        if (nextPlan != null) body.put("next_plan", nextPlanJson(nextPlan) ?: JSONObject.NULL)
        resetStrategy?.let { body.put("data_limit_reset_strategy", it) }
        // Panel 5.5.1 does not apply auto_delete_in_days in its user update path.
        executeJson(requestBuilder(session, userUrl(session, user)).put(body.toString().toRequestBody(jsonType)).build())
    }

    private fun validateOnHold(status: String?, duration: Long?, timeout: Long?) {
        if (status == "on_hold") {
            require(duration != null && duration in 1L..MAX_PLAN_SECONDS) { "Invalid on-hold duration" }
        }
        require(timeout == null || timeout in 0L..MAX_PLAN_SECONDS) { "Invalid on-hold deadline" }
    }

    private fun isOnHoldRequest(status: String?, onHoldExpireSeconds: Long?): Boolean =
        status == "on_hold" && (onHoldExpireSeconds ?: 0L) > 0L

    suspend fun resetUsage(session: Session, user: PanelUser) = withContext(Dispatchers.IO) {
        executeJson(requestBuilder(session, "${userUrl(session, user)}/reset").post("".toRequestBody(jsonType)).build())
    }

    suspend fun setDisabled(session: Session, user: PanelUser, disabled: Boolean) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("disabled", disabled)
        executeJson(requestBuilder(session, "${userUrl(session, user)}/disabled").put(body.toString().toRequestBody(jsonType)).build())
    }

    suspend fun deleteUser(session: Session, user: PanelUser) = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, userUrl(session, user)).delete().build()
        client.newCall(request).execute().use { response -> if (!response.isSuccessful) error("Delete failed: ${response.code}") }
    }

    private fun executeJson(request: Request) {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val details = errorDetail(response.body?.string())
                error("Request failed: ${response.code} $details".trim())
            }
        }
    }

    /**
     * Bulk write returning the panel's own affected count when it sends
     * one (`count` / `affected_users`); null when the panel does not
     * report it — the UI must then not claim the selected count changed.
     */
    private fun executeBulkCount(request: Request): Int? {
        val body = executeJsonForBody(request)
        for (key in listOf("count", "affected_users")) {
            if (body.has(key) && !body.isNull(key)) {
                val value = body.opt(key)
                if (value is Number) return value.toInt().coerceAtLeast(0)
            }
        }
        return null
    }

    /** بدنهٔ `next_plan`؛ اگر قالب و حجم و مدت هر سه خالی باشند null برمی‌گرداند. */
    private fun nextPlanJson(plan: NextPlan?): JSONObject? {
        if (plan == null) return null
        if (plan.templateId == null && plan.dataLimit == null && plan.expireSeconds == null) return null
        return JSONObject().apply {
            plan.templateId?.let { put("user_template_id", it) }
            plan.dataLimit?.let { put("data_limit", it) }
            // کلمپ به سقفِ پنل (v5.5 این سقف را برای next_plan هم اعمال می‌کند).
            plan.expireSeconds?.let { put("expire", it.coerceIn(0L, MAX_PLAN_SECONDS)) }
            put("add_remaining_traffic", plan.addRemainingTraffic)
        }
    }

    /**
     * لینکِ اشتراک را مطلق می‌کند.
     *
     * پنل لینک را `f"{url_prefix}/{path}/{token}"` می‌سازد و اگر ادمین
     * `XRAY_SUBSCRIPTION_URL_PREFIX` را (که پیش‌فرضش خالی است) تنظیم نکرده باشد،
     * پاسخ `/sub/<token>` است — یک مسیرِ نسبی. داشبوردِ خودِ پنل همین‌جا
     * `window.location.origin` را جلوی آن می‌گذارد؛ اپ هم باید آدرسِ پنل را
     * بگذارد، وگرنه لینک/QR کپی‌شده برای مشتری بی‌فایده بود.
     */
    internal fun absoluteSubUrl(raw: String, baseUrl: String?): String {
        val url = raw.trim()
        if (url.isEmpty() || baseUrl.isNullOrBlank()) return url
        return when {
            url.startsWith("//") -> baseUrl.substringBefore("://", "https") + ":" + url
            url.startsWith("/") -> baseUrl.trimEnd('/') + url
            else -> url
        }
    }

    internal fun parseUser(user: JSONObject, baseUrl: String? = null): PanelUser {
        val groupIds = mutableListOf<Int>()
        val groupNames = mutableListOf<String>()
        if (!user.isNull("group_ids")) {
            val arr = user.optJSONArray("group_ids")
            if (arr != null) for (i in 0 until arr.length()) groupIds.add(arr.optInt(i))
        }
        if (!user.isNull("group_names")) {
            val arr = user.optJSONArray("group_names")
            if (arr != null) for (i in 0 until arr.length()) groupNames.add(arr.optString(i))
        }
        // fallback: groups array of objects
        if (groupIds.isEmpty() && !user.isNull("groups")) {
            val arr = user.optJSONArray("groups")
            if (arr != null) for (i in 0 until arr.length()) {
                val g = arr.optJSONObject(i)
                if (g != null) {
                    groupIds.add(g.optInt("id"))
                    groupNames.add(g.optString("name"))
                }
            }
        }

        // وضعیتِ آنلاین: پنل فیلدِ boolean ندارد و فقط `online_at` می‌دهد؛ با همان پنجرهٔ
        // ۲ دقیقه‌ایِ پنل (DateLogic.ONLINE_WINDOW_MS) و پارسرِ مشترک (offset/Z، naive=UTC) حساب می‌شود.
        val onlineAtStr: String? = if (user.isNull("online_at")) null
            else user.optString("online_at").takeIf { it != "null" && it.isNotBlank() }
        val isOnline = user.optBoolean("online", false) || DateLogic.isOnline(onlineAtStr)

        return PanelUser(
            id = user.optLong("id", 0L),
            username = user.getString("username"),
            status = user.optString("status", "unknown"),
            usedTraffic = user.optLong("used_traffic", 0L),
            dataLimit = user.optLong("data_limit", 0L),
            expire = if (user.isNull("expire")) null else user.optString("expire").takeIf { it != "null" && it != "0" },
            createdAt = if (user.isNull("created_at")) null else user.optString("created_at"),
            editAt = if (user.isNull("edit_at")) null else user.optString("edit_at").takeIf { it.isNotBlank() && it != "null" },
            subUrl = absoluteSubUrl(user.optString("subscription_url", "").ifBlank { user.optString("sub_url", "") }, baseUrl),
            onlineAt = onlineAtStr,
            isOnline = isOnline,
            note = if (user.isNull("note")) null else user.optString("note").takeIf { it.isNotBlank() && it != "null" },
            hwidLimit = if (user.isNull("hwid_limit")) null else user.optInt("hwid_limit").takeIf { it >= 0 },
            groupIds = groupIds,
            groupNames = groupNames,
            lifetimeUsedTraffic = user.optLong("lifetime_used_traffic", 0L),
            nextPlan = user.optJSONObject("next_plan")?.let { np ->
                NextPlan(
                    templateId = if (np.isNull("user_template_id")) null else np.optInt("user_template_id"),
                    dataLimit = if (np.isNull("data_limit")) null else np.optLong("data_limit"),
                    expireSeconds = if (np.isNull("expire")) null else np.optLong("expire"),
                    addRemainingTraffic = np.optBoolean("add_remaining_traffic", false)
                )
            },
            // `admin` یک آبجکتِ AdminBase است؛ فقط نامش را نگه می‌داریم.
            ownerAdmin = user.optJSONObject("admin")?.optString("username")
                ?.takeIf { it.isNotBlank() && it != "null" },
            onHoldExpireDuration = if (user.isNull("on_hold_expire_duration")) null else user.optLong("on_hold_expire_duration").takeIf { it > 0L },
            onHoldTimeout = if (user.isNull("on_hold_timeout")) null else user.optString("on_hold_timeout").takeIf { it.isNotBlank() && it != "null" },
            dataLimitResetStrategy = if (user.isNull("data_limit_reset_strategy")) null else user.optString("data_limit_reset_strategy").takeIf { it.isNotBlank() && it != "null" },
            autoDeleteDays = if (!user.has("auto_delete_in_days") || user.isNull("auto_delete_in_days")) null else user.optInt("auto_delete_in_days"),
            // PasarGuard v5.5: تعداد دستگاه در خودِ پاسخِ لیست می‌آید (بدونِ درخواستِ جداگانهٔ HWID).
            // `null` = عدد در دسترس نیست؛ صفر یک مقدارِ واقعی است («دستگاهی ثبت نشده»).
            hwidCount = if (user.isNull("hwid_count")) null else user.optInt("hwid_count").takeIf { it >= 0 }
        )
    }

    /**
     * فهرستِ ادمین‌های پنل — `GET /api/admins`.
     *
     * فقط ادمینی که مجوزِ `admins:read` دارد می‌تواند بگیرد؛ برای بقیه پنل ۴۰۳
     * می‌دهد و صداکننده باید بخش را پنهان کند (نه اینکه خطا نشان بدهد).
     */
    suspend fun admins(session: Session): List<PanelAdmin> = adminsPage(session).admins

    /**
     * Complete admin list with the panel `total` (`AdminsResponse`).
     * The panel has no single-admin GET, so editors/details rely on this
     * list being complete: a malformed page, a short page before `total`
     * is reached, duplicate ids across pages, or the safety cap are all
     * errors — never a silently truncated list presented as complete.
     * A legacy bare-array response carries no total; it is accepted only
     * as a single short page.
     */
    suspend fun adminsPage(session: Session): AdminList = withContext(Dispatchers.IO) {
        val all = mutableListOf<PanelAdmin>()
        var offset = 0
        var total: Int? = null
        val limit = 100
        while (true) {
            val request = requestBuilder(session, "${session.baseUrl}/api/admins?limit=$limit&offset=$offset").get().build()
            val (chunk, pageTotal) = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Admins failed: ${response.code} ${errorDetail(body)}".trim())
                val trimmed = body.trim()
                if (trimmed.startsWith("[")) {
                    val arr = runCatching { org.json.JSONArray(trimmed) }.getOrNull()
                        ?: error("Admins failed: malformed response")
                    List(arr.length()) { i -> parseAdmin(arr.getJSONObject(i)) } to null
                } else {
                    val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                        ?: error("Admins failed: malformed response")
                    val arr = obj.optJSONArray("admins")
                        ?: error("Admins failed: malformed response")
                    val reported = if (obj.has("total") && !obj.isNull("total")) {
                        obj.optInt("total", -1).takeIf { it >= 0 }
                            ?: error("Admins failed: malformed response")
                    } else null
                    List(arr.length()) { i -> parseAdmin(arr.getJSONObject(i)) } to reported
                }
            }
            if (pageTotal != null) {
                if (total != null && total != pageTotal) error("Admins failed: incomplete response")
                total = pageTotal
            }
            val knownIds = all.map { it.id }.toSet()
            if (chunk.any { it.id in knownIds } || chunk.map { it.id }.distinct().size != chunk.size) {
                error("Admins failed: incomplete response")
            }
            all.addAll(chunk)
            val expected = total
            if (expected != null && all.size >= expected) {
                if (all.size > expected) error("Admins failed: incomplete response")
                break
            }
            if (chunk.size < limit) {
                if (expected != null && all.size < expected) error("Admins failed: incomplete response")
                break
            }
            offset += limit
            if (offset > 10_000) error("Admins failed: incomplete response")
        }
        AdminList(all, total ?: all.size)
    }

    /** یک آبجکتِ `AdminDetails` پنل → مدلِ اپ (فهرست و پاسخِ ساخت/ویرایش هر دو از همین رد می‌شوند). */
    private fun parseAdmin(a: JSONObject): PanelAdmin {
        val overrides = a.optJSONObject("permission_overrides")
        fun nullableInt(key: String): Int? =
            if (overrides == null || overrides.isNull(key)) null else overrides.optInt(key)
        fun nullableLong(key: String): Long? =
            if (overrides == null || overrides.isNull(key)) null else overrides.optLong(key)
        return PanelAdmin(
            id = a.optInt("id"),
            username = a.optString("username"),
            totalUsers = a.optInt("total_users", 0),
            usedTraffic = a.optLong("used_traffic", 0L),
            dataLimit = if (a.isNull("data_limit")) null else a.optLong("data_limit").takeIf { it > 0L },
            status = a.optString("status", "active"),
            isOwner = a.optJSONObject("role")?.optBoolean("is_owner", false) ?: false,
            roleName = a.optJSONObject("role")?.optString("name").orEmpty(),
            isDisabled = a.optBoolean("is_disabled", false) || a.optString("status") == "disabled",
            isLimited = a.optBoolean("is_limited", false) || a.optString("status") == "limited",
            roleId = a.optJSONObject("role")?.let { if (it.isNull("id")) null else it.optInt("id") },
            telegramId = if (a.isNull("telegram_id")) null else a.optLong("telegram_id"),
            // JSON null must become empty, not the literal string "null"
            // (optString's behaviour); same pattern as sub_template below.
            discordWebhook = a.opt("discord_webhook") as? String ?: "",
            note = a.opt("note") as? String ?: "",
            profileTitle = a.opt("profile_title") as? String ?: "",
            supportUrl = a.opt("support_url") as? String ?: "",
            subDomain = a.opt("sub_domain") as? String ?: "",
            // `optString` برای JSON null رشتهٔ «null» می‌دهد؛ مسیر قالب نباید آن شود.
            subTemplate = a.opt("sub_template") as? String ?: "",
            customVariables = PanelCustomVariable.listFrom(a.optJSONArray("custom_variables")),
            notificationEnable = AdminNotificationToggles.fromJson(
                a.optJSONObject("notification_enable")
            ),
            permissionOverrides = PanelRoleLimits(
                maxUsers = nullableInt("max_users"),
                dataLimitMin = nullableLong("data_limit_min"),
                dataLimitMax = nullableLong("data_limit_max"),
                expireMin = nullableLong("expire_min"),
                expireMax = nullableLong("expire_max"),
                minHwidPerUser = nullableInt("min_hwid_per_user"),
                maxHwidPerUser = nullableInt("max_hwid_per_user"),
                onHoldTimeoutMin = nullableLong("on_hold_timeout_min"),
                onHoldTimeoutMax = nullableLong("on_hold_timeout_max")
            ),
            rawJson = a.toString()
        )
    }

    /**
     * ساختِ ادمین — `POST /api/admins` (۲۰۱؛ مجوزِ `admins:create`).
     * بدنه را ویرایشگر می‌سازد: `username` + `password` + `role_id` الزامی‌اند
     * و رمز باید ≥۱۲ نویسه باشد (قانونِ خودِ پنل).
     */
    suspend fun createAdmin(session: Session, body: JSONObject): PanelAdmin = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admins")
            .post(body.toString().toRequestBody(jsonType)).build()
        parseAdmin(executeJsonForBody(request))
    }

    /** ویرایشِ ادمین — `PUT /api/admins/{username}` (مجوزِ `admins:update`). */
    suspend fun modifyAdmin(session: Session, username: String, body: JSONObject): PanelAdmin = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admins/$username")
            .put(body.toString().toRequestBody(jsonType)).build()
        parseAdmin(executeJsonForBody(request))
    }

    /**
     * Edit with a stale-snapshot guard: refetch the admin list first (the
     * panel has no single-admin GET) and merge only dirty fields onto the
     * fresh copy; a field changed on both sides blocks the save.
     */
    suspend fun modifyAdminSafely(session: Session, initial: PanelAdmin, body: JSONObject): PanelAdmin {
        val latest = admins(session).firstOrNull { it.username == initial.username }
            ?: throw StaleEditException(listOf("username"))
        fun snapshot(admin: PanelAdmin): JSONObject {
            val raw = runCatching { JSONObject(admin.rawJson ?: "{}") }.getOrDefault(JSONObject())
            val out = JSONObject()
            for (key in body.keys()) {
                when (key) {
                    "password" -> Unit // new secret, never in a snapshot
                    "role_id" -> raw.optJSONObject("role")?.opt("id")?.let { out.put(key, it) }
                    else -> if (raw.has(key)) out.put(key, raw.opt(key))
                }
            }
            return out
        }
        val merged = StaleEditGuard.merge(snapshot(initial), snapshot(latest), body)
        return modifyAdmin(session, initial.username, merged)
    }

    /**
     * عملیاتِ گروهیِ ادمین‌ها — `POST /api/admins/bulk/{delete|reset|disable|enable}`
     * با بدنهٔ `{"ids":[…]}` (مجوزها per-action در پنل: delete→`admins.delete`،
     * reset→`admins.reset_usage`، disable/enable→`admins.update`). پاسخ
     * `{admins, count}` است؛ در enable/disable شمارش فقط تغییرکرده‌هاست، پس
     * همان برگردانده می‌شود تا پیامِ UI دقیق باشد.
     */
    suspend fun bulkAdmins(session: Session, action: String, ids: List<Int>): Int =
        withContext(Dispatchers.IO) {
            require(action in setOf("delete", "reset", "disable", "enable")) { "Unknown bulk admin action" }
            require(ids.isNotEmpty()) { "No admins selected" }
            val body = JSONObject().put("ids", org.json.JSONArray(ids.distinct()))
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/admins/bulk/$action")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            if (response.isNull("count")) ids.distinct().size else response.optInt("count", ids.distinct().size)
        }

    /** حذفِ ادمین — `DELETE /api/admins/{username}` (۲۰۴؛ مجوزِ `admins:delete`). */
    suspend fun deleteAdmin(session: Session, username: String) = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admins/$username").delete().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val details = errorDetail(response.body?.string())
                error("Delete admin failed: ${response.code} $details".trim())
            }
        }
    }

    // ═══════════════════ نقش‌های ادمین (فازِ ۶.۲) ═══════════════════
    //
    // `GET /api/admin-roles?offset=&limit=` → `{"roles": [...], "total": N}`
    // (مجوزِ `admin_roles.read`). هر نقش `permissions` را به‌شکلِ
    // `resource → action → scope` می‌دهد؛ همان نگاشتی که هنگامِ بررسیِ
    // `AdminAccess.can` استفاده می‌شود. اینجا فقط **خواندنی** است.

    /**
     * فهرستِ نقش‌ها — صفحه‌بندی مثلِ ادمین‌ها تا نقشِ ۱۰۱ام بی‌صدا جا نماند؛
     * `total` هم برگردانده می‌شود تا اگر سقفِ ایمنی خورد، UI بگوید.
     */
    suspend fun adminRoles(session: Session, limit: Int = 100): AdminRoleList = withContext(Dispatchers.IO) {
        val all = mutableListOf<PanelAdminRole>()
        var offset = 0
        var total = 0
        while (true) {
            val request = requestBuilder(session, "${session.baseUrl}/api/admin-roles?offset=$offset&limit=$limit")
                .get().build()
            val body = executeJsonForBody(request)
            val arr = body.optJSONArray("roles") ?: break
            val chunk = List(arr.length()) { i -> parseAdminRole(arr.getJSONObject(i)) }
            all.addAll(chunk)
            total = body.optInt("total", all.size)
            if (chunk.size < limit || all.size >= total) break
            offset += limit
            if (offset > 10_000) break
        }
        AdminRoleList(all, maxOf(total, all.size))
    }

    private fun parseAdminRole(r: JSONObject): PanelAdminRole {
        val limits = r.optJSONObject("limits")
        val features = r.optJSONObject("features")
        val access = r.optJSONObject("access")
        val hwid = r.optJSONObject("hwid")
        fun nullableInt(o: JSONObject?, key: String): Int? =
            if (o == null || o.isNull(key)) null else o.optInt(key)
        fun nullableLong(o: JSONObject?, key: String): Long? =
            if (o == null || o.isNull(key)) null else o.optLong(key)
        fun intList(o: JSONObject?, key: String): List<Int>? {
            if (o == null || o.isNull(key)) return null
            val arr = o.optJSONArray(key) ?: return null
            return List(arr.length()) { i -> arr.optInt(i) }
        }
        val roleLimits = PanelRoleLimits(
            maxUsers = nullableInt(limits, "max_users"),
            dataLimitMin = nullableLong(limits, "data_limit_min"),
            dataLimitMax = nullableLong(limits, "data_limit_max"),
            expireMin = nullableLong(limits, "expire_min"),
            expireMax = nullableLong(limits, "expire_max"),
            minHwidPerUser = nullableInt(limits, "min_hwid_per_user"),
            maxHwidPerUser = nullableInt(limits, "max_hwid_per_user"),
            onHoldTimeoutMin = nullableLong(limits, "on_hold_timeout_min"),
            onHoldTimeoutMax = nullableLong(limits, "on_hold_timeout_max")
        )
        return PanelAdminRole(
            id = r.optInt("id"),
            name = r.optString("name"),
            isOwner = r.optBoolean("is_owner", false),
            createdAt = optionalString(r, "created_at"),
            permissions = parsePermissionMap(r.optJSONObject("permissions")),
            maxUsers = roleLimits.maxUsers,
            hwidMode = hwid?.let { optionalString(it, "mode") },
            limits = roleLimits,
            features = PanelRoleFeatures(
                canUseResetStrategy = features?.optBoolean("can_use_reset_strategy", true) ?: true,
                canUseNextPlan = features?.optBoolean("can_use_next_plan", true) ?: true
            ),
            access = PanelRoleAccess(
                requireTemplate = access?.optBoolean("require_template", false) ?: false,
                allowedTemplateIds = intList(access, "allowed_template_ids"),
                allowedGroupIds = intList(access, "allowed_group_ids")
            ),
            hwid = PanelRoleHwid(
                mode = hwid?.let { optionalString(it, "mode") } ?: "use_global",
                enabled = hwid?.optBoolean("enabled", true) ?: true,
                forced = hwid?.optBoolean("forced", false) ?: false,
                requireHwidForManualSub = hwid?.optBoolean("require_hwid_for_manual_sub", false) ?: false,
                fallbackLimit = nullableInt(hwid, "fallback_limit"),
                minLimit = nullableInt(hwid, "min_limit"),
                maxLimit = nullableInt(hwid, "max_limit")
            ),
            disabledWhenLimited = r.optBoolean("disabled_when_limited", false),
            disconnectUsersWhenLimited = r.optBoolean("disconnect_users_when_limited", true),
            disconnectUsersWhenDisabled = r.optBoolean("disconnect_users_when_disabled", true),
            rawJson = r.toString()
        )
    }

    /** ساختِ نقش — `POST /api/admin-roles` (۲۰۱؛ مجوزِ `admin_roles:create`). */
    suspend fun createAdminRole(session: Session, body: JSONObject): PanelAdminRole = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admin-roles")
            .post(body.toString().toRequestBody(jsonType)).build()
        parseAdminRole(executeJsonForBody(request))
    }

    /** ویرایشِ نقش — `PUT /api/admin-roles/{id}` (فقط مالک؛ `require_owner` پنل). */
    suspend fun modifyAdminRole(session: Session, roleId: Int, body: JSONObject): PanelAdminRole = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admin-roles/$roleId")
            .put(body.toString().toRequestBody(jsonType)).build()
        parseAdminRole(executeJsonForBody(request))
    }

    /** Lightweight roles for pickers — `GET /api/admin-roles/simple` (`admin_roles.read_simple`). */
    suspend fun adminRolesSimple(session: Session): List<PanelAdminRole> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admin-roles/simple").get().build()
        val body = executeJsonForBody(request)
        val arr = body.optJSONArray("roles") ?: org.json.JSONArray()
        List(arr.length()) { i ->
            val r = arr.getJSONObject(i)
            PanelAdminRole(id = r.optInt("id"), name = r.optString("name"), isOwner = r.optBoolean("is_owner", false))
        }
    }

    /** Role edit with stale guard: refetch `GET /api/admin-roles/{id}`, merge dirty fields only. */
    suspend fun modifyAdminRoleSafely(session: Session, initial: PanelAdminRole, body: JSONObject): PanelAdminRole {
        val latestRaw = executeJsonForBody(
            requestBuilder(session, "${session.baseUrl}/api/admin-roles/${initial.id}").get().build()
        )
        val editable = listOf(
            "name", "permissions", "limits", "features", "access", "hwid",
            "disabled_when_limited", "disconnect_users_when_limited", "disconnect_users_when_disabled"
        )
        fun subset(source: JSONObject): JSONObject {
            val out = JSONObject()
            editable.forEach { key -> if (source.has(key)) out.put(key, source.opt(key)) }
            return out
        }
        val initialRaw = runCatching { JSONObject(initial.rawJson ?: "{}") }.getOrDefault(JSONObject())
        val merged = StaleEditGuard.merge(subset(initialRaw), subset(latestRaw), subset(body))
        return modifyAdminRole(session, initial.id, merged)
    }

    /** حذفِ نقش — `DELETE /api/admin-roles/{id}` (۲۰۴؛ مجوزِ `admin_roles:delete`). */
    suspend fun deleteAdminRole(session: Session, roleId: Int) = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/admin-roles/$roleId").delete().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val details = errorDetail(response.body?.string())
                error("Delete role failed: ${response.code} $details".trim())
            }
        }
    }

    /**
     * حذفِ گروهیِ نقش‌ها — پنل برای نقش‌ها اندپوینتِ bulk ندارد
     * (`app/routers/admin_role.py` فقط حذفِ تکی دارد)، پس حذف‌ها پشتِ سرِ هم
     * با همان `DELETE /api/admin-roles/{id}` انجام می‌شوند. شکستِ یک نقش
     * (مثلاً در حالِ استفاده) بقیه را متوقف نمی‌کند؛ در پایان اولین خطا
     * پرتاب می‌شود تا UI هم خطا را بگوید هم فهرست را تازه کند.
     */
    suspend fun bulkDeleteAdminRoles(session: Session, ids: List<Int>): Int {
        require(ids.isNotEmpty()) { "No roles selected" }
        var deleted = 0
        var firstFailure: Throwable? = null
        for (id in ids.distinct()) {
            runCatching { deleteAdminRole(session, id) }
                .onSuccess { deleted++ }
                .onFailure { if (firstFailure == null) firstFailure = it }
        }
        // Partial success must be reportable: carry the deleted count with
        // the failure instead of throwing it away.
        firstFailure?.let { throw BulkRoleDeleteException(deleted, ids.distinct().size, it) }
        return deleted
    }

    /**
     * نگاشتِ `resource → action → scope` از آبجکتِ `permissions` پنل.
     *
     * مقدارِ هر اکشن در پنل سه شکل دارد: `true` (مجازِ کامل)،
     * `{"scope": N}` (محدود) یا `null`/غایب (ممنوع). اکشن‌های ممنوع **حذف**
     * می‌شوند تا UI فقط چیزی را نشان بدهد که واقعاً مجاز است و نگاشتِ خالی
     * (نقشِ بی‌مجوز) هم بی‌دلیل کلید نسازد.
     */
    private fun parsePermissionMap(perms: JSONObject?): Map<String, Map<String, Int>> {
        if (perms == null) return emptyMap()
        val out = mutableMapOf<String, Map<String, Int>>()
        perms.keys().forEach { resource ->
            val actions = perms.optJSONObject(resource) ?: return@forEach
            val map = mutableMapOf<String, Int>()
            actions.keys().forEach { action ->
                val scope = when (val v = actions.opt(action)) {
                    is Boolean -> if (v) PermissionScope.ALL else PermissionScope.NONE
                    is JSONObject -> v.optInt("scope", PermissionScope.NONE)
                    is Number -> v.toInt()
                    else -> PermissionScope.NONE
                }
                if (scope > PermissionScope.NONE) map[action] = scope
            }
            if (map.isNotEmpty()) out[resource] = map
        }
        return out
    }

    /**
     * باطل‌کردنِ لینکِ اشتراکِ کاربر — `POST /api/user/{username}/revoke_sub`.
     *
     * توکنِ اشتراک عوض می‌شود، پس لینکِ قبلی (و هر کسی که آن را دارد) از کار
     * می‌افتد و کاربر باید لینکِ تازه را بگیرد. تنها راهِ درستِ واکنش به لو رفتنِ
     * لینک است.
     */
    suspend fun revokeSubscription(session: Session, user: PanelUser): PanelUser = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${userUrl(session, user)}/revoke_sub")
            .post("".toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Revoke failed: ${response.code}")
            parseUser(JSONObject(response.body?.string() ?: error("Empty revoke response")), session.baseUrl)
        }
    }

    /**
     * Lightweight group list (id + name) for pickers/filters.
     *
     * Panel semantics (routers/group.py + operation/permissions.py): the
     * simple list needs exactly `groups.read_simple` and the full list
     * exactly `groups.read` — neither implies the other, and the default
     * reseller role has read_simple but NOT read. So the endpoint is chosen
     * from the verified permissions; only while permissions are still
     * unknown do we probe simple first and fall back to full on 403.
     *
     * Errors propagate: HTTP failures, malformed bodies and a failed later
     * page all throw instead of returning an empty/partial list that callers
     * rendered as a false "no groups".
     */
    suspend fun groups(session: Session): List<Group> = withContext(Dispatchers.IO) {
        val access = com.mrm.pgmanager.data.AdminAccess
        when {
            access.canFor(session, "groups", "read_simple") ->
                fetchAllGroups(session, "/api/groups/simple")
            access.canFor(session, "groups", "read") ->
                fetchAllGroups(session, "/api/groups")
            access.isVerifiedFor(session) ->
                error("Load groups failed: 403 Permission denied: groups.read_simple")
            else -> try {
                fetchAllGroups(session, "/api/groups/simple")
            } catch (error: IllegalStateException) {
                // Unknown permissions: a 403 here may just mean this role has
                // groups.read instead. Any other failure is real — surface it.
                if (error.message?.contains(": 403") == true) fetchAllGroups(session, "/api/groups")
                else throw error
            }
        }
    }

    /** Paginated group fetch; a partial result is an error, never a list. */
    private fun fetchAllGroups(session: Session, path: String): List<Group> {
        val all = mutableListOf<Group>()
        val limit = 200
        var offset = 0
        while (true) {
            val req = requestBuilder(session, "${session.baseUrl}$path?limit=$limit&offset=$offset").get().build()
            val (chunk, total) = client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Load groups failed: ${res.code} ${errorDetail(raw)}".trim())
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("groups") ?: obj.optJSONArray("items")
                    ?: error("Load groups failed: malformed response")
                val page = List(arr.length()) { i ->
                    val g = arr.getJSONObject(i)
                    Group(id = g.getInt("id"), name = g.getString("name"))
                }
                page to if (obj.has("total") && !obj.isNull("total")) obj.getInt("total") else null
            }
            all.addAll(chunk)
            if (total != null && all.size >= total) break
            if (chunk.size < limit) {
                if (total != null && all.size < total) error("Load groups failed: incomplete response")
                break
            }
            offset += limit
            if (offset > 10_000) error("Load groups failed: incomplete response")
        }
        return all
    }

    // ─────────────────────────────────────────────────────────────
    //  گروه‌ها — CRUD کامل
    //
    //  ⚠️ نکتهٔ مسیرها: پیشوندِ روترِ پنل «/api/group» (مفرد) است ولی
    //  فهرست‌گرفتن روی «s» سوار می‌شود. یعنی:
    //    ساخت    POST   /api/group
    //    فهرست   GET    /api/groups
    //    جزئیات  GET    /api/group/{id}
    //    ویرایش  PUT    /api/group/{id}
    //    حذف     DELETE /api/group/{id}
    //  اشتباه‌گرفتنِ مفرد/جمع باعث 404 می‌شود.
    // ─────────────────────────────────────────────────────────────

    /** فهرستِ کاملِ گروه‌ها همراه با inbound tags و تعداد کاربر — با صفحه‌بندی. */
    suspend fun groupsDetailed(session: Session): List<GroupDetail> = withContext(Dispatchers.IO) {
        val all = mutableListOf<GroupDetail>()
        var offset = 0
        val limit = 200
        while (true) {
            val req = requestBuilder(session, "${session.baseUrl}/api/groups?limit=$limit&offset=$offset").get().build()
            val (chunk, total) = client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Load groups failed: ${res.code} ${errorDetail(raw)}".trim())
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("groups") ?: obj.optJSONArray("items")
                    ?: error("Load groups failed: malformed response")
                List(arr.length()) { i -> parseGroupDetail(arr.getJSONObject(i)) } to
                    if (obj.has("total") && !obj.isNull("total")) obj.getInt("total") else null
            }
            all.addAll(chunk)
            if (total != null && all.size >= total) break
            if (chunk.size < limit) {
                if (total != null && all.size < total) error("Load groups failed: incomplete response")
                break
            }
            offset += limit
            if (offset > 10_000) error("Load groups failed: incomplete response")
        }
        all
    }

    /** تگ‌های inbound موجود در پنل — برای انتخاب در فرمِ گروه. */
    suspend fun inboundTags(session: Session): List<String> = try {
        inboundTagsStrict(session)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** Keep network, permission and malformed-response errors distinct from a genuinely empty list. */
    suspend fun inboundTagsStrict(session: Session): List<String> = withContext(Dispatchers.IO) {
        val req = requestBuilder(session, "${session.baseUrl}/api/inbounds").get().build()
        client.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Load inbounds failed: ${res.code} ${errorDetail(raw)}".trim())
            val trimmed = raw.trim()
            val arr = if (trimmed.startsWith("[")) org.json.JSONArray(trimmed)
            else JSONObject(trimmed).getJSONArray("inbounds")
            (0 until arr.length()).map { i ->
                val tag = when (val item = arr.opt(i)) {
                    is String -> item
                    is JSONObject -> item.opt("tag") as? String ?: error("Invalid inbound tag")
                    else -> error("Invalid inbound entry")
                }
                require(tag.isNotBlank()) { "Invalid inbound tag" }
                tag
            }.distinct()
        }
    }

    /** ساخت گروه. پنل حداقل یک inbound tag می‌خواهد. */
    suspend fun createGroup(session: Session, name: String, inboundTags: List<String>, isDisabled: Boolean = false) = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("name", name.trim())
            .put("inbound_tags", org.json.JSONArray(inboundTags))
            .put("is_disabled", isDisabled)
        executeJson(requestBuilder(session, "${session.baseUrl}/api/group").post(body.toString().toRequestBody(jsonType)).build())
        invalidateGroupNames(session)
    }

    /** ویرایش گروه (PUT روی مسیرِ مفرد + شناسه). */
    suspend fun modifyGroup(session: Session, groupId: Int, name: String, inboundTags: List<String>, isDisabled: Boolean) = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("name", name.trim())
            .put("inbound_tags", org.json.JSONArray(inboundTags))
            .put("is_disabled", isDisabled)
        executeJson(requestBuilder(session, "${session.baseUrl}/api/group/$groupId").put(body.toString().toRequestBody(jsonType)).build())
        invalidateGroupNames(session)
    }

    private fun groupBody(name: String, inboundTags: List<String>, isDisabled: Boolean): JSONObject =
        JSONObject()
            .put("name", name.trim())
            .put("inbound_tags", org.json.JSONArray(inboundTags))
            .put("is_disabled", isDisabled)

    /** Group edit with stale guard: refetch `GET /api/group/{id}`, merge dirty fields only. */
    suspend fun modifyGroupSafely(
        session: Session, initial: GroupDetail, name: String, inboundTags: List<String>, isDisabled: Boolean
    ) = withContext(Dispatchers.IO) {
        val latest = parseGroupDetail(
            executeJsonForBody(requestBuilder(session, "${session.baseUrl}/api/group/${initial.id}").get().build())
        )
        val merged = StaleEditGuard.merge(
            groupBody(initial.name, initial.inboundTags, initial.isDisabled),
            groupBody(latest.name, latest.inboundTags, latest.isDisabled),
            groupBody(name, inboundTags, isDisabled)
        )
        executeJson(requestBuilder(session, "${session.baseUrl}/api/group/${initial.id}")
            .put(merged.toString().toRequestBody(jsonType)).build())
        invalidateGroupNames(session)
    }

    /** حذف گروه. پنل 204 برمی‌گرداند (بدنهٔ خالی). */
    suspend fun deleteGroup(session: Session, groupId: Int) = withContext(Dispatchers.IO) {
        val req = requestBuilder(session, "${session.baseUrl}/api/group/$groupId").delete().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val details = errorDetail(res.body?.string())
                error("Delete group failed: ${res.code} $details".trim())
            }
        }
        invalidateGroupNames(session)
    }

    /**
     * Bulk group delete/enable/disable — `POST /api/groups/bulk/{action}`
     * (plural; permissions: delete→`groups.delete`,
     * enable/disable→`groups.update`). The panel counts only groups whose
     * state actually changed for enable/disable, and rejects the whole
     * batch with 404 if any id is missing/inaccessible.
     */
    suspend fun bulkGroups(session: Session, action: String, ids: Collection<Int>): Int =
        withContext(Dispatchers.IO) {
            require(action in setOf("delete", "disable", "enable")) { "Unknown bulk group action" }
            val distinct = ids.distinct()
            require(distinct.isNotEmpty()) { "No groups selected" }
            val body = JSONObject().put("ids", org.json.JSONArray(distinct))
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/groups/bulk/$action")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            invalidateGroupNames(session)
            if (response.isNull("count")) distinct.size else response.optInt("count", distinct.size)
        }

    /** Unused "name (copy)" / "name (copy N)" within the panel's 64-char name cap. */
    internal fun duplicateName(name: String, existingNames: Collection<String>, maxLength: Int = 64): String {
        val taken = existingNames.map { it.trim().lowercase() }.toSet()
        var attempt = 1
        while (true) {
            val suffix = if (attempt == 1) " (copy)" else " (copy $attempt)"
            val base = name.trim().take((maxLength - suffix.length).coerceAtLeast(1)).trimEnd()
            val candidate = base + suffix
            if (candidate.lowercase() !in taken) return candidate
            attempt++
        }
    }

    /**
     * Duplicate a group from a fresh read (never the stale list row).
     * The panel has no duplicate endpoint and its web UI offers none;
     * creation is the only route, and it requires at least one inbound
     * tag — a group with none cannot be duplicated this way and the
     * caller must say so instead of sending a doomed create.
     */
    suspend fun duplicateGroup(
        session: Session, group: GroupDetail, existingNames: Collection<String>
    ): String = withContext(Dispatchers.IO) {
        val latest = parseGroupDetail(
            executeJsonForBody(requestBuilder(session, "${session.baseUrl}/api/group/${group.id}").get().build())
        )
        require(latest.inboundTags.isNotEmpty()) { "Group has no inbound tags to duplicate" }
        val copyName = duplicateName(latest.name, existingNames)
        createGroup(session, copyName, latest.inboundTags, latest.isDisabled)
        copyName
    }

    /** تبدیل JSON گروه به مدل. نامِ کلیدها مطابق GroupResponse پنل است. */
    internal fun parseGroupDetail(g: JSONObject): GroupDetail {
        val tags = mutableListOf<String>()
        if (!g.isNull("inbound_tags")) {
            val arr = g.optJSONArray("inbound_tags")
            if (arr != null) for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { tags.add(it) }
            }
        }
        return GroupDetail(
            id = g.optInt("id"),
            name = g.optString("name"),
            inboundTags = tags,
            isDisabled = g.optBoolean("is_disabled", false),
            totalUsers = g.optInt("total_users", 0)
        )
    }

    suspend fun onlineUserCount(session: Session): Int = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder(session, "${session.baseUrl}/api/system/users").get().build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) JSONObject(res.body?.string() ?: "{}").optInt("online_users", 0) else 0
            }
        }.getOrDefault(0)
    }

    suspend fun userTemplates(session: Session): List<UserTemplateItem> = withContext(Dispatchers.IO) {
        // فقط endpoint کامل صدا زده می‌شود: فرم ویرایش به data_limit و expire_duration نیاز دارد
        // که در پاسخِ /simple وجود ندارد. (قبلاً هر دو صدا زده می‌شد و نتیجهٔ simple دور ریخته می‌شد.)
        val reqFull = requestBuilder(session, "${session.baseUrl}/api/user_templates").get().build()
        client.newCall(reqFull).execute().use { res ->
            if (!res.isSuccessful) error("Templates request failed: ${res.code}")
            // ⚠️ برخلافِ /api/groups که آبجکتِ {groups,total} می‌دهد،
            // این endpoint آرایهٔ خام برمی‌گرداند.
            val arr = org.json.JSONArray(res.body?.string() ?: "[]")
            List(arr.length()) { i -> parseUserTemplate(arr.getJSONObject(i)) }
        }
    }

    /**
     * Template choices for pickers (create/renew/bulk-apply): full list
     * with `templates.read`, otherwise the lightweight id+name list with
     * `templates.read_simple` — the panel grants neither from the other,
     * and reseller roles typically hold only read_simple, so gating
     * pickers on read alone left them empty. Simple entries carry no
     * limits/groups; callers must not cache them as the full list.
     * Unknown permissions probe simple first and fall back on 403.
     */
    suspend fun userTemplatesForPicker(session: Session): List<UserTemplateItem> = withContext(Dispatchers.IO) {
        val access = com.mrm.pgmanager.data.AdminAccess
        when {
            access.canFor(session, "templates", "read") -> userTemplates(session)
            access.canFor(session, "templates", "read_simple") -> userTemplatesSimple(session)
            access.isVerifiedFor(session) ->
                error("Templates request failed: 403 Permission denied: templates.read_simple")
            else -> try {
                userTemplatesSimple(session)
            } catch (error: IllegalStateException) {
                if (error.message?.contains(": 403") == true) userTemplates(session)
                else throw error
            }
        }
    }

    /** Paginated `GET /api/user_templates/simple` ({templates,total}). */
    private fun userTemplatesSimple(session: Session): List<UserTemplateItem> {
        val all = mutableListOf<UserTemplateItem>()
        val limit = 200
        var offset = 0
        while (true) {
            val req = requestBuilder(
                session, "${session.baseUrl}/api/user_templates/simple?limit=$limit&offset=$offset"
            ).get().build()
            val (chunk, total) = client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Templates request failed: ${res.code} ${errorDetail(raw)}".trim())
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("templates")
                    ?: error("Templates request failed: malformed response")
                List(arr.length()) { i ->
                    val t = arr.getJSONObject(i)
                    UserTemplateItem(
                        id = t.getInt("id"),
                        name = t.optString("name").takeIf { it.isNotBlank() }
                            ?: "Template #${t.getInt("id")}",
                        // Disabled templates must not be selectable even
                        // when only the simple list is available.
                        isDisabled = if (t.has("is_disabled") && !t.isNull("is_disabled"))
                            t.optBoolean("is_disabled") else null,
                        detailsKnown = false
                    )
                } to if (obj.has("total") && !obj.isNull("total")) obj.getInt("total") else null
            }
            all.addAll(chunk)
            if (total != null && all.size >= total) break
            if (chunk.size < limit) {
                if (total != null && all.size < total) error("Templates request failed: incomplete response")
                break
            }
            offset += limit
            if (offset > 10_000) error("Templates request failed: incomplete response")
        }
        return all
    }

    // ─────────────────────────────────────────────────────────────
    //  تمپلت‌های کاربر — CRUD کامل
    //
    //  ⚠️ همان تلهٔ مفرد/جمعِ گروه‌ها، ولی با underscore:
    //    ساخت    POST   /api/user_template      (۲۰۱)
    //    فهرست   GET    /api/user_templates     ← آرایهٔ خام
    //    جزئیات  GET    /api/user_template/{id}
    //    ویرایش  PUT    /api/user_template/{id}
    //    حذف     DELETE /api/user_template/{id} (۲۰۴)
    // ─────────────────────────────────────────────────────────────

    /** تبدیل JSON تمپلت به مدل. کلیدها مطابقِ UserTemplateResponse پنل. */
    internal fun parseUserTemplate(t: JSONObject): UserTemplateItem {
        val gids = mutableListOf<Int>()
        if (!t.isNull("group_ids")) {
            t.optJSONArray("group_ids")?.let { a -> for (i in 0 until a.length()) gids.add(a.optInt(i)) }
        }
        val method = if (t.isNull("extra_settings")) null
        else t.optJSONObject("extra_settings")?.optString("method")?.takeIf { it.isNotBlank() }
        return UserTemplateItem(
            id = t.optInt("id"),
            name = t.optString("name", "Template #${t.optInt("id")}"),
            // 0 is the panel's stored spelling of "unlimited" after a clear
            // (see templateBody); normalise it back to null for the UI.
            dataLimit = if (t.isNull("data_limit")) null else t.optLong("data_limit").takeIf { it > 0 },
            expireDuration = if (t.isNull("expire_duration")) null else t.optLong("expire_duration").takeIf { it > 0 },
            hwidLimit = if (t.isNull("hwid_limit")) null else t.optInt("hwid_limit"),
            usernamePrefix = if (t.isNull("username_prefix")) null else t.optString("username_prefix").takeIf { it.isNotBlank() },
            usernameSuffix = if (t.isNull("username_suffix")) null else t.optString("username_suffix").takeIf { it.isNotBlank() },
            groupIds = gids,
            status = if (t.isNull("status")) null else t.optString("status").takeIf { it.isNotBlank() },
            dataLimitResetStrategy = t.optString("data_limit_reset_strategy", TemplateOptions.RESET_NO_RESET)
                .ifBlank { TemplateOptions.RESET_NO_RESET },
            onHoldTimeout = if (t.isNull("on_hold_timeout")) null else t.optLong("on_hold_timeout").takeIf { it > 0 },
            resetUsages = if (t.isNull("reset_usages")) null else t.optBoolean("reset_usages"),
            isDisabled = if (t.isNull("is_disabled")) null else t.optBoolean("is_disabled"),
            ssMethod = method
        )
    }

    /**
     * Shared create/modify body — with panel-verified clearing semantics.
     *
     * The panel's `modify_user_template` (db/crud/user_template.py) applies
     * most fields only when they are `is not None`, so sending JSON null
     * for a cleared field silently kept the old value. Only `hwid_limit`
     * (and the reset strategy) honour explicit null via `model_fields_set`.
     * The rest clear through the panel's own "empty" sentinels, each of
     * which the panel stores and later reads as unset:
     *  - data_limit / expire_duration / on_hold_timeout: 0 (unlimited /
     *    no deadline; user creation and filters treat 0 as unset),
     *  - username_prefix / username_suffix: "" (validator accept_null),
     *  - extra_settings: {"method": null} (omitting it, or {}, would keep
     *    or default the Shadowsocks method instead of clearing it).
     * group_ids is the one field the panel truly cannot clear (applied
     * only when truthy), so the editor requires at least one group.
     */
    private fun templateBody(t: UserTemplateItem, includeGroups: Boolean = true): JSONObject {
        val b = JSONObject()
        b.put("name", t.name.trim())
        if (includeGroups) b.put("group_ids", org.json.JSONArray(t.groupIds))
        b.put("data_limit", t.dataLimit?.takeIf { it > 0 } ?: 0L)
        b.put("expire_duration", t.expireDuration?.takeIf { it > 0 } ?: 0L)
        b.put("hwid_limit", t.hwidLimit ?: JSONObject.NULL)
        b.put("username_prefix", t.usernamePrefix?.trim().orEmpty())
        b.put("username_suffix", t.usernameSuffix?.trim().orEmpty())
        b.put("data_limit_reset_strategy", t.dataLimitResetStrategy)
        t.status?.let { b.put("status", it) }
        // Always sent: switching away from on_hold (or clearing the field)
        // must clear a previously stored deadline, which null would not.
        b.put(
            "on_hold_timeout",
            if (t.status == TemplateOptions.STATUS_ON_HOLD) t.onHoldTimeout?.takeIf { it > 0 } ?: 0L else 0L
        )
        b.put("reset_usages", t.resetUsages ?: false)
        b.put("is_disabled", t.isDisabled ?: false)
        b.put("extra_settings", JSONObject().put("method", t.ssMethod ?: JSONObject.NULL))
        return b
    }

    /** ساخت تمپلت. پنل حداقل یک گروه می‌خواهد و ۲۰۱ برمی‌گرداند. */
    suspend fun createUserTemplate(session: Session, template: UserTemplateItem) = withContext(Dispatchers.IO) {
        val body = templateBody(template)
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/user_template")
                .post(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /** Template edit with stale guard: refetch `GET /api/user_template/{id}`, merge dirty fields only. */
    suspend fun modifyUserTemplateSafely(session: Session, initial: UserTemplateItem, template: UserTemplateItem) =
        withContext(Dispatchers.IO) {
            val latest = parseUserTemplate(
                executeJsonForBody(
                    requestBuilder(session, "${session.baseUrl}/api/user_template/${initial.id}").get().build()
                )
            )
            val merged = StaleEditGuard.merge(templateBody(initial), templateBody(latest), templateBody(template))
            executeJson(
                requestBuilder(session, "${session.baseUrl}/api/user_template/${initial.id}")
                    .put(merged.toString().toRequestBody(jsonType)).build()
            )
        }

    /** ویرایش تمپلت (PUT روی مسیرِ مفرد + شناسه). */
    suspend fun modifyUserTemplate(session: Session, templateId: Int, template: UserTemplateItem) = withContext(Dispatchers.IO) {
        val body = templateBody(template)
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/user_template/$templateId")
                .put(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /** حذف تمپلت. پنل ۲۰۴ با بدنهٔ خالی برمی‌گرداند. */
    suspend fun deleteUserTemplate(session: Session, templateId: Int) = withContext(Dispatchers.IO) {
        val req = requestBuilder(session, "${session.baseUrl}/api/user_template/$templateId").delete().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val details = res.body?.string()?.take(250).orEmpty()
                error("Delete template failed: ${res.code} $details")
            }
        }
    }

    /**
     * Bulk user-template delete/enable/disable —
     * `POST /api/user_templates/bulk/{action}` (plural; permissions:
     * delete→`templates.delete`, enable/disable→`templates.update`).
     * Enable/disable counts only templates whose state changed; any
     * missing/inaccessible id rejects the whole batch with 404.
     */
    suspend fun bulkUserTemplates(session: Session, action: String, ids: Collection<Int>): Int =
        withContext(Dispatchers.IO) {
            require(action in setOf("delete", "disable", "enable")) { "Unknown bulk template action" }
            val distinct = ids.distinct()
            require(distinct.isNotEmpty()) { "No templates selected" }
            val body = JSONObject().put("ids", org.json.JSONArray(distinct))
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/user_templates/bulk/$action")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            if (response.isNull("count")) distinct.size else response.optInt("count", distinct.size)
        }

    /**
     * Duplicate a user template from a fresh read, like the panel web UI
     * (`name + " (copy)"` through create; template names are unique in
     * the panel DB, so an unused copy name is chosen). Creation requires
     * at least one group — a template with none cannot be duplicated
     * this way and the caller must declare that instead of failing.
     */
    /**
     * One full template by id — `GET /api/user_template/{id}` (singular).
     * Needs `templates.read`; a `read_simple`-only role gets 403, which
     * callers that only enrich already-loaded data must tolerate.
     */
    suspend fun userTemplate(session: Session, templateId: Int): UserTemplateItem =
        withContext(Dispatchers.IO) {
            parseUserTemplate(
                executeJsonForBody(
                    requestBuilder(session, "${session.baseUrl}/api/user_template/$templateId").get().build()
                )
            )
        }

    suspend fun duplicateUserTemplate(
        session: Session, template: UserTemplateItem, existingNames: Collection<String>
    ): String = withContext(Dispatchers.IO) {
        val latest = userTemplate(session, template.id)
        require(latest.groupIds.isNotEmpty()) { "Template has no groups to duplicate" }
        val copyName = duplicateName(latest.name, existingNames)
        createUserTemplate(session, latest.copy(id = 0, name = copyName))
        copyName
    }

    suspend fun createUserFromTemplate(session: Session, username: String, templateId: Int, note: String = "") = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("username", username)
            put("user_template_id", templateId)
            if (note.isNotBlank()) put("note", note)
        }
        executeJson(requestBuilder(session, "${session.baseUrl}/api/user/from_template").post(body.toString().toRequestBody(jsonType)).build())
    }

    /**
     * ساخت گروهیِ کاربران از روی تمپلت — **سمت سرور** (`POST /api/users/bulk/from_template`).
     * به‌جای N درخواستِ جداگانه، یک درخواست می‌فرستد؛ خیلی سریع‌تر و بدون
     * ریسکِ نیمه‌کاره ماندن.
     *
     * @param count تعداد کاربر (پنل حداکثر ۵۰۰ را می‌پذیرد)
     * @param sequential true → نام‌های ترتیبی با پیشوندِ [username]؛ false → نامِ تصادفی
     * @param startNumber شمارهٔ شروع در حالتِ ترتیبی
     * @return تعداد ساخته‌شده به‌همراه لینک‌های اشتراک
     */
    suspend fun bulkCreateUsersFromTemplate(
        session: Session,
        templateId: Int,
        count: Int,
        sequential: Boolean,
        username: String? = null,
        startNumber: Int? = null,
        note: String = ""
    ): BulkCreateResult = withContext(Dispatchers.IO) {
        require(count in 1..500) { "Count must be between 1 and 500" }
        val body = JSONObject().apply {
            put("user_template_id", templateId)
            put("count", count)
            put("strategy", if (sequential) "sequence" else "random")
            // قرارداد پنل: در حالتِ random باید username تهی باشد.
            if (sequential) {
                put("username", username ?: error("A base name is required for sequential mode"))
                if (startNumber != null) put("start_number", startNumber)
            } else {
                put("username", JSONObject.NULL)
            }
            if (note.isNotBlank()) put("note", note)
        }
        val request = requestBuilder(session, "${session.baseUrl}/api/users/bulk/from_template")
            .post(body.toString().toRequestBody(jsonType)).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val details = response.body?.string()?.take(250).orEmpty()
                error("Bulk create failed: ${response.code} $details")
            }
            val o = try {
                JSONObject(response.body?.string() ?: throw java.io.IOException("Empty batch creation response"))
            } catch (e: Exception) {
                throw PanelWriteUnconfirmedException(java.io.IOException("Invalid batch creation response", e))
            }
            val urls = o.optJSONArray("subscription_urls")
            val created = o.optInt("created", urls?.length() ?: -1)
            if (created !in 0..count) throw PanelWriteUnconfirmedException()
            BulkCreateResult(
                created = created,
                subscriptionUrls = if (urls == null) emptyList() else List(urls.length()) { absoluteSubUrl(urls.optString(it), session.baseUrl) }
            )
        }
    }

    suspend fun modifyUserFromTemplate(session: Session, user: PanelUser, templateId: Int, note: String = "") = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("user_template_id", templateId)
            if (note.isNotBlank()) put("note", note)
        }
        // مسیرِ by-id از v3.2 هست؛ نسخهٔ username آن هم deprecated است.
        val url = if (user.id > 0L) "${session.baseUrl}/api/user/from_template/by-id/${user.id}"
            else "${session.baseUrl}/api/user/from_template/${URLEncoder.encode(user.username, "UTF-8")}"
        executeJson(requestBuilder(session, url).put(body.toString().toRequestBody(jsonType)).build())
    }

    suspend fun bulkDeleteUsers(session: Session, userIds: Set<Long>) = withContext(Dispatchers.IO) {
        val body = JSONObject().apply { put("ids", org.json.JSONArray(userIds)) }
        executeBulkCount(requestBuilder(session, "${session.baseUrl}/api/users/bulk/delete").post(body.toString().toRequestBody(jsonType)).build())
    }

    suspend fun bulkResetUsersUsage(session: Session, userIds: Set<Long>) = withContext(Dispatchers.IO) {
        val body = JSONObject().apply { put("ids", org.json.JSONArray(userIds)) }
        executeBulkCount(requestBuilder(session, "${session.baseUrl}/api/users/bulk/reset").post(body.toString().toRequestBody(jsonType)).build())
    }

    suspend fun bulkDisableUsers(session: Session, userIds: Set<Long>) = withContext(Dispatchers.IO) {
        val body = JSONObject().apply { put("ids", org.json.JSONArray(userIds)) }
        executeBulkCount(requestBuilder(session, "${session.baseUrl}/api/users/bulk/disable").post(body.toString().toRequestBody(jsonType)).build())
    }

    suspend fun bulkEnableUsers(session: Session, userIds: Set<Long>) = withContext(Dispatchers.IO) {
        val body = JSONObject().apply { put("ids", org.json.JSONArray(userIds)) }
        executeBulkCount(requestBuilder(session, "${session.baseUrl}/api/users/bulk/enable").post(body.toString().toRequestBody(jsonType)).build())
    }

    /**
     * افزودن/کاستنِ زمان برای چند کاربر — `POST /api/users/bulk/expire`.
     * `amount` بر حسب **ثانیه** است؛ منفی یعنی کم کن.
     *
     * توجه: این اندپوینت برخلافِ بقیهٔ bulkها کلیدش `users` است نه `ids`،
     * و اگر خالی بماند پنل روی *همهٔ* کاربران اعمالش می‌کند — پس خالی نمی‌فرستیم.
     */
    suspend fun bulkAddDays(session: Session, userIds: Set<Long>, days: Int) = withContext(Dispatchers.IO) {
        if (userIds.isEmpty() || days == 0) return@withContext null
        val body = JSONObject().apply {
            put("amount", days.toLong() * 86_400L)
            put("users", org.json.JSONArray(userIds))
        }
        executeBulkCount(
            requestBuilder(session, "${session.baseUrl}/api/users/bulk/expire")
                .post(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /** افزودن/کاستنِ حجم برای چند کاربر — `POST /api/users/bulk/data_limit` (بایت). */
    suspend fun bulkAddData(session: Session, userIds: Set<Long>, gb: Double) = withContext(Dispatchers.IO) {
        if (userIds.isEmpty() || gb == 0.0) return@withContext null
        val body = JSONObject().apply {
            put("amount", (gb * 1_073_741_824.0).toLong())
            put("users", org.json.JSONArray(userIds))
        }
        executeBulkCount(
            requestBuilder(session, "${session.baseUrl}/api/users/bulk/data_limit")
                .post(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /**
     * پیش‌نمایشِ عملیاتِ گروهی — پنل از v5 `dry_run` دارد و **هیچ تغییری اعمال نمی‌کند**.
     *
     * `POST /api/users/bulk/{expire|data_limit}` با `dry_run=true` فقط
     * `BulkOperationDryRunResponse{affected_users}` را برمی‌گرداند.
     *
     * سمتِ پنل شمارش این‌گونه است (`app/db/crud/bulk.py`):
     *  - `expire` → کاربرانی که `expire` دارند (کاربرِ بدونِ تاریخِ انقضا بی‌اثر است)؛
     *  - `data_limit` → کاربرانی که حجمِ محدود دارند (`data_limit` صفر/تهی نیست).
     *
     * @return تعدادِ کاربرانِ متأثر؛ یا `-1` اگر پنل عدد را برنگرداند (نامعلوم).
     *   عددِ منفی هرگز به‌عنوان «صفر کاربر» نمایش داده نمی‌شود — UI متنِ «نامعلوم» می‌گذارد.
     */
    suspend fun bulkPreview(session: Session, userIds: Set<Long>, kind: String): Int = withContext(Dispatchers.IO) {
        if (userIds.isEmpty()) return@withContext 0
        val path = if (kind == "days") "expire" else "data_limit"
        val body = JSONObject().apply {
            put("amount", 0)
            put("users", org.json.JSONArray(userIds))
            put("dry_run", true)
        }
        val request = requestBuilder(session, "${session.baseUrl}/api/users/bulk/$path")
            .tag(ReadOnlyPostMarker::class.java, ReadOnlyPostMarker)
            .post(body.toString().toRequestBody(jsonType)).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Preview failed: ${response.code}")
            JSONObject(response.body?.string() ?: "{}").optInt("affected_users", -1)
        }
    }

    /** باطل‌کردنِ لینکِ اشتراکِ چند کاربر — `POST /api/users/bulk/revoke_sub`. */
    suspend fun bulkRevokeSubs(session: Session, userIds: Set<Long>) = withContext(Dispatchers.IO) {
        if (userIds.isEmpty()) return@withContext
        val body = JSONObject().apply { put("ids", org.json.JSONArray(userIds)) }
        executeBulkCount(
            requestBuilder(session, "${session.baseUrl}/api/users/bulk/revoke_sub")
                .post(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /**
     * کاربرانی که هدفِ پاک‌سازی‌اند — `GET /api/users/expired?target=…`.
     *
     * `target` یکی از `expired` / `limited` / `on_hold` / `disabled` / **`inactive`**.
     * `inactive` از **PasarGuard v5.5** اضافه شده و برخلافِ بقیه بر اساسِ «آخرین
     * فعالیت» (online_at، و اگر هرگز آنلاین نشده created_at) فیلتر می‌کند؛ پنل برای
     * همین حالت `expired_before` را **الزامی** کرده است
     * (`ExpiredUsersQuery.validate_inactive_cutoff`) و بدونِ آن ۴۲۲ می‌دهد. پس همان
     * قاعده را سمتِ اپ هم اعتبارسنجی می‌کنیم تا خطا پیش از رفتن به شبکه روشن باشد.
     *
     * پاسخ آرایه‌ای از نام‌های کاربری است، پس می‌شود قبل از حذف نشانشان داد.
     */
    suspend fun cleanupCandidates(
        session: Session,
        target: String = "expired",
        expiredBefore: String? = null
    ): List<String> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, cleanupUrl(session, target, expiredBefore)).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Expired list failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val arr = org.json.JSONArray(response.body?.string() ?: "[]")
            List(arr.length()) { i -> arr.optString(i) }
        }
    }

    /**
     * پیش‌نمایشِ منجمدِ پاک‌سازی: نام‌ها از پنل گرفته و شناسهٔ دقیقِ همان‌ها
     * همان لحظه حل می‌شود تا حذفِ بعدی فقط همان مجموعه را بزند.
     *
     * `DELETE /api/users/expired` عمداً استفاده نمی‌شود: پنل هدف را هنگامِ
     * حذف دوباره ارزیابی می‌کند و کاربری که بعد از پیش‌نمایش منقضی شده
     * بی‌آنکه دیده شود حذف می‌شد. اگر شناسهٔ نامی پیدا نشود (مثلاً دامنهٔ
     * مجوز) خطا داده می‌شود و هیچ حذفی با مجموعهٔ ناقص انجام نمی‌شود.
     */
    suspend fun cleanupPreview(
        session: Session,
        target: String = "expired",
        expiredBefore: String? = null
    ): CleanupPreview {
        val names = cleanupCandidates(session, target, expiredBefore).distinct()
        if (names.isEmpty()) return CleanupPreview(emptyList(), emptyList())
        val wanted = names.toSet()
        val found = mutableMapOf<String, Long>()
        var offset = 0
        while (found.size < wanted.size) {
            val chunk = usersSimple(session, offset = offset, limit = 1000)
            if (chunk.isEmpty()) break
            chunk.forEach { ref -> if (ref.username in wanted) found[ref.username] = ref.id }
            if (chunk.size < 1000) break
            offset += chunk.size
        }
        val ids = freezeCleanupIds(names, found)
            ?: error("Cleanup preview could not be frozen: some users were not found")
        return CleanupPreview(names, ids)
    }

    /** شناسه‌ها به ترتیبِ نام‌ها؛ `null` اگر حتی یک نام حل نشده باشد. */
    internal fun freezeCleanupIds(names: List<String>, idByUsername: Map<String, Long>): List<Long>? {
        val ids = names.map { idByUsername[it] ?: return null }
        return ids.distinct().takeIf { it.size == ids.size }
    }

    /**
     * حذفِ دقیقاً همان شناسه‌های منجمدشده در پیش‌نمایش —
     * `POST /api/users/bulk/delete` در دسته‌های ۵۰۰تایی. شمارِ واقعیِ
     * حذف‌شده‌ها از پاسخِ پنل برمی‌گردد.
     */
    suspend fun deleteFrozenCleanup(session: Session, preview: CleanupPreview): Int =
        withContext(Dispatchers.IO) {
            require(preview.ids.isNotEmpty()) { "No cleanup targets" }
            var removed = 0
            try {
                preview.ids.chunked(500).forEach { chunk ->
                    val body = JSONObject().put("ids", org.json.JSONArray(chunk))
                    val response = executeJsonForBody(
                        requestBuilder(session, "${session.baseUrl}/api/users/bulk/delete")
                            .post(body.toString().toRequestBody(jsonType)).build()
                    )
                    removed += if (response.isNull("count")) chunk.size
                        else response.optInt("count", chunk.size)
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                // Earlier chunks may already be gone: report exactly how
                // many, never a bare failure (or a full-count success).
                if (removed > 0) throw CleanupDeleteException(removed, preview.ids.size, error)
                throw error
            }
            if (removed != preview.ids.size) {
                throw CleanupDeleteException(removed, preview.ids.size)
            }
            removed
        }

    /** ساختِ URLِ پاک‌سازی با همان اعتبارسنجیِ پنل (`inactive` بدونِ مهلت = ۴۲۲). */
    private fun cleanupUrl(session: Session, target: String, expiredBefore: String?): String {
        require(target in CLEANUP_TARGETS) { "Unknown cleanup target: $target" }
        val cutoff = expiredBefore?.trim()?.takeIf { it.isNotEmpty() }
        require(target != CLEANUP_INACTIVE || cutoff != null) {
            "expired_before is required for the inactive target"
        }
        return buildString {
            append(session.baseUrl); append("/api/users/expired?target="); append(target)
            if (cutoff != null) {
                append("&expired_before="); append(URLEncoder.encode(cutoff, "UTF-8"))
            }
        }
    }

    /**
     * فهرستِ سبکِ کاربران — `GET /api/users/simple` (فقط `id` و `username`).
     *
     * برای جست‌وجوی «فقط یک نام» (بدهکارِ سررسیدشده در ورکر پس‌زمینه، یا پیدا کردنِ
     * شناسهٔ یک نام) از `/api/users` با همهٔ فیلدهای سنگین‌اش استفاده نمی‌کنیم؛
     * پنل برای همین کارکرد اندپوینتِ ارزان‌تر دارد و روی پنل‌های چند‌هزار‌کاربری
     * تفاضلِ پارس/شبکه محسوس است.
     */
    suspend fun usersSimple(
        session: Session,
        search: String? = null,
        offset: Int = 0,
        limit: Int = 50
    ): List<UserRef> = withContext(Dispatchers.IO) {
        require(limit in 1..1000) { "limit must be between 1 and 1000" }
        val url = buildString {
            append(session.baseUrl); append("/api/users/simple?offset="); append(offset)
            append("&limit="); append(limit)
            search?.takeIf { it.isNotBlank() }?.let {
                append("&search="); append(URLEncoder.encode(escapeSearchWildcards(it), "UTF-8"))
            }
        }
        val request = requestBuilder(session, url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Simple users failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val arr = JSONObject(response.body?.string() ?: "{}").optJSONArray("users") ?: return@use emptyList()
            List(arr.length()) { i ->
                val u = arr.getJSONObject(i)
                UserRef(id = u.optLong("id", 0L), username = u.optString("username"))
            }
        }
    }

    /**
     * ذخیرهٔ ترتیبِ نمایشِ نودها — `PUT /api/nodes/order` (**PasarGuard v5.5**،
     * مجوزِ `nodes.update`، بدنه `{"ordered_ids": [..]}`).
     *
     * پنل حداقل دو شناسه و بدونِ تکرار می‌خواهد (`ReorderRequest`)، پس همان قواعد
     * سمتِ اپ بررسی می‌شوند تا درخواستِ بی‌معنا اصلاً نرود.
     */
    suspend fun reorderNodes(session: Session, orderedIds: List<Int>) = withContext(Dispatchers.IO) {
        require(orderedIds.size >= 2) { "Reordering needs at least two nodes" }
        require(orderedIds.size == orderedIds.distinct().size) { "Node ids must be unique" }
        val body = JSONObject().put("ordered_ids", org.json.JSONArray(orderedIds))
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/nodes/order")
                .put(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /** ذخیرهٔ ترتیبِ نمایشِ کورها — `PUT /api/cores/order` (مجوزِ `cores.update`، همان `ReorderRequest` نودها). */
    suspend fun reorderCores(session: Session, orderedIds: List<Int>) = withContext(Dispatchers.IO) {
        require(orderedIds.size >= 2) { "Reordering needs at least two cores" }
        require(orderedIds.size == orderedIds.distinct().size) { "Core ids must be unique" }
        val body = JSONObject().put("ordered_ids", org.json.JSONArray(orderedIds))
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/cores/order")
                .put(body.toString().toRequestBody(jsonType)).build()
        )
    }

    /**
     * حذفِ گروهیِ کورها — `POST /api/cores/bulk/delete` با بدنهٔ `{"ids":[…]}`.
     * خودِ پنل نودهای کورهای حذف‌شده را سمتِ سرور ریستارت می‌کند.
     * پاسخ `RemoveCoresResponse` است؛ تعدادِ حذف‌شده‌ها برگردانده می‌شود.
     */
    suspend fun bulkDeleteCores(session: Session, ids: List<Int>): Int = withContext(Dispatchers.IO) {
        require(ids.isNotEmpty()) { "No cores selected" }
        val body = JSONObject().put("ids", org.json.JSONArray(ids.distinct())).toString().toRequestBody(jsonType)
        val request = requestBuilder(session, "${session.baseUrl}/api/cores/bulk/delete")
            .tag(CoreWriteMarker::class.java, CoreWriteMarker).post(oneShot(body)).build()
        val responseBody = executeCoreForBody(request, infrastructureWriteClient, unconfirmedOnServerError = true)
        responseBody.json.optInt("count", ids.distinct().size)
    }

    /** اسکنِ یک هدفِ Reality — `POST /api/core/reality-scan` (مجوزِ `cores.read`). */
    suspend fun realityScan(session: Session, target: String, timeoutSeconds: Int? = null): com.mrm.pgmanager.data.model.RealityScanResult =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().put("target", target)
            if (timeoutSeconds != null) payload.put("timeout", timeoutSeconds)
            val request = requestBuilder(session, "${session.baseUrl}/api/core/reality-scan")
                .post(payload.toString().toRequestBody(jsonType)).build()
            val body = executeCoreForBody(request, client)
            val o = body.json
            com.mrm.pgmanager.data.model.RealityScanResult(
                target = o.optString("target", target),
                host = o.optString("host", ""),
                ip = if (o.isNull("ip")) null else o.optString("ip").takeIf { it.isNotBlank() },
                port = o.optInt("port", 443),
                sni = if (o.isNull("sni")) null else o.optString("sni").takeIf { it.isNotBlank() },
                sniDiscovered = o.optBoolean("sni_discovered", false),
                feasible = o.optBoolean("feasible", false),
                tls13 = o.optBoolean("tls13", false),
                tlsVersion = if (o.isNull("tls_version")) null else o.optString("tls_version").takeIf { it.isNotBlank() },
                h2 = o.optBoolean("h2", false),
                alpn = if (o.isNull("alpn")) null else o.optString("alpn").takeIf { it.isNotBlank() },
                x25519 = if (o.isNull("x25519")) null else o.optBoolean("x25519"),
                postQuantum = if (o.isNull("post_quantum")) null else o.optBoolean("post_quantum"),
                curve = if (o.isNull("curve")) null else o.optString("curve").takeIf { it.isNotBlank() },
                h3 = o.optBoolean("h3", false),
                certValid = o.optBoolean("cert_valid", false),
                certSubject = if (o.isNull("cert_subject")) null else o.optString("cert_subject").takeIf { it.isNotBlank() },
                certIssuer = if (o.isNull("cert_issuer")) null else o.optString("cert_issuer").takeIf { it.isNotBlank() },
                notAfter = if (o.isNull("not_after")) null else o.optString("not_after").takeIf { it.isNotBlank() },
                serverNames = o.optJSONArray("server_names")?.let { arr ->
                    List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
                } ?: emptyList(),
                latencyMs = if (o.isNull("latency_ms")) null else o.optInt("latency_ms"),
                reason = if (o.isNull("reason")) null else o.optString("reason").takeIf { it.isNotBlank() }
            )
        }

    /**
     * تنظیماتِ عمومیِ پنل — `GET /api/settings/general` (مجوزِ `settings.read_general`).
     * فقط برای خواندنِ `on_hold_timeout_action` استفاده می‌شود (v5.5)؛ اگر نقش مجوز
     * نداشته باشد ۴۰۳ می‌دهد و صداکننده باید سکوت کند، نه اینکه خطا نشان دهد.
     */
    suspend fun generalSettings(session: Session): PanelGeneralSettings = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/settings/general").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("General settings failed: ${response.code} ${errorDetail(response.body?.string())}".trim())
            val o = JSONObject(response.body?.string() ?: "{}")
            val action = o.optString("on_hold_timeout_action", OnHoldAction.ACTIVATE)
            PanelGeneralSettings(
                defaultMethod = o.optString("default_method", ""),
                // مقدارِ ناشناخته → پیش‌فرضِ پنل (`activate`) تا متنِ UI چیزی از خودش نسازد.
                onHoldTimeoutAction = if (action in ON_HOLD_ACTIONS) action else OnHoldAction.ACTIVATE
            )
        }
    }

    /** Lazy read for the host editor; the panel enforces settings.read_general. */
    internal suspend fun hostCustomVariables(session: Session): List<HostCustomVariable> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/settings/general").get().build()
        val body = client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Custom variables request failed: ${response.code} ${errorDetail(text)}".trim())
            JSONObject(text)
        }
        require(body.has("custom_variables")) { "Custom variables are not provided by this panel" }
        val raw = body.opt("custom_variables")
        if (raw == null || raw === JSONObject.NULL) return@withContext emptyList()
        require(raw is org.json.JSONArray) { "Invalid custom variables response" }
        val result = mutableListOf<HostCustomVariable>()
        for (index in 0 until raw.length()) {
            val item = raw.opt(index) as? JSONObject ?: error("Invalid custom variable")
            val key = item.opt("key") as? String ?: error("Invalid custom variable key")
            val value = item.opt("value")
            require(value == null || value === JSONObject.NULL || value is String) { "Invalid custom variable value" }
            if (key.isNotBlank()) result += HostCustomVariable(key, value as? String ?: "")
        }
        result
    }

    suspend fun bulkApplyTemplate(session: Session, userIds: Set<Long>, templateId: Int, note: String = "") = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("ids", org.json.JSONArray(userIds))
            put("user_template_id", templateId)
            if (note.isNotBlank()) put("note", note)
        }
        executeBulkCount(requestBuilder(session, "${session.baseUrl}/api/users/bulk/apply_template").post(body.toString().toRequestBody(jsonType)).build())
    }

    // ═══════════════════ زیرساختِ پنل (فاز ۲) ═══════════════════
    //
    // سه گروهِ «دادهٔ سطحِ سرور» که تا امروز فقط از پنلِ وب قابلِ مدیریت بودند:
    // هاست‌ها (سازندهٔ لینکِ اشتراک)، کورها (کانفیگِ Xray/WireGuard/MTProto/sing-box) و
    // قالب‌های کلاینت (خروجیِ اشتراک). همه با مجوزِ خودِ پنل گیت شده‌اند و هر
    // خطای ۴۰۳/۴۲۲ عیناً با `detail` به UI می‌رسد (نقش‌های محدود در v5.5
    // سخت‌گیرانه‌تر شده‌اند).

    /**
     * فهرستِ هاست‌ها — `GET /api/hosts` (مجوزِ `hosts.read`).
     *
     * `limit=0` در پنل یعنی «همه»؛ هاست‌ها معمولاً چند ده‌تایی هستند و صفحه‌بندی
     * برایشان معنا ندارد. پاسخ آرایهٔ خالص است، ولی پوششِ `{"hosts": […]}` هم
     * تحمل می‌شود تا با فورک‌های پنل نشکند.
     */
    suspend fun hosts(session: Session): List<PanelHost> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/hosts?limit=0&offset=0").get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Load hosts failed: ${response.code} ${errorDetail(raw)}".trim())
            val trimmed = raw.trim()
            val arr = if (trimmed.startsWith("[")) org.json.JSONArray(trimmed)
            else JSONObject(trimmed.ifBlank { "{}" }).optJSONArray("hosts") ?: org.json.JSONArray()
            List(arr.length()) { i -> parseHost(arr.getJSONObject(i)) }
        }
    }

    /** Fetch a complete host immediately before a guarded edit. */
    internal suspend fun host(session: Session, hostId: Int): PanelHost = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/host/$hostId").get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Load host failed: ${response.code} ${errorDetail(raw)}".trim())
            val body = JSONObject(raw)
            require(body.has("id") && body.optInt("id", -1) == hostId) { "Invalid host response" }
            parseHost(body)
        }
    }

    /**
     * ساختِ هاست — `POST /api/host/` (مجوزِ `hosts.create`).
     *
     * فقط کمینهٔ لازم فرستاده می‌شود: پنل بقیهٔ فیلدها را با پیش‌فرضِ خودش
     * می‌سازد. `inbound_tag` باید در یکی از کورها موجود باشد، وگرنه پنل ۴۰۰
     * با پیامِ روشن می‌دهد — همان پیام به کاربر نشان داده می‌شود.
     */
    suspend fun createHost(
        session: Session,
        remark: String,
        addresses: List<String>,
        inboundTag: String? = null,
        port: Int? = null,
        security: String = "inbound_default"
    ): PanelHost = createHostWithChanges(session, remark, addresses, inboundTag, port, security, emptyList())

    internal suspend fun createHostWithChanges(
        session: Session,
        remark: String,
        addresses: List<String>,
        inboundTag: String?,
        port: Int?,
        security: String,
        changes: List<HostFieldChange>
    ): PanelHost = withContext(Dispatchers.IO) {
        require(remark.isNotBlank()) { "Remark cannot be empty" }
        val cleanAddresses = addresses.map { it.trim() }.filter { it.isNotEmpty() }
        require(cleanAddresses.isNotEmpty()) { "At least one address is required" }
        val body = JSONObject()
            .put("remark", remark.trim())
            .put("address", org.json.JSONArray(cleanAddresses))
            .put("security", security)
            .put("priority", 0)
            .put("is_disabled", false)
            .put("alpn", org.json.JSONArray())
        if (!inboundTag.isNullOrBlank()) body.put("inbound_tag", inboundTag)
        port?.let { body.put("port", it) }
        HostEditMerge.apply(body, changes)
        val response = executeJsonForBody(
            requestBuilder(session, "${session.baseUrl}/api/host/")
                .post(body.toString().toRequestBody(jsonType)).build()
        )
        parseHost(response)
    }

    /**
     * تکثیرِ هاست — پنل اندپوینتِ duplicate ندارد؛ داشبورد (`hosts-list.tsx`)
     * با همان `POST /api/host/` (مجوزِ `hosts.create`) یک کپی می‌سازد:
     * remark با پسوندِ « (copy)» و priority یکی بیشتر از بیشینهٔ فهرست.
     * بدنه از تازه‌ترین خوانشِ خودِ هاست شروع می‌شود تا هیچ فیلدی (از جمله
     * کلیدهای ناشناختهٔ نسخه‌های تازه‌تر) در کپی گم نشود؛ فقط `id` برداشته
     * و remark/priority عوض می‌شوند.
     */
    suspend fun duplicateHost(session: Session, host: PanelHost, maxPriority: Int): PanelHost =
        withContext(Dispatchers.IO) {
            val latest = host(session, host.id)
            val body = runCatching { JSONObject(latest.raw) }.getOrElse { JSONObject() }
            require(body.length() > 0) { "Invalid host response" }
            body.remove("id")
            body.put("remark", "${latest.remark} (copy)")
            body.put("priority", maxPriority + 1)
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/host/")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            parseHost(response)
        }

    /**
     * ویرایشِ هاست — `PUT /api/host/{id}` (مجوزِ `hosts.update`).
     *
     * پنل برای PUT **کلِ** بدنهٔ `CreateHost` را می‌خواهد؛ اگر فقط فیلدهای فرم را
     * بفرستیم، بقیه (transport/mux/fragment/ECH/…) به پیش‌فرض برمی‌گردند و
     * هاستی که با پنلِ وب ساخته شده بی‌سروصدا خراب می‌شود. پس بدنهٔ خامِ همان
     * ردیف گرفته و فقط کلیدهای تغییرکرده رویش merge می‌شوند؛ مقدارِ `null`
     * یعنی «کلید را بردار».
     */
    suspend fun modifyHost(session: Session, host: PanelHost, changes: Map<String, Any?>): PanelHost =
        withContext(Dispatchers.IO) {
            val body = runCatching { JSONObject(host.raw) }.getOrElse { JSONObject() }
            changes.forEach { (key, value) ->
                // `value == null` کافی نبود: فرم برای «این فیلد را پاک کن» مقدارِ
                // `JSONObject.NULL` می‌فرستد (چون `Map<String, Any?>` است و برای
                // رسیدن به کاتلینِ `null` باید کلید را حذف کنند) و نتیجه این بود که
                // بدنه `"port": null` می‌گرفت — کلید همچنان *هست* و پنل آن را
                // «صریحاً خالی» می‌فهمد، نه «پیش‌فرضِ inbound». حالا هر دو شکل
                // یعنی «کلید را بردار».
                if (value == null || value === JSONObject.NULL) body.remove(key) else body.put(key, value)
            }
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/host/${host.id}")
                    .put(body.toString().toRequestBody(jsonType)).build()
            )
            parseHost(response)
        }

    /**
     * Read the latest complete body and merge only intentional edits. Do not fall back to
     * a cached body when the GET fails: doing so could silently erase newer settings.
     */
    internal suspend fun modifyHostSafely(
        session: Session,
        initial: PanelHost,
        changes: List<HostFieldChange>
    ): PanelHost = withContext(Dispatchers.IO) {
        require(changes.isNotEmpty()) { "No host changes" }
        val latest = host(session, initial.id)
        val body = HostEditMerge.merge(initial.raw, latest.raw, initial.id, changes)
        val response = executeJsonForBody(
            requestBuilder(session, "${session.baseUrl}/api/host/${initial.id}")
                .put(body.toString().toRequestBody(jsonType)).build()
        )
        parseHost(response)
    }

    /** حذفِ هاست — `DELETE /api/host/{id}` (مجوزِ `hosts.update`، پاسخ ۲۰۴). */
    suspend fun deleteHost(session: Session, hostId: Int) = withContext(Dispatchers.IO) {
        executeJson(requestBuilder(session, "${session.baseUrl}/api/host/$hostId").delete().build())
    }

    /**
     * فعال/غیرفعال‌کردنِ گروهیِ هاست‌ها — `POST /api/hosts/bulk/{enable|disable}`
     * (مجوزِ `hosts.update`). پنل تعدادِ انجام‌شده را در `count` می‌دهد؛ همان
     * برگردانده می‌شود تا UI «۳ هاست غیرفعال شد» بگوید، نه یک پیامِ کلی.
     */
    suspend fun setHostsDisabled(session: Session, ids: Set<Int>, disabled: Boolean): Int =
        withContext(Dispatchers.IO) {
            require(ids.isNotEmpty()) { "No hosts selected" }
            val body = JSONObject().put("ids", org.json.JSONArray(ids.toList()))
            val action = if (disabled) "disable" else "enable"
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/hosts/bulk/$action")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            if (response.isNull("count")) ids.size else response.optInt("count", ids.size)
        }

    /** حذفِ گروهیِ هاست‌ها — `POST /api/hosts/bulk/delete` (مجوزِ `hosts.update`؛ پنل `hosts.delete` ندارد). */
    suspend fun bulkDeleteHosts(session: Session, ids: Set<Int>): Int =
        withContext(Dispatchers.IO) {
            require(ids.isNotEmpty()) { "No hosts selected" }
            val body = JSONObject().put("ids", org.json.JSONArray(ids.toList()))
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/hosts/bulk/delete")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            if (response.isNull("count")) ids.size else response.optInt("count", ids.size)
        }

    /**
     * بدنه‌های `PUT /api/hosts` برای ترتیبِ تازه — از بدنهٔ **تازهٔ** هر هاست
     * ساخته می‌شوند و فقط `priority` رویشان عوض می‌شود؛ هاستی که اولویتش
     * عوض نشده اصلاً فرستاده نمی‌شود. هاستِ گمشده (حذف‌شده در همین فاصله)
     * خطاست: فرستادنش با شناسهٔ ناشناخته در پنل هاستِ تازه می‌سازد.
     */
    internal fun hostReorderBodies(orderedIds: List<Int>, fresh: List<PanelHost>): org.json.JSONArray {
        require(orderedIds.size == orderedIds.distinct().size) { "Host ids must be unique" }
        // A host created on the server since the list was read is not in
        // orderedIds: assigning priorities 0..n-1 around it would leave
        // its priority interleaved/colliding with the reordered hosts.
        // Abort so the caller refreshes and the user reorders what they see.
        val extra = fresh.map { it.id }.toSet() - orderedIds.toSet()
        if (extra.isNotEmpty()) throw StaleEditException(listOf("hosts"))
        val freshById = fresh.associateBy { it.id }
        val array = org.json.JSONArray()
        orderedIds.forEachIndexed { index, id ->
            val host = freshById[id]
                ?: error("Host $id no longer exists; reorder aborted")
            if (host.priority == index) return@forEachIndexed
            val body = runCatching { JSONObject(host.raw) }.getOrElse { JSONObject() }
            body.put("id", host.id)
            body.put("priority", index)
            array.put(body)
        }
        return array
    }

    /**
     * ذخیرهٔ ترتیبِ هاست‌ها. پنل اندپوینتِ ترتیبِ جدا برای هاست ندارد
     * (`app/routers/host.py` فقط `PUT /api/hosts` با بدنهٔ کامل دارد)، پس
     * درست پیش از ارسال فهرست تازه خوانده می‌شود و فقط `priority` روی
     * بدنه‌های تازه عوض می‌شود تا ویرایشِ هم‌زمانِ پنلِ وب برگردانده نشود.
     */
    suspend fun reorderHosts(session: Session, ordered: List<PanelHost>) = withContext(Dispatchers.IO) {
        require(ordered.size >= 2) { "Reordering needs at least two hosts" }
        val fresh = hosts(session)
        val array = hostReorderBodies(ordered.map { it.id }, fresh)
        if (array.length() == 0) return@withContext
        val request = requestBuilder(session, "${session.baseUrl}/api/hosts")
            .put(array.toString().toRequestBody(jsonType)).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Reorder hosts failed: ${response.code} ${errorDetail(raw)}".trim())
        }
    }

    /**
     * فهرستِ کورها — `GET /api/cores` (مجوزِ `cores.read`).
     * بدونِ `limit` همه برمی‌گردند (`CoreListQuery.limit = None`).
     */
    suspend fun cores(session: Session): List<PanelCore> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/cores").get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Load cores failed: ${response.code}")
            val arr = JSONObject(raw.ifBlank { "{}" }).optJSONArray("cores") ?: org.json.JSONArray()
            List(arr.length()) { i -> parseCore(arr.getJSONObject(i)) }
        }
    }

    private class CoreHttpBody(val raw: String, val json: JSONObject) {
        override fun toString(): String = "CoreHttpBody(redacted)"
    }

    /** Core errors must not retain server-echoed configuration or credentials. */
    private fun executeCoreForBody(
        request: Request,
        httpClient: OkHttpClient = client,
        unconfirmedOnServerError: Boolean = false
    ): CoreHttpBody = httpClient.newCall(request).execute().use { response ->
            if (unconfirmedOnServerError && response.code >= 500) throw CoreUpdateUnconfirmedException()
            if (!response.isSuccessful) error("Request failed: ${response.code}")
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw.ifBlank { "{}" }) }.getOrElse { JSONObject() }
            CoreHttpBody(raw, json)
        }

    /** Fetch one current core before a full-body update. Requires cores.read. */
    internal suspend fun core(session: Session, coreId: Int): PanelCore = withContext(Dispatchers.IO) {
        require(coreId > 0) { "Invalid core id" }
        val response = executeCoreForBody(
            requestBuilder(session, "${session.baseUrl}/api/core/$coreId").get().build(),
            infrastructureReadClient
        )
        parseCompleteCore(response, coreId)
    }

    /** Require fields needed for a trustworthy update or update confirmation. */
    private fun parseCompleteCore(body: CoreHttpBody, coreId: Int): PanelCore {
        val response = body.json
        require(response.has("id") && response.optInt("id", -1) == coreId) { "Invalid core response" }
        require(response.opt("name") is String && response.optJSONObject("config") != null) { "Incomplete core response" }
        val type = response.opt("type")
        require(response.has("type") && (type === JSONObject.NULL || (type is String && type.isNotBlank()))) {
            "Incomplete core response"
        }
        for (key in listOf("exclude_inbound_tags", "fallbacks_inbound_tags")) {
            val tags = response.optJSONArray(key) ?: throw IllegalArgumentException("Incomplete core response")
            require((0 until tags.length()).all { index ->
                val tag = tags.opt(index)
                tag is String
            }) { "Invalid core tags" }
        }
        val config = rawJsonObjectField(body.raw, "config") ?: throw IllegalArgumentException("Invalid core response")
        return parseCore(response).copy(config = config)
    }

    /**
     * The panel requires a complete config and the restart_nodes query for PUT.
     * Merge only user-edited metadata into a fresh core; never resend a cached config.
     * This reduces lost updates but is not atomic without a server-side precondition.
     */
    suspend fun modifyCore(
        session: Session,
        core: PanelCore,
        name: String,
        type: String?,
        excludeInboundTags: List<String>,
        fallbacksInboundTags: List<String>,
        restartNodes: Boolean,
        editedConfig: String? = null
    ): PanelCore = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "Core name cannot be empty" }
        val requestedType = type?.takeIf { it.isNotBlank() }
        // CoreCreate is dumped with exclude_none=True; null cannot clear an existing type.
        require(core.type == null || requestedType != null) { "The panel cannot clear an existing core type" }
        val latest = core(session, core.id)
        if (editedConfig != null) {
            // The user edited the config they were shown; refuse to overwrite a server-side change.
            val edited = runCatching { JSONObject(editedConfig) }.getOrNull()
            require(edited != null && edited.length() > 0) { "Core config cannot be empty" }
            if (canonicalCoreConfig(latest.config) != canonicalCoreConfig(core.config)) {
                throw CoreEditConflictException(listOf("config"))
            }
        }
        val addedTags = (excludeInboundTags.toSet() - core.excludeInboundTags.toSet()) +
            (fallbacksInboundTags.toSet() - core.fallbacksInboundTags.toSet())
        if (addedTags.isNotEmpty()) {
            val previousTags = coreConfigInboundTags(core.config, core.type)
            val currentTags = coreConfigInboundTags(editedConfig ?: latest.config, latest.type)
            if (editedConfig == null &&
                (previousTags == null || currentTags == null || previousTags.toSet() != currentTags.toSet())) {
                throw CoreEditConflictException(listOf("inbounds"))
            }
            if (currentTags == null) throw CoreEditConflictException(listOf("inbounds"))
            val offeredTags = currentTags.toSet() + core.excludeInboundTags + core.fallbacksInboundTags
            require(addedTags.all { it in offeredTags }) { "Core tag is not available" }
        }
        val merged = CoreEditMerge.merge(
            initial = core,
            latest = latest,
            edit = CoreEditValues(name, requestedType, excludeInboundTags, fallbacksInboundTags)
        )
        require(merged.name.isNotBlank() && merged.name.codePointCount(0, merged.name.length) <= 256) {
            "Invalid core name"
        }
        for (tags in listOf(merged.excludeInboundTags, merged.fallbacksInboundTags)) {
            val serialized = tags.joinToString(",")
            require(tags.all(::coreTagCanRoundTrip) && serialized.codePointCount(0, serialized.length) <= 2048) {
                "Core tags cannot be stored by the panel"
            }
        }
        require(merged.type != com.mrm.pgmanager.data.model.CoreType.WG ||
            (merged.excludeInboundTags.isEmpty() && merged.fallbacksInboundTags.isEmpty())) {
            "WireGuard cores do not support excluded or fallback tags"
        }
        val config = runCatching { JSONObject(latest.config) }.getOrElse { JSONObject() }
        require(config.length() > 0) { "Core config cannot be empty" }
        val metadata = JSONObject()
            .put("name", merged.name)
            .put("exclude_inbound_tags", org.json.JSONArray(merged.excludeInboundTags))
            .put("fallbacks_inbound_tags", org.json.JSONArray(merged.fallbacksInboundTags))
        if (merged.type.isNullOrBlank()) metadata.put("type", JSONObject.NULL) else metadata.put("type", merged.type)
        // JSON number parsing can lose precision. Embed the config verbatim — the user's
        // edited text when they changed it, otherwise the freshly read server config.
        val body = metadata.toString().dropLast(1) + ",\"config\":" + (editedConfig ?: latest.config) + "}"
        val url = "${session.baseUrl}/api/core/${core.id}?restart_nodes=$restartNodes"
        val updated = try {
            val request = requestBuilder(session, url).tag(CoreWriteMarker::class.java, CoreWriteMarker)
                .put(oneShot(body.toRequestBody(jsonType))).build()
            executeCoreForBody(request, infrastructureWriteClient, unconfirmedOnServerError = true)
        } catch (_: java.io.IOException) {
            // The write may already have reached the server; do not invite a blind retry.
            throw CoreUpdateUnconfirmedException()
        }
        try {
            parseCompleteCore(updated, core.id)
        } catch (_: IllegalArgumentException) {
            throw CoreUpdateUnconfirmedException()
        }
    }

    /**
     * Create a core: POST /api/core (cores.create). The panel validates the config
     * server-side; the config text is embedded verbatim like modifyCore does.
     */
    suspend fun createCore(
        session: Session,
        name: String,
        type: String?,
        configJson: String,
        excludeInboundTags: List<String>,
        fallbacksInboundTags: List<String>
    ): PanelCore = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "Core name cannot be empty" }
        val config = runCatching { JSONObject(configJson) }.getOrNull()
        require(config != null && config.length() > 0) { "Core config cannot be empty" }
        for (tags in listOf(excludeInboundTags, fallbacksInboundTags)) {
            val serialized = tags.joinToString(",")
            require(tags.all(::coreTagCanRoundTrip) && serialized.codePointCount(0, serialized.length) <= 2048) {
                "Core tags cannot be stored by the panel"
            }
        }
        val metadata = JSONObject()
            .put("name", name.trim())
            .put("exclude_inbound_tags", org.json.JSONArray(excludeInboundTags))
            .put("fallbacks_inbound_tags", org.json.JSONArray(fallbacksInboundTags))
        if (type.isNullOrBlank()) metadata.put("type", JSONObject.NULL) else metadata.put("type", type)
        val body = metadata.toString().dropLast(1) + ",\"config\":" + configJson + "}"
        val created = try {
            val request = requestBuilder(session, "${session.baseUrl}/api/core")
                .tag(CoreWriteMarker::class.java, CoreWriteMarker)
                .post(oneShot(body.toRequestBody(jsonType))).build()
            executeCoreForBody(request, infrastructureWriteClient, unconfirmedOnServerError = true)
        } catch (_: java.io.IOException) {
            throw CoreUpdateUnconfirmedException()
        }
        val newId = created.json.optInt("id", -1)
        require(newId > 0) { "Invalid core response" }
        try {
            parseCompleteCore(created, newId)
        } catch (_: IllegalArgumentException) {
            throw CoreUpdateUnconfirmedException()
        }
    }

    /** Restart nodes assigned to a core: POST /api/core/{id}/restart. */
    suspend fun restartCore(session: Session, coreId: Int) = withContext(Dispatchers.IO) {
        executeCoreForBody(
            requestBuilder(session, "${session.baseUrl}/api/core/$coreId/restart")
                .post("".toRequestBody(jsonType)).build()
        )
        Unit
    }

    /** Delete a core: DELETE /api/core/{id}?restart_nodes=... */
    suspend fun deleteCore(session: Session, coreId: Int, restartNodes: Boolean = false) =
        withContext(Dispatchers.IO) {
            executeCoreForBody(
                requestBuilder(session, "${session.baseUrl}/api/core/$coreId?restart_nodes=$restartNodes")
                    .delete().build()
            )
            Unit
        }

    /**
     * فهرستِ قالب‌های کلاینت — `GET /api/client_templates` (مجوزِ `client_templates.read`).
     * برخلافِ `/api/user_templates` پاسخ **پوشیده** است: `{"count": n, "templates": […]}`
     * (آن یکی آرایهٔ خالص بود) — همین تفاوت قبلاً منبعِ باگِ پارس بوده است.
     */
    suspend fun clientTemplates(session: Session): List<ClientTemplate> = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/client_templates").get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Load client templates failed: ${response.code} ${errorDetail(raw)}".trim())
            val arr = JSONObject(raw.ifBlank { "{}" }).optJSONArray("templates") ?: org.json.JSONArray()
            List(arr.length()) { i -> parseClientTemplate(arr.getJSONObject(i)) }
        }
    }

    /**
     * The host editor needs names and ids, not template contents. This endpoint uses
     * client_templates.read_simple, matching the web panel's least-privilege selector.
     */
    internal suspend fun hostXrayTemplates(session: Session): List<HostXrayTemplate> = withContext(Dispatchers.IO) {
        val url = "${session.baseUrl}/api/client_templates/simple?template_type=xray_subscription&all=true"
        val request = requestBuilder(session, url).get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Load templates failed: ${response.code} ${errorDetail(raw)}".trim())
            val templates = JSONObject(raw).getJSONArray("templates")
            (0 until templates.length()).mapNotNull { index ->
                val item = templates.getJSONObject(index)
                val id = item.getInt("id")
                if (id <= 0 || item.optBoolean("is_default") || item.optString("template_type") != "xray_subscription") null
                else HostXrayTemplate(id, item.getString("name"))
            }.distinctBy { it.id }
        }
    }

    /** ساختِ قالبِ کلاینت — `POST /api/client_template` (مجوزِ `client_templates.create`). */
    suspend fun createClientTemplate(
        session: Session,
        name: String,
        templateType: String,
        content: String,
        isDefault: Boolean = false
    ): ClientTemplate = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "Template name cannot be empty" }
        require(content.isNotBlank()) { "Template content cannot be empty" }
        val body = JSONObject()
            .put("name", name.trim())
            .put("template_type", templateType)
            .put("content", content)
            .put("is_default", isDefault)
        parseClientTemplate(
            executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/client_template")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
        )
    }

    /**
     * تکثیرِ قالبِ کلاینت — پنل اندپوینتِ duplicate ندارد؛ داشبورد
     * (`client-template-actions-menu.tsx`) با ساختِ تازه کپی می‌کند: نام با
     * پسوندِ « (copy)»، همان نوع و محتوا، و `is_default=false` (کپی هیچ‌وقت
     * پیش‌فرض نمی‌شود). مسیرِ ساخت در بک‌اند مفرد است
     * (`POST /api/client_template`، مجوزِ `client_templates.create`)؛ جمع
     * فقط برای فهرست و حذفِ گروهی است.
     */
    suspend fun duplicateClientTemplate(
        session: Session,
        template: ClientTemplate
    ): ClientTemplate = withContext(Dispatchers.IO) {
        require(template.name.isNotBlank()) { "Template name cannot be empty" }
        require(template.content.isNotBlank()) { "Template content cannot be empty" }
        val body = JSONObject()
            .put("name", "${template.name} (copy)")
            .put("template_type", template.templateType)
            .put("content", template.content)
            .put("is_default", false)
        parseClientTemplate(
            executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/client_template")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
        )
    }

    /**
     * ویرایشِ قالبِ کلاینت — `PUT /api/client_template/{id}` (مجوزِ `client_templates.update`).
     *
     * `template_type` در پنل تغییرپذیر نیست (`ClientTemplateModify` فقط نام/محتوا/
     * پیش‌فرض را می‌پذیرد)، پس انتخابِ نوع فقط در فرمِ «ساخت» دیده می‌شود.
     */
    suspend fun modifyClientTemplate(
        session: Session,
        templateId: Int,
        name: String? = null,
        content: String? = null,
        isDefault: Boolean? = null
    ): ClientTemplate = withContext(Dispatchers.IO) {
        val body = JSONObject()
        name?.let { body.put("name", it.trim()) }
        content?.let { body.put("content", it) }
        isDefault?.let { body.put("is_default", it) }
        require(body.length() > 0) { "Nothing to update" }
        parseClientTemplate(
            executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/client_template/$templateId")
                    .put(body.toString().toRequestBody(jsonType)).build()
            )
        )
    }

    /**
     * Client-template edit with stale guard. Only dirty fields are sent, so
     * unchanged content is never rewritten; a field changed on the server
     * since the editor opened blocks the save instead of being reverted.
     */
    suspend fun modifyClientTemplateSafely(
        session: Session,
        initial: ClientTemplate,
        name: String,
        content: String,
        isDefault: Boolean
    ): ClientTemplate {
        val latest = parseClientTemplate(
            executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/client_template/${initial.id}").get().build()
            )
        )
        fun bodyOf(n: String, c: String, d: Boolean) = JSONObject()
            .put("name", n.trim()).put("content", c).put("is_default", d)
        val merged = StaleEditGuard.merge(
            bodyOf(initial.name, initial.content, initial.isDefault),
            bodyOf(latest.name, latest.content, latest.isDefault),
            bodyOf(name, content, isDefault)
        )
        // Drop fields that ended up equal to the fresh server copy: sending
        // them is harmless but omitting unchanged content keeps it untouched.
        val fresh = bodyOf(latest.name, latest.content, latest.isDefault)
        for (key in listOf("name", "content", "is_default")) {
            if (merged.has(key) && StaleEditGuard.equivalent(merged.opt(key), fresh.opt(key))) {
                merged.remove(key)
            }
        }
        if (merged.length() == 0) return latest
        return parseClientTemplate(
            executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/client_template/${initial.id}")
                    .put(merged.toString().toRequestBody(jsonType)).build()
            )
        )
    }

    /** حذفِ قالبِ کلاینت — `DELETE /api/client_template/{id}` (پاسخ ۲۰۰/۲۰۴). */
    suspend fun deleteClientTemplate(session: Session, templateId: Int) = withContext(Dispatchers.IO) {
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/client_template/$templateId").delete().build()
        )
    }

    /**
     * حذفِ گروهیِ قالب‌های کلاینت — `POST /api/client_templates/bulk/delete`
     * (مجوزِ `client_templates.delete`)؛ پاسخ `count` دارد.
     */
    suspend fun bulkDeleteClientTemplates(session: Session, ids: Set<Int>): Int =
        withContext(Dispatchers.IO) {
            require(ids.isNotEmpty()) { "No templates selected" }
            val body = JSONObject().put("ids", org.json.JSONArray(ids.toList()))
            val response = executeJsonForBody(
                requestBuilder(session, "${session.baseUrl}/api/client_templates/bulk/delete")
                    .post(body.toString().toRequestBody(jsonType)).build()
            )
            if (response.isNull("count")) ids.size else response.optInt("count", ids.size)
        }

    // ═══════════════════ کلیدهای API (فازِ ۵.۲) ═══════════════════
    //
    // مسیرها (PasarGuard 5.5.1): `GET /api/api_keys`، `POST /api/api_key`،
    // `POST /api/api_key/{id}/revoke` (چرخش؛ متنِ تازه برمی‌گرداند)،
    // `PATCH /api/api_key/{id}` (نام/یادداشت/وضعیت) و `DELETE /api/api_key/{id}`.
    // متنِ کاملِ کلید فقط در پاسخِ ساخت/چرخش می‌آید و اینجا هم جایی ذخیره نمی‌شود.

    /** فهرستِ کلیدهای API — `GET /api/api_keys` (مجوزِ `api_keys.read`). */
    suspend fun apiKeys(session: Session, limit: Int = 200): List<PanelApiKey> =
        apiKeysPage(session, limit).keys

    /** One page (panel limit max 200) with the total, for load-more pagination. */
    suspend fun apiKeysPage(session: Session, limit: Int = 200, offset: Int = 0): ApiKeyList = withContext(Dispatchers.IO) {
        val request = requestBuilder(session, "${session.baseUrl}/api/api_keys?offset=$offset&limit=$limit")
            .get().build()
        val body = executeInfrastructureJsonForBody(request)
        val arr = body.optJSONArray("api_keys") ?: return@withContext ApiKeyList(emptyList(), 0)
        val keys = List(arr.length()) { i -> parseApiKey(arr.getJSONObject(i)) }
        ApiKeyList(keys, maxOf(body.optInt("total", keys.size), keys.size))
    }

    /**
     * ساختِ کلید — `POST /api/api_key` (مجوزِ `api_keys.create`، پاسخ ۲۰۱).
     *
     * `expireDays = null` یعنی «بی‌انقضا» (`expire_date: null`). پنل تاریخِ گذشته را
     * رد می‌کند و ارقامِ مثبت را می‌پذیرد.
     */
    suspend fun createApiKey(
        session: Session,
        name: String,
        note: String = "",
        expireDays: Long? = null,
        quota: ApiKeyQuota? = null
    ): CreatedApiKey = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "API key name cannot be empty" }
        require(quota == null || (quota.isValid() && quota.maxRequests != null)) { "Invalid API key quota" }
        // An empty list proves nothing about capability (the first key may
        // still carry a quota); only a non-empty list with no supporting key
        // proves the panel does not report request limits. On an empty list
        // the create proceeds and requestLimitConfirmed below reports
        // whether the panel actually honoured the quota.
        if (quota != null) {
            val existing = apiKeys(session)
            if (existing.isNotEmpty() && existing.none { it.supportsRequestLimits }) {
                throw ApiKeyQuotaUnsupportedException()
            }
        }
        // Explicit, never implicit: keys created here inherit ALL of the
        // owning admin's permissions (the panel default). Scoped/custom
        // key permissions are not offered in the app; the UI discloses
        // the inheritance and points to the web panel for scoped keys.
        val body = JSONObject()
            .put("name", name.trim())
            .put("note", note.trim().ifBlank { JSONObject.NULL })
            .put("inherit_permissions", true)
            .put("expire_date", expireDays?.let { DateLogic.isoFromNow(it) } ?: JSONObject.NULL)
        if (quota != null) {
            body.put("max_requests", quota.maxRequests)
            body.put("delete_on_limit", quota.deleteOnLimit)
        }
        val request = requestBuilder(session, "${session.baseUrl}/api/api_key")
            .post(oneShot(body.toString().toRequestBody(jsonType))).build()
        val created = parseCreatedApiKey(executeApiKeyWrite(request, requireSecret = true))
        // Return the secret even when a nonconforming server ignores the requested limit.
        val confirmed = quota == null || (created.item.supportsRequestLimits &&
            created.item.maxRequests == quota.maxRequests && created.item.deleteOnLimit == quota.deleteOnLimit)
        created.copy(requestLimitConfirmed = confirmed)
    }

    /** Update only explicitly changed quota fields. The server does not reset request_count. */
    internal suspend fun updateApiKeyQuota(session: Session, base: PanelApiKey, quota: ApiKeyQuota): PanelApiKey =
        withContext(Dispatchers.IO) {
            require(base.id > 0 && quota.isValid(base.maxRequests)) { "Invalid API key quota" }
            if (!base.supportsRequestLimits) throw ApiKeyQuotaUnsupportedException()
            val read = requestBuilder(session, "${session.baseUrl}/api/api_key/${base.id}").get().build()
            val latest = parseApiKey(executeInfrastructureJsonForBody(read))
            if (latest.id != base.id || !latest.supportsRequestLimits) throw ApiKeyQuotaUnsupportedException()
            val body = JSONObject()
            if (quota.maxRequests != base.maxRequests) {
                if (latest.maxRequests != base.maxRequests && latest.maxRequests != quota.maxRequests) {
                    throw ApiKeyQuotaConflictException()
                }
                if (latest.maxRequests != quota.maxRequests) body.put("max_requests", quota.maxRequests ?: JSONObject.NULL)
            }
            if (quota.deleteOnLimit != base.deleteOnLimit) {
                if (latest.deleteOnLimit != base.deleteOnLimit && latest.deleteOnLimit != quota.deleteOnLimit) {
                    throw ApiKeyQuotaConflictException()
                }
                if (latest.deleteOnLimit != quota.deleteOnLimit) body.put("delete_on_limit", quota.deleteOnLimit)
            }
            if (body.length() == 0) return@withContext latest
            val request = requestBuilder(session, "${session.baseUrl}/api/api_key/${base.id}")
                .tag(CoreWriteMarker::class.java, CoreWriteMarker)
                .patch(oneShot(body.toString().toRequestBody(jsonType))).build()
            val updated = parseApiKey(executeApiKeyWrite(request))
            if (updated.id != base.id || !updated.supportsRequestLimits ||
                (body.has("max_requests") && updated.maxRequests != quota.maxRequests) ||
                (body.has("delete_on_limit") && updated.deleteOnLimit != quota.deleteOnLimit)
            ) throw ApiKeyWriteUnconfirmedException()
            updated
        }

    private fun executeApiKeyWrite(request: Request, requireSecret: Boolean = false): JSONObject {
        try {
            infrastructureWriteClient.newCall(request).execute().use { response ->
                if (response.code >= 500) throw ApiKeyWriteUnconfirmedException()
                if (!response.isSuccessful) error("API key request failed: ${response.code}")
                val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
                    ?: throw ApiKeyWriteUnconfirmedException()
                if (json.optInt("id", 0) <= 0 || (requireSecret && json.optString("api_key").isBlank())) {
                    throw ApiKeyWriteUnconfirmedException()
                }
                return json
            }
        } catch (_: java.io.IOException) {
            throw ApiKeyWriteUnconfirmedException()
        }
    }

    /**
     * چرخشِ کلید — `POST /api/api_key/{id}/revoke`.
     *
     * اسمِ مسیر «revoke» است ولی رفتارش **چرخش** است: همان کلید با متنِ تازه
     * برمی‌گردد و کلیدِ قبلی بی‌درنگ از کار می‌افتد. برای «غیرفعال‌کردن» از
     * [setApiKeyDisabled] استفاده کنید.
     */
    suspend fun rotateApiKey(session: Session, keyId: Int): CreatedApiKey = withContext(Dispatchers.IO) {
        // requireSecret: a blank/missing api_key in a 200 response is an
        // unconfirmed write (the old secret is already invalidated), never
        // a successful reveal of an empty key.
        parseCreatedApiKey(
            executeApiKeyWrite(
                requestBuilder(session, "${session.baseUrl}/api/api_key/$keyId/revoke")
                    .post(oneShot(EMPTY_JSON.toRequestBody(jsonType))).build(),
                requireSecret = true
            )
        )
    }

    /** فعال/غیرفعال‌کردنِ کلید — `PATCH /api/api_key/{id}` با `status`. */
    suspend fun setApiKeyDisabled(session: Session, keyId: Int, disabled: Boolean): PanelApiKey =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put(
                "status",
                if (disabled) PanelApiKey.DISABLED else PanelApiKey.ACTIVE
            )
            parseApiKey(
                executeJsonForBody(
                    requestBuilder(session, "${session.baseUrl}/api/api_key/$keyId")
                        .patch(body.toString().toRequestBody(jsonType)).build()
                )
            )
        }

    /**
     * حذفِ گروهیِ کلیدها — `POST /api/api_keys/bulk/delete` با بدنهٔ
     * `{"ids":[…]}` (مجوزِ `api_keys.delete`؛ پاسخ `{api_keys, count}`).
     * همان الگوی حذفِ گروهیِ کورها؛ شمارشِ برگشتیِ پنل ملاکِ پیامِ موفقیت است.
     */
    suspend fun bulkDeleteApiKeys(session: Session, ids: List<Int>): Int = withContext(Dispatchers.IO) {
        require(ids.isNotEmpty()) { "No API keys selected" }
        val body = JSONObject().put("ids", org.json.JSONArray(ids.distinct())).toString().toRequestBody(jsonType)
        val request = requestBuilder(session, "${session.baseUrl}/api/api_keys/bulk/delete")
            .post(oneShot(body)).build()
        try {
            executeJsonForBody(request).optInt("count", ids.distinct().size)
        } catch (_: java.io.IOException) {
            throw ApiKeyWriteUnconfirmedException()
        }
    }

    /** حذفِ کلید — `DELETE /api/api_key/{id}` (پاسخ ۲۰۴). */
    suspend fun deleteApiKey(session: Session, keyId: Int) = withContext(Dispatchers.IO) {
        executeJson(
            requestBuilder(session, "${session.baseUrl}/api/api_key/$keyId").delete().build()
        )
    }

    private fun parseApiKey(o: JSONObject): PanelApiKey {
        fun integer(name: String): Long? = when (val value = o.opt(name)) {
            is Int -> value.toLong()
            is Long -> value
            else -> null
        }
        val limit = integer("max_requests")?.takeIf { it > 0 }
        val limitUnknown = o.has("max_requests") && !o.isNull("max_requests") && limit == null
        return PanelApiKey(
            id = o.optInt("id"),
            name = o.optString("name"),
            trimmed = o.optString("api_key_trimmed"),
            status = o.optString("status", PanelApiKey.ACTIVE),
            note = optionalString(o, "note"),
            adminId = o.optInt("admin_id"),
            createdAt = optionalString(o, "created_at"),
            expireDate = optionalString(o, "expire_date"),
            isExpired = o.optBoolean("is_expired", false),
            inheritPermissions = o.optBoolean("inherit_permissions", true),
            maxRequests = limit,
            requestCount = integer("request_count")?.takeIf { it >= 0 },
            deleteOnLimit = o.opt("delete_on_limit") as? Boolean,
            requestLimitReported = o.has("max_requests"),
            requestLimitUnknown = limitUnknown
        )
    }

    private fun parseCreatedApiKey(o: JSONObject): CreatedApiKey =
        CreatedApiKey(key = o.optString("api_key"), item = parseApiKey(o))

    // Settings sections other than general are replaced by the panel. Always rebase
    // the user's edits onto a fresh read; no server-side atomic precondition exists.
    private val PANEL_SETTINGS_SECTIONS =
        setOf(
            "general", "subscription", "hwid", "notification_settings", "cleanup",
            "notification_enable", "telegram", "webhook"
        )

    suspend fun panelSettings(session: Session): PanelSettings = withContext(Dispatchers.IO) {
        PanelSettings.from(
            executeInfrastructureJsonForBody(requestBuilder(session, "${session.baseUrl}/api/settings").get().build())
        )
    }

    private fun putPanelSection(session: Session, section: String, body: JSONObject, merged: SettingsEditMerge.Result): PanelSettings {
        require(section in PANEL_SETTINGS_SECTIONS) { "Unknown settings section" }
        val payload = JSONObject().put(section, body)
        val request = requestBuilder(session, "${session.baseUrl}/api/settings")
            .tag(CoreWriteMarker::class.java, CoreWriteMarker)
            .put(oneShot(payload.toString().toRequestBody(jsonType))).build()
        try {
            infrastructureWriteClient.newCall(request).execute().use { response ->
                if (response.code >= 500) throw SettingsWriteUnconfirmedException()
                // Settings and validation bodies can contain secrets; never include them in an error.
                if (!response.isSuccessful) error("Settings request failed: ${response.code}")
                val parsed = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
                    ?: throw SettingsWriteUnconfirmedException()
                val returned = parsed.optJSONObject(section) ?: throw SettingsWriteUnconfirmedException()
                if (!SettingsEditMerge.changesApplied(merged, returned)) throw SettingsWriteUnconfirmedException()
                return PanelSettings.from(parsed)
            }
        } catch (_: java.io.IOException) {
            throw SettingsWriteUnconfirmedException()
        }
    }

    suspend fun savePanelGeneral(
        session: Session, base: PanelGeneralSection, draft: PanelGeneralSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        if (base.raw == null) throw SettingsUnavailableException()
        val latest = panelSettings(session)
        val raw = latest.general.raw ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), latest.general.toJson(), raw)
        if (!merged.changed) return@withContext latest
        val body = if (latest.runtime != null) merged.changes else merged.complete
        // custom_variables are stored in subscription and trigger a second full-section write.
        if (!merged.changes.has("custom_variables")) body.remove("custom_variables")
        putPanelSection(session, "general", body, merged)
    }

    suspend fun savePanelSubscription(
        session: Session, base: PanelSubscriptionSection, draft: PanelSubscriptionSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        if (base.raw == null) throw SettingsUnavailableException()
        val latest = panelSettings(session)
        val raw = latest.subscription.raw ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), latest.subscription.toJson(), raw)
        if (!merged.changed) return@withContext latest
        // Subscription.rules is required even when the list is empty.
        if (!merged.complete.has("rules")) merged.complete.put("rules", org.json.JSONArray())
        putPanelSection(session, "subscription", merged.complete, merged)
    }

    suspend fun savePanelHwid(
        session: Session, base: PanelHwidSection, draft: PanelHwidSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        if (base.raw == null) throw SettingsUnavailableException()
        val latest = panelSettings(session)
        val raw = latest.hwid.raw ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), latest.hwid.toJson(), raw)
        if (!merged.changed) return@withContext latest
        putPanelSection(session, "hwid", merged.complete, merged)
    }

    suspend fun savePanelNotifications(
        session: Session, base: PanelNotificationSection, draft: PanelNotificationSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        if (base.raw == null) throw SettingsUnavailableException()
        val latest = panelSettings(session)
        val raw = latest.notifications.raw ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), latest.notifications.toJson(), raw)
        if (!merged.changed) return@withContext latest
        // A full replacement cannot preserve a server-masked token. Require the actual token.
        if (latest.notifications.tokenMasked && !merged.changes.has("telegram_api_token")) {
            throw SettingsMaskedSecretException()
        }
        putPanelSection(session, "notification_settings", merged.complete, merged)
    }

    suspend fun savePanelNotificationEnable(
        session: Session, base: PanelNotificationEnableSection, draft: PanelNotificationEnableSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        val latest = panelSettings(session)
        val raw = latest.notificationEnable.raw ?: JSONObject()
        val merged = SettingsEditMerge.merge(
            base.toJson(), draft.toJson(), latest.notificationEnable.toJson(), raw
        )
        if (!merged.changed) return@withContext latest
        putPanelSection(session, "notification_enable", merged.complete, merged)
    }

    suspend fun savePanelTelegramBot(
        session: Session, base: PanelTelegramBotSection, draft: PanelTelegramBotSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        if (base.raw == null) throw SettingsUnavailableException()
        val latest = panelSettings(session)
        val current = latest.telegramBot ?: throw SettingsUnavailableException()
        val raw = current.raw ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), current.toJson(), raw)
        if (!merged.changed) return@withContext latest
        putPanelSection(session, "telegram", merged.complete, merged)
    }

    suspend fun savePanelWebhook(
        session: Session, base: PanelWebhookSection, draft: PanelWebhookSection
    ): PanelSettings = withContext(Dispatchers.IO) {
        if (base.raw == null) throw SettingsUnavailableException()
        val latest = panelSettings(session)
        val current = latest.webhook ?: throw SettingsUnavailableException()
        val raw = current.raw ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), current.toJson(), raw)
        if (!merged.changed) return@withContext latest
        putPanelSection(session, "webhook", merged.complete, merged)
    }

    suspend fun savePanelRuntime(
        session: Session, base: PanelRuntimeSettings, draft: PanelRuntimeSettings
    ): PanelSettings = withContext(Dispatchers.IO) {
        require(draft.isValid()) { "Invalid runtime settings" }
        val latest = panelSettings(session)
        val current = latest.runtime ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), current.toJson(), current.raw)
        if (!merged.changed) return@withContext latest
        putPanelSection(session, "general", merged.changes, merged)
    }

    suspend fun savePanelCleanup(
        session: Session, base: PanelCleanupSettings, draft: PanelCleanupSettings
    ): PanelSettings = withContext(Dispatchers.IO) {
        require(draft.isValid()) { "Invalid cleanup settings" }
        val latest = panelSettings(session)
        val current = latest.cleanup ?: throw SettingsUnavailableException()
        val merged = SettingsEditMerge.merge(base.toJson(), draft.toJson(), current.toJson(), current.raw)
        if (!merged.changed) return@withContext latest
        if (PanelCleanupSettings.from(merged.complete)?.isValid() != true) {
            throw SettingsEditConflictException(listOf("cleanup"))
        }
        putPanelSection(session, "cleanup", merged.complete, merged)
    }

    // ── پارسِ زیرساخت ────────────────────────────────────────────────────

    private fun parseHost(o: JSONObject): PanelHost = PanelHost(
        id = o.optInt("id"),
        remark = o.optString("remark"),
        addresses = jsonStringList(o, "address"),
        inboundTag = optionalString(o, "inbound_tag"),
        port = if (o.isNull("port")) null else o.optInt("port"),
        sni = jsonStringList(o, "sni"),
        host = jsonStringList(o, "host"),
        path = optionalString(o, "path"),
        security = optionalString(o, "security") ?: "inbound_default",
        alpn = jsonStringList(o, "alpn"),
        fingerprint = optionalString(o, "fingerprint") ?: "none",
        isDisabled = o.optBoolean("is_disabled", false),
        priority = when (val value = o.opt("priority")) {
            is Number, is String -> value.toString().toIntOrNull()
            else -> null
        },
        status = jsonStringList(o, "status"),
        useSniAsHost = o.optBoolean("use_sni_as_host", false),
        randomUserAgent = o.optBoolean("random_user_agent", false),
        raw = o.toString()
    )

    private fun parseCore(o: JSONObject): PanelCore = PanelCore(
        id = o.optInt("id"),
        name = o.optString("name"),
        type = (o.opt("type") as? String)?.takeIf { it.isNotBlank() },
        excludeInboundTags = jsonCoreTags(o, "exclude_inbound_tags"),
        fallbacksInboundTags = jsonCoreTags(o, "fallbacks_inbound_tags"),
        sortOrder = o.optInt("sort_order", 0),
        // Keep the snapshot for viewing; updates fetch a fresh configuration.
        config = o.optJSONObject("config")?.toString() ?: "{}"
    )

    private fun parseClientTemplate(o: JSONObject): ClientTemplate = ClientTemplate(
        id = o.optInt("id"),
        name = o.optString("name"),
        templateType = o.optString("template_type"),
        content = o.optString("content"),
        isDefault = o.optBoolean("is_default", false),
        isSystem = o.optBoolean("is_system", false)
    )

    /**
     * رشتهٔ اختیاری از JSON. `optString` برای مقدارِ null رشتهٔ `"null"` می‌دهد؛
     * این تابع آن حالت و رشتهٔ خالی را به `null` تبدیل می‌کند (مثلِ `inbound_tag`).
     */
    private fun optionalString(o: JSONObject, key: String): String? =
        o.optString(key).takeIf { it.isNotBlank() && it != "null" }

    /** آرایهٔ رشته‌ها؛ کلیدِ غایب یا null → لیستِ خالی (نه خطا). */
    private fun jsonStringList(o: JSONObject, key: String): List<String> {
        val arr = o.optJSONArray(key) ?: return emptyList()
        return List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() && it != "null" }
    }

    /** Preserve unusual but valid string tags; JSON null is not the string "null". */
    private fun jsonCoreTags(o: JSONObject, key: String): List<String> {
        val array = o.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.opt(it) as? String }.distinct()
    }

    /** مثلِ [executeJson] ولی بدنهٔ پاسخ را هم برمی‌گرداند (برای POST/PUT که آبجکت می‌دهند). */
    private fun executeJsonForBody(request: Request): JSONObject =
        client.newCall(request).execute().use { parseJsonResponse(it) }

    /** Do not forward API-key headers through a redirect from a sensitive endpoint. */
    private fun executeInfrastructureJsonForBody(request: Request): JSONObject =
        infrastructureReadClient.newCall(request).execute().use { parseJsonResponse(it) }

    /** Cancel a pending statistics request when its filter or screen goes away. */
    private suspend fun executeCancellableInfrastructureJson(request: Request): JSONObject = coroutineScope {
        suspendCancellableCoroutine { continuation ->
            val call = infrastructureReadClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            launch(Dispatchers.IO) {
                try {
                    val result = call.execute().use { parseJsonResponse(it) }
                    if (continuation.isActive) continuation.resume(result)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
        }
    }

    private fun parseJsonResponse(response: okhttp3.Response): JSONObject {
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            error("Request failed: ${response.code} ${errorDetail(raw)}".trim())
        }
        return runCatching { JSONObject(raw.ifBlank { "{}" }) }.getOrElse { JSONObject() }
    }

    private fun gbToBytes(value: Double): Long = (value * 1024 * 1024 * 1024).toLong()
    // تاریخ انقضا را به‌صورت «اکنون + N روز» می‌فرستیم (سازگار با رفتار پنل و بدون خطای گردکردن).
    // تاریخ امروز/گذشته → 0 (نامحدود) تا کاربر ناخواسته «منقضی» ساخته نشود.
    private fun expireValue(date: String): Any = DateLogic.expireValue(date)
}
