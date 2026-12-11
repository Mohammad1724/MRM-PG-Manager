package com.mrm.pgmanager.ui.screens

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.LocalEmbeddedInShell
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.AdminSelf
import com.mrm.pgmanager.data.model.ClientTemplate
import com.mrm.pgmanager.data.model.ClientTemplateType
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.data.model.PanelHost
import com.mrm.pgmanager.data.model.PanelNode
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercises the real sections with fresh test cache entries, not production mock data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelInfraScrollTest {
    @get:Rule val rule = createComposeRule()

    private val session = Session("https://panel.example.test", "test-token", "test-admin")
    private var backs = 0

    @Before fun setUp() {
        MotionPrefs.reduceMotion = true
        // Robolectric AndroidKeyStore ندارد؛ هر مسیری که در این صفحه به
        // SessionStore برسد (مثلاً تمِ ویرایشگر) باید prefs ساده بگیرد.
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { it.getSharedPreferences("panel_infra_scroll_test", Context.MODE_PRIVATE) }
        AdminAccess.reset()
        runBlocking { AdminAccess.refreshWith(session) { AdminSelf(id = 1, username = session.username, isOwner = true) } }
        PanelCache.clear()
        PanelCache.clock = { 1_000L }
        seed(session)
    }

    @After fun tearDown() {
        PanelApi.allowCleartextLoopbackForTests = false
        SessionStore.resetPrefsForTests()
        AdminAccess.reset()
        PanelCache.clear()
        PanelCache.resetClockForTests()
        MotionPrefs.reduceMotion = false
    }

    private fun str(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun seed(target: Session, count: Int = 35) {
        PanelCache.put(PanelCache.hostsKey(target), (0 until count).map { index ->
            PanelHost(id = index + 1, remark = "Host $index", addresses = listOf("node-$index.example.test"), priority = index + 1)
        })
        PanelCache.put(PanelCache.inboundsKey(target), emptyList<String>())
        PanelCache.put(PanelCache.coresKey(target), (0 until count).map { index ->
            PanelCore(id = index + 1, name = "Core $index", type = "xray")
        })
        PanelCache.put(PanelCache.nodesKey(target), (0 until count).map { index ->
            PanelNode(id = index + 1, name = "Node $index", address = "node-$index.example.test")
        })
        PanelCache.put(PanelCache.clientTemplatesKey(target), (0 until count).map { index ->
            ClientTemplate(
                id = index + 1,
                name = "Template $index",
                templateType = if (index % 2 == 0) ClientTemplateType.CLASH else ClientTemplateType.XRAY,
                content = "test content"
            )
        })
    }


    private data class RenderParams(
        val target: Session,
        val width: Dp,
        val height: Dp,
        val direction: LayoutDirection,
        val fontScale: Float,
        val embedded: Boolean,
        val section: String
    )

    // setContent may run only once per test, so the viewport/section live in
    // snapshot state and switching sections recomposes instead of re-setting
    // content. key(section) gives each section a fresh composition, exactly
    // as opening it directly from the hub does.
    private var renderParams by mutableStateOf<RenderParams?>(null)
    private var contentSet = false

    private fun render(
        target: Session = session,
        width: Dp = 320.dp,
        height: Dp = 640.dp,
        direction: LayoutDirection = LayoutDirection.Ltr,
        fontScale: Float = 1f,
        embedded: Boolean = false,
        section: String = "nodes"
    ) {
        renderParams = RenderParams(target, width, height, direction, fontScale, embedded, section)
        if (contentSet) return
        contentSet = true
        rule.setContent {
            renderParams?.let { params ->
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, params.fontScale),
                    LocalLayoutDirection provides params.direction,
                    LocalEmbeddedInShell provides params.embedded
                ) {
                    Box(Modifier.size(params.width, params.height)) {
                        key(params.section) {
                            PanelInfraScreen(params.target, onBack = { backs++ }, initialTabId = params.section)
                        }
                    }
                }
            }
        }
    }

    /** No inner tab bar any more: a section is opened directly, as the hub does. */
    private fun openSection(section: String) {
        rule.runOnIdle { renderParams = renderParams?.copy(section = section) }
        rule.waitForIdle()
    }

    private fun titleBounds(): Rect =
        rule.onNodeWithTag("infra_page_header", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun checkSectionScroll(tag: String, item: String, searchLabel: Int) {
        val before = titleBounds()
        rule.onNodeWithTag("infra_page_header", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(searchLabel)).assertExists()
        rule.onNodeWithTag(tag).performScrollToIndex(20)
        rule.onNodeWithTag("infra_page_header", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.cd_back)).assertIsDisplayed()
        val after = titleBounds()
        assertEquals("The page header must stay fixed", before.top, after.top, 1f)
        assertEquals("The page header must keep its height", before.bottom, after.bottom, 1f)
        // No inner tab bar; section controls (search) scroll with the list.
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(searchLabel)).assertDoesNotExist()
        rule.onNodeWithText(item).assertIsDisplayed()
        rule.onNodeWithTag(tag).performScrollToIndex(0)
        rule.onNodeWithTag("infra_page_header", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(searchLabel)).assertExists()
    }

    @Test fun `single node details use the card gutter instead of reserved reorder space`() {
        PanelCache.put(PanelCache.nodesKey(session), listOf(
            PanelNode(id = 1, name = "Only node", address = "node.example.test", status = "connected")
        ))
        render(embedded = true)
        val card = rule.onNodeWithTag("node_card_1").fetchSemanticsNode().boundsInRoot
        val address = rule.onNodeWithTag("node_address_1_label", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Details should begin at the card gutter, not after empty controls", address.left - card.left < card.width * 0.08f)
    }

    @Test fun `core scan lives in the search row overflow menu`() {
        render(embedded = true)
        openSection("cores")
        // No title row: the tool is one tap into the search row ⋮.
        rule.onNodeWithText(str(R.string.core_reality_scan)).assertDoesNotExist()
        rule.onNodeWithTag("cores_section_overflow")
            .assertIsDisplayed().assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
            .performClick()
        rule.onNode(hasText(str(R.string.core_reality_scan)) and hasClickAction())
            .assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test fun `embedded infrastructure omits page header tab bar and title row`() {
        render(embedded = true)
        rule.onNodeWithTag("infra_page_header", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.node_search)).assertExists()
    }

    @Test fun `sections keep the page header fixed while section controls scroll away`() {
        render()
        rule.onNodeWithContentDescription(str(R.string.cd_back))
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        openSection("hosts")
        checkSectionScroll("infra_hosts_list", "Host 19", R.string.search_hosts)
        openSection("cores")
        checkSectionScroll("infra_cores_list", "Core 19", R.string.search_cores)
        openSection("templates")
        checkSectionScroll("infra_templates_list", "Template 19", R.string.search_ct)
        rule.onNodeWithContentDescription(str(R.string.cd_back)).performClick()
        rule.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun `no tab bar and content swipe does not switch sections`() {
        render()
        openSection("hosts")
        val headerBefore = titleBounds()
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        // Horizontal swipe belongs to the main menus: on section content it
        // must not switch sections. The move starts on the non-interactive
        // header area so a host row does not open its editor in this test
        // without the main pager.
        rule.onNodeWithTag("infra_hosts_list").performTouchInput {
            swipe(
                start = Offset(width * 0.70f, height * 0.08f),
                end = Offset(width * 0.15f, height * 0.08f),
                durationMillis = 400
            )
        }
        rule.onNodeWithContentDescription(str(R.string.search_hosts)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.search_ct)).assertDoesNotExist()
        assertEquals(headerBefore.top, titleBounds().top, 1f)
        // Switching sections is a direct open (hub card), not a tab tap.
        openSection("templates")
        rule.onNodeWithContentDescription(str(R.string.search_ct)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.search_hosts)).assertDoesNotExist()
        assertEquals(headerBefore.top, titleBounds().top, 1f)
    }

    @Test fun `back remains interactive while the list is scrolled`() {
        render()
        openSection("hosts")
        rule.onNodeWithTag("infra_hosts_list").performScrollToIndex(20)
        rule.onNodeWithContentDescription(str(R.string.cd_back))
            .assertIsDisplayed().assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp).performClick()
        rule.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun `search and clear still update the real host list`() {
        render()
        openSection("hosts")
        val search = rule.onNodeWithContentDescription(str(R.string.search_hosts))
        search.performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("not-a-host")) }
        rule.onNodeWithText(str(R.string.no_results)).assertExists()
        rule.onNodeWithText(str(R.string.clear_filter)).performClick()
        rule.onNodeWithText("Host 0").assertExists()
        search.performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("node-14.example.test")) }
        rule.onNodeWithText("Host 14").assertExists()
        rule.onNodeWithText("Host 0").assertDoesNotExist()
    }

    @Test fun `template type filter remains interactive inside the scrolling header`() {
        render()
        openSection("templates")
        rule.onNodeWithTag("template_filters_toggle").performClick()
        rule.onNodeWithTag("infra_template_filter_${ClientTemplateType.XRAY}", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("infra_templates_list").performScrollToIndex(1)
        rule.onNodeWithText("Template 1").assertExists()
        rule.onNodeWithText("Template 0").assertDoesNotExist()
        rule.onNodeWithTag("infra_templates_list").performScrollToIndex(0)
        rule.onNodeWithTag("infra_template_filter_all", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("infra_templates_list").performScrollToIndex(1)
        rule.onNodeWithText("Template 0").assertExists()
    }

    @Test fun `empty sections retain navigation and their empty states`() {
        seed(session, count = 0)
        render()
        openSection("hosts")
        rule.onNodeWithTag("infra_hosts_list").performScrollToIndex(1)
        rule.onNodeWithText(str(R.string.no_hosts)).assertExists()
        rule.onNodeWithTag("infra_hosts_list").performScrollToIndex(0)
        openSection("cores")
        rule.onNodeWithTag("infra_cores_list").performScrollToIndex(1)
        rule.onNodeWithText(str(R.string.no_cores)).assertExists()
        rule.onNodeWithTag("infra_cores_list").performScrollToIndex(0)
        openSection("templates")
        rule.onNodeWithTag("infra_templates_list").performScrollToIndex(1)
        rule.onNodeWithText(str(R.string.no_ct)).assertExists()
    }

    @Test
    @Config(qualifiers = "fa-rIR-w320dp-h800dp")
    fun `RTL with large text keeps the header fixed while section content scrolls`() {
        render(direction = LayoutDirection.Rtl, fontScale = 2f)
        openSection("hosts")
        checkSectionScroll("infra_hosts_list", "Host 19", R.string.search_hosts)
        openSection("cores")
        checkSectionScroll("infra_cores_list", "Core 19", R.string.search_cores)
        openSection("templates")
        checkSectionScroll("infra_templates_list", "Template 19", R.string.search_ct)
        rule.onNodeWithContentDescription(str(R.string.cd_back))
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
    }

    @Test
    @Config(qualifiers = "fa-rIR-w320dp-h800dp")
    fun `short RTL viewport keeps navigation and scrolled content reachable at large text`() {
        render(height = 320.dp, direction = LayoutDirection.Rtl, fontScale = 2f)
        openSection("hosts")
        val before = titleBounds()
        rule.onNodeWithTag("infra_hosts_list").performScrollToIndex(20)
        rule.onNodeWithContentDescription(str(R.string.cd_back))
            .assertIsDisplayed().assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp).performClick()
        rule.onNodeWithText("Host 19").assertIsDisplayed()
        assertEquals(before.top, titleBounds().top, 1f)
        rule.runOnIdle { assertEquals(1, backs) }
    }

    @Test
    @Config(qualifiers = "w900dp-h800dp")
    fun `wide screens keep the table until text scale requires readable rows`() {
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                Box(Modifier.size(800.dp, 640.dp)) {
                    PanelInfraScreen(session, onBack = {}, initialTabId = "hosts")
                }
            }
        }
        assertEquals(0, rule.onAllNodesWithTag("host_readable_row", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNodeWithText(str(R.string.col_address)).assertExists()
        rule.runOnIdle { scale = 2f }
        assertTrue(rule.onAllNodesWithTag("host_readable_row", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `core cache stays hidden while permissions are unknown`() {
        AdminAccess.reset()
        render()
        // Unknown permissions mount no section, so the seeded cache must
        // not surface and no tab bar exists to switch with.
        rule.onNodeWithTag("infra_scrollable_tabs", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("Core 0").assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.search_cores)).assertDoesNotExist()
        // Not blank: the access-loading skeleton stands in.
        rule.onNodeWithTag("infra_access_loading", useUnmergedTree = true).assertExists()
    }

    @Test fun `no read permission shows a permission empty state instead of a blank page`() {
        runBlocking {
            // setUp already verified this same session as owner, and
            // refreshWith is a no-op for an already-verified session unless
            // forced — without force the owner permissions would stand and
            // every tab would (correctly) render instead of the empty state.
            AdminAccess.refreshWith(session, force = true) {
                AdminSelf(id = 2, username = session.username, isOwner = false)
            }
        }
        render()
        rule.onNodeWithTag("infra_access_loading", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.infra_read_permission)).assertExists()
        rule.onNodeWithText("Core 0").assertDoesNotExist()
        rule.onNodeWithText("Node 0").assertDoesNotExist()
    }

    @Test fun `read-only permissions still hide host and template mutations`() {
        val server = MockWebServer()
        server.start()
        try {
            PanelApi.allowCleartextLoopbackForTests = true
            val readOnly = Session(server.url("/").toString().trimEnd('/'), "test-token", "reader")
            server.enqueue(MockResponse().setBody("""{"id":1,"username":"reader","role":{"is_owner":false,"permissions":{"hosts":{"read":true},"cores":{"read":true},"client_templates":{"read":true}}}}"""))
            runBlocking { AdminAccess.refresh(readOnly) }
            seed(readOnly)
            render(target = readOnly)
            // No nodes.read; Hosts/Templates open directly from the hub.
            openSection("hosts")
            rule.onNodeWithContentDescription(str(R.string.add_host)).assertDoesNotExist()
            rule.onNodeWithContentDescription(str(R.string.act_more)).assertDoesNotExist()
            rule.onAllNodesWithTag("host_readable_row")[0].assertHasNoClickAction()
            openSection("templates")
            rule.onNodeWithContentDescription(str(R.string.ct_create)).assertDoesNotExist()
            rule.onNodeWithContentDescription(str(R.string.act_more)).assertDoesNotExist()
        } finally {
            server.shutdown()
        }
    }

    @Test fun `failed host load shows retry and recovers without losing navigation`() {
        val server = MockWebServer()
        server.start()
        try {
            PanelApi.allowCleartextLoopbackForTests = true
            val target = Session(server.url("/").toString().trimEnd('/'), "test-token", "test-admin")
            // Permissions are bound to the session they were verified for;
            // setUp verified the example session, so verify this one as owner
            // too or the hosts load is (correctly) refused before any request.
            runBlocking { AdminAccess.refreshWith(target) { AdminSelf(id = 1, username = target.username, isOwner = true) } }
            // Fresh cache entries keep unrelated loads from consuming the
            // queued host responses below.
            PanelCache.put(PanelCache.coresKey(target), emptyList<PanelCore>())
            PanelCache.put(PanelCache.clientTemplatesKey(target), emptyList<ClientTemplate>())
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(MockResponse().setResponseCode(503))
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(MockResponse().setBody("[]"))
            render(target = target)
            openSection("hosts")
            rule.waitUntil(15_000) { PanelCache.get<List<String>>(PanelCache.inboundsKey(target)) != null }
            rule.onNodeWithTag("infra_hosts_list").performScrollToIndex(1)
            rule.onNodeWithText(str(R.string.load_failed)).assertExists()
            PanelCache.clock = { 2_000L }
            rule.onNodeWithText(str(R.string.retry)).performClick()
            // Retry launches in the section's retained SessionMemory scope
            // (Dispatchers.Main.immediate), not the composition scope the
            // initial LaunchedEffect load used. Its post-network resumption
            // is a Handler post on the main looper, which Robolectric's
            // paused looper never runs on its own — compose's waitUntil only
            // pumps the frame clock — so pump the looper while waiting or
            // the recovered hosts/inbounds never land in the cache.
            rule.waitUntil(15_000) {
                shadowOf(Looper.getMainLooper()).idle()
                PanelCache.get<List<PanelHost>>(PanelCache.hostsKey(target)) != null &&
                    PanelCache.ageMs(PanelCache.inboundsKey(target)) == 0L
            }
            rule.onNodeWithText(str(R.string.no_hosts)).assertExists()
            rule.onNodeWithTag("infra_hosts_list").performScrollToIndex(0)
            rule.onNodeWithContentDescription(str(R.string.cd_back)).performClick()
            rule.runOnIdle { assertEquals(1, backs) }
            assertEquals(5, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
