package com.mrm.pgmanager.data.api

import com.mrm.pgmanager.data.model.AdminCustomVariableRow
import com.mrm.pgmanager.data.model.AdminEditorFields
import com.mrm.pgmanager.data.model.AdminNotificationToggles
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.PanelRoleLimits
import com.mrm.pgmanager.data.model.PanelSettingsErrors
import com.mrm.pgmanager.data.model.Session
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * مرحله ۴: تکثیر هاست/قالب کلاینت و فیلدهای گمشدهٔ ویرایشگر ادمین.
 *
 * پنل برای هیچ‌کدام اندپوینت duplicate ندارد؛ داشبورد با ساخت تازه کپی
 * می‌کند. قراردادهایی که اینجا قفل می‌شوند:
 *  ۱. هاست: خوانش تازه، بدنهٔ خام بدون `id`، remark با « (copy)» و
 *     priority یکی بیشتر از بیشینه — کلید ناشناخته هم در کپی می‌ماند.
 *  ۲. قالب کلاینت: `POST /api/client_template` (مفرد) با `is_default=false`.
 *  ۳. ادمین: `sub_template` رشتهٔ خالی برای پاک‌کردن (نه null)، و
 *     `custom_variables`/`notification_enable`/`permission_overrides`
 *     با حفظ کلیدهای ناشناختهٔ پاسخ پنل.
 */
class DuplicateAndAdminFieldsTest {

    private lateinit var server: MockWebServer
    private lateinit var session: Session

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        session = Session(
            server.url("/").toString().trimEnd('/'),
            "pg_key_00000000-0000-4000-8000-000000000000",
            "admin"
        )
        PanelApi.allowCleartextLoopbackForTests = true
    }

    @After fun tearDown() {
        PanelApi.allowCleartextLoopbackForTests = false
        server.shutdown()
    }

    @Test fun `duplicate host refetches and posts the raw body as a copy`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"id":7,"remark":"edge","address":["a.example.com"],"inbound_tag":"in-1",
                    "port":443,"security":"tls","priority":3,"is_disabled":true,
                    "future_field":{"nested":1}}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """{"id":8,"remark":"edge (copy)","address":["a.example.com"],
                    "inbound_tag":"in-1","port":443,"security":"tls","priority":10}"""
            )
        )
        val created = PanelApi.duplicateHost(
            session, PanelHost(id = 7, remark = "stale-name"), maxPriority = 9
        )

        val get = server.takeRequest()
        assertEquals("GET", get.method)
        assertEquals("/api/host/7", get.path)
        val post = server.takeRequest()
        assertEquals("POST", post.method)
        assertEquals("/api/host/", post.path)
        val body = JSONObject(post.body.readUtf8())
        assertFalse("copy must not carry the source id", body.has("id"))
        assertEquals("edge (copy)", body.getString("remark"))
        assertEquals(10, body.getInt("priority"))
        assertEquals("tls", body.getString("security"))
        assertTrue(body.getBoolean("is_disabled"))
        assertEquals(1, body.getJSONObject("future_field").getInt("nested"))
        assertEquals(8, created.id)
    }

    @Test fun `duplicate client template posts a non-default copy to the singular route`() =
        runBlocking {
            server.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """{"id":9,"name":"mine (copy)","template_type":"xray_subscription",
                        "content":"{}","is_default":false,"is_system":false}"""
                )
            )
            val created = PanelApi.duplicateClientTemplate(
                session,
                ClientTemplate(
                    id = 4, name = "mine", templateType = "xray_subscription",
                    content = "{}", isDefault = true
                )
            )
            val req = server.takeRequest()
            assertEquals("POST", req.method)
            assertEquals("/api/client_template", req.path)
            val body = JSONObject(req.body.readUtf8())
            assertEquals("mine (copy)", body.getString("name"))
            assertEquals("xray_subscription", body.getString("template_type"))
            assertEquals("{}", body.getString("content"))
            assertFalse("a copy never becomes the default", body.getBoolean("is_default"))
            assertEquals(9, created.id)
        }

    @Test fun `admins parse the stage four fields`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"admins":[
                     {"id":2,"username":"op","status":"active",
                      "role":{"id":3,"name":"Operator","is_owner":false},
                      "sub_template":"templates/op.html",
                      "custom_variables":[{"key":"CUSTOM_HOST","value":"x.example.com"}],
                      "notification_enable":{"create":false,"delete":true},
                      "permission_overrides":{"max_users":25,"expire_max":2592000,
                                              "data_limit_min":null}},
                     {"id":3,"username":"plain","status":"active",
                      "role":{"id":3,"name":"Operator","is_owner":false},
                      "sub_template":null,"custom_variables":null,
                      "notification_enable":null,"permission_overrides":null}
                   ],"total":2}"""
            )
        )
        val admins = PanelApi.admins(session)
        server.takeRequest()

        val op = admins[0]
        assertEquals("templates/op.html", op.subTemplate)
        assertEquals(1, op.customVariables.size)
        assertEquals("CUSTOM_HOST", op.customVariables[0].key)
        assertFalse(op.notificationEnable.create)
        assertTrue(op.notificationEnable.delete)
        // کلید غایب یعنی پیش‌فرض پنل (روشن)، نه خاموش.
        assertTrue(op.notificationEnable.statusChange)
        assertEquals(25, op.permissionOverrides.maxUsers)
        assertEquals(2592000L, op.permissionOverrides.expireMax)
        assertNull(op.permissionOverrides.dataLimitMin)
        assertTrue(op.rawJson!!.contains("sub_template"))

        val plain = admins[1]
        assertEquals("", plain.subTemplate)
        assertTrue(plain.customVariables.isEmpty())
        assertEquals(7, plain.notificationEnable.enabledCount)
        assertNull(plain.permissionOverrides.maxUsers)
    }

    @Test fun `applyExtras sends panel payloads and keeps unknown keys`() {
        val initialRaw = """{
            "sub_template":"old.html",
            "custom_variables":[{"key":"CUSTOM_HOST","value":"a","future":1}],
            "notification_enable":{"create":true,"future_flag":true},
            "permission_overrides":{"max_users":5,"future_limit":9}
        }"""
        val body = AdminEditorFields.applyExtras(
            body = JSONObject(),
            subTemplate = "  ",
            customVariables = listOf(
                AdminCustomVariableRow(
                    key = "{custom_host}", value = " b.example.com ",
                    rawJson = """{"key":"CUSTOM_HOST","value":"a","future":1}"""
                ),
                AdminCustomVariableRow(key = "", value = "dropped")
            ),
            notifications = AdminNotificationToggles(create = false),
            permissionOverrides = PanelRoleLimits(maxUsers = 25),
            initialRawJson = initialRaw
        )

        // خالی یعنی پاک‌کردن؛ null را بک‌اند در ویرایش نادیده می‌گیرد.
        assertEquals("", body.getString("sub_template"))
        val vars = body.getJSONArray("custom_variables")
        assertEquals(1, vars.length())
        assertEquals("CUSTOM_HOST", vars.getJSONObject(0).getString("key"))
        assertEquals("b.example.com", vars.getJSONObject(0).getString("value"))
        assertEquals(1, vars.getJSONObject(0).getInt("future"))
        val notif = body.getJSONObject("notification_enable")
        assertFalse(notif.getBoolean("create"))
        assertTrue(notif.getBoolean("subscription_revoked"))
        assertTrue(notif.getBoolean("future_flag"))
        val overrides = body.getJSONObject("permission_overrides")
        assertEquals(25, overrides.getInt("max_users"))
        assertTrue(overrides.isNull("expire_max"))
        assertEquals(9, overrides.getInt("future_limit"))
    }

    @Test fun `password confirm is required only for a new password`() {
        assertTrue(AdminEditorFields.passwordConfirmRequired(isCreate = true, password = ""))
        assertTrue(
            AdminEditorFields.passwordConfirmRequired(isCreate = false, password = "secret")
        )
        assertFalse(
            AdminEditorFields.passwordConfirmRequired(isCreate = false, password = "")
        )
        assertTrue(AdminEditorFields.passwordConfirmMatches("secret", "secret"))
        assertFalse(AdminEditorFields.passwordConfirmMatches("secret", "secreT"))
        assertFalse(AdminEditorFields.passwordConfirmMatches("secret", ""))
    }

    @Test fun `custom variables validation mirrors the panel rules`() {
        assertNull(
            AdminEditorFields.customVariablesError(
                listOf(
                    AdminCustomVariableRow(key = "CUSTOM_HOST", value = "x"),
                    AdminCustomVariableRow(key = "", value = "blank rows are dropped")
                )
            )
        )
        assertEquals(
            PanelSettingsErrors.VAR_DUP,
            AdminEditorFields.customVariablesError(
                listOf(
                    AdminCustomVariableRow(key = "CUSTOM_HOST"),
                    AdminCustomVariableRow(key = "{custom_host}")
                )
            )
        )
        assertEquals(
            PanelSettingsErrors.VAR_BUILTIN,
            AdminEditorFields.customVariablesError(
                listOf(AdminCustomVariableRow(key = "USERNAME"))
            )
        )
        assertEquals(
            PanelSettingsErrors.VAR_KEY,
            AdminEditorFields.customVariablesError(
                listOf(AdminCustomVariableRow(key = "9BAD"))
            )
        )
    }
}
