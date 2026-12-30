package dev.binwalker.anyhato

import android.Manifest
import android.app.LocaleManager
import android.content.ClipboardManager
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.input.ImeAction
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import dev.binwalker.anyhato.channel.telegram.R as TelegramR
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.source.sms.R as SmsR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

class AnyHatoAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun home() {
        compose.waitUntil(5000) {
            compose
                .onAllNodesWithText(resource(R.string.first_title))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun pathOverviewCanOpenSetupAndReturnHome() {
        home()
        compose.onNodeWithText(resource(CoreR.string.source)).performClick()
        compose.onNodeWithText(resource(SmsR.string.forward_paths)).assertIsDisplayed()
        compose.onNodeWithText(resource(CoreR.string.add_target)).performClick()
        compose.onNodeWithContentDescription(resource(CoreR.string.save)).assertExists()
        compose.awaitInputFocus()
        pressBack()
        compose.onNodeWithText(resource(SmsR.string.forward_paths)).assertIsDisplayed()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        home()
    }

    @Test
    fun templatesOpenBeforeTheFirstTargetAndDiscardReturnsToSettings() {
        home()
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        compose.onNodeWithText(resource(R.string.templates)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.template_add)).performScrollTo().performClick()
        compose.onNodeWithText(resource(SmsR.string.message_body)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithText(resource(CoreR.string.discard)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.template_builtin)).assertExists()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithText(resource(CoreR.string.targets)).assertExists()
    }

    @Test
    fun firstLaunchValidatesRequiredFieldsInDisplayOrder() {
        home()
        compose.onNodeWithText(resource(R.string.enable_title)).assertExists()
        compose
            .onNodeWithContentDescription(resource(CoreR.string.forwarding))
            .assertIsOff()
            .assertIsNotEnabled()
        compose.onNodeWithText(resource(R.string.open_setup)).performClick()
        compose.onNodeWithText("/newbot").assertDoesNotExist()
        val help = compose.onNodeWithText(resource(TelegramR.string.bot_help))
        val save = compose.onNodeWithContentDescription(resource(CoreR.string.save))
        check(save.getUnclippedBoundsInRoot().left >= help.getUnclippedBoundsInRoot().right)
        compose.onNodeWithContentDescription(resource(CoreR.string.delete)).assertDoesNotExist()
        help.performClick()
        compose.onNodeWithText("/newbot").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("https://api.telegram.org/bot<token>/getUpdates").assertExists()
        compose.onNodeWithText(resource(CoreR.string.got_it)).performScrollTo().performClick()
        compose.saveEditor()
        compose.onNodeWithText(resource(TelegramR.string.token_required)).assertExists()
        compose.onNodeWithText(resource(TelegramR.string.chat_required)).assertExists()
        compose.onNodeWithText(resource(SmsR.string.all_sims)).assertDoesNotExist()
        val token = compose.onNodeWithContentDescription("Bot Token")
        val chat = compose.onNodeWithContentDescription("Chat ID")
        val name = compose.onNode(hasSetTextAction() and hasText("Telegram Bot"))
        check(name.getUnclippedBoundsInRoot().top < token.getUnclippedBoundsInRoot().top)
        check(token.getUnclippedBoundsInRoot().top < chat.getUnclippedBoundsInRoot().top)
        token.assertIsFocused().assert(hasImeAction(ImeAction.Next)).performImeAction()
        chat.assertIsFocused().assert(hasImeAction(ImeAction.Done)).performImeAction()
        token.assertIsFocused()
        name.performScrollTo().performTextClearance()
        compose.saveEditor()
        compose.onNodeWithText(resource(R.string.target_name_error)).assertExists()
        compose
            .onNode(hasSetTextAction() and isFocused())
            .assertTextContains(
                resource(CoreR.string.required_field, resource(R.string.target_name)),
            )
    }

    @Test
    fun helpLinkCopiesThePlaceholderAndConfirms() {
        home()
        compose.onNodeWithText(resource(R.string.open_setup)).performClick()
        compose.onNodeWithText(resource(TelegramR.string.bot_help)).performClick()
        val address = "https://api.telegram.org/bot<token>/getUpdates"
        compose.onNodeWithText(address).performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText(resource(TelegramR.string.bot_copied)).assertExists()
        compose.awaitInputFocus()
        val clipboard =
            checkNotNull(compose.activity.getSystemService(ClipboardManager::class.java))
        assertEquals(address, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun settingsSeparatesFivePermissionsFromLogging() {
        home()
        val permissions =
            listOf(
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_PHONE_NUMBERS,
                Manifest.permission.READ_SMS,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        fun granted(permission: String) =
            compose.activity.checkSelfPermission(permission) == PERMISSION_GRANTED
        val allowed = permissions.count(::granted)
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        fun checkOrder(vararg ids: Int) {
            for (id in ids) {
                compose.onNodeWithText(resource(id)).performScrollTo().assertIsDisplayed()
            }
            val positions = ids.map {
                compose.onNodeWithText(resource(it)).getUnclippedBoundsInRoot().top
            }
            check(positions.zipWithNext().all { (above, below) -> above < below })
        }
        checkOrder(
            R.string.notice_option,
            R.string.background_setup,
            R.string.permissions,
            R.string.data_management,
            R.string.about,
        )
        compose.onNodeWithText(resource(R.string.notice_permission)).assertDoesNotExist()
        compose.onNodeWithText(resource(R.string.clear_data)).assertDoesNotExist()
        val mode = resource(R.string.notice_shade_only)
        val subtitle =
            if (granted(Manifest.permission.POST_NOTIFICATIONS)) mode
            else resource(CoreR.string.inactive_option, mode)
        compose
            .onNode(hasText(resource(R.string.notice_option)) and hasText(subtitle))
            .assertExists()
        val phone = granted(Manifest.permission.READ_PHONE_STATE)
        val numbers = granted(Manifest.permission.READ_PHONE_NUMBERS)
        val masked = resource(SmsR.string.number_masked)
        val receiver =
            if (phone && numbers) masked else resource(CoreR.string.inactive_option, masked)
        compose
            .onNode(hasText(resource(SmsR.string.sender_number)) and hasText(masked))
            .assertExists()
        compose
            .onNode(hasText(resource(SmsR.string.receiving_number)) and hasText(receiver))
            .assertExists()
        compose.onNodeWithText(resource(R.string.data_management)).performScrollTo().performClick()
        val record = compose.onNodeWithContentDescription(resource(SmsR.string.record_receiver))
        record.assertIsEnabled().assertIsOff()
        compose.onNodeWithText(resource(R.string.delete_logs)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithText(resource(R.string.permissions)).performScrollTo().performClick()
        checkOrder(
            SmsR.string.sms,
            SmsR.string.phone,
            SmsR.string.read_numbers,
            SmsR.string.search_inbox,
            R.string.notice_permission,
        )
        record.assertDoesNotExist()
        val locked = if (!phone && !numbers) 1 else 0
        compose.onAllNodesWithText(resource(SmsR.string.not_granted)).assertCountEquals(locked)
        compose.onAllNodesWithText(resource(CoreR.string.granted)).assertCountEquals(allowed)
        compose
            .onAllNodesWithText(resource(CoreR.string.allow))
            .assertCountEquals(permissions.size - allowed - locked)
        if (!granted(Manifest.permission.RECEIVE_SMS)) {
            compose
                .onAllNodesWithText(resource(CoreR.string.allow))
                .onFirst()
                .performScrollTo()
                .performClick()
            compose.onNodeWithText(resource(R.string.target_before_access)).assertExists()
            compose.onNodeWithText(resource(CoreR.string.cancel)).performScrollTo().performClick()
        }
        if (!granted(Manifest.permission.READ_PHONE_STATE)) {
            compose
                .onAllNodesWithText(resource(CoreR.string.allow))[
                    if (granted(Manifest.permission.RECEIVE_SMS)) 0 else 1]
                .performScrollTo()
                .performClick()
            compose.onNodeWithText(resource(SmsR.string.phone_access_review)).assertExists()
            compose.onNodeWithText(resource(CoreR.string.cancel)).performScrollTo().performClick()
        }
        compose.onNodeWithText(resource(R.string.all_permissions)).performScrollTo().performClick()
        compose
            .onNode(
                hasText(resource(TelegramR.string.network_purpose), substring = true) and
                    hasText(resource(R.string.update_network_purpose), substring = true),
            )
            .performScrollTo()
            .assertIsDisplayed()
        compose
            .onNodeWithText(resource(R.string.internal_purpose))
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText(resource(CoreR.string.got_it)).performScrollTo().performClick()
    }

    @Test
    fun aboutShowsTheInstalledVersionAndReturnsToSettings() {
        home()
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        compose.onNodeWithText(resource(R.string.about)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.app_name)).assertIsDisplayed()
        compose
            .onNodeWithText(resource(R.string.version_name, BuildConfig.DISPLAY_VERSION))
            .assertIsDisplayed()
        compose.onNodeWithText(resource(R.string.check_updates)).assertIsEnabled()
        compose.onNodeWithText(resource(R.string.github_home)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithText(resource(R.string.data_management)).assertIsDisplayed()
    }

    @Test
    fun languageChangesInPlaceOnTheSettingsPage() {
        home()
        val activity = compose.activity
        val manager = checkNotNull(activity.getSystemService(LocaleManager::class.java))
        val original = manager.applicationLocales
        val previous = activity.resources.configuration.locales[0].language
        val (button, language) = if (previous == "en") "日本語" to "ja" else "English" to "en"
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        try {
            val choice = compose.onNode(hasText(button) and isSelectable())
            choice.performScrollTo().performClick()
            compose.waitUntil(5000) {
                compose.activity.resources.configuration.locales[0].language == language
            }
            compose.waitForIdle()
            assertSame(activity, compose.activity)
            compose
                .onNode(hasText(resource(CoreR.string.settings)) and !hasClickAction())
                .assertIsDisplayed()
            choice.assertIsSelected()
        } finally {
            manager.applicationLocales = original
            compose.waitUntil(5000) {
                compose.activity.resources.configuration.locales[0].language == previous
            }
        }
    }

    @Test
    fun settingsCanReturnFromConfigurationAndSurviveRecreation() {
        home()
        compose.onNodeWithContentDescription(resource(CoreR.string.settings)).performClick()
        compose.onNodeWithText(resource(R.string.permissions)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Telegram Bot").performScrollTo().performClick()
        compose.onNodeWithContentDescription(resource(CoreR.string.save)).assertExists()
        compose.onNodeWithContentDescription("Chat ID").performTextInput("-5550001234")
        compose.awaitInputFocus()
        closeSoftKeyboard()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(5000) {
            compose
                .onAllNodesWithContentDescription(resource(CoreR.string.save))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithContentDescription("Chat ID").assertTextContains("-5550001234")
        compose.onNodeWithContentDescription(resource(CoreR.string.back)).performClick()
        compose.onNodeWithText(resource(R.string.permissions)).performScrollTo().assertIsDisplayed()
        compose.awaitInputFocus()
        pressBack()
        home()
    }
}
