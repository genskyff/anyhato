package dev.binwalker.anyhato.ui.screens

import android.telephony.PhoneNumberUtils
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.LogEntry
import dev.binwalker.anyhato.forward.NumberDisplay
import dev.binwalker.anyhato.forward.Receipt
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.UNKNOWN_CARRIER
import dev.binwalker.anyhato.forward.maskedNumber
import dev.binwalker.anyhato.forward.sms
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.ChoiceGroup
import dev.binwalker.anyhato.ui.CompactChoice
import dev.binwalker.anyhato.ui.SimTag
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.SymbolButton
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.ui.theme.digits
import dev.binwalker.anyhato.ui.theme.success
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun LocalDate.displayDate(): String {
    val locale = LocalConfiguration.current.locales[0]
    val format =
        remember(locale) {
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMEd"), locale)
        }
    return format(format)
}

private val shortTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val fullTime = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)

private fun Long.local(zone: ZoneId) = Instant.ofEpochMilli(this).atZone(zone)

@Composable
internal fun Long.dayLabel(zone: ZoneId): String = local(zone).toLocalDate().displayDate()

internal fun Long.clock(zone: ZoneId): String = local(zone).format(fullTime)

internal fun Long.offsetLabel(zone: ZoneId): String =
    "UTC" + local(zone).offset.id.replace("Z", "+00:00")

@Composable
internal fun senderLabel(sender: String): String =
    if (sender.isEmpty()) stringResource(R.string.unknown_sender)
    else
        remember(sender) {
            if (sender.startsWith("+") && sender.drop(1).all(Char::isDigit))
                PhoneNumberUtils.formatNumber(sender, "ZZ") ?: sender
            else sender
        }

@Composable
internal fun LogBar(
    filter: LogQuery,
    slots: List<Int>,
    stuck: Boolean,
    expanded: Boolean,
    toggle: () -> Unit,
    filters: () -> Unit,
    select: (LogQuery) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            .background(c.surface)
            .drawBehind {
                if (stuck)
                    drawLine(
                        c.outlineVariant,
                        Offset(0f, size.height),
                        Offset(size.width, size.height),
                        1.dp.toPx(),
                    )
            }
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        val active = filter != LogQuery()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SectionToggle(stringResource(CoreR.string.log_heading), expanded, toggle)
            }
            if (expanded) {
                if (active)
                    TextButton(onClick = { select(LogQuery()) }) {
                        Text(stringResource(R.string.reset_filters))
                    }
                SymbolButton(
                    CoreR.drawable.ic_tune,
                    stringResource(R.string.filter_logs),
                    filters,
                    if (active) c.primary else c.onSurfaceVariant,
                )
            }
        }
        if (expanded) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChoiceGroup(
                    LogPeriod.entries.map { stringResource(it.title) },
                    Modifier.selectableGroup(),
                ) { index, label, modifier ->
                    val day = LogPeriod.entries[index]
                    val selected = filter.period == day
                    CompactChoice(
                        label,
                        selected,
                        modifier,
                        first = day == LogPeriod.TODAY,
                        last = day == LogPeriod.LAST_SEVEN,
                    ) {
                        select(filter.withPeriod(if (selected) null else day))
                    }
                }
                ChoiceGroup(slots.map { slotLabel(it) }) { index, label, modifier ->
                    val slot = slots[index]
                    CompactChoice(
                        label,
                        slot in filter.slots,
                        modifier,
                        first = true,
                        last = true,
                        multiple = true,
                    ) {
                        select(filter.toggleSlot(slot))
                    }
                }
            }
            val summary = filter.summary()
            if (summary.isNotEmpty())
                Text(
                    summary,
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, onClick = filters)
                        .padding(vertical = 6.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = Type.body,
                    color = c.primary,
                )
            filter.body?.let { match ->
                Text(
                    stringResource(
                        match.error
                            ?: if (match.ids == null) R.string.log_body_running
                            else R.string.log_body_limited,
                    ),
                    style = Type.note,
                    color = if (match.error == null) c.onSurfaceVariant else c.error,
                )
            }
        }
    }
}

@Composable
internal fun slotLabel(slot: Int) =
    if (slot == UNKNOWN_SLOT) stringResource(R.string.unknown_sim) else "SIM $slot"

@Composable
internal fun StatusChoices(filter: LogFilter, select: (LogFilter) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LogFilter.entries.forEach { item ->
            CompactChoice(
                stringResource(item.title),
                item == filter,
                first = item == LogFilter.ALL,
                last = item == LogFilter.FAILED,
            ) {
                select(item)
            }
        }
    }
}

private val logGap = 8.dp

internal data class LogLayout(val directionWidth: Dp, val separateStatus: Boolean)

@Composable
internal fun measureLogLayout(width: Dp): LogLayout {
    val measure = rememberTextMeasurer()
    with(LocalDensity.current) {
        val directionWidth =
            maxOf(
                    measure.measure(stringResource(R.string.log_from), Type.caption).size.width,
                    measure.measure(stringResource(R.string.log_to), Type.caption).size.width,
                )
                .toDp() + 8.dp
        val number = measure.measure("+888 888••••8888", Type.row.digits).size.width.toDp()
        val time = measure.measure("00:00", Type.body.digits).size.width.toDp()
        val result =
            maxOf(
                    measure.measure(stringResource(R.string.success), Type.body).size.width,
                    measure.measure(stringResource(R.string.failed), Type.body).size.width,
                )
                .toDp() + 20.dp
        val required = 40.dp + directionWidth + logGap * 2 + number + maxOf(time, result)
        return LogLayout(directionWidth, separateStatus = width < required)
    }
}

internal fun LazyListScope.logRows(
    groups: Map<LocalDate, List<LogEntry>>,
    today: LocalDate,
    layout: LogLayout,
    currentSenderCards: Map<String, Sim>,
    open: (LogEntry) -> Unit,
) {
    if (groups.isEmpty())
        item("noMatch") {
            Text(
                stringResource(R.string.log_no_match),
                Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 20.dp),
                style = Type.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    groups.forEach { (date, logs) ->
        item(date.toString(), contentType = "date") {
            val title =
                when (date) {
                    today -> stringResource(R.string.today)
                    today.minusDays(1) -> stringResource(R.string.yesterday)
                    else -> date.displayDate()
                }
            Text(
                title,
                Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                style = Type.caption.digits,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(logs, key = { _, item -> item.id }, contentType = { _, _ -> "log" }) { i, entry
            ->
            if (i != 0)
                HorizontalDivider(
                    Modifier.padding(horizontal = 20.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f),
                )
            LogRow(entry, currentSenderCards[entry.receipt.sms.sender], layout) { open(entry) }
        }
    }
}

@Composable
private fun LogRow(
    entry: LogEntry,
    currentSender: Sim?,
    layout: LogLayout,
    open: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val receipt = entry.receipt
    val senderCard = receipt.senderCard(currentSender)
    val success = entry.failure == null
    val color = if (success) c.success else c.error
    val time: @Composable () -> Unit = {
        Text(
            receipt.receivedAt.local(receipt.zone).format(shortTime),
            style = Type.body.digits.copy(lineHeight = Type.row.lineHeight),
            color = c.onSurfaceVariant,
        )
    }
    val status: @Composable () -> Unit = {
        Symbol(if (success) CoreR.drawable.ic_check else CoreR.drawable.ic_error_fill, 16, color)
        Text(
            if (success) stringResource(R.string.success) else stringResource(R.string.failed),
            Modifier.padding(start = 4.dp),
            style = Type.body,
            color = color,
        )
    }
    Column(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = open)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (layout.separateStatus) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                time()
                Spacer(Modifier.weight(1f))
                status()
            }
        }
        LogEndpoint(
            layout,
            isSender = true,
            card = senderCard,
            number = senderLabel(receipt.sms.sender.maskedNumber()),
            trailing = time,
        )
        LogEndpoint(
            layout,
            isSender = false,
            card = receipt.sms.sim,
            number = NumberDisplay.MASKED.formatReceiver(receipt.sms.receiver),
            trailing = status,
        )
        Column(Modifier.padding(start = layout.directionWidth + logGap)) {
            Text(
                receipt.destination.name + " · " + receipt.destination.maskedTarget,
                style = Type.note.digits,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            entry.failure?.let { Text(stringResource(it.title), style = Type.body, color = color) }
        }
    }
}

internal fun Receipt.senderCard(current: Sim?): Sim? =
    if (sms.senderSlot != null && sms.senderSlot != current?.number)
        Sim(sms.senderSlot, UNKNOWN_CARRIER)
    else current

@Composable
internal fun LogParty(
    card: Sim?,
    number: String?,
    main: TextStyle = Type.heading,
) {
    val c = MaterialTheme.colorScheme
    val hasCard =
        card != null && (card.number != null || card.carrier.isNotEmpty() || card.embedded)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (card != null && hasCard) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                card.number?.let {
                    Box(
                        Modifier.heightIn(
                            min = with(LocalDensity.current) { main.lineHeight.toDp() },
                        ),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        SimTag(it)
                    }
                }
                if (card.carrier.isNotEmpty() || card.embedded)
                    Text(card.carrierLabel(), style = main)
            }
        }
        if (!number.isNullOrBlank()) {
            Text(
                number,
                style = if (hasCard) Type.body.digits else main.digits,
                color = if (hasCard) c.onSurfaceVariant else Color.Unspecified,
            )
        } else if (!hasCard) Text(stringResource(R.string.unknown_sim), style = main)
    }
}

@Composable
private fun LogEndpoint(
    layout: LogLayout,
    isSender: Boolean,
    card: Sim?,
    number: String?,
    trailing: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val role = stringResource(if (isSender) R.string.sender else R.string.sim)
    val main =
        if (isSender) Type.row.copy(lineBreak = Type.shortText.lineBreak)
        else Type.shortText.copy(color = c.onSurfaceVariant)
    Row(
        Modifier.fillMaxWidth().semantics { text = AnnotatedString(role) },
        horizontalArrangement = Arrangement.spacedBy(logGap),
    ) {
        Box(
            Modifier.width(layout.directionWidth)
                .heightIn(min = with(LocalDensity.current) { main.lineHeight.toDp() })
                .wrapContentHeight()
                .background(c.surfaceContainerHigh, RoundedCornerShape(5.dp))
                .heightIn(min = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (isSender) R.string.log_from else R.string.log_to),
                Modifier.semantics { hideFromAccessibility() },
                style = Type.caption,
                color = c.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Box(Modifier.weight(1f)) { LogParty(card, number, main) }
        if (!layout.separateStatus) {
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }
}
