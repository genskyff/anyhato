package dev.binwalker.anyhato.channel.telegram

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.net.Uri
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.binwalker.anyhato.channel.ChannelConfig
import dev.binwalker.anyhato.channel.ChannelForm
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.ui.AppDialog
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.SymbolButton
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.ui.theme.digits
import kotlinx.coroutines.delay

// Keep credentials in the ViewModel and out of saved activity state
internal class TelegramDraft(config: TelegramConfig?) : ChannelForm {
    private var help by mutableStateOf(false)
    private val token = TextFieldState(config?.token.orEmpty())
    private val chat = TextFieldState(config?.chatId.orEmpty())
    private var tokenProblem by mutableStateOf<Int?>(null)
    private var chatProblem by mutableStateOf<Int?>(null)
    private val tokenFocus = FocusRequester()
    private val chatFocus = FocusRequester()

    override fun read(focus: Boolean, duplicate: (ChannelConfig) -> Boolean): ChannelConfig? {
        tokenProblem = tokenError(token.text.toString())
        chatProblem = chatError(chat.text.toString())
        if (tokenProblem == null && chatProblem == null) {
            val config = TelegramConfig(token.text.toString().trim(), chat.text.toString().trim())
            if (!duplicate(config)) return config
            chatProblem = CoreR.string.target_duplicate
        }
        if (focus) {
            if (tokenProblem != null) tokenFocus.requestFocus() else chatFocus.requestFocus()
        }
        return null
    }

    @Composable
    override fun HelpButton() {
        val focus = LocalFocusManager.current
        TextButton(
            onClick = {
                focus.clearFocus()
                help = true
            },
        ) {
            Text(stringResource(R.string.bot_help), style = Type.label)
        }
        if (help) Instructions(token) { help = false }
    }

    @Composable
    override fun Fields(submit: () -> Unit) {
        val c = MaterialTheme.colorScheme
        var reveal by remember(help) { mutableStateOf(false) }
        LaunchedEffect(token.text) {
            tokenProblem = null
            if (chatProblem == CoreR.string.target_duplicate) chatProblem = null
        }
        LaunchedEffect(chat.text) { chatProblem = null }
        LaunchedEffect(reveal) {
            if (reveal) {
                delay(8000)
                reveal = false
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { reveal = false }
        Field(
            "Bot Token",
            token,
            tokenFocus,
            ImeAction.Next,
            { chatFocus.requestFocus() },
            tokenProblem?.let { stringResource(it) },
            if (reveal) stringResource(R.string.token_visible)
            else stringResource(R.string.token_sample),
            reveal = reveal,
            peek = { reveal = !reveal },
        )
        Row(
            Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Symbol(CoreR.drawable.ic_lock, 16, c.onSurfaceVariant)
            Text(
                stringResource(R.string.token_privacy),
                style = Type.note,
                color = c.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        Field(
            "Chat ID",
            chat,
            chatFocus,
            ImeAction.Done,
            submit,
            chatProblem?.let { stringResource(it) },
            stringResource(R.string.chat_hint),
        )
    }
}

private const val UPDATES_URL = "https://api.telegram.org/bot<token>/getUpdates"

fun telegramUpdatesClip(token: String): ClipData {
    val value = token.trim()
    val url =
        if (value.isEmpty()) UPDATES_URL else UPDATES_URL.replace("<token>", Uri.encode(value, ":"))
    return ClipData.newPlainText("Telegram Bot API", url).apply {
        description.extras =
            PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
    }
}

@Composable
private fun Instructions(token: TextFieldState, close: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val copyHint = stringResource(R.string.bot_copy)
    var feedback by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(5000)
            feedback = null
        }
    }
    AppDialog(
        stringResource(R.string.bot_help_title),
        stringResource(CoreR.string.got_it),
        close,
        null,
    ) {
        listOf(R.string.bot_step1, R.string.bot_step2, R.string.bot_step3).forEachIndexed { i, id ->
            Row(
                Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text((i + 1).toString(), style = Type.label.digits, color = c.primary)
                Column {
                    Text(stringResource(id), style = Type.body, color = c.onSurfaceVariant)
                    if (i == 0)
                        Text(
                            "/newbot",
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            style = Type.label,
                            softWrap = false,
                        )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceContainer)
                .combinedClickable(
                    onClick = { Toast.makeText(context, copyHint, Toast.LENGTH_SHORT).show() },
                    onLongClickLabel = copyHint,
                    onLongClick = {
                        val clipboard =
                            checkNotNull(context.getSystemService(ClipboardManager::class.java))
                        feedback =
                            try {
                                clipboard.setPrimaryClip(telegramUpdatesClip(token.text.toString()))
                                R.string.bot_copied
                            } catch (_: SecurityException) {
                                R.string.bot_copy_failed
                            }
                    },
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(UPDATES_URL, style = Type.body, color = c.primary)
            Text(
                stringResource(feedback ?: R.string.bot_copy),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.note,
                color =
                    when (feedback) {
                        R.string.bot_copy_failed -> c.error
                        R.string.bot_copied -> c.primary
                        else -> c.onSurfaceVariant
                    },
            )
        }
        Text(
            stringResource(
                if (token.text.isBlank()) R.string.bot_placeholder else R.string.bot_sensitive,
            ),
            Modifier.padding(top = 10.dp),
            style = Type.note,
            color = c.onSurfaceVariant,
        )
    }
}

@Composable
private fun Field(
    label: String,
    state: TextFieldState,
    request: FocusRequester,
    imeAction: ImeAction,
    submit: () -> Unit,
    problem: String?,
    hint: String,
    reveal: Boolean = false,
    peek: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val secret = peek != null
    val line =
        when {
            problem != null -> c.error
            focused -> c.primary
            else -> c.outline
        }
    val help = if (problem != null) c.error else c.onSurfaceVariant
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .border(
                    if (focused || problem != null) 2.dp else 1.dp,
                    line,
                    RoundedCornerShape(12.dp),
                )
                .padding(start = 16.dp, end = if (secret) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val modifier =
                Modifier.weight(1f)
                    .focusRequester(request)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics {
                        contentDescription = label
                        if (problem != null) error(problem)
                    }
                    .onPreviewKeyEvent {
                        if (
                            it.type == KeyEventType.KeyDown &&
                                (it.key == Key.Enter || it.key == Key.NumPadEnter)
                        ) {
                            submit()
                            true
                        } else false
                    }
            val keyboard =
                KeyboardOptions(
                    keyboardType = if (secret) KeyboardType.Password else KeyboardType.Ascii,
                    autoCorrectEnabled = false,
                    imeAction = imeAction,
                )
            val decorator =
                androidx.compose.foundation.text.input.TextFieldDecorator { inner ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        inner()
                    }
                }
            if (secret) {
                BasicSecureTextField(
                    state = state,
                    modifier = modifier,
                    textStyle = Type.row.copy(color = c.onSurface),
                    keyboardOptions = keyboard,
                    onKeyboardAction = { submit() },
                    textObfuscationMode =
                        if (reveal) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                    cursorBrush = SolidColor(line),
                    decorator = decorator,
                )
            } else {
                BasicTextField(
                    state = state,
                    modifier = modifier,
                    textStyle = Type.row.digits.copy(color = c.onSurface),
                    keyboardOptions = keyboard,
                    onKeyboardAction = { submit() },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    cursorBrush = SolidColor(line),
                    decorator = decorator,
                )
            }
            if (peek != null)
                SymbolButton(
                    if (reveal) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                    if (reveal) stringResource(R.string.hide_token)
                    else stringResource(R.string.show_token),
                    peek,
                    tint = c.onSurfaceVariant,
                )
        }
        Text(
            stringResource(CoreR.string.required_field, label),
            Modifier.padding(start = 12.dp)
                .offset { IntOffset(0, -8.sp.roundToPx()) }
                .background(c.surface)
                .padding(horizontal = 4.dp),
            style = Type.caption,
            color = if (focused || problem != null) line else help,
        )
    }
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (problem != null) Symbol(CoreR.drawable.ic_error_fill, 16, c.error)
        Text(problem ?: hint, style = Type.note, color = help)
    }
}
