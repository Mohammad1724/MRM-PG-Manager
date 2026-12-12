package com.mrm.pgmanager.ui.screens

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.AdminSelf
import com.mrm.pgmanager.data.model.PanelApiKey
import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.runBlocking
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * تستِ رفتاریِ **صفحهٔ «کلیدهای API»** — چیزی که تستِ قرارداد نمی‌بیند.
 *
 * `ApiKeysApiTest` می‌گوید مسیرها و بدنه‌ها درست‌اند؛ اینجا سنجیده می‌شود که خودِ
 * صفحه همان چیزی را نشان می‌دهد که ادعا می‌کند: فقط متنِ ماسک‌شده (نه رازِ
 * کامل)، حفظِ ردیف‌ها وقتی رفرش شکست می‌خورد، حالتِ خالیی که راهِ حل را
 * پیشنهاد می‌کند، و غیب‌شدنِ همهٔ اکشن‌ها وقتی نقشِ ادمین نوشتن ندارد.
 *
 * ### سه قاعدهٔ این فایل (هر کدام یک اجرای CI خواباند)
 * ۱. **صفحه با اسپینرِ بی‌پایان مونتاژ نشود.** `CircularProgressIndicator` هیچ‌وقت
 *    idle نمی‌شود؛ `setContent` تا ۶۰ ثانیه بلوکه می‌ماند و چون لوپرِ اصلیِ
 *    Robolectric در اختیارِ تست است، ادامهٔ کوروتینِ شبکه (که روی Main می‌آید) هم
 *    جلو نمی‌آید — قفلِ کامل، آن‌قدر شدید که تست‌هایِ بعد از این کلاس هم سرخ
 *    شدند. راهش همان مسیرِ تولید است: `PanelCache` را پر کن تا `loading` از همان
 *    فریمِ اول false باشد؛ برای همین `ApiKeysScreen` هم مثلِ بقیهٔ صفحه‌های
 *    سطح‌سرور با کشِ تازه دوباره درخواست نمی‌فرستد.
 * ۲. **از درونِ شرطِ `waitUntil` گرهٔ semantics نخوان.** `fetchSemanticsNodes()`
 *    خودش `runOnIdle` است؛ داخلِ شرط یعنی `waitForIdle` تودرتو و همان قفل. شرط
 *    فقط شمارندهٔ سرور باشد و متن‌ها بعد از آن بی‌واسطه سنجیده شوند.
 * ۳. **هیچ `Dialog`ی باز نشود.** پنجرهٔ دیالوگ در Robolectric هرگز idle
 *    گزارش نمی‌شود، پس حتی `performClick` روی دکمهٔ بازکردنش تست را می‌خواباند.
 *    مسیرهای دیالوگ‌دار (ساخت/چرخش/حذف) در لایهٔ داده قفل شده‌اند؛ اگر خواستید
 *    این‌جا هم پوشش دهید، محتوای دیالوگ را از خودِ `Dialog` جدا کنید و همان را
 *    بدونِ پنجره رندر کنید — الگوی `UserDetailsSectionsScreenshotTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class ApiKeysScreenTest {

    @get:Rule val rule = createComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var session: Session

    private val seedKeys = listOf(
        PanelApiKey(id = 3, name = "widget", trimmed = "pg_key_…f7a2", note = "رویِ سرورِ ci"),
        PanelApiKey(id = 4, name = "ci", trimmed = "pg_key_…11bc", status = PanelApiKey.DISABLED)
    )

    private fun str(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        PanelApi.allowCleartextLoopbackForTests = true
        PanelCache.clear()
        AdminAccess.reset()
        // «کاهش انیمیشن» روشن: هیچ انیمیشنی (listIntro، pressScale، گذارِ تب)
        // روی صحنه نمی‌ماند، پس waitForIdle هرگز تا ۶۰ ثانیه کش نمی‌آید.
        MotionPrefs.reduceMotion = true
        session = Session(server.url("/").toString().trimEnd('/'), "tok", "admin")
        runBlocking { AdminAccess.refreshWith(session) { AdminSelf(id = 1, username = session.username, isOwner = true) } }
    }

    @After fun tearDown() {
        AdminAccess.reset()
        MotionPrefs.reduceMotion = false
        PanelCache.resetClockForTests()
        PanelApi.allowCleartextLoopbackForTests = false
        PanelCache.clear()
        server.shutdown()
    }

    /** کشِ **تازه** ⇒ صفحه بی‌درخواستِ شبکه ساخته می‌شود (قاعدهٔ ۱). */
    private fun seedFresh(keys: List<PanelApiKey> = seedKeys) =
        PanelCache.put(PanelCache.apiKeysKey(session), keys)

    /** کشِ **کهنه** ⇒ همان اول یک رفرش راه می‌افتد؛ برای تستِ مسیرِ خطا. */
    private fun seedStale(keys: List<PanelApiKey> = seedKeys) {
        seedFresh(keys)
        // `at` با elapsedRealtimeِ Robolectric (عددِ کوچک) ثبت شده؛ این ساعت، سن
        // را از DefaultFreshMs رد می‌کند.
        PanelCache.clock = { 1_000_000_000L }
    }

    /**
     * @param keysBody response for `GET /api/api_keys`; null returns keysErrorCode.
     * @param adminBody پاسخِ `GET /api/admin` برای نقش‌دادنِ تستِ RBAC.
     */
    private fun installResponses(keysBody: String? = null, adminBody: String? = null, keysErrorCode: Int = 403) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                when (request.path.orEmpty().substringBefore('?')) {
                    "/api/admin" -> adminBody?.let { MockResponse().setBody(it) }
                        ?: MockResponse().setResponseCode(404)
                    "/api/api_keys" -> keysBody?.let { MockResponse().setBody(it) }
                        ?: MockResponse().setResponseCode(keysErrorCode).setBody("""{"detail":"nope"}""")
                    else -> MockResponse().setResponseCode(404)
                }
        }
    }

    private fun render() = rule.setContent {
        ApiKeysScreen(session = session, onBack = {})
    }

    /** قاعدهٔ ۲: فقط شمارندهٔ سرور؛ هیچ `fetchSemanticsNodes` داخلِ شرط نیست. */
    private fun awaitRequests(atLeast: Int) {
        rule.waitUntil(15_000) { server.requestCount >= atLeast }
    }

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size
    private fun countDesc(desc: String) = rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().size

    /**
     * اکشن‌های ردیف از Audit-11 در منوی ⋮ مشترک‌اند (`InfraRowActions`) و تا
     * منو باز نشود هیچ گره‌ای ندارند؛ برچسب و گیتشان از همان تابعی سنجیده
     * می‌شود که ردیف صدا می‌زند (`apiKeyRowActions`، الگوی `hostRowActions`) و
     * خودِ صفحه فقط حضورِ دکمهٔ ⋮ را ثابت می‌کند.
     */
    private fun menuLabels(
        key: PanelApiKey,
        canUpdate: Boolean = true,
        canDelete: Boolean = true
    ): List<Int> = apiKeyRowActions(
        key = key, canUpdate = canUpdate, canDelete = canDelete, bulkBusy = false,
        onEditQuota = {}, onRotate = {}, onToggle = {}, onDelete = {}
    ).map { it.labelRes }

    @Test fun verified_session_change_recomposes_even_when_admin_data_is_equal() {
        val second = session.copy(token = "another-token")
        val sameAdmin = AdminSelf(id = 1, username = session.username, isOwner = true)
        rule.setContent {
            Text(if (AdminAccess.canFor(second, "api_keys", "read")) "Granted" else "Not granted")
        }
        assertEquals(1, count("Not granted"))

        runBlocking { AdminAccess.refreshWith(second) { sameAdmin } }
        assertEquals(1, count("Granted"))
        assertEquals(0, count("Not granted"))
    }

    @Test fun row_shows_the_masked_key_and_never_the_secret() {
        seedFresh()
        installResponses()
        render()

        // داده از کش آمد، پس اصلاً درخواستی نرفته باشد (قاعدهٔ کشِ ۲۰ ثانیه‌ای).
        assertEquals("با کشِ تازه نباید درخواستی برود", 0, server.requestCount)

        assertEquals("متنِ ماسک‌شده باید دقیقاً یک بار دیده شود", 1, count("pg_key_…f7a2"))
        assertTrue("وضعیتِ فعال باید از غیرفعال جدا باشد", count(str(R.string.ak_status_active)) > 0)
        assertTrue(count(str(R.string.ak_status_disabled)) > 0)
        assertTrue("کلیدِ بی‌انقضا باید «هرگز» داشته باشد", count(str(R.string.ak_no_expiry)) > 0)
        assertTrue("یادداشت فقط وقتی هست نشان داده می‌شود", count("رویِ سرورِ ci") > 0)
        // متنِ کاملِ کلید هیچ‌جا در فهرست نیست — این همان چیزی است که پنل هم
        // برنمی‌گرداند؛ اگر روزی بیاید، این ردیف‌ها آن را لو می‌دهند.
        assertEquals(0, count("pg_key_full_secret"))
        // جست‌وجو و چک‌باکسِ انتخابِ گروهی همیشه دیده می‌شوند (مثل پنل، مرحله ۳ج).
        assertTrue(countDesc(str(R.string.search_cd)) > 0)
        // چک‌باکس نام‌دار است (مرحله ۷): «Select widget» نه «Select» خالی.
        assertEquals(1, countDesc(str(R.string.cd_select_item, "widget")))
        assertEquals(1, countDesc(str(R.string.cd_select_item, "ci")))
        assertEquals(0, countDesc(str(R.string.cd_select)))
    }

    @Test fun exhausted_key_shows_limit_and_offers_disable_not_enable() {
        val key = PanelApiKey(
            id = 5,
            name = "limited",
            trimmed = "pg_key_…321",
            maxRequests = 9,
            requestCount = 9,
            deleteOnLimit = true
        )
        seedFresh(listOf(key))
        installResponses()
        render()

        assertEquals(1, count(str(R.string.ak_status_limit_reached)))
        assertEquals(1, count(str(R.string.ak_request_usage_limited, "9", "9")))
        assertEquals(1, count(str(R.string.ak_delete_on_limit)))
        assertEquals(0, count(str(R.string.ak_status_active)))
        assertEquals(1, countDesc(str(R.string.act_more)))
        assertEquals(1, menuLabels(key).count { it == R.string.ak_disable })
        assertEquals(0, menuLabels(key).count { it == R.string.ak_enable })
    }

    @Test fun limited_key_without_count_is_not_reported_active() {
        val key = PanelApiKey(id = 6, name = "unknown", maxRequests = 10)
        seedFresh(listOf(key))
        installResponses()
        render()

        assertEquals(1, count(str(R.string.ak_status_count_unknown)))
        assertEquals(0, count(str(R.string.ak_status_active)))
        assertEquals(1, countDesc(str(R.string.act_more)))
        assertEquals(1, menuLabels(key).count { it == R.string.ak_disable })
        assertEquals(0, menuLabels(key).count { it == R.string.ak_enable })
    }

    @Test fun invalid_limit_is_not_presented_as_an_unlimited_active_key() {
        val key = PanelApiKey(id = 8, name = "invalid", requestLimitReported = true, requestLimitUnknown = true)
        seedFresh(listOf(key))
        installResponses()
        render()

        assertEquals(1, count(str(R.string.ak_status_limit_unknown)))
        assertEquals(0, count(str(R.string.ak_status_active)))
        assertEquals(1, countDesc(str(R.string.act_more)))
        assertEquals(0, menuLabels(key).count { it == R.string.ak_edit_quota })
    }

    @Test fun failed_refresh_keeps_the_rows_instead_of_showing_the_empty_state() {
        seedStale()
        installResponses(keysErrorCode = 500) // A transient server error retains the cached rows.
        render()

        awaitRequests(atLeast = 1)
        // خطا روی دادهٔ موجود فقط بنر است: نه فهرست پاک می‌شود، نه «حالتِ خالی»
        // جای دادهٔ کش‌شده را می‌گیرد (ادامهٔ کار با همان ردیف‌ها بهتر از پریدنِ
        // کاربر به صفحهٔ خالی است).
        assertEquals(1, count("pg_key_…f7a2"))
        assertEquals(0, count(str(R.string.ak_empty)))
    }

    @Test fun losing_read_permission_hides_and_invalidates_key_rows() {
        seedFresh()
        installResponses()
        render()
        assertEquals(1, count("pg_key_…f7a2"))

        rule.runOnIdle {
            runBlocking {
                AdminAccess.refreshWith(session, force = true) {
                    AdminSelf(id = 2, username = session.username,
                        permissions = mapOf("api_keys" to mapOf("update" to 2)))
                }
            }
        }
        rule.waitUntil(15_000) { PanelCache.get<List<PanelApiKey>>(PanelCache.apiKeysKey(session)) == null }
        assertEquals(0, count("pg_key_…f7a2"))
        assertEquals(0, countDesc(str(R.string.act_more)))
    }

    @Test fun forbidden_refresh_discards_cached_key_rows() {
        seedStale()
        installResponses(keysErrorCode = 403)
        render()

        awaitRequests(atLeast = 1)
        rule.waitUntil(15_000) { PanelCache.get<List<PanelApiKey>>(PanelCache.apiKeysKey(session)) == null }
        assertEquals(0, count("pg_key_…f7a2"))
        assertEquals(0, count(str(R.string.ak_empty)))
    }

    // دیالوگِ ساخت این‌جا تست نمی‌شود: پنجرهٔ `Dialog` در Robolectric هیچ‌وقت
    // idle گزارش نمی‌شود و هر `performClick`/`fetchSemanticsNodes` رویش ۶۰ ثانیه
    // می‌خوابد (دو اجرای CI را همین خواباند). رفتارِ درستش — «نامِ خالی =
    // دکمهٔ غیرفعال» و «۱..۱۲۸ کاراکتر» — در `ApiKeysApiTest` روی لایهٔ داده
    // قفل شده و خودِ گارد در `CreateApiKeyDialog` یک `enabled` ساده است.
    // اگر روزی خواستید دیالوگ را تست کنید، محتوایش را از دیالوگ جدا کنید و
    // همان محتوا را بدونِ `Dialog` رندر کنید (الگوی UserDetailsSectionsScreenshotTest).

    @Test fun read_only_role_sees_no_row_action_and_no_create_button() {
        seedFresh()
        installResponses(
            adminBody = """{"id":1,"username":"ops","role":{"id":2,"name":"Viewer","is_owner":false,
                          "permissions":{"api_keys":{"read":true}}}}"""
        )
        runBlocking { AdminAccess.refresh(session, force = true) }
        render()

        assertEquals("با مجوزِ خواندن هم ردیف‌ها ساخته می‌شوند", 1, count("pg_key_…f7a2"))
        assertEquals("بدونِ create دکمهٔ ساخت نباید باشد", 0, countDesc(str(R.string.ak_create)))
        // اکشن‌ها در منوی ⋮اند: بدونِ update/delete اصلاً منویی نیست و فهرستِ
        // اکشنِ هر ردیف هم خالی است (چرخش/فعال‌سازی/حذف هیچ‌کدام پیشنهاد نمی‌شوند).
        assertEquals("بدونِ update/delete منوی اکشن نباید باشد", 0, countDesc(str(R.string.act_more)))
        assertTrue(seedKeys.all { menuLabels(it, canUpdate = false, canDelete = false).isEmpty() })
    }

    @Test fun empty_list_still_offers_the_create_path() {
        seedFresh(keys = emptyList())
        installResponses()
        render()

        assertEquals(1, count(str(R.string.ak_empty)))
        // حالتِ خالی باید راهِ حل را هم پیشنهاد کند، نه فقط «چیزی نیست»:
        // دکمهٔ ساختِ خودِ حالتِ خالی هست و دقیقاً یکی است — دکمهٔ + سربرگ
        // در این حالت تکراری است و نباید هم‌زمان دیده شود.
        assertTrue(count(str(R.string.ak_empty_hint)) > 0)
        assertEquals("دکمهٔ ساختِ حالتِ خالی", 1, count(str(R.string.ak_create)))
        assertEquals("دکمهٔ + سربرگ در حالتِ خالی نباید تکراری باشد", 0, countDesc(str(R.string.ak_create)))
        // لمسی: دکمهٔ ساخت باید کفِ ۴۸dp را داشته باشد (لمسش نمی‌کنیم؛
        // خودِ دیالوگِ ساخت پنجرهٔ جداست و در Robolectric idle نمی‌شود).
        rule.onAllNodesWithText(str(R.string.ak_create))[0]
            .assertHeightIsAtLeast(48.dp)
    }
    @Test fun quota_editor_is_exposed_only_for_a_complete_supported_response() {
        val supported = PanelApiKey(id = 5, name = "supported", maxRequests = 10, requestCount = 2,
            deleteOnLimit = false, requestLimitReported = true)
        val legacy = PanelApiKey(id = 6, name = "legacy")
        seedFresh(listOf(supported, legacy))
        installResponses()
        render()
        // هر دو ردیف منوی ⋮ دارند، ولی ویرایشِ سهمیه فقط در منوی کلیدی است که
        // پاسخِ سرورش کامل بوده؛ کلیدِ قدیمی آن را پیشنهاد نمی‌کند.
        assertEquals(2, countDesc(str(R.string.act_more)))
        assertEquals(
            listOf(R.string.ak_edit_quota, R.string.ak_rotate, R.string.ak_disable, R.string.ak_delete),
            menuLabels(supported)
        )
        assertEquals(0, menuLabels(legacy).count { it == R.string.ak_edit_quota })
    }

}
