package com.mrm.pgmanager.ui.screens

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.AdminSelf
import com.mrm.pgmanager.data.model.PanelSettings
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
 * تستِ رفتاریِ **صفحهٔ «تنظیماتِ پنل»**.
 *
 * `PanelSettingsApiTest` شکلِ درخواست/پاسخ را می‌سنجد؛ اینجا سه قراردادی قفل
 * می‌شود که فقط در خودِ صفحه معنا دارند:
 *  ۱. چهار تب واقعاً چهار بخشِ جدا را باز می‌کند و محتوای تبِ قبلی **جایش را
 *     می‌گیرد** (نه اینکه زیرِ تبِ تازه هم بماند)؛
 *  ۲. «ذخیره» تا چیزی عوض نشده غیرفعال است — هر `PUT` روی `SettingsSchema`
 *     سرویس‌های پنل را ری‌استارت می‌کند، پس یک ذخیرهٔ بی‌دلیل یعنی قطعیِ
 *     اختراک برای همهٔ کاربرها. این مهم‌ترین خطِ قرمزِ همین صفحه است؛
 *  ۳. نقشِ فقط‌خواندن هیچ دکمهٔ ذخیره‌ای نمی‌بیند (به‌جایش توضیحِ دلیلش).
 *
 * قاعدهٔ «صفحه با اسپینرِ بی‌پایان مونتاژ نشود» و «در فیلدِ متنی تایپ نشود»
 * (شرحِ هر دو در `ApiKeysScreenTest`)
 * اینجا هم رعایت شده: کش با دادهٔ **تازه** پر می‌شود، پس `loading` از همان
 * فریمِ اول false است و `setContent` روی idle گیر نمی‌کند. برای همین هیچ‌وقت
 * «ذخیره» لمس نمی‌شود: `saving=true` اسپینرِ بی‌پایان می‌آورد و تست می‌خوابد —
 * مسیرِ ذخیره در `PanelSettingsApiTest` روی لایهٔ داده قفل شده است.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class PanelSettingsScreenTest {

    @get:Rule val rule = createComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var session: Session

    /** بدنهٔ `PUT`هایی که UI فرستاد — برای سنجیدنِ «فقط بخشِ کثیف». */
    private val putBodies = java.util.concurrent.ConcurrentLinkedQueue<String>()

    private val settingsJson = """
        {"general":{
            "default_method":"chacha20-ietf-poly1305",
            "on_hold_timeout_action":"activate",
            "custom_variables":[{"key":"BRAND","value":"MRM"}]
         },
         "subscription":{
            "url_prefix":"sub","update_interval":12,"support_url":"https://t.me/support",
            "profile_title":"MRM","announce":"","announce_url":"","header_placement":"header",
            "response_headers":[],"rules":[],"applications":[],
            "allow_browser_config":true,"disable_sub_template":false,"randomize_order":false,
            "manual_sub_request":{"links":true,"links_base64":true,"xray":true,"wireguard":false,
                                  "sing_box":true,"clash":true,"clash_meta":true,"outline":false}
         },
         "hwid":{"enabled":true,"forced":false,"require_hwid_for_manual_sub":false,
                 "fallback_limit":2,"min_limit":1,"max_limit":5},
         "notification_settings":{"notify_telegram":false,"notify_discord":false}
        }
    """.trimIndent()

    private fun str(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        PanelApi.allowCleartextLoopbackForTests = true
        PanelCache.clear()
        AdminAccess.reset()
        putBodies.clear()
        // «کاهش انیمیشن» روشن: هیچ انیمیشنی (listIntro، pressScale، گذارِ تب)
        // روی صحنه نمی‌ماند، پس waitForIdle هرگز تا ۶۰ ثانیه کش نمی‌آید.
        MotionPrefs.reduceMotion = true
        session = Session(server.url("/").toString().trimEnd('/'), "tok", "admin")
        runBlocking { AdminAccess.refreshWith(session) { AdminSelf(id = 1, username = session.username, isOwner = true) } }
        PanelCache.put(PanelCache.panelSettingsKey(session), PanelSettings.from(org.json.JSONObject(settingsJson)))
    }

    @After fun tearDown() {
        AdminAccess.reset()
        MotionPrefs.reduceMotion = false
        PanelCache.resetClockForTests()
        PanelApi.allowCleartextLoopbackForTests = false
        PanelCache.clear()
        server.shutdown()
    }

    private fun installDispatcher(
        settingsResponse: MockResponse? = null,
        adminBody: String? = null,
        putResponse: String? = null
    ) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    // `PUT /api/settings` را خودِ دیسپچر می‌گیرد تا بدنهٔ ارسالیِ UI
                    // سنجیده شود؛ پاسخ پیش‌فرض همان `settingsJson` است (پنل همیشه
                    // `SettingsSchema` کامل را برمی‌گرداند).
                    path == "/api/settings" && request.method == "PUT" -> {
                        putBodies += request.body.readUtf8()
                        MockResponse().setBody(putResponse ?: settingsJson)
                    }
                    path == "/api/admin" -> adminBody?.let { MockResponse().setBody(it) }
                        ?: MockResponse().setResponseCode(404)
                    path.startsWith("/api/settings") -> settingsResponse ?: MockResponse().setBody(settingsJson)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
    }

    private fun render() = rule.setContent {
        PanelSettingsScreen(session = session, onBack = {})
    }

    /**
     * شرط‌ها فقط شمارندهٔ سرور می‌خوانند؛ `fetchSemanticsNodes()` خودش
     * `runOnIdle` است و داخلِ `waitUntil` یعنی `waitForIdle` تودرتو (شرحش در
     * `ApiKeysScreenTest`). با کشِ تازه هیچ درخواستی در راه نیست، پس متن‌ها
     * بی‌واسطه سنجیده می‌شوند.
     */
    private fun awaitRequests(atLeast: Int) {
        rule.waitUntil(15_000) { server.requestCount >= atLeast }
    }

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /**
     * تب‌ها صفحه‌های پیجرند و همه ساخته می‌مانند (حفظِ پیش‌نویس)؛ «دیده‌شدن»
     * یعنی مرکزِ گره داخلِ قابِ ریشه باشد، نه صرفاً وجود در درختِ semantics.
     *
     * صفحه‌های بیرونِ قابِ پیجر ساخته می‌مانند ولی **placed نمی‌شوند** و
     * `boundsInRoot`شان `Rect.Zero` است؛ مرکزشان (0,0) داخلِ قابِ ریشه
     * می‌افتد، پس بدونِ شرطِ اندازهٔ مثبت، صفحهٔ دیده‌نشده هم «دیده‌شده»
     * شمرده می‌شود (همین دو تست را در CI سرخ کرد). گرهٔ placed اندازهٔ
     * مثبت دارد؛ گرهٔ صفحهٔ جاری هم مرکزش داخلِ قاب است.
     */
    private fun countDisplayed(text: String): Int {
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        return rule.onAllNodesWithText(text).fetchSemanticsNodes().count { node ->
            val bounds = node.boundsInRoot
            val center = bounds.center
            bounds.width > 0 && bounds.height > 0 &&
                center.x in root.left..root.right && center.y in root.top..root.bottom
        }
    }

    @Test fun four_tabs_render_once_with_a_min_touch_target() {
        installDispatcher()
        render()

        val labels = listOf(
            str(R.string.panel_settings_tab_general),
            str(R.string.panel_settings_tab_subscription),
            str(R.string.panel_settings_tab_hwid),
            str(R.string.panel_settings_tab_notifications)
        )
        labels.forEachIndexed { index, label ->
            // برچسبِ تب ممکن است با عنوانِ کارتِ همان بخش یکی باشد و صفحه‌های
            // پیجر همه ساخته‌اند؛ یکتایی و هدفِ لمسی روی خودِ تب سنجیده می‌شود.
            rule.onNodeWithTag("pg_tab_visual_$index", useUnmergedTree = true)
                .assertHeightIsAtLeast(40.dp)
            assertTrue("تبِ «$label» باید باشد", count(label) >= 1)
        }
        // با کشِ تازه نباید اصلاً درخواستی رفته باشد (قاعدهٔ «یک بار در ۲۰ ثانیه»).
        assertEquals("کشِ تازه نباید بازخوانی راه بیندازد", 0, server.requestCount)
        // یک فوترِ ذخیره برای هر تب (مرحله ۳ج) — چهار تب، چهار «ذخیره»؛
        // قبلاً اشتراک و اعلان‌ها هرکدام دو فوتر داشتند.
        assertEquals(4, count(str(R.string.ps_save)))
        assertEquals(4, count(str(R.string.ps_revert)))
    }

    @Test fun switching_tabs_preserves_unsaved_subscription_draft() {
        installDispatcher()
        render()
        rule.onNodeWithTag("pg_tab_visual_1", useUnmergedTree = true).performClick()
        // The initial URL-prefix field contains "sub" in this fixture.
        rule.onNodeWithText("sub").performTextReplacement("draft-prefix")
        rule.onNodeWithTag("pg_tab_visual_2", useUnmergedTree = true).performClick()
        // صفحهٔ اشتراک در پیجر ساخته می‌ماند، ولی دیده نمی‌شود.
        assertEquals(0, countDisplayed("draft-prefix"))
        rule.onNodeWithTag("pg_tab_visual_1", useUnmergedTree = true).performClick()
        assertEquals(1, countDisplayed("draft-prefix"))
        assertTrue(putBodies.isEmpty())
    }

    @Test fun switching_tab_replaces_the_previous_section() {
        installDispatcher()
        render()

        assertTrue(
            "تبِ عمومی باید فیلدِ رویهٔ Shadowsocks را نشان بدهد",
            countDisplayed(str(R.string.ps_default_method)) > 0
        )
        assertEquals(
            "تبِ اشتراک نباید از اول دیده شود",
            0, countDisplayed(str(R.string.ps_url_prefix))
        )

        rule.onNodeWithTag("pg_tab_visual_1", useUnmergedTree = true).performClick()

        // بخشِ تازه دیده می‌شود و بخشِ قبلی دیگر در قاب نیست؛ صفحه‌های پیجر
        // ساخته می‌مانند تا پیش‌نویس حفظ شود، ولی روی هم دیده نمی‌شوند.
        assertTrue(countDisplayed(str(R.string.ps_url_prefix)) > 0)
        assertEquals(0, countDisplayed(str(R.string.ps_default_method)))
    }

    @Test fun save_stays_disabled_until_a_field_actually_changes() {
        installDispatcher()
        render()

        // همان تبِ اول (عمومی) می‌مانیم: چیپِ رویه‌ها بالای صفحه است و لمسش
        // قطعی است، برعکسِ کنترل‌های پایینِ فهرست که ممکن است بریده شوند.
        val save = str(R.string.ps_save)
        // قراردادِ خطِ قرمز: بدونِ تغییر، ذخیره فعال نیست — هر `PUT` روی
        // SettingsSchema سرویس‌های پنل را ری‌استارت می‌کند، پس «ذخیرهٔ بی‌دلیل»
        // یعنی قطعیِ اختراک برای همه.
        rule.onAllNodesWithText(save)[0].assertIsNotEnabled()

        // «کثیف‌شدنِ» فرم با *چیپ* سنجیده می‌شود نه تایپ: `performTextInput`
        // فوکوس می‌آورد و مکانکِ چشمک‌زنِ BasicTextField دیگر هیچ‌وقت idle
        // نمی‌شود (شرحش در `ApiKeysScreenTest`).
        rule.onNodeWithText("aes-128-gcm").performClick()

        rule.onAllNodesWithText(save)[0].assertIsEnabled()
        // «برگرداندن» هم همان لحظه معنا پیدا می‌کند.
        rule.onAllNodesWithText(str(R.string.ps_revert))[0].assertIsEnabled()
    }

    @Test fun stale_cache_is_refetched_instead_of_shown_as_current() {
        // کش «تازه» است؛ ساعت را یک دقیقه جلو می‌بریم تا کهنه شود — همان کاری
        // که در گوشیِ واقعی بعد از DefaultFreshMs اتفاق می‌افتد.
        // `at` در کش با `elapsedRealtime` (در Robolectric عددی کوچک) ثبت شده؛
        // ساعت را به یک مقدارِ بزرگ می‌بریم تا سنِ داده از DefaultFreshMs رد شود.
        PanelCache.clock = { 1_000_000_000L }
        installDispatcher()
        render()

        awaitRequests(1)
        // داده نباید وسطِ کار غیب شود: تب‌ها همان اول هم بودند و بعد هم هستند.
        rule.onNodeWithTag("pg_tab_visual_0", useUnmergedTree = true).assertExists()
    }

    @Test fun forbidden_refresh_discards_cached_settings() {
        PanelCache.clock = { 1_000_000_000L }
        installDispatcher(settingsResponse = MockResponse().setResponseCode(403))
        render()

        awaitRequests(1)
        val key = PanelCache.panelSettingsKey(session)
        rule.waitUntil(15_000) { PanelCache.get<PanelSettings>(key) == null }
        assertEquals(0, count(str(R.string.ps_default_method)))
    }

    @Test fun losing_read_permission_hides_and_invalidates_settings() {
        installDispatcher()
        render()
        assertTrue(count(str(R.string.ps_default_method)) > 0)

        rule.runOnIdle {
            runBlocking {
                AdminAccess.refreshWith(session, force = true) {
                    AdminSelf(id = 2, username = session.username,
                        permissions = mapOf("settings" to mapOf("update" to 2)))
                }
            }
        }
        rule.waitUntil(15_000) { PanelCache.get<PanelSettings>(PanelCache.panelSettingsKey(session)) == null }
        assertEquals(0, count(str(R.string.ps_default_method)))
        assertEquals(0, count(str(R.string.ps_save)))
    }

    /**
     * نشانهٔ «پاسخِ سرور اعمال شد» کش است، نه گرهٔ semantics: خواندنِ کش در حلقه
     * مجاز است (قاعدهٔ ۲ فقط خواندنِ گره را از داخلِ شرطِ `waitUntil` منع می‌کند)
     * و مسابقهٔ نخ‌ها را حذف می‌کند — `putResponse` دقیقاً همان چیزی است که
     * `persist` بعد از موفقیت در کش می‌گذارد.
     */
    private fun awaitCached(method: String): Boolean {
        val key = PanelCache.panelSettingsKey(session)
        repeat(60) {
            if (PanelCache.get<PanelSettings>(key)?.general?.defaultMethod == method) return true
            rule.waitForIdle()
            Thread.sleep(10)
        }
        return PanelCache.get<PanelSettings>(key)?.general?.defaultMethod == method
    }

    /**
     * The UI sends a fresh GET followed by one guarded PUT for the edited section.
     * Legacy general settings retain unchanged fields, but unchanged virtual
     * subscription variables are omitted to avoid rewriting the other section.
     * A confirmed response resets the form's dirty state.
     */
    @Test fun save_sends_one_put_for_the_dirty_section_only() {
        // پنل تغییر را پذیرفته و `SettingsSchema` کاملِ تازه را برگردانده است.
        installDispatcher(
            putResponse = settingsJson.replace(
                "\"default_method\":\"chacha20-ietf-poly1305\"",
                "\"default_method\":\"aes-128-gcm\""
            )
        )
        render()

        val save = str(R.string.ps_save)
        rule.onAllNodesWithText(save)[0].assertIsNotEnabled()
        rule.onNodeWithText("aes-128-gcm").performClick()
        rule.onAllNodesWithText(save)[0].performClick()

        awaitRequests(2)
        rule.waitUntil(15_000) { putBodies.isNotEmpty() }
        val sent = putBodies.toList()
        assertEquals("دقیقاً یک ذخیرهٔ بخش", 1, sent.size)
        val body = org.json.JSONObject(sent.single())
        // `has`/`opt` (نه `keySet()`): پیاده‌سازیِ org.json در کلاسِ تست
        // ممکن است اندروید یا مرجعِ maven باشد، ولی این دو در هر دو یکی‌اند.
        assertTrue(
            "بدنهٔ `PUT` باید فقط بخشِ تبِ باز را داشته باشد: $body",
            body.has("general") && !body.has("subscription") && !body.has("hwid") &&
                !body.has("notification_settings")
        )
        val general = body.getJSONObject("general")
        assertEquals("aes-128-gcm", general.getString("default_method"))
        assertEquals(
            "فیلدِ دست‌نخورده باید عیناً بماند",
            "activate", general.getString("on_hold_timeout_action")
        )
        assertTrue("Unchanged virtual variables must not rewrite subscription", !general.has("custom_variables"))
        // Exactly one fresh read precedes the one-shot write.
        assertEquals(2, server.requestCount)

        assertTrue("پاسخ باید به کش هم برسد (برگشتن به صفحه دادهٔ تازه می‌خواهد)", awaitCached("aes-128-gcm"))
        rule.waitForIdle()
        rule.onAllNodesWithText(save)[0].assertIsNotEnabled()
        rule.onAllNodesWithText(str(R.string.ps_revert))[0].assertIsNotEnabled()
    }

    @Test fun read_only_role_gets_no_save_button_only_an_explanation() {
        installDispatcher(
            adminBody = """{"id":1,"username":"ops","role":{"id":2,"name":"Viewer","is_owner":false,
                          "permissions":{"settings":{"read":true,"read_general":true}}}}"""
        )
        runBlocking { AdminAccess.refresh(session, force = true) }
        render()

        assertTrue(
            "باید نوشته شود که نقشِ کاربر فقط خواندن است",
            count(str(R.string.ps_readonly)) > 0
        )
        assertEquals("دکمهٔ ذخیره برای نقشِ فقط‌خواندن نباید ساخته شود", 0, count(str(R.string.ps_save)))
        // و هیچ فیلدِ قابلِ ویرایشی هم نباید باشد (همه ردیفِ اطلاعات‌اند).
        assertEquals(0, rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
    }
    @Test fun compatible_panel_exposes_runtime_and_cleanup_without_changing_them() {
        val json = org.json.JSONObject(settingsJson)
        json.getJSONObject("general")
            .put("usage", org.json.JSONObject("""{"record_node_usage":true,"record_node_stats":false,
                "reset_usage_clean_chart_data":false,"record_outbound_usage":false}"""))
            .put("node_health", org.json.JSONObject("""{"fail_threshold":3,"recover_threshold":2,"probe_timeout":5,"max_backoff":60}"""))
            .put("stop_nodes_on_shutdown", true)
        json.put("cleanup", org.json.JSONObject("""{
            "expired_users_retention_days":null,"include_limited_users":false,"usage_history_retention_days":null,
            "node_stats_retention_days":null,"usage_rollup_hourly_after_days":null,
            "usage_rollup_half_day_after_days":null,"usage_rollup_daily_after_days":null
        }"""))
        PanelCache.put(PanelCache.panelSettingsKey(session), PanelSettings.from(json))
        installDispatcher()
        render()

        // Runtime (۵٫۶) تهِ تبِ عمومی است، مثلِ پنل؛ پاک‌سازی تبِ جدا دارد.
        assertTrue(count(str(R.string.ps_record_outbound)) > 0)
        rule.onNodeWithTag("pg_tab_visual_4", useUnmergedTree = true).performClick()
        assertTrue(count(str(R.string.ps_cleanup_title)) > 0)
        assertEquals(0, server.requestCount)
    }

}
