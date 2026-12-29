package dev.binwalker.anyhato.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.binwalker.anyhato.core.R
import dev.binwalker.anyhato.ui.theme.Type

@Composable
fun AppDialog(
    title: String,
    action: String,
    cancel: () -> Unit,
    confirm: (() -> Unit)?,
    dismiss: String = stringResource(R.string.cancel),
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = cancel,
        properties =
            DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            enter.animateTo(1f, tween(280, easing = CubicBezierEasing(.05f, .7f, .1f, 1f)))
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.matchParentSize()
                    .background(c.scrim.copy(alpha = .36f * enter.value))
                    .pointerInput(cancel) {
                        detectTapGestures { cancel() }
                    },
            )
            Box(
                Modifier.safeDrawingPadding().padding(24.dp).graphicsLayer {
                    alpha = enter.value
                    scaleX = .94f + .06f * enter.value
                    scaleY = scaleX
                },
            ) {
                Column(
                    Modifier.widthIn(max = 348.dp)
                        .fillMaxWidth()
                        .background(c.surfaceContainerHigh, RoundedCornerShape(28.dp))
                        .semantics { paneTitle = title }
                        .pointerInput(Unit) { detectTapGestures {} }
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                ) {
                    Text(title, style = Type.title)
                    Spacer(Modifier.height(12.dp))
                    content()
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (confirm != null)
                            Action(
                                dismiss,
                                cancel,
                                background = Color.Transparent,
                                foreground = c.primary,
                            )
                        Action(
                            action,
                            confirm ?: cancel,
                            background = if (destructive) c.error else c.primary,
                            foreground = if (destructive) c.onError else c.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Confirm(
    title: String,
    text: String,
    action: String,
    cancel: () -> Unit,
    destructive: Boolean = false,
    confirm: (() -> Unit)? = null,
) {
    AppDialog(title, action, cancel, confirm, destructive = destructive) {
        Text(text, style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
