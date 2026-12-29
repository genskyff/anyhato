package dev.rin.simhato

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.rin.simhato.channel.ChannelDraft
import dev.rin.simhato.channel.ChannelEditor
import dev.rin.simhato.data.SettingsFailure
import dev.rin.simhato.forward.Status
import dev.rin.simhato.forward.availableChannels
import dev.rin.simhato.ui.screens.ForwardPathsScreen
import dev.rin.simhato.ui.screens.HomeScreen
import dev.rin.simhato.ui.screens.RuleEditor
import dev.rin.simhato.ui.screens.RulesScreen
import dev.rin.simhato.ui.screens.SettingsScreen
import dev.rin.simhato.ui.screens.TemplateEditor
import dev.rin.simhato.ui.screens.TemplatesScreen
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.HomeState
import dev.rin.simhato.viewmodel.HomeViewModel
import dev.rin.simhato.viewmodel.TemplateDraft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable internal data object Home : NavKey

@Serializable internal data object ForwardPaths : NavKey

@Serializable internal data object Preferences : NavKey

@Serializable internal data class Channel(val id: String?) : NavKey

@Serializable internal data object Templates : NavKey

@Serializable
internal data class EditTemplate(val sourceId: String, val id: String?, val previewOnly: Boolean) :
    NavKey

@Serializable internal data object Rules : NavKey

@Serializable internal data class EditRule(val id: String?) : NavKey

@Composable
internal fun SimHatoApp() {
    val activity = LocalActivity.current as ComponentActivity
    val model = viewModel { HomeViewModel(activity.application as SimHato) }
    val state by model.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = c.surface, contentColor = c.onSurface) {
        state?.let { screen ->
            val request = permissions(activity, screen, model)
            val notices = notificationPermission(activity, screen, model)
            AppNavigation(screen, model, request, notices)
        }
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
private fun AppNavigation(
    state: HomeState,
    model: HomeViewModel,
    request: (Boolean) -> Unit,
    requestNotices: () -> Unit,
) {
    val stack = rememberNavBackStack(Home)
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var snack by remember { mutableStateOf<Int?>(null) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, model) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.problems.collect { snack = it }
        }
    }
    var previous by rememberSaveable { mutableStateOf(state.status) }
    LaunchedEffect(state.status) {
        if (previous == Status.INTERRUPTED && state.status == Status.RUNNING)
            snack = R.string.recovered
        previous = state.status
    }
    LaunchedEffect(snack) {
        if (snack != null) {
            delay(2600)
            snack = null
        }
    }
    // 清空后 SQLite 可能复用日志编号，旧的正文搜索结果随之失效。
    var logGeneration by rememberSaveable { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    val configure: (String?) -> Unit = { id ->
        if (stack.lastOrNull() !is Channel) stack.add(Channel(id))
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
                                grant = { request(true) },
                                paths = { navigate(Home, ForwardPaths) },
                                enable = model::setEnabled,
                            )
                        }
                    }
                    entry<ForwardPaths> {
                        ForwardPathsScreen(
                            state,
                            back = { backFrom(ForwardPaths) },
                            openRule = { id ->
                                navigate(ForwardPaths, if (id == null) Rules else EditRule(id))
                            },
                            configure = configure,
                        )
                    }
                    entry<Preferences> {
                        SettingsScreen(
                            state,
                            channelName = availableChannels.first().title,
                            back = { backFrom(Preferences) },
                            configure = configure,
                            openRules = { navigate(Preferences, Rules) },
                            openTemplates = { navigate(Preferences, Templates) },
                            toggleChannel = model::toggleChannel,
                            toggleSender = model::toggleSender,
                            setReceiverDisplay = model::setReceiverDisplay,
                            setNoticeMode = model::setNoticeMode,
                            requestNotices = requestNotices,
                            requestSms = { request(true) },
                            requestPhone = { request(false) },
                            recordReceiver = model::recordReceiver,
                            refreshPermissions = model::refresh,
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
                                value = model.editChannel(key.id)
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
                            id,
                            previewOnly ->
                            navigate(Templates, EditTemplate(source.id, id, previewOnly))
                        }
                    }
                    entry<EditTemplate> { key ->
                        val draft by
                            produceState<TemplateDraft?>(null, key) {
                                value = model.editTemplate(key.sourceId, key.id)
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
                    entry<Rules> {
                        RulesScreen(
                            state,
                            back = { backFrom(Rules) },
                            edit = { id -> navigate(Rules, EditRule(id)) },
                            toggle = model::toggleRule,
                        )
                    }
                    entry<EditRule> { key ->
                        val draft = remember(key) { model.editRule(key.id, state) }
                        RuleEditor(
                            draft,
                            state,
                            back = { backFrom(key) },
                            save = { rule ->
                                commit(key, R.string.rule_saved) { model.save(rule) }
                            },
                            delete = {
                                key.id?.let { id ->
                                    commit(key, R.string.rule_deleted) { model.deleteRule(id) }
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
