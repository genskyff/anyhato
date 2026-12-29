package dev.binwalker.anyhato.ui.screens

import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import dev.binwalker.anyhato.forward.sms
import dev.binwalker.anyhato.viewmodel.SmsUi

@Composable
internal fun smsLogs(
    state: SmsUi,
    width: Dp,
    stuck: Boolean,
    logsExpanded: Boolean,
    toggleLogs: () -> Unit,
    resetScroll: (Boolean) -> Unit,
    configure: (String?) -> Unit,
): LazyListScope.() -> Unit {
    val context = LocalContext.current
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
        resetScroll(fromSheet)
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
                        configure(id)
                    },
                )
            }

    val logLayout = measureLogLayout(width)
    return {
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
