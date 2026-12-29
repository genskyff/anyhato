package dev.rin.simhato.ui.screens

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.Status
import dev.rin.simhato.forward.sms
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.SymbolButton
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun HomeScreen(
    state: HomeState,
    settings: () -> Unit,
    configure: (String?) -> Unit,
    grant: () -> Unit,
    paths: () -> Unit,
    enable: (Boolean) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val preferences =
        remember(context) { context.getSharedPreferences("home", Context.MODE_PRIVATE) }
    var pathsExpanded by remember { mutableStateOf(preferences.getBoolean("paths", true)) }
    var logsExpanded by remember { mutableStateOf(preferences.getBoolean("logs", true)) }
    var consent by rememberSaveable { mutableStateOf(false) }
    val toggle: () -> Unit = {
        if (state.agreed) enable(!state.enabled) else consent = true
    }
    if (consent && state.routes.isNotEmpty() && state.access.sms) {
        ConsentDialog(state, { consent = false }) {
            consent = false
            enable(true)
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
        val empty = state.setupStep == null && state.logs.isEmpty()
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
                    StatusPanel(state, toggle, grant)
                    HomePaths(state, pathsExpanded, paths) {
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
                        stringResource(R.string.settings),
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
                val setup = state.setupStep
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
                                stringResource(R.string.log_heading),
                                logsExpanded,
                                toggleLogs,
                                Modifier.padding(start = 20.dp),
                            )
                            if (logsExpanded) EmptyLog(state.status == Status.RUNNING)
                        }
                    }
                } else {
                    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
                    val filters =
                        remember(context) {
                            context.getSharedPreferences("log_filters", Context.MODE_PRIVATE)
                        }
                    var filter by rememberSaveable { mutableStateOf(filters.readQuery()) }
                    var filtering by rememberSaveable { mutableStateOf(false) }
                    val slots =
                        remember(state.cards, state.logs, filter.slots) {
                            val available = state.cards.mapNotNullTo(sortedSetOf()) { it.number }
                            state.logs.mapTo(available) {
                                it.receipt.sms.sim.number ?: UNKNOWN_SLOT
                            }
                            available.addAll(filter.slots)
                            available.toList()
                        }
                    val resources = LocalResources.current
                    val locales = LocalConfiguration.current.locales
                    val groups =
                        remember(state.logs, state.today, filter, locales, logsExpanded) {
                            if (!logsExpanded) emptyMap()
                            else groupLogs(state.logs, filter, state.today, resources::getString)
                        }
                    fun applyFilter(next: LogQuery) {
                        val fromSheet = filtering
                        filtering = false
                        if (filter == next) return
                        filter = next
                        filters.writeQuery(next)
                        val header = (if (wide) 0 else 1) + (if (setup == null) 0 else 1)
                        if (fromSheet || list.firstVisibleItemIndex >= header)
                            list.requestScrollToItem(header)
                    }
                    if (filtering) LogFilterSheet(filter, state, slots, ::applyFilter)
                    val search = filter.body
                    if (search != null && search.ids == null && search.error == null) {
                        key(search) {
                            SearchBody(search.term, state.logs) {
                                if (filter.body === search) filter = filter.copy(body = it)
                            }
                        }
                    }
                    val bottom =
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val stuck by
                        remember(wide) {
                            derivedStateOf {
                                list.firstVisibleItemIndex > 0 || (wide && list.canScrollBackward)
                            }
                        }
                    val logLayout = measureLogLayout(maxColumn - panelWidth)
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
                                    state.access.sms,
                                    { configure(null) },
                                    grant,
                                    toggle,
                                )
                            }
                        }
                        if (setup == null || state.logs.isNotEmpty()) {
                            stickyHeader(key = "filter") {
                                LogBar(
                                    filter,
                                    slots,
                                    stuck,
                                    logsExpanded,
                                    toggleLogs,
                                    { filtering = true },
                                    ::applyFilter,
                                )
                            }
                            if (logsExpanded && (search == null || search.ids != null))
                                logRows(
                                    groups,
                                    state.today,
                                    logLayout,
                                    state.currentSenderCards,
                                ) {
                                    selected = it.id
                                }
                        }
                    }
                    if (selected != null)
                        state.logs
                            .find { it.id == selected }
                            ?.let { entry ->
                                LogDetail(
                                    entry,
                                    state.currentSenderCards[entry.receipt.sms.sender],
                                    { selected = null },
                                    {
                                        selected = null
                                        val id = entry.receipt.channelId
                                        if (state.routes.any { it.id == id }) configure(id)
                                        else settings()
                                    },
                                )
                            }
                }
            }
        }
    }
}

@Composable
internal fun SectionToggle(
    title: String,
    expanded: Boolean,
    toggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val action =
        stringResource(if (expanded) R.string.collapse_section else R.string.expand_section, title)
    Row(
        modifier
            .clickable(role = Role.Button, onClickLabel = action, onClick = toggle)
            .heightIn(min = 48.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = Type.heading, modifier = Modifier.weight(1f, fill = false))
        Box(Modifier.rotate(if (expanded) -90f else 90f)) {
            Symbol(CoreR.drawable.ic_chevron_right, 18, MaterialTheme.colorScheme.onSurfaceVariant)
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
