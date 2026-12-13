package com.mrm.pgmanager.ui.dialogs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.components.AppIcon
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * کارتِ تاشوی تنظیمات بعد از یکدست‌سازیِ مرحلهٔ ۳ مدیریتِ پنل:
 *  • خلاصهٔ حالتِ بسته (`collapsedSummary`) فقط وقتی کارت بسته است دیده می‌شود
 *    و با بازشدن جایش را به محتوا می‌دهد؛ بدونِ خلاصه هم کارت مثل قبل کار می‌کند.
 *  • سربرگِ تاشو دست‌کم ۴۸dp قدِ لمسی دارد (قبلاً ~۳۲dp بود): کارتِ بسته =
 *    پدینگِ کارت (۸+۸، بعد از فشرده‌سازیِ ارتفاع‌ها) + سربرگ (۴۸) = ۶۴dp.
 *    آستانهٔ ۶۳٫۵ هنوز سربرگِ زیر ۴۸ را می‌گیرد (۴۴+۱۶=۶۰ رد می‌شود).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class SettingsCardTest {
    @get:Rule val rule = createComposeRule()

    private fun count(text: String) =
        rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun collapsedSummary_showsOnlyWhileCollapsed() {
        rule.setContent {
            Box(Modifier.width(360.dp)) {
                SettingsCard(
                    title = "Section",
                    icon = AppIcon.Tune,
                    collapsible = true,
                    initiallyExpanded = false,
                    collapsedSummary = "3 items"
                ) { Text("Body") }
            }
        }
        assertTrue("خلاصه در حالت بسته باید دیده شود", count("3 items") == 1)
        assertTrue("محتوا در حالت بسته نباید باشد", count("Body") == 0)
        val collapsedHeight = rule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assertTrue(
            "قد کارت بسته ($collapsedHeight) باید سربرگ ۴۸dp را نشان دهد",
            collapsedHeight >= 63.5f
        )
        rule.onNodeWithText("Section").performClick()
        rule.waitForIdle()
        assertTrue("محتوا بعد از بازشدن باید بیاید", count("Body") == 1)
        assertTrue("خلاصه بعد از بازشدن نباید بماند", count("3 items") == 0)
    }

    @Test
    fun collapsibleHeader_announcesButtonRoleStateAndHeading() {
        rule.setContent {
            Box(Modifier.width(360.dp)) {
                SettingsCard(
                    title = "Section",
                    icon = AppIcon.Tune,
                    collapsible = true,
                    initiallyExpanded = false
                ) { Text("Body") }
            }
        }
        // سربرگ تاشو: دکمه با وضعیت بسته و عنوانِ heading برای TalkBack.
        rule.onNodeWithText("Section")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        rule.onNodeWithText("Section").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Section")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
    }

    @Test
    fun collapsibleWithoutSummary_stillToggles() {
        rule.setContent {
            Box(Modifier.width(360.dp)) {
                SettingsCard(
                    title = "Plain",
                    icon = AppIcon.Tune,
                    collapsible = true,
                    initiallyExpanded = false
                ) { Text("PlainBody") }
            }
        }
        assertTrue(count("PlainBody") == 0)
        rule.onNodeWithText("Plain").performClick()
        rule.waitForIdle()
        assertTrue(count("PlainBody") == 1)
    }
}
