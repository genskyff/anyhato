package dev.binwalker.anyhato.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.data.canReadInbox
import dev.binwalker.anyhato.data.searchInbox
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.sms
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.AppSheet
import dev.binwalker.anyhato.ui.CompactChoice
import dev.binwalker.anyhato.ui.Hint
import dev.binwalker.anyhato.ui.PageBar
import dev.binwalker.anyhato.ui.SectionLabel
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.SmsUi
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun dateLabel(first: LocalDate, last: LocalDate?) =
    if (last == null || first == last) first.toString() else "$first – $last"

@Composable
internal fun LogQuery.summary() =
    listOfNotNull(
            status.takeUnless { it == LogFilter.ALL }?.let { stringResource(it.title) },
            from?.let { dateLabel(it, through) },
            if (keyword.isNotBlank()) stringResource(R.string.keyword) else null,
            body?.let { stringResource(R.string.message_body) },
            if (sender.isNotBlank()) stringResource(R.string.sender_number) else null,
            if (receiver.isNotBlank()) stringResource(R.string.receiving_number) else null,
        )
        .joinToString(" · ")

@Composable
internal fun SearchBody(term: String, logs: List<LogEntry>, done: (BodyMatch) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun search() {
        scope.launch {
            val result =
                try {
                    BodyMatch(term, context.searchInbox(logs, term))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: SecurityException) {
                    BodyMatch(term, error = R.string.log_body_denied)
                } catch (_: RuntimeException) {
                    // Provider errors can include the search term
                    BodyMatch(term, error = R.string.log_body_error)
                }
            done(result)
        }
    }
    val request =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            if (granted) search() else done(BodyMatch(term, error = R.string.log_body_denied))
        }
    val granted = remember { context.canReadInbox() }
    var requested by rememberSaveable { mutableStateOf(false) }
    if (granted) {
        LaunchedEffect(Unit) { search() }
    } else if (!requested) {
        PermissionReview(
            Manifest.permission.READ_SMS,
            { done(BodyMatch(term, error = R.string.log_body_denied)) },
        ) {
            requested = true
            request.launch(Manifest.permission.READ_SMS)
        }
    }
}

@Composable
internal fun LogFilterSheet(
    current: LogQuery,
    state: SmsUi,
    slots: List<Int>,
    today: LocalDate,
    apply: (LogQuery) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(current) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var body by remember { mutableStateOf(current.body?.term.orEmpty()) }
    val context = LocalContext.current
    val problem = current.body?.takeIf { it.term == body.trim() }?.error
    fun finish() {
        val term = body.trim()
        val match =
            when {
                term.isEmpty() -> null
                term == current.body?.term -> current.body
                else -> BodyMatch(term)
            }
        apply(
            draft.copy(
                keyword = draft.keyword.trim(),
                sender = draft.sender.trim(),
                receiver = draft.receiver.trim(),
                body = match,
            ),
        )
    }
    val hasNumbers = remember(state.logs) { state.logs.any { it.receipt.sms.receiver != null } }
    AppSheet(
        close = ::finish,
        modifier = Modifier.imePadding(),
        header = {
            PageBar(stringResource(R.string.filter_logs), ::finish) {
                TextButton(
                    onClick = {
                        draft = LogQuery()
                        body = ""
                    },
                ) {
                    Text(stringResource(R.string.reset_filters))
                }
            }
        },
    ) {
        StatusChoices(draft.status) { draft = draft.copy(status = it) }
        SectionLabel(
            stringResource(R.string.log_day),
            draft.from?.let { dateLabel(it, draft.through) } ?: stringResource(R.string.pick_day),
        ) {
            calendar = true
        }
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CompactChoice(
                stringResource(R.string.any_day),
                draft.from == null && draft.period == null,
                first = true,
            ) {
                draft = draft.withPeriod(null)
            }
            for (day in LogPeriod.entries) {
                CompactChoice(
                    stringResource(day.title),
                    draft.period == day,
                    last = day == LogPeriod.LAST_SEVEN,
                ) {
                    draft = draft.withPeriod(day)
                }
            }
        }
        SectionLabel(stringResource(R.string.sim))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CompactChoice(
                stringResource(R.string.all_sims),
                draft.slots.isEmpty(),
                first = true,
                last = true,
                multiple = true,
            ) {
                draft = draft.copy(slots = emptySet())
            }
            for (slot in slots) {
                CompactChoice(
                    slotLabel(slot),
                    slot in draft.slots,
                    first = true,
                    last = true,
                    multiple = true,
                ) {
                    draft = draft.toggleSlot(slot)
                }
            }
        }
        FilterInput(stringResource(R.string.keyword), draft.keyword) {
            draft = draft.copy(keyword = it)
        }
        Hint(stringResource(R.string.log_keywords_hint))
        FilterInput(stringResource(R.string.message_body), body) { body = it }
        Hint(stringResource(problem ?: R.string.log_body_hint), error = problem != null)
        if (problem == R.string.log_body_denied)
            TextButton(
                onClick = reviewedRequest(Manifest.permission.READ_SMS, context::openAppSettings),
            ) {
                Text(stringResource(R.string.open_system_settings))
            }
        FilterInput(
            stringResource(R.string.sender_number),
            draft.sender,
            phone = true,
            last = !hasNumbers,
        ) {
            draft = draft.copy(sender = it)
        }
        FilterInput(
            stringResource(R.string.receiving_number),
            draft.receiver,
            phone = true,
            last = true,
            enabled = hasNumbers,
        ) {
            draft = draft.copy(receiver = it)
        }
        if (!hasNumbers)
            Hint(
                stringResource(
                    if (state.recordReceiver) R.string.no_numbers else R.string.log_numbers_off,
                ),
            )
    }
    if (calendar) {
        val (first, last) = draft.dates(today)
        LogCalendar(first, last?.takeIf { it != first }, { calendar = false }) { start, end ->
            draft = draft.copy(from = start, through = end, period = null)
            calendar = false
        }
    }
}

@Composable
private fun FilterInput(
    label: String,
    value: String,
    phone: Boolean = false,
    last: Boolean = false,
    enabled: Boolean = true,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        label = { Text(label) },
        enabled = enabled,
        textStyle = Type.row,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (phone) KeyboardType.Phone else KeyboardType.Text,
                imeAction = if (last) ImeAction.Done else ImeAction.Next,
            ),
    )
}

// Material date pickers represent calendar dates as midnight UTC
private fun LocalDate.asPickerDay() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.asDate() = Instant.ofEpochMilli(this).atOffset(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogCalendar(
    from: LocalDate?,
    through: LocalDate?,
    cancel: () -> Unit,
    choose: (LocalDate, LocalDate?) -> Unit,
) {
    val picker =
        rememberDateRangePickerState(
            initialSelectedStartDateMillis = from?.asPickerDay(),
            initialSelectedEndDateMillis = through?.asPickerDay(),
        )
    val start = picker.selectedStartDateMillis?.asDate()
    val end = picker.selectedEndDateMillis?.asDate()?.takeIf { it != start }
    DatePickerDialog(
        onDismissRequest = cancel,
        confirmButton = {
            TextButton(
                enabled = start != null,
                onClick = { if (start != null) choose(start, end) },
            ) {
                Text(stringResource(CoreR.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = cancel) { Text(stringResource(CoreR.string.cancel)) }
        },
    ) {
        DateRangePicker(
            state = picker,
            title = {
                Text(
                    stringResource(R.string.date_instruction),
                    Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp),
                    style = Type.body,
                )
            },
            headline = {
                Text(
                    start?.let { dateLabel(it, end) } ?: stringResource(R.string.log_day),
                    Modifier.padding(start = 20.dp, end = 8.dp, bottom = 12.dp),
                    style = Type.heading,
                )
            },
        )
    }
}
