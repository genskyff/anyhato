package dev.binwalker.anyhato

import android.content.res.Configuration
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import dev.binwalker.anyhato.channel.ChannelDraft
import dev.binwalker.anyhato.channel.ChannelEditor
import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramConfig
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.data.Settings
import dev.binwalker.anyhato.forward.MessageTemplate
import dev.binwalker.anyhato.forward.SmsSource
import dev.binwalker.anyhato.source.sms.R as SmsR
import dev.binwalker.anyhato.ui.screens.TemplateEditor
import dev.binwalker.anyhato.ui.theme.AppTheme
import dev.binwalker.anyhato.viewmodel.TemplateDraft
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TemplateScreenTest {
    @get:Rule val compose = createComposeRule()
    private val template = MessageTemplate("template", "sms", Telegram.id, "Short", "{{body}}")
    private val target =
        SavedChannel("a", "Test", TelegramConfig("123456789:" + "X".repeat(35), "123454321"))
    private val settings = Settings(channels = listOf(target), templates = listOf(template))

    private fun draft(id: String? = null, state: Settings = settings) =
        TemplateDraft(
            SmsSource,
            Telegram,
            id,
            state,
        ) {
            InstrumentationRegistry.getInstrumentation().targetContext.getString(it)
        }

    private fun tap(id: Int) = compose.onNodeWithText(resource(id)).performScrollTo().performClick()

    @Test
    fun builtInPreviewFollowsTheCurrentLanguageWithoutReopeningTheEditor() {
        val draft = draft()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val language = mutableStateOf(Locale.US)
        compose.setContent {
            val config =
                Configuration(context.resources.configuration).apply { setLocale(language.value) }
            val localized = context.createConfigurationContext(config)
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalContext provides localized,
                LocalResources provides localized.resources,
            ) {
                AppTheme { Surface { TemplateEditor(draft, true, {}, {}, {}) } }
            }
        }
        compose.onNodeWithText("From  10010", substring = true).assertExists()
        compose.runOnIdle { language.value = Locale.JAPAN }
        compose.onNodeWithText("送信  10010", substring = true).assertExists()
        compose.onNodeWithText("From  10010", substring = true).assertDoesNotExist()
    }

    @Test
    fun chipsReplaceSelectionAndLeaveCaretAfterVariable() {
        val draft = draft()
        var saved: MessageTemplate? = null
        compose.setContent {
            AppTheme { Surface { TemplateEditor(draft, false, {}, { saved = it }, {}) } }
        }
        val name = compose.onNode(hasSetTextAction() and hasText(resource(R.string.template_name)))
        name.performTextReplacement(resource(R.string.template_builtin))
        compose.onNodeWithText(resource(R.string.template_duplicate)).assertExists()
        name.performTextReplacement("New")
        val editor =
            compose.onNode(hasSetTextAction() and hasText(resource(R.string.template_text)))
        editor.performTextReplacement("XabcdY")
        editor.performTextInputSelection(TextRange(1, 5))
        tap(SmsR.string.message_body)
        compose.runOnIdle {
            assertEquals("X{{body}}Y", draft.pattern)
            assertEquals(TextRange(9), draft.content.selection)
        }
        tap(R.string.template_more)
        tap(SmsR.string.sender_number)
        compose.saveEditor()
        compose.runOnIdle { assertEquals("X{{body}}{{sender_number}}Y", saved?.pattern) }
    }

    @Test
    fun builtInPreviewChangesScenarioAndRejectsUnknownPlaceholders() {
        val draft = draft()
        compose.setContent {
            AppTheme {
                Surface { TemplateEditor(draft, true, {}, { error("invalid template saved") }, {}) }
            }
        }
        compose.onNodeWithText(resource(SmsR.string.sample_body), substring = true).assertExists()
        compose.onNodeWithText("SIM 2", substring = true).assertDoesNotExist()
        tap(SmsR.string.sample_local_sms)
        compose.onNodeWithText("SIM 2 · Nagi Mobile", substring = true).assertExists()
        compose.onNodeWithText("SIM 1 · Sora", substring = true).assertExists()
        compose.onNodeWithText("+1 202••••0198", substring = true).assertExists()
        compose.onNodeWithContentDescription(resource(CoreR.string.save)).assertDoesNotExist()
        tap(R.string.template_from_builtin)
        val editor =
            compose.onNode(hasSetTextAction() and hasText(resource(R.string.template_text)))
        editor.performTextReplacement("{{unknown}}")
        compose.saveEditor()
        compose.onNodeWithText(resource(CoreR.string.template_unknown_variable)).assertExists()
        editor.performTextReplacement("{{receiver_number}}")
        compose.onNodeWithText("+1 202••••0198").assertExists()
        tap(SmsR.string.sample_sms)
        editor.performTextReplacement("{{sender_sim}}")
        compose.onNodeWithText(resource(R.string.template_preview_empty)).assertExists()
    }

    @Test
    fun previewTogglesSpoilersSeparatelyWithoutChangingTheTemplate() {
        val pattern = "||123456|| and ||*7890*||"
        val draft =
            draft(template.id, Settings(templates = listOf(template.copy(pattern = pattern))))
        compose.setContent {
            AppTheme { Surface { TemplateEditor(draft, false, {}, {}, {}) } }
        }
        val preview = compose.onNodeWithText("123456 and 7890").performScrollTo()
        fun image() = preview.captureToImage().asAndroidBitmap()
        val hidden = image()
        preview.performFirstLinkClick()
        val first = image()
        assertFalse(hidden.sameAs(first))
        preview.performFirstLinkClick { it.start > 0 }
        assertFalse(first.sameAs(image()))
        preview.performFirstLinkClick()
        preview.performFirstLinkClick { it.start > 0 }
        assertTrue(hidden.sameAs(image()))
        compose.runOnIdle { assertFalse(draft.changed) }
    }

    @Test
    fun disabledTargetStillProtectsSharedTemplate() {
        val linked = target.copy(enabled = false, templateIds = mapOf("sms" to template.id))
        val draft = draft(template.id, settings.save(linked))
        compose.setContent {
            AppTheme {
                Surface { TemplateEditor(draft, false, {}, {}, { error("used template deleted") }) }
            }
        }
        compose
            .onNodeWithContentDescription(resource(CoreR.string.delete))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText(resource(R.string.template_in_use)).assertIsDisplayed()
        tap(CoreR.string.got_it)
        compose.onNodeWithText(resource(R.string.template_in_use)).assertDoesNotExist()
    }

    @Test
    fun savingScrollsToAnUnresolvedTemplate() {
        val broken = target.copy(templateIds = mapOf(SmsSource.id to "missing"))
        val draft =
            ChannelDraft(
                broken.id,
                broken.config.channel.id,
                settings.copy(channels = listOf(broken)),
                dev.binwalker.anyhato.forward.installed,
            ) {
                resource(it)
            }
        compose.setContent {
            AppTheme {
                Surface(Modifier.height(280.dp)) {
                    ChannelEditor(draft, {}, { error("Saved a broken template reference") }, {})
                }
            }
        }
        val error = compose.onNodeWithText(resource(R.string.template_missing))
        error.assertIsNotDisplayed()
        compose.saveEditor()
        error.assertIsDisplayed()
    }

    @Test
    fun targetDropdownScrollsAndOnlySavesTheChosenTemplateWithTheTarget() {
        val options = (1..35).map { template.copy(id = "t$it", name = "Template $it") }
        val last = options.last()
        val configured = target.copy(templateIds = mapOf("sms" to last.id))
        val draft =
            ChannelDraft(
                target.id,
                target.config.channel.id,
                settings.copy(channels = listOf(configured), templates = options),
                dev.binwalker.anyhato.forward.installed,
            ) {
                resource(it)
            }
        var saved: SavedChannel? = null
        compose.setContent {
            AppTheme { Surface { ChannelEditor(draft, {}, { saved = it }, {}) } }
        }
        val builtin = resource(R.string.template_builtin)
        fun openDropdown() =
            compose
                .onNodeWithText(
                    resource(SmsSource.title) + " · " + resource(R.string.template_selection),
                )
                .performScrollTo()
                .performClick()

        fun option(name: String) = compose.onNode(hasText(name) and isSelectable())
        openDropdown()
        option(last.name).assertIsSelected().assertIsDisplayed()
        option(builtin).assertIsNotDisplayed()
        compose.awaitInputFocus()
        pressBack()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.runOnIdle { assertEquals(configured.templateIds, draft.templateIds) }
        openDropdown()
        val first = options.first()
        option(first.name).performScrollTo().assertIsDisplayed().performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(first.id, draft.templateIds["sms"])
            assertNull(saved)
        }
        compose.saveEditor()
        compose.runOnIdle {
            assertEquals(target.id, saved?.id)
            assertEquals(mapOf("sms" to first.id), saved?.templateIds)
        }
        openDropdown()
        option(first.name).assertIsSelected().assertIsDisplayed()
        option(builtin).performScrollTo().performClick()
        compose.saveEditor()
        compose.runOnIdle { assertEquals(emptyMap<String, String>(), saved?.templateIds) }
    }
}
