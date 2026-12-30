package dev.binwalker.anyhato.control

import android.Manifest
import android.app.NotificationManager
import android.content.ClipDescription
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import dev.binwalker.anyhato.MainActivity
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.SmsScenario
import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramFormatter
import dev.binwalker.anyhato.channel.telegram.telegramUpdatesClip
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.testRoute
import dev.binwalker.anyhato.ui.screens.permissionGroups
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class SystemControlsTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun statusIconChangesImportanceWithoutSoundOrVibration() {
        val icon = app.statusChannel(true)
        val shade = app.statusChannel(false)
        assertNotEquals(icon.id, shade.id)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, icon.importance)
        assertEquals(NotificationManager.IMPORTANCE_MIN, shade.importance)
        for (channel in listOf(icon, shade)) {
            assertNull(channel.sound)
            assertFalse(channel.shouldVibrate())
        }
    }

    @Test
    fun permissionsInTheInstalledApkAreDisclosed() {
        val declared =
            app.packageManager
                .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()
                .toSet()
        val disclosed =
            permissionGroups(dev.binwalker.anyhato.forward.installed).flatMap { (_, uses) ->
                uses.map { it.name }
            }
        assertEquals(
            declared,
            disclosed.toSet() + "${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
    }

    @Test
    fun openingFromSystemControlsReusesTheTopActivity() {
        val main =
            app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, main.launchMode)
        assertTrue(app.openApp().isActivity)
    }

    @Test
    fun tileRequiresSystemPermissionAndStatusReceiverIsPrivate() {
        val pm = app.packageManager
        val tile = pm.getServiceInfo(ComponentName(app, ForwardTile::class.java), 0)
        assertTrue(tile.exported)
        assertEquals(Manifest.permission.BIND_QUICK_SETTINGS_TILE, tile.permission)
        val receiver = pm.getReceiverInfo(ComponentName(app, StatusReceiver::class.java), 0)
        assertFalse(receiver.exported)
    }

    @Test
    fun updatesClipUsesTheDraftTokenAndHidesItFromClipboardPreviews() {
        val empty = telegramUpdatesClip("  ")
        assertEquals("https://api.telegram.org/bot<token>/getUpdates", empty.getItemAt(0).text)
        val token = "123456789:" + "A_b-".repeat(9)
        val clip = telegramUpdatesClip(" $token ")
        assertEquals("https://api.telegram.org/bot$token/getUpdates", clip.getItemAt(0).text)
        assertTrue(clip.description.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        assertFalse(clip.description.label.toString().contains(token))
    }

    @Test
    fun simAndGenericRouteHintsSurviveResourceMerging() {
        assertNotEquals(
            app.getString(dev.binwalker.anyhato.core.R.string.no_routes),
            app.getString(dev.binwalker.anyhato.source.sms.R.string.sim_no_routes),
        )
    }

    @Test
    fun languageCoversBrandStatusAndOutgoingLabelsWithoutTranslatingText() {
        val sim = Sim(1, "Test")
        val message = ForwardMessage("+1234567890", sim, null, 1L, 2L, "Original SMS")
        val status =
            SmsScenario(
                    listOf(testRoute("a", Destination("A", "••••1234"))),
                    agreed = true,
                    enabled = true,
                    cards = listOf(sim),
                    logs = emptyList(),
                )
                .home
                .summary
        val cases =
            listOf(
                listOf("zh", "运行中", "发", "收"),
                listOf("zh-TW", "執行中", "發", "收"),
                listOf("zh-Hant", "執行中", "發", "收"),
                listOf("ja", "動作中", "送信", "受信"),
                listOf("en", "Running", "From", "To"),
            )
        cases.forEach { (tag, running, from, to) ->
            val ctx =
                app.createConfigurationContext(
                    Configuration(app.resources.configuration).apply {
                        setLocale(Locale.forLanguageTag(tag))
                    },
                )
            assertEquals("dev.binwalker.anyhato.debug", ctx.packageName)
            assertEquals("AnyHato Dev", ctx.getString(R.string.app_name))
            assertEquals(running, ctx.getString(status.title))
            val forwarded =
                TelegramFormatter.parts(formatSms(message, ctx::getString, Telegram.templateFormat))
                    .single()
            assertTrue(forwarded.startsWith("*$from*  \\+1 234••••7890\n*$to*  SIM 1 · Test\n\n"))
            assertTrue(forwarded.endsWith("\n\n||Original SMS||"))
        }
    }
}
