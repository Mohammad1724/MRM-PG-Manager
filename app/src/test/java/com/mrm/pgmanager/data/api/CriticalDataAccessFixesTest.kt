package com.mrm.pgmanager.data.api

import com.mrm.pgmanager.data.model.AdminEditorFields
import com.mrm.pgmanager.data.model.CleanupPreview
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserEditorFields
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * مرحلهٔ ۱: نقص‌های بحرانیِ داده/دسترسی.
 *
 *  ۱. نقش: `[]` (هیچ‌کدام) با `null` (همه) یکی نیست.
 *  ۲. ادمینِ limited با ذخیره active نمی‌شود؛ پاک‌کردنِ سقف/رشته‌ها واقعاً
 *     پاک می‌کند و تلگرامِ پاک‌نشدنی در فرم رد می‌شود.
 *  ۳. پاک‌سازی فقط شناسه‌های منجمدِ پیش‌نمایش را حذف می‌کند.
 *  ۴. ذخیرهٔ قالب ویرایش‌های دیگر را بی‌صدا دور نمی‌ریزد.
 *  ۵. ترتیبِ هاست از بدنه‌های تازه ساخته می‌شود و فقط priority عوض می‌شود.
 */
class CriticalDataAccessFixesTest {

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

    // ── ۱. دسترسیِ نقش ────────────────────────────────────────────────────

    @Test fun `role access keeps none distinct from all`() {
        assertEquals(JSONObject.NULL, AdminEditorFields.accessIdsJson(null))
        val none = AdminEditorFields.accessIdsJson(emptySet())
        assertTrue(none is JSONArray)
        assertEquals(0, (none as JSONArray).length())
        val some = AdminEditorFields.accessIdsJson(setOf(3, 1)) as JSONArray
        assertEquals(listOf(1, 3), listOf(some.getInt(0), some.getInt(1)))
    }

    // ── ۲. ادمینِ limited و پاک‌کردنِ فیلدها ─────────────────────────────

    @Test fun `limited admin status is preserved unless toggled`() {
        // کلیدِ روشن + وضعیتِ limited = دست نزن (وگرنه محدودیت برداشته می‌شد).
        assertNull(AdminEditorFields.statusPayload(false, "limited", active = true))
        assertNull(AdminEditorFields.statusPayload(false, "active", active = true))
        assertNull(AdminEditorFields.statusPayload(false, "disabled", active = false))
        assertEquals("disabled", AdminEditorFields.statusPayload(false, "limited", active = false))
        assertEquals("active", AdminEditorFields.statusPayload(false, "disabled", active = true))
        assertEquals("active", AdminEditorFields.statusPayload(true, null, active = true))
        assertEquals("disabled", AdminEditorFields.statusPayload(true, null, active = false))
    }

    @Test fun `data limit clear sends zero and untouched sends nothing`() {
        // 0 در پنل یعنی پاک‌کردن؛ null نادیده گرفته می‌شود.
        assertEquals(0L, AdminEditorFields.dataLimitPayload(false, changed = true, parsedBytes = 0L))
        assertEquals(5L, AdminEditorFields.dataLimitPayload(false, changed = true, parsedBytes = 5L))
        assertNull(AdminEditorFields.dataLimitPayload(false, changed = false, parsedBytes = 5L))
        assertNull(AdminEditorFields.dataLimitPayload(true, changed = true, parsedBytes = 0L))
        assertEquals(5L, AdminEditorFields.dataLimitPayload(true, changed = true, parsedBytes = 5L))
    }

    @Test fun `telegram clear is blocked only when a value exists`() {
        assertTrue(AdminEditorFields.telegramClearBlocked(123L, ""))
        assertTrue(AdminEditorFields.telegramClearBlocked(123L, "  "))
        assertEquals(false, AdminEditorFields.telegramClearBlocked(123L, "456"))
        assertEquals(false, AdminEditorFields.telegramClearBlocked(null, ""))
    }

    // ── ۳. پاک‌سازیِ منجمد ────────────────────────────────────────────────

    @Test fun `freeze cleanup ids requires every name resolved`() {
        assertEquals(
            listOf(2L, 1L),
            PanelApi.freezeCleanupIds(listOf("b", "a"), mapOf("a" to 1L, "b" to 2L))
        )
        assertNull(PanelApi.freezeCleanupIds(listOf("a", "ghost"), mapOf("a" to 1L)))
        assertNull(PanelApi.freezeCleanupIds(listOf("a", "b"), mapOf("a" to 1L, "b" to 1L)))
    }

    @Test fun `cleanup preview resolves exact ids and delete hits only those`() = runBlocking {
        server.enqueue(MockResponse().setBody("""["ali","sara"]"""))
        server.enqueue(
            MockResponse().setBody(
                """{"users":[{"id":7,"username":"ali"},{"id":9,"username":"sara"},
                    {"id":11,"username":"reza"}],"total":3}"""
            )
        )
        val preview = PanelApi.cleanupPreview(session, "expired")
        assertEquals(listOf("ali", "sara"), preview.names)
        assertEquals(listOf(7L, 9L), preview.ids)
        server.takeRequest(); server.takeRequest()

        server.enqueue(MockResponse().setBody("""{"users":["ali","sara"],"count":2}"""))
        val removed = PanelApi.deleteFrozenCleanup(session, preview)
        val req = server.takeRequest()
        assertEquals("/api/users/bulk/delete", req.path)
        val body = JSONObject(req.body.readUtf8())
        val ids = body.getJSONArray("ids")
        assertEquals(listOf(7, 9), listOf(ids.getInt(0), ids.getInt(1)))
        assertEquals(2, removed)
    }

    @Test fun `cleanup preview fails instead of freezing a partial set`() {
        server.enqueue(MockResponse().setBody("""["ali","ghost"]"""))
        server.enqueue(MockResponse().setBody("""{"users":[{"id":7,"username":"ali"}],"total":1}"""))
        assertThrows(IllegalStateException::class.java) {
            runBlocking { PanelApi.cleanupPreview(session, "expired") }
        }
    }

    @Test fun `frozen cleanup delete chunks large sets`() = runBlocking {
        val ids = (1L..501L).toList()
        server.enqueue(MockResponse().setBody("""{"users":[],"count":500}"""))
        server.enqueue(MockResponse().setBody("""{"users":[],"count":1}"""))
        val removed = PanelApi.deleteFrozenCleanup(session, CleanupPreview(emptyList(), ids))
        assertEquals(501, removed)
        assertEquals(2, server.requestCount)
    }

    // ── ۴. قالب + ویرایش‌ها ───────────────────────────────────────────────

    @Test fun `template save mode applies both on edit and confirms on create`() {
        assertEquals(
            UserEditorFields.TemplateSaveMode.NORMAL,
            UserEditorFields.templateSaveMode(false, templateSelected = false, hasDiscardedEdits = true, canApplyBoth = true)
        )
        assertEquals(
            UserEditorFields.TemplateSaveMode.APPLY_BOTH,
            UserEditorFields.templateSaveMode(false, templateSelected = true, hasDiscardedEdits = true, canApplyBoth = true)
        )
        assertEquals(
            UserEditorFields.TemplateSaveMode.CONFIRM_DISCARD,
            UserEditorFields.templateSaveMode(true, templateSelected = true, hasDiscardedEdits = true, canApplyBoth = true)
        )
        assertEquals(
            UserEditorFields.TemplateSaveMode.NORMAL,
            UserEditorFields.templateSaveMode(true, templateSelected = true, hasDiscardedEdits = false, canApplyBoth = true)
        )
        assertEquals(
            UserEditorFields.TemplateSaveMode.CONFIRM_DISCARD,
            UserEditorFields.templateSaveMode(false, templateSelected = true, hasDiscardedEdits = true, canApplyBoth = false)
        )
    }

    @Test fun `discarded template edits are named`() {
        val edits = UserEditorFields.discardedTemplateEdits(
            statusChanged = true, groupsChanged = false, limitManuallyEdited = false,
            daysManuallyEdited = true, hwidChanged = false, nextPlanChanged = true,
            resetStrategyChanged = false, autoDeleteSet = true
        )
        assertEquals(listOf("status", "expiry", "nextPlan", "autoDelete"), edits)
    }

    // ── ۵. ترتیبِ هاست ────────────────────────────────────────────────────

    private fun host(id: Int, priority: Int, remark: String) = PanelHost(
        id = id, remark = remark, priority = priority,
        raw = """{"id":$id,"remark":"$remark","priority":$priority,"address":["a.example.com"]}"""
    )

    @Test fun `host reorder bodies come from fresh hosts and change only priority`() {
        // بدنهٔ تازه remarkِ ویرایش‌شده در وب را دارد؛ همان باید برگردد.
        val fresh = listOf(host(1, 0, "web-edit"), host(2, 1, "two"), host(3, 2, "three"))
        val bodies = PanelApi.hostReorderBodies(listOf(3, 1, 2), fresh)
        assertEquals(3, bodies.length())
        val byId = (0 until bodies.length()).associate {
            val o = bodies.getJSONObject(it); o.getInt("id") to o
        }
        assertEquals("web-edit", byId.getValue(1).getString("remark"))
        assertEquals(1, byId.getValue(1).getInt("priority"))
        assertEquals(0, byId.getValue(3).getInt("priority"))
        assertEquals(2, byId.getValue(2).getInt("priority"))
    }

    @Test fun `host reorder skips unchanged priorities`() {
        val fresh = listOf(host(1, 0, "one"), host(2, 1, "two"))
        assertEquals(0, PanelApi.hostReorderBodies(listOf(1, 2), fresh).length())
        val swapped = PanelApi.hostReorderBodies(listOf(2, 1), fresh)
        assertEquals(2, swapped.length())
    }

    @Test fun `host reorder aborts when a host vanished`() {
        val fresh = listOf(host(1, 0, "one"))
        assertThrows(IllegalStateException::class.java) {
            PanelApi.hostReorderBodies(listOf(1, 2), fresh)
        }
    }

    @Test fun `reorder hosts refetches before putting`() = runBlocking {
        // فهرستِ تازه (با remarkِ وب) اول خوانده می‌شود، بعد PUT با همان بدنه.
        server.enqueue(
            MockResponse().setBody(
                """[{"id":1,"remark":"web-edit","priority":0,"address":["a.example.com"]},
                    {"id":2,"remark":"two","priority":1,"address":["b.example.com"]}]"""
            )
        )
        server.enqueue(MockResponse().setBody("[]"))
        PanelApi.reorderHosts(
            session,
            listOf(host(2, 1, "two"), host(1, 0, "stale"))
        )
        val get = server.takeRequest()
        assertTrue(get.path!!.startsWith("/api/hosts?"))
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/api/hosts", put.path)
        val bodies = JSONArray(put.body.readUtf8())
        val remarks = (0 until bodies.length()).map { bodies.getJSONObject(it).getString("remark") }
        assertTrue("web-edit" in remarks)
        assertTrue("stale" !in remarks)
    }
}
