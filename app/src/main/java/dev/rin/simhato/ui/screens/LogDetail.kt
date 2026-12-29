package dev.rin.simhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.sms
import dev.rin.simhato.source.sms.R as SmsR
import dev.rin.simhato.ui.Action
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits
import dev.rin.simhato.ui.theme.success
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogDetail(
    entry: LogEntry,
    currentSender: Sim?,
    close: () -> Unit,
    configure: () -> Unit,
) {
    val closeDescription = stringResource(R.string.close_detail)
    val c = MaterialTheme.colorScheme
    val failure = entry.failure
    val receipt = entry.receipt
    val senderCard = receipt.senderCard(currentSender)
    val success = failure == null
    val ink = if (success) c.success else c.error
    val icon = if (success) R.drawable.ic_check_circle_fill else CoreR.drawable.ic_error_fill
    val scope = rememberCoroutineScope()
    val sheet =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = sheet,
        sheetMaxWidth = 560.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = c.surfaceContainerLow,
        contentColor = c.onSurface,
        tonalElevation = 0.dp,
        scrimColor = c.scrim.copy(alpha = .36f),
        dragHandle = {
            Box(
                Modifier.fillMaxWidth()
                    .height(48.dp)
                    .semantics { contentDescription = closeDescription }
                    .clickable(role = Role.Button) {
                        scope.launch {
                            sheet.hide()
                            if (!sheet.isVisible) close()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Spacer(Modifier.size(32.dp, 4.dp).background(c.outline, CircleShape))
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Symbol(icon, 28, ink)
                Text(
                    if (success) stringResource(R.string.log_success)
                    else stringResource(R.string.log_error),
                    Modifier.weight(1f).semantics { heading() },
                    style = Type.title,
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        receipt.receivedAt.dayLabel(receipt.zone),
                        style = Type.body.digits,
                        color = c.onSurfaceVariant,
                    )
                    Text(
                        receipt.receivedAt.offsetLabel(receipt.zone),
                        style = Type.note.digits,
                        color = c.onSurfaceVariant,
                    )
                }
            }
            if (failure != null) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(top = 16.dp)
                        .background(c.errorContainer, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        stringResource(failure.title),
                        style = Type.heading,
                        color = c.onErrorContainer,
                    )
                    Text(
                        stringResource(failure.explanation),
                        Modifier.padding(top = 4.dp),
                        style = Type.body,
                        color = c.onErrorContainer,
                    )
                    if (failure.checkConfig)
                        Action(
                            stringResource(R.string.check_destination),
                            configure,
                            Modifier.padding(top = 12.dp, bottom = 4.dp),
                            Color.Transparent,
                            c.onErrorContainer,
                            outlined = true,
                        )
                }
            }
            Spacer(Modifier.height(24.dp))
            TimelineStep(
                if (receipt.sms.senderSlot == null && senderCard != null)
                    stringResource(R.string.sender_current_slot)
                else stringResource(SmsR.string.sender),
                if (receipt.sms.smsAt != null) stringResource(SmsR.string.sms_time) else "",
                receipt.sms.smsAt?.clock(receipt.zone).orEmpty(),
                marker = {
                    Spacer(
                        Modifier.fillMaxSize().drawBehind {
                            val x = size.width / 2
                            drawCircle(
                                c.outline,
                                5.dp.toPx(),
                                Offset(x, 8.dp.toPx()),
                                style = Stroke(2.dp.toPx()),
                            )
                            drawLine(
                                c.outlineVariant,
                                Offset(x, 18.dp.toPx()),
                                Offset(x, size.height - 2.dp.toPx()),
                                2.dp.toPx(),
                            )
                        },
                    )
                },
            ) {
                LogParty(senderCard, senderLabel(receipt.sms.sender))
            }
            TimelineStep(
                stringResource(SmsR.string.sim),
                stringResource(SmsR.string.received_time),
                receipt.receivedAt.clock(receipt.zone),
                marker = {
                    Spacer(
                        Modifier.fillMaxSize().drawBehind {
                            val x = size.width / 2
                            drawCircle(
                                if (success) ink else c.outline,
                                6.dp.toPx(),
                                Offset(x, 8.dp.toPx()),
                            )
                            val dash =
                                if (success) null
                                else
                                    PathEffect.dashPathEffect(
                                        floatArrayOf(3.dp.toPx(), 4.dp.toPx()),
                                    )
                            drawLine(
                                ink,
                                Offset(x, 18.dp.toPx()),
                                Offset(x, size.height - 6.dp.toPx()),
                                2.dp.toPx(),
                                pathEffect = dash,
                            )
                        },
                    )
                },
            ) {
                LogParty(receipt.sms.sim, receipt.sms.receiver?.let { senderLabel(it) })
            }
            TimelineStep(
                stringResource(R.string.log_channel),
                if (entry.startedAt == null) stringResource(R.string.finish_time)
                else stringResource(SmsR.string.forward_time),
                (entry.startedAt ?: entry.finishedAt).clock(receipt.zone),
                last = true,
                marker = {
                    Box(Modifier.offset(y = (-2).dp)) { Symbol(icon, 20, ink) }
                },
            ) {
                Text(receipt.destination.name, style = Type.heading)
                Text(
                    receipt.destination.maskedTarget,
                    style = Type.body.digits,
                    color = c.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TimelineStep(
    label: String,
    timeLabel: String = "",
    time: String = "",
    last: Boolean = false,
    marker: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 40.dp + with(LocalDensity.current) { 270.sp.toDp() }
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                marker()
            }
            Column(
                Modifier.weight(1f).padding(bottom = if (last) 4.dp else 20.dp).semantics(
                    mergeDescendants = true,
                ) {},
            ) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, style = Type.caption, color = c.onSurfaceVariant)
                    if (compact && time.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(timeLabel, style = Type.caption, color = c.onSurfaceVariant)
                            Text(time, style = Type.body.digits)
                        }
                    }
                }
                content()
            }
            if (!compact && time.isNotEmpty())
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        timeLabel,
                        Modifier.padding(bottom = 2.dp),
                        style = Type.caption,
                        color = c.onSurfaceVariant,
                    )
                    Text(time, style = Type.heading.digits)
                }
        }
    }
}
