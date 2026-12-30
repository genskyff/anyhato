package dev.binwalker.anyhato

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawn
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.binwalker.anyhato.channel.ChannelDraft
import dev.binwalker.anyhato.channel.ChannelEditor
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.data.SettingsFailure
import dev.binwalker.anyhato.forward.SourceUi
import dev.binwalker.anyhato.ui.AppDialog
import dev.binwalker.anyhato.ui.Confirm
import dev.binwalker.anyhato.ui.screens.AboutScreen
import dev.binwalker.anyhato.ui.screens.DataManagementScreen
import dev.binwalker.anyhato.ui.screens.HomeScreen
import dev.binwalker.anyhato.ui.screens.PermissionSettings
import dev.binwalker.anyhato.ui.screens.SettingRow
import dev.binwalker.anyhato.ui.screens.SettingsScreen
import dev.binwalker.anyhato.ui.screens.TemplateEditor
import dev.binwalker.anyhato.ui.screens.TemplatesScreen
import dev.binwalker.anyhato.ui.screens.rememberSettingsGrant
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.HomeState
import dev.binwalker.anyhato.viewmodel.HomeViewModel
import dev.binwalker.anyhato.viewmodel.TemplateDraft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable internal data object Home : NavKey

@Serializable internal data class ForwardPaths(val sourceId: String) : NavKey

@Serializable internal data object Preferences : NavKey

@Serializable internal data object Permissions : NavKey

@Serializable internal data object DataManagement : NavKey

@Serializable internal data object About : NavKey

@Serializable internal data class Channel(val id: String?, val type: String) : NavKey

@Serializable internal data object Templates : NavKey

@Serializable
internal data class EditTemplate(
    val sourceId: String,
    val channelType: String,
    val id: String?,
    val previewOnly: Boolean,
) : NavKey

@Serializable internal data class Rules(val sourceId: String) : NavKey

@Serializable internal data class EditRule(val sourceId: String, val id: String?) : NavKey

@Composable
internal fun AnyHatoApp() {
    val activity = LocalActivity.current as ComponentActivity
    val model = viewModel { HomeViewModel((activity.application as AnyHato).controls) }
    AnyHatoContent(model, activity)
}

@Composable
internal fun AnyHatoContent(model: HomeViewModel, activity: ComponentActivity) {
    val state = model.state.collectAsStateWithLifecycle().value ?: return
    ReportDrawn()
    val c = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = c.surface, contentColor = c.onSurface) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refresh() }
        val notices = notificationPermission(activity, state, model)
        AppNavigation(state, model, notices)
    }
}

private val easing = CubicBezierEasing(.2f, 0f, 0f, 1f)

private fun slide(forward: Boolean): ContentTransform {
    val direction = if (forward) 1 else -1
    val enter =
        slideInHorizontally(tween(320, easing = easing)) { direction * it / 6 } + fadeIn(tween(200))
    val exit =
        slideOutHorizontally(tween(320, easing = easing)) { -direction * it / 12 } +
            fadeOut(tween(200))
    return enter togetherWith exit
}

@Composable
internal fun SourceUi.RuleList(
    back: () -> Unit,
    edit: (String?) -> Unit,
    toggle: (String, Boolean) -> Unit,
) {
    val last = state.rules.singleOrNull { it.enabled && state.source.sendAllWithoutRules }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    if (last != null && pending == last.id) {
        Confirm(
            stringResource(R.string.last_rule_title, last.name),
            stringResource(R.string.last_rule_warning, stringResource(state.source.title)),
            stringResource(R.string.turn_off_rule),
            { pending = null },
            destructive = true,
        ) {
            pending = null
            toggle(last.id, true)
        }
    }
    Rules(back, edit) { id ->
        if (id == last?.id) pending = id else toggle(id, false)
    }
}

@Composable
private fun AppNavigation(
    state: HomeState,
    model: HomeViewModel,
    requestNotices: () -> Unit,
) {
    val stack = rememberNavBackStack(Home)
    val actions =
        remember(model) { state.registry.sources.keys.associateWith { model.actions(it) } }
    val grants = mutableMapOf<String, () -> Unit>()
    for (source in state.sources) {
        val id = source.state.source.id
        grants[id] = key(id) { source.rememberGrant(actions.getValue(id)) }
    }
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var snack by remember { mutableStateOf<Int?>(null) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, model) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.problems.collect { snack = it }
        }
    }
    LaunchedEffect(snack) {
        if (snack != null) {
            delay(2600)
            snack = null
        }
    }
    // SQLite can reuse deleted row IDs, invalidating earlier body search results
    var logGeneration by rememberSaveable { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val types = state.registry.channels.values
    val configure: (String?) -> Unit = { id ->
        val type =
            if (id == null) types.singleOrNull()?.id
            else state.routes.find { it.id == id }?.channelType
        if (stack.lastOrNull() !is Channel) {
            if (type != null) stack.add(Channel(id, type)) else if (id == null) choosing = true
        }
    }
    val requestSource =
        rememberSettingsGrant(state, configure, { model.accept(it, true, false) }, grants)
    if (choosing) {
        AppDialog(
            stringResource(CoreR.string.add_target),
            stringResource(dev.binwalker.anyhato.core.R.string.cancel),
            { choosing = false },
            null,
        ) {
            types.forEachIndexed { index, channel ->
                SettingRow(
                    stringResource(channel.title),
                    stringResource(R.string.open_setup),
                    index,
                    types.size,
                    channel.icon,
                    {
                        choosing = false
                        stack.add(Channel(null, channel.id))
                    },
                )
            }
        }
    }
    val back: () -> Unit = {
        if (!saving && stack.size > 1) {
            when (stack.removeAt(stack.lastIndex)) {
                is Channel,
                is EditTemplate,
                is EditRule -> model.discardDraft()
            }
        }
    }
    fun backFrom(page: NavKey) {
        if (stack.lastOrNull() == page) back()
    }

    fun navigate(from: NavKey, to: NavKey) {
        if (stack.lastOrNull() == from) stack.add(to)
    }

    fun commit(key: NavKey, success: Int, operation: suspend () -> Unit) {
        if (saving || stack.lastOrNull() != key) return
        saving = true
        scope.launch {
            try {
                operation()
                saving = false
                backFrom(key)
                snack = success
            } catch (e: SettingsFailure) {
                snack = e.reason
            } finally {
                saving = false
            }
        }
    }
    Box(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        NavDisplay(
            backStack = stack,
            onBack = back,
            transitionSpec = { slide(true) },
            popTransitionSpec = { slide(false) },
            entryProvider =
                entryProvider {
                    entry<Home> {
                        key(logGeneration) {
                            HomeScreen(
                                state,
                                settings = { navigate(Home, Preferences) },
                                configure = configure,
                                grant = { grants.getValue(it)() },
                                paths = { navigate(Home, ForwardPaths(it)) },
                                enable = model::setEnabled,
                                accept = { model.accept(it, true, true) },
                            )
                        }
                    }
                    entry<ForwardPaths> { key ->
                        state
                            .source(key.sourceId)
                            .Paths(
                                back = { backFrom(key) },
                                edit = { id ->
                                    navigate(
                                        key,
                                        if (id == null) Rules(key.sourceId)
                                        else EditRule(key.sourceId, id),
                                    )
                                },
                                configure = configure,
                            )
                    }
                    entry<Preferences> {
                        SettingsScreen(
                            state,
                            back = { backFrom(Preferences) },
                            configure = configure,
                            openRules = { navigate(Preferences, Rules(it)) },
                            openTemplates = { navigate(Preferences, Templates) },
                            openPermissions = { navigate(Preferences, Permissions) },
                            openData = { navigate(Preferences, DataManagement) },
                            openAbout = { navigate(Preferences, About) },
                            toggleChannel = model::toggleChannel,
                            setSource = { id, active ->
                                if (active) requestSource(id) else model.accept(id, false, false)
                            },
                            setNoticeMode = model::setNoticeMode,
                            actions = actions,
                        )
                    }
                    entry<Permissions> {
                        PermissionSettings(
                            state,
                            back = { backFrom(Permissions) },
                            grant = requestSource,
                            actions = actions,
                            requestNotices = requestNotices,
                        )
                    }
                    entry<About> { AboutScreen(back = { backFrom(About) }) }
                    entry<DataManagement> {
                        DataManagementScreen(
                            state,
                            back = { backFrom(DataManagement) },
                            actions = actions,
                            deleteLogs = {
                                scope.launch {
                                    if (model.deleteLogs()) {
                                        logGeneration++
                                        snack = R.string.logs_deleted
                                    } else snack = R.string.delete_logs_failed
                                }
                            },
                            clearAppData = {
                                if (!model.clearAppData()) snack = R.string.clear_data_failed
                            },
                        )
                    }
                    entry<Channel> { key ->
                        val draft by
                            produceState<ChannelDraft?>(null, key) {
                                value = model.editChannel(key.id, key.type)
                            }
                        draft?.let {
                            ChannelEditor(
                                it,
                                back = { backFrom(key) },
                                save = { credentials ->
                                    commit(key, R.string.saved) { model.save(credentials) }
                                },
                                delete = {
                                    key.id?.let { id ->
                                        commit(key, R.string.target_deleted) {
                                            model.deleteChannel(id)
                                        }
                                    }
                                },
                            )
                        }
                    }
                    entry<Templates> {
                        TemplatesScreen(state, back = { backFrom(Templates) }) {
                            source,
                            channel,
                            id,
                            previewOnly ->
                            navigate(
                                Templates,
                                EditTemplate(source.id, channel.id, id, previewOnly),
                            )
                        }
                    }
                    entry<EditTemplate> { key ->
                        val draft by
                            produceState<TemplateDraft?>(null, key) {
                                value = model.editTemplate(key.sourceId, key.channelType, key.id)
                            }
                        draft?.let {
                            TemplateEditor(
                                it,
                                previewOnly = key.previewOnly,
                                back = { backFrom(key) },
                                save = { template ->
                                    commit(key, R.string.template_saved) { model.save(template) }
                                },
                                delete = { id ->
                                    commit(key, R.string.template_deleted) {
                                        model.deleteTemplate(id)
                                    }
                                },
                            )
                        }
                    }
                    entry<Rules> { key ->
                        state
                            .source(key.sourceId)
                            .RuleList(
                                back = { backFrom(key) },
                                edit = { id -> navigate(key, EditRule(key.sourceId, id)) },
                                toggle = { id, confirmed ->
                                    model.toggleRule(key.sourceId, id, confirmed)
                                },
                            )
                    }
                    entry<EditRule> { key ->
                        val ui = state.source(key.sourceId)
                        val form = remember(key) { model.editRule(key.id, ui) }
                        form.Content(
                            ui,
                            back = { backFrom(key) },
                            save = { rule ->
                                require(
                                    rule.source.id == key.sourceId &&
                                        (key.id == null || rule.id == key.id),
                                )
                                commit(key, R.string.rule_saved) { model.save(rule) }
                            },
                            delete = {
                                key.id?.let { id ->
                                    commit(key, R.string.rule_deleted) {
                                        model.deleteRule(key.sourceId, id)
                                    }
                                }
                            },
                        )
                    }
                },
        )
        AnimatedContent(
            snack,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            contentAlignment = Alignment.BottomCenter,
            transitionSpec = {
                ((fadeIn(tween(200)) + slideInVertically(tween(280)) { it / 4 }) togetherWith
                        fadeOut(tween(180)))
                    .using(null)
            },
        ) { text ->
            if (text != null)
                Box(
                    Modifier.widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .background(c.inverseSurface, RoundedCornerShape(12.dp))
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(stringResource(text), style = Type.body, color = c.inverseOnSurface)
                }
        }
    }
}
