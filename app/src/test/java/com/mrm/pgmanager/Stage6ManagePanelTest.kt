package com.mrm.pgmanager

import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.api.StaleEditException
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.GroupDetail
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.ui.screens.canSelectClientTemplate
import com.mrm.pgmanager.ui.screens.clientTemplateBulkSelection
import com.mrm.pgmanager.ui.screens.clientTemplateSelectAll
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Stage 6: group/user-template bulk, duplicate and toggle against the
 * panel (v5.6 routers), client-template last-of-type bulk guard, API-key
 * permission inheritance, host reorder interleaving, complete admins.
 */
class Stage6ManagePanelTest {

    private lateinit var server: MockWebServer
    private lateinit var session: Session

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        session = Session(server.url("/").toString().trimEnd('/'), "tok", "admin")
    }

    @After fun tearDown() = server.shutdown()

    @Test fun bulkGroups_usesPluralBulkPathAndPanelCount() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"groups":["a"],"count":1}"""))
        // Panel counts only changed groups for disable.
        assertEquals(1, PanelApi.bulkGroups(session, "disable", listOf(3, 4, 4)))
        val request = server.takeRequest()
        assertEquals("/api/groups/bulk/disable", request.path)
        assertEquals("[3,4]", JSONObject(request.body.readUtf8()).getJSONArray("ids").toString())
    }

    @Test fun bulkUserTemplates_usesPluralBulkPathAndPanelCount() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"templates":["a","b"],"count":2}"""))
        assertEquals(2, PanelApi.bulkUserTemplates(session, "enable", listOf(1, 2)))
        assertEquals("/api/user_templates/bulk/enable", server.takeRequest().path)
    }

    @Test fun duplicateGroup_copiesFreshServerStateNotStaleRow() = runBlocking {
        // Fresh read differs from the stale list row in name, tags, disabled.
        server.enqueue(MockResponse().setBody(
            """{"id":7,"name":"Premium","inbound_tags":["fresh-tag"],"is_disabled":true,"total_users":3}"""
        ))
        server.enqueue(MockResponse().setResponseCode(201).setBody(
            """{"id":8,"name":"Premium (copy)","inbound_tags":["fresh-tag"],"is_disabled":true,"total_users":0}"""
        ))
        val stale = GroupDetail(7, "OldName", listOf("stale-tag"), isDisabled = false, totalUsers = 1)
        assertEquals("Premium (copy)", PanelApi.duplicateGroup(session, stale, listOf("Premium")))
        assertEquals("/api/group/7", server.takeRequest().path)
        val create = server.takeRequest()
        assertEquals("/api/group", create.path)
        val body = JSONObject(create.body.readUtf8())
        assertEquals("Premium (copy)", body.getString("name"))
        assertEquals("[\"fresh-tag\"]", body.getJSONArray("inbound_tags").toString())
        assertTrue(body.getBoolean("is_disabled"))
    }

    @Test fun duplicateGroup_withoutInboundTags_isDeclaredUnsupported() = runBlocking {
        server.enqueue(MockResponse().setBody(
            """{"id":7,"name":"Empty","inbound_tags":[],"is_disabled":false,"total_users":0}"""
        ))
        val error = runCatching {
            PanelApi.duplicateGroup(session, GroupDetail(7, "Empty"), emptyList())
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(1, server.requestCount) // no doomed create was sent
    }

    @Test fun duplicateUserTemplate_copiesFreshAndChoosesUnusedName() = runBlocking {
        server.enqueue(MockResponse().setBody(
            """{"id":5,"name":"Gold","data_limit":1073741824,"expire_duration":2592000,"group_ids":[2],"is_disabled":false}"""
        ))
        server.enqueue(MockResponse().setResponseCode(201).setBody(
            """{"id":6,"name":"Gold (copy 2)","group_ids":[2]}"""
        ))
        val stale = UserTemplateItem(id = 5, name = "Old", groupIds = listOf(9))
        val name = PanelApi.duplicateUserTemplate(
            session, stale, listOf("Gold", "Gold (copy)")
        )
        assertEquals("Gold (copy 2)", name)
        assertEquals("/api/user_template/5", server.takeRequest().path)
        val create = server.takeRequest()
        assertEquals("/api/user_template", create.path)
        val body = JSONObject(create.body.readUtf8())
        assertEquals("[2]", body.getJSONArray("group_ids").toString())
        assertEquals(1073741824L, body.getLong("data_limit"))
    }

    @Test fun duplicateName_respectsPanelNameCap() {
        val long = "x".repeat(64)
        val copy = PanelApi.duplicateName(long, listOf(long))
        assertTrue(copy.length <= 64)
        assertTrue(copy.endsWith(" (copy)"))
    }

    private fun ct(id: Int, type: String, default: Boolean = false, system: Boolean = false) =
        ClientTemplate(id, "t$id", type, "{}", isDefault = default, isSystem = system)

    @Test fun clientTemplateSelection_neverCoversEveryTemplateOfAType() {
        val templates = listOf(
            ct(1, "clash_subscription", default = true),
            ct(2, "clash_subscription"),
            ct(3, "xray_subscription", system = true),
            ct(4, "xray_subscription")
        )
        // Selecting both clash templates would make the panel reject the
        // whole bulk delete; the second selection is refused.
        assertTrue(canSelectClientTemplate(templates[0], templates, emptySet()))
        assertFalse(canSelectClientTemplate(templates[1], templates, setOf(1)))
        // A system template remaining means the only custom one may go.
        assertTrue(canSelectClientTemplate(templates[3], templates, emptySet()))
        assertFalse(canSelectClientTemplate(templates[2], templates, emptySet()))

        val (capped, heldBack) = clientTemplateSelectAll(templates, templates, emptySet())
        assertTrue(heldBack)
        assertEquals(setOf(2, 4), capped) // default clash template is kept

        // Stale selection covering a whole type is trimmed, keeping default.
        assertEquals(setOf(2), clientTemplateBulkSelection(templates, setOf(1, 2)))
    }

    @Test fun createApiKey_declaresInheritanceExplicitly() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201).setBody(
            """{"id":1,"name":"ci","api_key":"pg_key_x","api_key_trimmed":"pg…x","admin_id":1,"inherit_permissions":true}"""
        ))
        val created = PanelApi.createApiKey(session, name = "ci")
        assertTrue(created.item.inheritPermissions)
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertTrue(body.getBoolean("inherit_permissions"))
    }

    @Test fun hostReorder_freshServerHostAbortsInsteadOfInterleaving() {
        fun host(id: Int, priority: Int) = PanelHost(
            id = id, remark = "h$id", priority = priority,
            raw = """{"id":$id,"remark":"h$id","priority":$priority}"""
        )
        val fresh = listOf(host(1, 0), host(99, 1), host(2, 2))
        val error = runCatching {
            PanelApi.hostReorderBodies(listOf(2, 1), fresh)
        }.exceptionOrNull()
        assertTrue(error is StaleEditException)
        // Same set still reorders normally.
        assertEquals(2, PanelApi.hostReorderBodies(listOf(2, 1), listOf(host(1, 0), host(2, 1))).length())
    }

    @Test fun admins_incompleteOrMalformedListIsAnErrorNotSilent() = runBlocking {
        // total says 3, page returns 1 and then stops short.
        server.enqueue(MockResponse().setBody(
            """{"admins":[{"id":1,"username":"a"}],"total":3,"active":3,"disabled":0,"limited":0}"""
        ))
        assertTrue(runCatching { PanelApi.adminsPage(session) }.isFailure)

        server.enqueue(MockResponse().setBody("""{"unexpected":true}"""))
        assertTrue(runCatching { PanelApi.adminsPage(session) }.isFailure)

        server.enqueue(MockResponse().setBody(
            """{"admins":[{"id":1,"username":"a"},{"id":2,"username":"b"}],"total":2,"active":2,"disabled":0,"limited":0}"""
        ))
        val page = PanelApi.adminsPage(session)
        assertEquals(2, page.total)
        assertEquals(listOf("a", "b"), page.admins.map { it.username })
    }
}
