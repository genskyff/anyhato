package dev.rin.simhato.ui.screens

import android.app.LocaleManager
import android.os.LocaleList
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.control.NoticeAccess
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.forward.ReceiverDisplay
import dev.rin.simhato.forward.availableChannels
import dev.rin.simhato.source.sms.R as SmsR
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun SettingsScreen(
    state: HomeState,
    channelName: String,
    back: () -> Unit,
    configure: (String?) -> Unit,
    openRules: () -> Unit,
    toggleChannel: (String) -> Unit,
    toggleSender: () -> Unit,
    setReceiverDisplay: (ReceiverDisplay) -> Unit,
    setNoticeMode: (NoticeMode) -> Unit,
    requestNotices: () -> Unit,
    requestSms: () -> Unit,
    requestPhone: () -> Unit,
    recordReceiver: (Boolean) -> Unit,
    deleteLogs: () -> Unit,
    clearAppData: () -> Unit,
    refreshPermissions: () -> Unit,
    openTemplates: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) GuideSheet { guide = false }
    Column(
        Modifier.fillMaxSize().statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageBar(stringResource(R.string.settings), back)
        Column(
            Modifier.widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            SectionLabel(
                stringResource(R.string.targets),
                if (state.routes.isEmpty()) null else stringResource(R.string.add_target),
            ) {
                configure(null)
            }
            if (state.routes.isEmpty()) {
                SettingRow(
                    channelName,
                    stringResource(R.string.not_configured),
                    icon = availableChannels.first().icon,
                    click = { configure(null) },
                ) {
                    Text(stringResource(R.string.open_setup), style = Type.body, color = c.primary)
                }
            }
            state.routes.forEachIndexed { i, target ->
                val name = target.destination.name
                SettingRow(
                    name,
                    target.destination.maskedTarget,
                    i,
                    state.routes.size,
                    target.icon ?: availableChannels.first().icon,
                    { configure(target.id) },
                ) {
                    ForwardSwitch(
                        target.enabled,
                        true,
                        false,
                        { toggleChannel(target.id) },
                        stringResource(R.string.target_switch, name),
                    )
                }
            }
            SectionLabel(stringResource(R.string.preferences))
            SettingRow(
                stringResource(SmsR.string.rules),
                when {
                    state.routes.isEmpty() -> stringResource(R.string.rules_setup)
                    state.rules.isEmpty() -> stringResource(R.string.rules_none)
                    state.routing.activeRules.isEmpty() -> stringResource(R.string.rules_off)
                    else ->
                        stringResource(
                            R.string.rules_count,
                            state.routing.activeRules.size,
                            state.rules.size,
                        )
                },
                size = 4,
                icon = R.drawable.ic_tune,
                click = if (state.routes.isEmpty()) null else openRules,
            )
            SettingRow(
                stringResource(R.string.templates),
                if (state.templates.isEmpty()) stringResource(R.string.template_builtin_hint)
                else stringResource(R.string.template_count, state.templates.size),
                index = 1,
                size = 4,
                icon = R.drawable.ic_sms,
                click = openTemplates,
            )
            SenderDisplayRow(state.showFullSender, toggleSender)
            ReceiverDisplayRow(state, setReceiverDisplay)

            SectionLabel(stringResource(R.string.background))
            NoticeModeRow(state, setNoticeMode)
            SettingRow(
                stringResource(R.string.background_setup),
                stringResource(R.string.help_link),
                index = 1,
                size = 2,
                icon = R.drawable.ic_shield_lock,
                click = { guide = true },
            )
            LanguageSetting()
            PermissionSettings(state, requestSms, requestPhone, requestNotices, refreshPermissions)

            SectionLabel(stringResource(R.string.data_management))
            RecordReceiverRow(state, recordReceiver)
            Spacer(Modifier.height(12.dp))
            CleanupButton(
                R.string.delete_logs,
                R.string.delete_logs_hint,
                CoreR.string.delete,
                c.primary,
                enabled = state.logs.isNotEmpty(),
                onConfirm = deleteLogs,
            )
            Spacer(Modifier.height(8.dp))
            CleanupButton(
                R.string.clear_data,
                R.string.clear_data_hint,
                R.string.clear_and_exit,
                c.error,
                onConfirm = clearAppData,
            )
        }
    }
}

@Composable
private fun CleanupButton(
    label: Int,
    hint: Int,
    action: Int,
    color: Color,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    val title = stringResource(label)
    FilledTonalButton(
        onClick = { confirming = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = color,
            ),
    ) {
        Text(title, style = Type.label)
    }
    if (confirming) {
        Confirm(
            title,
            stringResource(hint),
            stringResource(action),
            { confirming = false },
            destructive = true,
        ) {
            confirming = false
            onConfirm()
        }
    }
}

@Composable
internal fun ChoiceOption(label: String, selected: Boolean, choose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = choose),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Text(label, style = Type.body)
    }
}

private val NoticeMode.label
    get() =
        when (this) {
            NoticeMode.OFF -> R.string.notice_off
            NoticeMode.SHADE_ONLY -> R.string.notice_shade_only
            NoticeMode.WITH_ICON -> R.string.notice_with_icon
        }

@Composable
private fun NoticeModeRow(state: HomeState, change: (NoticeMode) -> Unit) {
    val mode = state.noticeMode
    val title = stringResource(R.string.notice_option)
    val label = stringResource(mode.label)
    val inactive = mode != NoticeMode.OFF && state.noticeAccess != NoticeAccess.ALLOWED
    var prompt by rememberSaveable { mutableStateOf<NoticeMode?>(null) }
    SettingRow(
        title,
        if (inactive) stringResource(R.string.inactive_option, label) else label,
        size = 2,
        icon = R.drawable.ic_dove,
        click = { prompt = mode },
    )
    prompt?.let { next ->
        AppDialog(
            title,
            stringResource(CoreR.string.ok),
            { prompt = null },
            {
                prompt = null
                if (next != mode) change(next)
            },
        ) {
            Column(Modifier.selectableGroup()) {
                NoticeMode.entries.forEach { option ->
                    ChoiceOption(stringResource(option.label), option == next) { prompt = option }
                }
            }
            val hint =
                when (next) {
                    NoticeMode.OFF -> R.string.notice_off_hint
                    NoticeMode.SHADE_ONLY -> R.string.notice_shade_hint
                    NoticeMode.WITH_ICON -> R.string.notice_with_icon_hint
                }
            Hint(stringResource(hint))
            if (
                next != NoticeMode.OFF &&
                    state.noticeAccess != NoticeAccess.ALLOWED &&
                    (state.noticeAccess != NoticeAccess.CHANNEL_BLOCKED || next == mode)
            ) {
                Hint(stringResource(R.string.notice_blocked))
            }
        }
    }
}

@Composable
private fun SenderDisplayRow(full: Boolean, toggle: () -> Unit) {
    val title = stringResource(SmsR.string.sender_number)
    var selection by rememberSaveable { mutableStateOf<Boolean?>(null) }
    SettingRow(
        title,
        stringResource(if (full) R.string.number_full else R.string.number_masked),
        index = 2,
        size = 4,
        icon = CoreR.drawable.ic_lock,
        click = { selection = full },
    )
    selection?.let { next ->
        AppDialog(
            title,
            stringResource(CoreR.string.ok),
            { selection = null },
            {
                selection = null
                if (full != next) toggle()
            },
        ) {
            Column(Modifier.selectableGroup()) {
                ChoiceOption(stringResource(R.string.number_masked), !next) { selection = false }
                ChoiceOption(stringResource(R.string.number_full), next) { selection = true }
            }
            Hint(stringResource(if (next) R.string.consent_full else R.string.consent_mask))
        }
    }
}

private val ReceiverDisplay.label
    get() =
        when (this) {
            ReceiverDisplay.HIDDEN -> R.string.number_hidden
            ReceiverDisplay.MASKED -> R.string.number_masked
            ReceiverDisplay.FULL -> R.string.number_full
        }

private val HomeState.hasNumberPermissions
    get() = access.phone && numberAccess

@Composable
internal fun HomeState.receiverNumberHint(display: ReceiverDisplay): String {
    val description =
        when (display) {
            ReceiverDisplay.HIDDEN -> return stringResource(SmsR.string.receiver_hidden_hint)
            ReceiverDisplay.MASKED -> stringResource(R.string.receiver_consent_mask)
            ReceiverDisplay.FULL -> stringResource(R.string.receiver_consent_full)
        }
    return if (hasNumberPermissions) description
    else stringResource(R.string.receiver_pending, description)
}

@Composable
private fun ReceiverDisplayRow(state: HomeState, change: (ReceiverDisplay) -> Unit) {
    val display = state.receiverDisplay
    val inactive = display != ReceiverDisplay.HIDDEN && !state.hasNumberPermissions
    var prompt by rememberSaveable { mutableStateOf<ReceiverDisplay?>(null) }
    val title = stringResource(SmsR.string.receiving_number)
    val label = stringResource(display.label)
    SettingRow(
        title,
        if (inactive) stringResource(R.string.inactive_option, label) else label,
        index = 3,
        size = 4,
        icon = R.drawable.ic_sim_card,
        click = { prompt = display },
    )
    prompt?.let { next ->
        AppDialog(
            title,
            stringResource(CoreR.string.ok),
            { prompt = null },
            {
                prompt = null
                if (next != display) change(next)
            },
        ) {
            Column(Modifier.selectableGroup()) {
                ReceiverDisplay.entries.forEach { option ->
                    ChoiceOption(stringResource(option.label), option == next) { prompt = option }
                }
            }
            Hint(state.receiverNumberHint(next))
        }
    }
}

@Composable
private fun RecordReceiverRow(state: HomeState, change: (Boolean) -> Unit) {
    val title = stringResource(R.string.record_receiver)
    val description =
        if (state.recordReceiver && !state.hasNumberPermissions) {
            val missing =
                when {
                    !state.access.phone && !state.numberAccess -> R.string.number_needs_both
                    !state.access.phone -> R.string.number_needs_sim
                    else -> R.string.number_needs_read
                }
            stringResource(R.string.number_inactive, stringResource(missing))
        } else stringResource(R.string.record_receiver_hint)
    SettingRow(title, description, icon = R.drawable.ic_sim_card) {
        ForwardSwitch(state.recordReceiver, true, false, { change(!state.recordReceiver) }, title)
    }
}

@Composable
private fun LanguageSetting() {
    val manager = checkNotNull(LocalContext.current.getSystemService(LocaleManager::class.java))
    // 从自动切到相同语言时，系统可能不分发配置变化。
    var locales by
        remember(LocalConfiguration.current.locales) { mutableStateOf(manager.applicationLocales) }
    val locale = locales.takeUnless { it.isEmpty }?.get(0)
    val tag =
        when {
            locale == null -> ""
            locale.language == "zh" && (locale.script == "Hant" || locale.country == "TW") ->
                "zh-TW"
            else -> locale.language
        }
    SectionLabel(stringResource(R.string.language))
    val options =
        listOf(
            "" to stringResource(R.string.system_language),
            "zh" to "简体中文",
            "zh-TW" to "繁體中文",
            "en" to "English",
            "ja" to "日本語",
        )
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.chunked(3).forEach { group ->
            ChoiceGroup(group.map { it.second }) { index, label, modifier ->
                val code = group[index].first
                CompactChoice(
                    label,
                    tag == code,
                    modifier,
                    first = code.isEmpty(),
                    last = code == "ja",
                    inset = 0.dp,
                ) {
                    if (tag != code) {
                        val selection = LocaleList.forLanguageTags(code)
                        manager.applicationLocales = selection
                        locales = selection
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingRow(
    title: String,
    subtitle: String,
    index: Int = 0,
    size: Int = 1,
    icon: Int,
    click: (() -> Unit)? = null,
    disabledReason: String? = null,
    end: @Composable (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val top = if (index == 0) 12.dp else 4.dp
    val bottom = if (index == size - 1) 12.dp else 4.dp
    if (index != 0) Spacer(Modifier.height(2.dp))
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(c.surfaceContainer)
            .then(
                when {
                    disabledReason != null ->
                        Modifier.clickable(role = Role.Button, onClickLabel = disabledReason) {
                            Toast.makeText(context, disabledReason, Toast.LENGTH_SHORT).show()
                        }
                    click != null -> Modifier.clickable(role = Role.Button, onClick = click)
                    else -> Modifier
                },
            )
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .then(if (disabledReason == null) Modifier else Modifier.alpha(.68f))
                .heightIn(min = 72.dp)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Symbol(icon, 24, c.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.heading.copy(lineBreak = Type.shortText.lineBreak))
                Text(
                    subtitle,
                    modifier = Modifier.fillMaxWidth(),
                    style = Type.description.digits,
                    color = c.onSurfaceVariant,
                )
            }
            if (click != null) Symbol(CoreR.drawable.ic_chevron_right, 20, c.onSurfaceVariant)
        }
        end?.invoke()
    }
}
