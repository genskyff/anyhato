package dev.rin.simhato.ui.screens

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.control.NoticeAccess
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.forward.SourceActions
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun SettingsScreen(
    state: HomeState,
    back: () -> Unit,
    configure: (String?) -> Unit,
    openRules: (String) -> Unit,
    toggleChannel: (String) -> Unit,
    setSource: (String, Boolean) -> Unit,
    setNoticeMode: (NoticeMode) -> Unit,
    requestNotices: () -> Unit,
    grants: Map<String, () -> Unit>,
    actions: Map<String, SourceActions>,
    deleteLogs: () -> Unit,
    clearAppData: () -> Unit,
    openTemplates: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) GuideSheet(state.registry.sources.values.mapNotNull { it.guide }) { guide = false }
    val only = state.registry.channels.values.singleOrNull()
    var consentId by rememberSaveable { mutableStateOf<String?>(null) }
    consentId?.let { id ->
        ConsentDialog(state.source(id), { consentId = null }, agreeOnly = !state.enabled) {
            consentId = null
            setSource(id, true)
        }
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageBar(stringResource(CoreR.string.settings), back)
        Column(
            Modifier.widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            SectionLabel(
                stringResource(CoreR.string.targets),
                if (state.routes.isEmpty()) null else stringResource(CoreR.string.add_target),
            ) {
                configure(null)
            }
            if (state.routes.isEmpty()) {
                SettingRow(
                    stringResource(only?.title ?: CoreR.string.add_target),
                    stringResource(CoreR.string.not_configured),
                    icon = only?.icon ?: R.drawable.ic_dove,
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
                    target.icon ?: R.drawable.ic_dove,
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
            state.sources.forEach { ui ->
                val page = ui.state
                val source = page.source
                val id = source.id
                key(id) {
                    if (state.multi) {
                        SettingRow(
                            stringResource(source.title),
                            stringResource(
                                if (page.agreed) state.summaryFor(ui).detail
                                else R.string.inactive_source,
                            ),
                            icon = source.icon,
                        ) {
                            ForwardSwitch(
                                page.agreed,
                                state.routes.isNotEmpty(),
                                false,
                                {
                                    when {
                                        page.agreed -> setSource(id, false)
                                        !page.granted -> grants.getValue(id)()
                                        else -> consentId = id
                                    }
                                },
                                stringResource(source.title),
                            )
                        }
                    }
                    val active = page.rules.count { it.enabled }
                    val title = stringResource(CoreR.string.rules)
                    SettingRow(
                        if (state.multi) stringResource(source.title) + " · " + title else title,
                        when {
                            state.routes.isEmpty() -> stringResource(R.string.rules_setup)
                            active > 0 ->
                                stringResource(R.string.rules_count, active, page.rules.size)
                            !source.sendAllWithoutRules -> stringResource(CoreR.string.needs_rules)
                            page.rules.isEmpty() -> stringResource(R.string.rules_none)
                            else -> stringResource(R.string.rules_off)
                        },
                        size = if (state.multi) 1 else 2,
                        icon = CoreR.drawable.ic_tune,
                        click = if (state.routes.isEmpty()) null else ({ openRules(id) }),
                    )
                    if (state.multi) ui.Preferences(actions.getValue(id).change)
                }
            }
            SettingRow(
                stringResource(R.string.templates),
                if (state.templates.isEmpty()) stringResource(R.string.template_builtin_hint)
                else stringResource(R.string.template_count, state.templates.size),
                index = if (state.multi) 0 else 1,
                size = if (state.multi) 1 else 2,
                icon = state.registry.sources.values.singleOrNull()?.icon ?: CoreR.drawable.ic_tune,
                click = openTemplates,
            )
            if (!state.multi)
                state.sources.single().let {
                    it.Preferences(actions.getValue(it.state.source.id).change)
                }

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
            PermissionSettings(state, grants, actions, requestNotices)

            SectionLabel(stringResource(R.string.data_management))
            state.sources.forEach { ui ->
                key(ui.state.source.id) {
                    ui.LogOptions(actions.getValue(ui.state.source.id).change)
                }
            }
            Spacer(Modifier.height(12.dp))
            CleanupButton(
                R.string.delete_logs,
                R.string.delete_logs_hint,
                CoreR.string.delete,
                c.primary,
                enabled = state.hasLogs,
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
        if (inactive) stringResource(CoreR.string.inactive_option, label) else label,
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
