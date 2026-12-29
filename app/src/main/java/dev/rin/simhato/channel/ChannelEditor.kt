package dev.rin.simhato.channel

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.channel.telegram.TelegramConfig
import dev.rin.simhato.channel.telegram.TelegramDraft
import dev.rin.simhato.data.Settings
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import java.util.UUID

internal interface ChannelForm {
    val title: String

    @Composable fun HelpButton()

    @Composable fun Fields(submit: () -> Unit)

    fun read(focus: Boolean, duplicate: (ChannelConfig) -> Boolean): ChannelConfig?
}

internal class ChannelDraft(id: String?, val settings: Settings) {
    val original = id?.let { key -> settings.channels.find { it.id == key } }
    private val key = original?.id ?: UUID.randomUUID().toString()
    val form: ChannelForm =
        when (val config = original?.config) {
            null,
            is TelegramConfig -> TelegramDraft(config)
            else -> error("Missing channel form")
        }
    private val defaultName =
        generateSequence(1) { it + 1 }
            .map {
                if (it == 1) form.title else form.title + " " + it
            }
            .first { candidate -> settings.channels.none { it.name == candidate } }
    var name by mutableStateOf(original?.name ?: defaultName)
    val nameFocus = FocusRequester()
    var problem by mutableStateOf<Int?>(null)

    fun read(): SavedChannel? {
        val trimmed = name.trim()
        problem = settings.nameProblem(key, trimmed)
        val config =
            form.read(focus = problem == null) { next ->
                settings.channels.any { it.id != key && it.config.sameTarget(next) }
            }
        if (problem != null) {
            nameFocus.requestFocus()
            return null
        }
        return config?.let { SavedChannel(key, trimmed, it, original?.enabled ?: true) }
    }
}

@Composable
internal fun ChannelEditor(
    draft: ChannelDraft,
    back: () -> Unit,
    save: (SavedChannel) -> Unit,
    delete: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var deleting by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<SavedChannel?>(null) }
    fun submit() {
        val channel = draft.read() ?: return
        focus.clearFocus()
        val original = draft.original
        if (
            draft.settings.agreed &&
                (original == null || !original.config.sameTarget(channel.config))
        ) {
            pending = channel
        } else save(channel)
    }
    EditorPage(draft.form.title, back, action = { draft.form.HelpButton() }) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = {
                draft.name = it
                draft.problem = null
            },
            label = {
                Text(stringResource(R.string.required_field, stringResource(R.string.target_name)))
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            isError = draft.problem != null,
            supportingText = draft.problem?.let { problem -> { Text(stringResource(problem)) } },
            textStyle = Type.row,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(draft.nameFocus),
        )
        Spacer(Modifier.height(20.dp))
        draft.form.Fields(::submit)
        Action(
            stringResource(R.string.save),
            ::submit,
            Modifier.fillMaxWidth().padding(top = 20.dp),
            large = true,
        )
        if (draft.original != null) DeleteAction { deleting = true }
    }
    pending?.let { channel ->
        val summary = channel.name + " · " + channel.route.destination.maskedTarget
        Confirm(
            stringResource(R.string.confirm_target),
            summary + "\n\n" + stringResource(R.string.confirm_target_hint),
            stringResource(R.string.confirm_save),
            { pending = null },
        ) {
            pending = null
            save(channel)
        }
    }
    if (deleting) {
        val used = draft.settings.rules.filter { draft.original?.id in it.targets }
        if (used.isEmpty()) {
            Confirm(
                stringResource(R.string.delete_target_title),
                stringResource(R.string.delete_target_hint, draft.original?.name.orEmpty()),
                stringResource(R.string.delete),
                { deleting = false },
                true,
            ) {
                deleting = false
                delete()
            }
        } else {
            Confirm(
                stringResource(R.string.target_used),
                stringResource(R.string.target_used_hint) +
                    "\n\n" +
                    used.joinToString(", ") { it.name },
                stringResource(R.string.got_it),
                { deleting = false },
            )
        }
    }
}
