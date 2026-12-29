package dev.rin.simhato.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.data.canReadInbox
import dev.rin.simhato.data.searchInbox
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.sms
import dev.rin.simhato.source.sms.R as SmsR
import dev.rin.simhato.ui.CompactChoice
import dev.rin.simhato.ui.Hint
import dev.rin.simhato.ui.PageBar
import dev.rin.simhato.ui.SectionLabel
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.HomeState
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
            if (keyword.isNotBlank()) stringResource(SmsR.string.keyword) else null,
            body?.let { stringResource(SmsR.string.message_body) },
            if (sender.isNotBlank()) stringResource(SmsR.string.sender_number) else null,
            if (receiver.isNotBlank()) stringResource(SmsR.string.receiving_number) else null,
        )
        .joinToString(" · ")

// 仅在用户修改正文条件并返回后查询收件箱。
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
                    // 短信提供器的异常原文可能包含搜索词。
                    BodyMatch(term, error = R.string.log_body_error)
                }
            done(result)
        }
    }
    val request =
        rememberLauncherForActivityResult(RequestPermission()) { granted ->
            if (granted) search() else done(BodyMatch(term, error = R.string.log_body_denied))
        }
    LaunchedEffect(Unit) {
        if (context.canReadInbox()) search() else request.launch(Manifest.permission.READ_SMS)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogFilterSheet(
    current: LogQuery,
    state: HomeState,
    slots: List<Int>,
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
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = ::finish,
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        sheetMaxWidth = 560.dp,
        containerColor = c.surfaceContainerLow,
        scrimColor = c.scrim.copy(alpha = .36f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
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
        Column(
            Modifier.fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            StatusChoices(draft.status) { draft = draft.copy(status = it) }
            SectionLabel(
                stringResource(R.string.log_day),
                draft.from?.let { dateLabel(it, draft.through) }
                    ?: stringResource(R.string.pick_day),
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
            SectionLabel(stringResource(SmsR.string.sim))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactChoice(
                    stringResource(SmsR.string.all_sims),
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
            FilterInput(stringResource(SmsR.string.keyword), draft.keyword) {
                draft = draft.copy(keyword = it)
            }
            Hint(stringResource(R.string.log_keywords_hint))
            FilterInput(stringResource(SmsR.string.message_body), body) { body = it }
            Hint(stringResource(problem ?: R.string.log_body_hint), error = problem != null)
            if (problem == R.string.log_body_denied)
                TextButton(onClick = context::openAppSettings) {
                    Text(stringResource(R.string.open_system_settings))
                }
            FilterInput(
                stringResource(SmsR.string.sender_number),
                draft.sender,
                phone = true,
                last = !hasNumbers,
            ) {
                draft = draft.copy(sender = it)
            }
            FilterInput(
                stringResource(SmsR.string.receiving_number),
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
    }
    if (calendar) {
        val (first, last) = draft.dates(state.today)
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

// Material 日期选择器用 UTC 零点表示日历日期。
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
