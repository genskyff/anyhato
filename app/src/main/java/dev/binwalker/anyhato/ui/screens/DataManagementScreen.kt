package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.SourceActions
import dev.binwalker.anyhato.ui.Confirm
import dev.binwalker.anyhato.ui.EditorPage
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.HomeState

@Composable
internal fun DataManagementScreen(
    state: HomeState,
    back: () -> Unit,
    actions: Map<String, SourceActions>,
    deleteLogs: () -> Unit,
    clearAppData: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    EditorPage(stringResource(R.string.data_management), back) {
        state.configuredSources.forEach { ui ->
            key(ui.state.source.id) {
                ui.LogOptions(actions.getValue(ui.state.source.id).change)
            }
        }
        Spacer(Modifier.height(12.dp))
        CleanupButton(
            R.string.delete_logs,
            R.string.delete_logs_hint,
            CoreR.string.delete,
            c.primary,
            enabled = state.hasLogs,
            onConfirm = deleteLogs,
        )
        Spacer(Modifier.height(8.dp))
        CleanupButton(
            R.string.clear_data,
            R.string.clear_data_hint,
            R.string.clear_and_exit,
            c.error,
            onConfirm = clearAppData,
        )
    }
}

@Composable
private fun CleanupButton(
    label: Int,
    hint: Int,
    action: Int,
    color: Color,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    val title = stringResource(label)
    FilledTonalButton(
        onClick = { confirming = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = color,
            ),
    ) {
        Text(title, style = Type.label)
    }
    if (confirming) {
        Confirm(
            title,
            stringResource(hint),
            stringResource(action),
            { confirming = false },
            destructive = true,
        ) {
            confirming = false
            onConfirm()
        }
    }
}
