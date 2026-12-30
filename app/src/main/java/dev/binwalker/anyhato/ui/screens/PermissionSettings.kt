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
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.SourceActions
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.HomeState

@Composable
internal fun rememberSettingsGrant(
    state: HomeState,
    configure: (String?) -> Unit,
    setSource: (String) -> Unit,
    grants: Map<String, () -> Unit>,
): (String) -> Unit {
    var consentId by rememberSaveable { mutableStateOf<String?>(null) }
    consentId?.let { id ->
        val ui = state.source(id)
        val blocked = ui.state.blockedReason
        val dismiss = { consentId = null }
        when {
            blocked != null ->
                Confirm(
                    stringResource(ui.state.source.title),
                    stringResource(blocked),
                    stringResource(CoreR.string.got_it),
                    dismiss,
                )
            state.routes.isEmpty() ->
                Confirm(
                    stringResource(R.string.configure_title),
                    stringResource(R.string.target_before_access),
                    stringResource(R.string.open_setup),
                    dismiss,
                ) {
                    dismiss()
                    configure(null)
                }
            else ->
                ConsentDialog(ui, state.registry, dismiss, agreeOnly = !state.enabled) {
                    dismiss()
                    if (ui.state.granted) setSource(id) else grants.getValue(id)()
                }
        }
    }
    return { consentId = it }
}

@Composable
internal fun PermissionSettings(
    state: HomeState,
    back: () -> Unit,
    grant: (String) -> Unit,
    actions: Map<String, SourceActions>,
    requestNotices: () -> Unit,
) {
    var permissions by rememberSaveable { mutableStateOf(false) }
    if (permissions) PermissionSheet(state.registry) { permissions = false }

    EditorPage(stringResource(R.string.permissions), back) {
        state.configuredSources.forEach { ui ->
            key(ui.state.source.id) {
                if (state.multi) SectionLabel(stringResource(ui.state.source.title))
                ui.Permissions(
                    { grant(ui.state.source.id) },
                    actions.getValue(ui.state.source.id),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        SettingRow(
            stringResource(R.string.notice_permission),
            stringResource(
                if (state.noticeAccess == NoticeAccess.CHANNEL_BLOCKED)
                    R.string.notice_channel_blocked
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
        TextButton(onClick = { permissions = true }) {
            Text(stringResource(R.string.all_permissions), style = Type.label)
        }
    }
}
