package dev.rin.simhato

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.test.platform.app.InstrumentationRegistry
import dev.rin.simhato.channel.ChannelDraft
import dev.rin.simhato.channel.ChannelEditor
import dev.rin.simhato.channel.SavedChannel
import dev.rin.simhato.channel.telegram.TelegramConfig
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.data.Settings
import dev.rin.simhato.forward.MessageTemplate
import dev.rin.simhato.forward.SmsSource
import dev.rin.simhato.source.sms.R as SmsR
import dev.rin.simhato.ui.screens.TemplateEditor
import dev.rin.simhato.ui.theme.AppTheme
import dev.rin.simhato.viewmodel.TemplateDraft
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TemplateScreenTest {
    @get:Rule val compose = createComposeRule()
    private val template = MessageTemplate("template", "sms", "Short", "{{body}}")
    private val target =
        SavedChannel("a", "Test", TelegramConfig("123456789:" + "X".repeat(35), "123454321"))
    private val settings = Settings(channels = listOf(target), templates = listOf(template))

    private fun draft(id: String? = null, state: Settings = settings) =
        TemplateDraft(
            SmsSource,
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
        tap(CoreR.string.save)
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
        compose.onNodeWithText("0198", substring = true).assertDoesNotExist()
        tap(R.string.template_from_builtin)
        val editor =
            compose.onNode(hasSetTextAction() and hasText(resource(R.string.template_text)))
        editor.performTextReplacement("{{unknown}}")
        tap(CoreR.string.save)
        compose.onNodeWithText(resource(CoreR.string.template_unknown_variable)).assertExists()
        editor.performTextReplacement("{{receiver_number}}")
        compose.onNodeWithText(resource(R.string.template_preview_empty)).assertExists()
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
        tap(CoreR.string.delete)
        compose.onNodeWithText(resource(R.string.template_in_use)).assertIsDisplayed()
        tap(CoreR.string.got_it)
        compose.onNodeWithText(resource(R.string.template_in_use)).assertDoesNotExist()
    }

    @Test
    fun targetPickerCommitsOnlyConfirmedChoiceAndCanResetToBuiltIn() {
        val draft =
            ChannelDraft(
                target.id,
                target.config.channel.id,
                settings,
                dev.rin.simhato.forward.installed,
            ) {
                resource(it)
            }
        var saved: SavedChannel? = null
        compose.setContent {
            AppTheme { Surface { ChannelEditor(draft, {}, { saved = it }, {}) } }
        }
        fun selectShort() {
            tap(R.string.template_selection)
            compose
                .onNode(hasText(template.name) and isSelectable())
                .performScrollTo()
                .performClick()
        }
        selectShort()
        tap(CoreR.string.cancel)
        compose.runOnIdle { assertTrue(draft.templateIds.isEmpty()) }
        selectShort()
        tap(CoreR.string.ok)
        tap(CoreR.string.save)
        compose.runOnIdle {
            assertEquals(target.id, saved?.id)
            assertEquals(mapOf("sms" to template.id), saved?.templateIds)
        }
        tap(R.string.template_selection)
        compose
            .onNode(hasText(resource(R.string.template_builtin)) and isSelectable())
            .performScrollTo()
            .performClick()
        tap(CoreR.string.ok)
        tap(CoreR.string.save)
        compose.runOnIdle { assertEquals(emptyMap<String, String>(), saved?.templateIds) }
    }
}
