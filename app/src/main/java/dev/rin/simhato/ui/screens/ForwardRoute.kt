package dev.rin.simhato.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.Status
import dev.rin.simhato.ui.SimTag
import dev.rin.simhato.ui.Symbol
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits
import dev.rin.simhato.ui.theme.warn
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun ForwardRoute(state: HomeState, paths: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val cards = if (state.access.phone) state.cards else emptyList()
    val sources = cards.size.coerceAtLeast(1)
    val targets = state.routes.size.coerceAtLeast(1)
    val connected =
        remember(cards, state.routes, state.rules) {
            (0 until sources).map { i ->
                if (state.routes.isEmpty()) listOf(0)
                else {
                    val ids = state.routing.possible(cards.getOrNull(i))
                    state.routes.mapIndexedNotNull { j, route -> j.takeIf { route.id in ids } }
                }
            }
        }
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val targetsTitle = stringResource(R.string.targets)
    val emptyLabel = stringResource(R.string.not_configured)
    val preferredWidth =
        remember(state.routes, targetsTitle, emptyLabel, measure, density) {
            with(density) {
                val label = measure.measure(targetsTitle, Type.caption).size.width.toDp()
                val names =
                    state.routes.maxOfOrNull { route ->
                        val target = route.destination
                        maxOf(
                            measure.measure(target.name, Type.label).size.width.toDp(),
                            measure
                                .measure(target.maskedTarget, Type.note.digits)
                                .size
                                .width
                                .toDp(),
                        )
                    } ?: (measure.measure(emptyLabel, Type.body).size.width.toDp() + 24.dp)
                maxOf(label, names, 94.dp) + 2.dp
            }
        }
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.open_paths),
                onClick = paths,
            )
            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
    ) {
        val gap = if (maxWidth <= 340.dp) 8.dp else 12.dp
        val width = minOf(maxWidth * .4f, preferredWidth)
        val labelWidth = (maxWidth - width - gap * 2 - 32.dp).coerceAtLeast(0.dp)
        val carriers = cards.map { it.carrierLabel() }
        val unknown = stringResource(R.string.unknown_sim)
        val stacked =
            remember(cards, carriers, unknown, measure, density, labelWidth) {
                cards.indices.any { i ->
                    val tag =
                        measure.measure(cards[i].label ?: unknown, Type.caption.digits).size.width
                    val name = measure.measure(carriers[i], Type.shortText).size.width
                    with(density) { tag + name + 24.dp.roundToPx() > labelWidth.roundToPx() }
                }
            }
        Column {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.sim),
                    Modifier.weight(1f),
                    style = Type.caption,
                    color = c.onSurfaceVariant,
                )
                Text(
                    targetsTitle,
                    Modifier.widthIn(min = width),
                    style = Type.caption,
                    color = c.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                Column(Modifier.widthIn(max = labelWidth).fillMaxHeight()) {
                    if (cards.isEmpty()) {
                        Row(
                            Modifier.heightIn(min = 48.dp).fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Symbol(R.drawable.ic_sim_card, 20, c.onSurfaceVariant)
                            Text(
                                if (state.access.phone) stringResource(R.string.no_sim)
                                else stringResource(R.string.sim_pending),
                                style = Type.body,
                                color = c.onSurfaceVariant,
                            )
                        }
                    } else
                        cards.forEachIndexed { i, card ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                SimLine(card, carriers[i], stacked)
                            }
                        }
                }
                RouteLines(
                    if (state.access.phone && cards.isEmpty() && state.status == Status.RUNNING)
                        Status.SETUP
                    else state.status,
                    connected,
                    targets,
                    Modifier.weight(1f).fillMaxHeight(),
                )
                Column(Modifier.width(width).fillMaxHeight()) {
                    repeat(targets) { index ->
                        val route = state.routes.getOrNull(index)
                        val target = route?.destination
                        val note =
                            when {
                                route == null -> stringResource(R.string.not_configured)
                                !route.enabled -> stringResource(R.string.disabled)
                                connected.none { index in it } ->
                                    stringResource(R.string.disconnected)
                                else -> null
                            }
                        Column(
                            Modifier.weight(1f)
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (target != null) {
                                Text(
                                    target.name,
                                    style = Type.label,
                                    color = if (note == null) c.onSurface else c.onSurfaceVariant,
                                )
                                Text(
                                    note ?: target.maskedTarget,
                                    style = Type.note.digits,
                                    color = c.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    emptyLabel,
                                    Modifier.drawBehind {
                                            val dash =
                                                PathEffect.dashPathEffect(
                                                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                                                )
                                            drawRoundRect(
                                                c.outline,
                                                cornerRadius = CornerRadius(12.dp.toPx()),
                                                style = Stroke(1.dp.toPx(), pathEffect = dash),
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    style = Type.body,
                                    color = c.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Sim.carrierLabel(): String {
    val name = carrier.ifEmpty { stringResource(R.string.unknown_carrier) }
    return if (embedded) stringResource(R.string.carrier_esim, name) else name
}

@Composable
private fun SimLine(sim: Sim, carrier: String, stacked: Boolean) {
    val c = MaterialTheme.colorScheme
    val name =
        @Composable {
            Text(
                carrier,
                style = Type.shortText,
                color = if (sim.carrier.isEmpty()) c.onSurfaceVariant else c.onSurface,
            )
        }
    val padding = Modifier.padding(vertical = 4.dp)
    if (stacked) {
        Column(padding, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SimTag(sim.number)
            name()
        }
    } else {
        Row(
            padding,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SimTag(sim.number)
            name()
        }
    }
}

@Composable
internal fun RouteLines(
    status: Status,
    connections: List<List<Int>>,
    targets: Int,
    modifier: Modifier,
) {
    val c = MaterialTheme.colorScheme
    val running = status == Status.RUNNING
    val interrupted = status == Status.INTERRUPTED
    val color = if (running) c.primary else c.outline
    val reveal = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(running) }
    LaunchedEffect(running) {
        val animate = running && !previous
        previous = running
        if (animate) {
            reveal.snapTo(0f)
            reveal.animateTo(
                1f,
                tween(
                    550,
                    easing = androidx.compose.animation.core.CubicBezierEasing(.2f, 0f, 0f, 1f),
                ),
            )
        } else reveal.snapTo(1f)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = if (running) 2.dp.toPx() else 1.75.dp.toPx()
            val dash =
                if (running) null
                else PathEffect.dashPathEffect(floatArrayOf(1.5.dp.toPx(), 5.dp.toPx()))
            val tipX = size.width - 1.dp.toPx()
            val end = if (status == Status.SETUP || interrupted) tipX else tipX - 4.dp.toPx()
            fun sourceY(i: Int) = (i + .5f) * size.height / connections.size
            fun targetY(i: Int) = (i + .5f) * size.height / targets
            val ends = connections.flatten().distinct()
            fun link(x1: Float, y1: Float, x2: Float, y2: Float, crossing: Boolean = false) {
                val bend = (x2 - x1) * .48f
                val path =
                    Path().apply {
                        moveTo(x1, y1)
                        cubicTo(x1 + bend, y1, x2 - bend, y2, x2, y2)
                    }
                if (crossing) drawPath(path, c.surface, style = Stroke(stroke + 3.dp.toPx()))
                drawPath(
                    path,
                    color,
                    style = Stroke(stroke, cap = StrokeCap.Round, pathEffect = dash),
                )
            }
            clipRect(right = size.width * reveal.value) {
                val bundle = connections.distinct().size == 1 && ends.isNotEmpty()
                if (
                    bundle &&
                        (connections.size > 2 || ends.size > 2 || size.height > size.width * 1.75f)
                ) {
                    val first = minOf(sourceY(0), targetY(ends.first()))
                    val last = maxOf(sourceY(connections.lastIndex), targetY(ends.last()))
                    val x = end / 2
                    val radius = minOf(5.dp.toPx(), end * .22f, (last - first) / 2)
                    val branches =
                        Path().apply {
                            moveTo(x, first + radius)
                            lineTo(x, last - radius)
                            fun branch(start: Float, y: Float) {
                                val turn =
                                    when (y) {
                                        first -> radius
                                        last -> -radius
                                        else -> 0f
                                    }
                                moveTo(start, y)
                                if (turn == 0f) lineTo(x, y)
                                else {
                                    lineTo(if (start < x) x - radius else x + radius, y)
                                    quadraticTo(x, y, x, y + turn)
                                }
                            }
                            for (i in connections.indices) branch(1.dp.toPx(), sourceY(i))
                            for (j in ends) branch(end, targetY(j))
                        }
                    drawPath(
                        branches,
                        color,
                        style = Stroke(stroke, cap = StrokeCap.Round, pathEffect = dash),
                    )
                } else if (bundle) {
                    val middle = size.height / 2f
                    val join = end * .42f
                    val split = end * .58f
                    for (i in connections.indices) link(1.dp.toPx(), sourceY(i), join, middle)
                    link(join, middle, split, middle)
                    for (j in ends) link(split, middle, end, targetY(j))
                } else {
                    connections.forEachIndexed { i, to ->
                        for (j in to) link(1.dp.toPx(), sourceY(i), end, targetY(j), true)
                    }
                }
                if (status != Status.SETUP && !interrupted) {
                    for (j in ends) {
                        val tip = Offset(tipX, targetY(j))
                        drawLine(color, Offset(end, tip.y), tip, stroke, StrokeCap.Round)
                        for (sign in listOf(-1, 1)) drawLine(
                            color,
                            tip,
                            tip + Offset(-5.dp.toPx(), sign * 5.dp.toPx()),
                            2.dp.toPx(),
                            StrokeCap.Round,
                        )
                    }
                }
            }
        }
        if (interrupted) {
            Box(Modifier.background(c.surface, RoundedCornerShape(10.dp))) {
                Symbol(R.drawable.ic_cancel_fill, 20, c.warn)
            }
        }
    }
}
