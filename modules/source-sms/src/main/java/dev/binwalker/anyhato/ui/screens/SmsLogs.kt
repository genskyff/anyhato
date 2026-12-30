package dev.binwalker.anyhato.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.binwalker.anyhato.forward.sms
import dev.binwalker.anyhato.viewmodel.SmsUi
import java.time.LocalDate

@Composable
private fun rememberToday(): LocalDate {
    val context = LocalContext.current
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(context) {
        today = LocalDate.now()
        val calendar =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    today = LocalDate.now()
                }
            }
        val changes =
            IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        context.registerReceiver(calendar, changes, Context.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { context.unregisterReceiver(calendar) }
    }
    return today
}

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
    val today = rememberToday()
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
        remember(state.logs, today, filter, locales, logsExpanded) {
            if (!logsExpanded) emptyMap()
            else groupLogs(state.logs, filter, today, resources::getString)
        }
    fun applyFilter(next: LogQuery) {
        val fromSheet = filtering
        filtering = false
        if (filter == next) return
        filter = next
        filters.writeQuery(next)
        resetScroll(fromSheet)
    }
    if (filtering) LogFilterSheet(filter, state, slots, today, ::applyFilter)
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
                        configure(entry.receipt.channelId)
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
                today,
                logLayout,
                state.currentSenderCards,
            ) {
                selected = it.id
            }
    }
}
