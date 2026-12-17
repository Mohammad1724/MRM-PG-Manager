package com.mrm.pgmanager.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.theme.LampColor
import com.mrm.pgmanager.ui.theme.ThemeState
import com.mrm.pgmanager.utils.BackupManager
import com.mrm.pgmanager.utils.CustomColorCodec
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The custom accent used to be stored as `color.value.toLong()` (packed
 * Compose value, ARGB in the high 32 bits) and read back through
 * `Color(Long)`, which shifted it again into transparency: presets
 * survived a restart, the custom color did not. These tests lock the
 * standard-ARGB encoding and the recovery of values already stored (or
 * backed up) in the legacy packing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CustomAccentColorPersistenceTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var store: SessionStore

    // Representative olive; the user's stored value is the same shape.
    private val olive = Color(0xFF808000)
    private val oliveArgb = 0xFF808000.toInt()

    // What the old writer put in prefs/backups for that olive:
    // ARGB in the high 32 bits, zero in the low 32.
    private val oliveLegacyPacked = -35888059530608640L

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("custom-accent-color-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        store = SessionStore(context)
    }

    @After fun tearDown() {
        prefs.edit().clear().commit()
        SessionStore.resetPrefsForTests()
    }

    @Test fun `olive round-trips through the store as standard ARGB`() {
        store.saveTheme(ThemeState(customColor = olive))
        // Stored as zero-extended ARGB, not the packed Compose value.
        assertEquals(0xFF808000L, prefs.getLong("theme_custom", -1L))

        SessionStore.resetPrefsForTests()
        SessionStore.prefsFactory = { prefs }
        val restored = SessionStore(context).readTheme()
        assertEquals(oliveArgb, restored.customColor?.toArgb())
        assertEquals(oliveArgb, restored.accentPrimary.toArgb())
    }

    @Test fun `HSV picker colors round-trip with exact ARGB`() {
        // The picker's slider ranges: hue 0..360, saturation 0.25..1,
        // value 0.45..1, alpha always 1.
        for (hue in 0..360 step 15) {
            for (sat in listOf(0.25f, 0.6f, 1f)) {
                for (bright in listOf(0.45f, 0.7f, 1f)) {
                    val picked = Color.hsv(hue.toFloat(), sat, bright)
                    val decoded = CustomColorCodec.decode(CustomColorCodec.encode(picked))
                    assertEquals(
                        "hsv($hue, $sat, $bright)",
                        picked.toArgb(), decoded?.toArgb()
                    )
                }
            }
        }
        // And one picker color through the actual preference.
        val picked = Color.hsv(60f, 1f, 0.5f)
        store.saveTheme(ThemeState(customColor = picked))
        assertEquals(picked.toArgb(), store.readTheme().customColor?.toArgb())
    }

    @Test fun `legacy packed value in preferences is recovered, then migrated on save`() {
        assertEquals(oliveLegacyPacked, olive.value.toLong())
        prefs.edit().putLong("theme_custom", oliveLegacyPacked).commit()

        val recovered = store.readTheme()
        assertEquals(oliveArgb, recovered.customColor?.toArgb())

        // Reading does not rewrite; the next save stores standard ARGB.
        store.saveTheme(recovered)
        assertEquals(0xFF808000L, prefs.getLong("theme_custom", -1L))
        assertEquals(oliveArgb, store.readTheme().customColor?.toArgb())
    }

    @Test fun `backup round-trips the custom color as standard ARGB`() {
        store.saveTheme(ThemeState(lamp = LampColor.EMERALD, customColor = olive))
        val output = ByteArrayOutputStream()
        BackupManager.createBackup(context, output)
        val theme = JSONObject(output.toString(Charsets.UTF_8.name()))
            .getJSONObject("data").getJSONObject("theme")
        assertEquals(0xFF808000L, theme.getLong("custom"))

        store.saveTheme(ThemeState(lamp = LampColor.GOLD, customColor = null))
        BackupManager.restoreBackup(
            context, output.toByteArray().inputStream(),
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true
        )
        val restored = store.readTheme()
        assertEquals(LampColor.EMERALD, restored.lamp)
        assertEquals(oliveArgb, restored.customColor?.toArgb())
        assertEquals(0xFF808000L, prefs.getLong("theme_custom", -1L))
    }

    @Test fun `legacy backup custom color is recovered on restore`() {
        val legacy = """{"_meta":{"v":1},"data":{"theme":{
            "lamp":"GOLD","custom":$oliveLegacyPacked}}}"""
        BackupManager.restoreBackup(
            context, legacy.byteInputStream(),
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true
        )
        assertEquals(oliveArgb, store.readTheme().customColor?.toArgb())
        // Restore stages through the store, so prefs now hold the new format.
        assertEquals(0xFF808000L, prefs.getLong("theme_custom", -1L))
    }

    @Test fun `none and preset survive store and backup`() {
        store.saveTheme(ThemeState(lamp = LampColor.VIOLET, customColor = null))
        assertEquals(-1L, prefs.getLong("theme_custom", 0L))
        val read = store.readTheme()
        assertEquals(LampColor.VIOLET, read.lamp)
        assertNull(read.customColor)
        assertEquals(LampColor.VIOLET.primary.toArgb(), read.accentPrimary.toArgb())

        val output = ByteArrayOutputStream()
        BackupManager.createBackup(context, output)
        val theme = JSONObject(output.toString(Charsets.UTF_8.name()))
            .getJSONObject("data").getJSONObject("theme")
        assertEquals(-1L, theme.getLong("custom"))

        // Restoring "none" clears a custom color that is currently set.
        store.saveTheme(ThemeState(customColor = olive))
        BackupManager.restoreBackup(
            context, output.toByteArray().inputStream(),
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true
        )
        assertNull(store.readTheme().customColor)
        assertEquals(LampColor.VIOLET, store.readTheme().lamp)

        // A backup theme without the field at all also means "none".
        val noField = """{"_meta":{"v":1},"data":{"theme":{"lamp":"SKY_BLUE"}}}"""
        BackupManager.restoreBackup(
            context, noField.byteInputStream(),
            restoreAccounts = false, restoreDebtors = false, restoreSettings = true
        )
        assertNull(store.readTheme().customColor)
        assertEquals(LampColor.SKY_BLUE, store.readTheme().lamp)
    }

    @Test fun `codec edge cases do not collide with none or legacy`() {
        assertEquals(-1L, CustomColorCodec.encode(null))
        assertNull(CustomColorCodec.decode(-1L))
        assertNull(CustomColorCodec.decode(CustomColorCodec.NONE))

        // Opaque white: ARGB 0xFFFFFFFF must not become the -1 sentinel.
        assertEquals(0xFFFFFFFFL, CustomColorCodec.encode(Color(0xFFFFFFFF)))
        assertEquals(
            0xFFFFFFFF.toInt(),
            CustomColorCodec.decode(0xFFFFFFFFL)?.toArgb()
        )
        // Legacy packed white (high32 all ones, low32 zero) is white, not none.
        assertEquals(
            0xFFFFFFFF.toInt(),
            CustomColorCodec.decode(-4294967296L)?.toArgb()
        )

        // Alpha-only colors (RGB zero) have a nonzero low32 and decode as-is.
        for (argb in listOf(0xFF000000, 0x80000000)) {
            val color = Color(argb)
            assertEquals(argb.toInt(), CustomColorCodec.decode(
                CustomColorCodec.encode(color))?.toArgb())
        }

        // Fully transparent is the one legit color with low32 == 0; its
        // high32 is zero too, so it is not mistaken for legacy or none.
        assertEquals(0L, CustomColorCodec.encode(Color(0x00000000)))
        assertEquals(0, CustomColorCodec.decode(0L)?.toArgb())
    }
}
