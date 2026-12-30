package dev.binwalker.anyhato.ui.screens

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.ui.Action
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.SymbolButton
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.HomeState

@Composable
internal fun HomeScreen(
    state: HomeState,
    settings: () -> Unit,
    configure: (String?) -> Unit,
    grant: (String) -> Unit,
    paths: (String) -> Unit,
    enable: (Boolean) -> Unit,
    accept: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val preferences =
        remember(context) { context.getSharedPreferences("home", Context.MODE_PRIVATE) }
    var pathsExpanded by remember { mutableStateOf(preferences.getBoolean("paths", true)) }
    var logsExpanded by remember { mutableStateOf(preferences.getBoolean("logs", true)) }
    val first =
        state.sources.firstOrNull { it.state.agreed && state.summaryFor(it).canToggle }
            ?: state.sources.firstOrNull { it.state.agreed && it.state.granted }
            ?: state.sources.firstOrNull { it.state.agreed }
            ?: state.sources.firstOrNull { it.state.granted }
            ?: state.sources.first()
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val ui = state.sources.find { it.state.source.id == chosen } ?: first
    val sourceId = ui.state.source.id
    var consent by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewed by remember(sourceId, state.routes, ui.state.rules) { mutableStateOf(false) }
    val request: () -> Unit = {
        val blocked = state.sources.firstOrNull { it.state.agreed && !it.state.granted }
        consent =
            if (ui.state.agreed && !ui.state.granted) sourceId
            else blocked?.state?.source?.id ?: sourceId
    }
    val setup = state.setupStep(ui)
    val agreeOnly = !state.enabled && (state.agreed || (setup == 3 && !ui.summary.canToggle))
    val activate: () -> Unit = {
        if (reviewed && ui.state.granted) accept(sourceId) else consent = sourceId
    }
    val toggle: () -> Unit = {
        if (state.agreed) enable(!state.enabled) else activate()
    }
    consent?.let { id ->
        val page = state.source(id)
        ConsentDialog(page, state.registry, { consent = null }, agreeOnly) {
            consent = null
            if (!page.state.granted) {
                reviewed = id == sourceId
                grant(id)
            } else accept(id)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val maxColumn = if (wide) maxWidth else minOf(maxWidth, 640.dp)
        val panelWidth = if (wide) 392.dp else 0.dp
        val list = rememberLazyListState()
        val emptyScroll = rememberScrollState()
        val toggleLogs: () -> Unit = {
            logsExpanded = !logsExpanded
            preferences.edit { putBoolean("logs", logsExpanded) }
            if (!logsExpanded) list.requestScrollToItem(0)
        }
        val empty = setup == null && ui.state.logs.isEmpty()
        val scrolled by
            remember(empty) {
                derivedStateOf {
                    if (empty) emptyScroll.canScrollBackward else list.canScrollBackward
                }
            }
        val bar by animateColorAsState(if (!wide && scrolled) c.surfaceContainer else c.surface)
        val panel =
            @Composable {
                Column {
                    StatusPanel(
                        if (state.agreed) state.summary else state.summaryFor(ui),
                        toggle,
                        request,
                    )
                    if (state.multi) {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.sources.forEach { page ->
                                val source = page.state.source
                                FilterChip(
                                    selected = sourceId == source.id,
                                    onClick = {
                                        chosen = source.id
                                        list.requestScrollToItem(0)
                                    },
                                    label = {
                                        Text(
                                            stringResource(source.title) +
                                                " · " +
                                                page.state.logs.size,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    if (state.multi && ui.state.agreed && !ui.state.granted && state.enabled) {
                        Action(
                            stringResource(CoreR.string.allow) +
                                " · " +
                                stringResource(ui.state.source.title),
                            { consent = sourceId },
                            Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    ui.Overview(pathsExpanded, { paths(sourceId) }) {
                        pathsExpanded = !pathsExpanded
                        preferences.edit { putBoolean("paths", pathsExpanded) }
                    }
                }
            }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.fillMaxWidth().background(bar).statusBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.widthIn(max = maxColumn)
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Symbol(R.drawable.ic_dove, 28, c.primary)
                    Text(
                        stringResource(R.string.app_name),
                        Modifier.weight(1f).semantics { heading() },
                        style = Type.brand,
                    )
                    SymbolButton(
                        R.drawable.ic_settings,
                        stringResource(CoreR.string.settings),
                        settings,
                    )
                }
            }
            Row(Modifier.widthIn(max = maxColumn).fillMaxSize()) {
                if (wide) {
                    Column(
                        Modifier.width(panelWidth)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding(),
                    ) {
                        panel()
                    }
                }
                if (empty) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        Column(
                            Modifier.fillMaxWidth()
                                .verticalScroll(emptyScroll)
                                .heightIn(min = maxHeight)
                                .navigationBarsPadding(),
                        ) {
                            if (!wide) panel()
                            SectionToggle(
                                stringResource(CoreR.string.log_heading),
                                logsExpanded,
                                toggleLogs,
                                Modifier.padding(start = 20.dp),
                            )
                            if (logsExpanded) EmptyLog(state.summaryFor(ui).running)
                        }
                    }
                } else {
                    val bottom =
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val stuck by
                        remember(wide) {
                            derivedStateOf {
                                list.firstVisibleItemIndex > 0 || (wide && list.canScrollBackward)
                            }
                        }
                    val feed =
                        if (ui.state.logs.isEmpty()) null
                        else
                            key(sourceId) {
                                ui.logs(
                                    maxColumn - panelWidth,
                                    stuck,
                                    logsExpanded,
                                    toggleLogs,
                                    { fromSheet ->
                                        val header =
                                            (if (wide) 0 else 1) + (if (setup == null) 0 else 1)
                                        if (fromSheet || list.firstVisibleItemIndex >= header)
                                            list.requestScrollToItem(header)
                                    },
                                ) { id ->
                                    if (state.routes.any { it.id == id }) configure(id)
                                    else settings()
                                }
                            }
                    LazyColumn(
                        Modifier.weight(1f).fillMaxHeight(),
                        state = list,
                        contentPadding = PaddingValues(bottom = bottom),
                    ) {
                        if (!wide) item("panel") { panel() }
                        if (setup != null) {
                            item("setup") {
                                SetupSteps(
                                    setup,
                                    ui,
                                    agreeOnly,
                                    { configure(null) },
                                    { consent = sourceId },
                                    activate,
                                )
                            }
                        }
                        feed?.invoke(this)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.EmptyLog(running: Boolean) {
    val c = MaterialTheme.colorScheme
    Spacer(Modifier.weight(1f))
    Column(
        Modifier.fillMaxWidth()
            .heightIn(min = 300.dp)
            .padding(start = 32.dp, end = 32.dp, bottom = 72.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Symbol(R.drawable.ic_dove, 56, c.outline)
        Text(
            stringResource(R.string.empty_log),
            Modifier.padding(top = 16.dp),
            style = Type.heading,
        )
        Text(
            stringResource(if (running) R.string.empty_running else R.string.empty_stopped),
            Modifier.padding(top = 4.dp).widthIn(max = 260.dp),
            style = Type.body,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.weight(1f))
}
