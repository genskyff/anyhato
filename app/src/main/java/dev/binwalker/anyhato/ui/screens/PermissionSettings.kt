package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.control.NoticeAccess
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.HomeState

@Composable
internal fun PermissionSettings(
    state: HomeState,
    grants: Map<String, () -> Unit>,
    actions: Map<String, dev.binwalker.anyhato.forward.SourceActions>,
    requestNotices: () -> Unit,
) {
    var permissions by rememberSaveable { mutableStateOf(false) }
    if (permissions) PermissionSheet(state.registry) { permissions = false }

    SectionLabel(
        stringResource(R.string.permissions),
        stringResource(R.string.all_permissions),
    ) {
        permissions = true
    }
    state.configuredSources.forEach { ui ->
        key(ui.state.source.id) {
            if (state.multi) SectionLabel(stringResource(ui.state.source.title))
            ui.Permissions(
                grants.getValue(ui.state.source.id),
                actions.getValue(ui.state.source.id),
            )
        }
    }
    state.routes
        .mapNotNull { it.channelType }
        .distinct()
        .forEach { id ->
            key(id) { state.registry.channels.getValue(id).Permissions() }
        }
    Spacer(Modifier.height(4.dp))
    SettingRow(
        stringResource(R.string.notice_permission),
        stringResource(
            if (state.noticeAccess == NoticeAccess.CHANNEL_BLOCKED) R.string.notice_channel_blocked
            else R.string.notice_permission_hint,
        ),
        index = 0,
        size = 1,
        icon = R.drawable.ic_dove,
    ) {
        when (state.noticeAccess) {
            NoticeAccess.ALLOWED -> PermissionAction(true, requestNotices)
            NoticeAccess.PERMISSION -> PermissionAction(false, requestNotices)
            else ->
                TextButton(onClick = requestNotices) {
                    Text(stringResource(R.string.notice_settings), style = Type.label)
                }
        }
    }
    Hint(stringResource(R.string.local_privacy, stringResource(R.string.app_name)))
}
