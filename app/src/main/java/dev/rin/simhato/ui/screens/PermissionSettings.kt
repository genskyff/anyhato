package dev.rin.simhato.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.rin.simhato.R
import dev.rin.simhato.control.NoticeAccess
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.onWarnContainer
import dev.rin.simhato.ui.theme.success
import dev.rin.simhato.ui.theme.warnContainer
import dev.rin.simhato.viewmodel.HomeState

@Composable
internal fun PermissionSettings(
    state: HomeState,
    requestSms: () -> Unit,
    requestPhone: () -> Unit,
    requestNotices: () -> Unit,
    refreshPermissions: () -> Unit,
) {
    var permissions by rememberSaveable { mutableStateOf(false) }
    if (permissions) PermissionSheet { permissions = false }

    SectionLabel(
        stringResource(R.string.permissions),
        stringResource(R.string.all_permissions),
    ) {
        permissions = true
    }
    SettingRow(
        stringResource(R.string.sms),
        stringResource(R.string.sms_hint),
        icon = R.drawable.ic_sms,
    ) {
        PermissionAction(state.access.sms, requestSms)
    }
    SectionLabel(stringResource(R.string.optional_permission))
    SettingRow(
        stringResource(R.string.phone),
        stringResource(R.string.phone_hint),
        size = 4,
        icon = R.drawable.ic_sim_card,
    ) {
        PermissionAction(state.access.phone, requestPhone)
    }
    NumberPermissionRow(state, refreshPermissions)
    SettingRow(
        stringResource(R.string.search_inbox),
        stringResource(R.string.search_inbox_hint),
        index = 2,
        size = 4,
        icon = R.drawable.ic_sms,
    ) {
        OptionalPermissionAction(
            Manifest.permission.READ_SMS,
            state.inboxAccess,
            refreshPermissions,
        )
    }
    SettingRow(
        stringResource(R.string.notice_permission),
        stringResource(
            if (state.noticeAccess == NoticeAccess.CHANNEL_BLOCKED) R.string.notice_channel_blocked
            else R.string.notice_permission_hint,
        ),
        index = 3,
        size = 4,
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
    Hint(stringResource(R.string.local_privacy))
}

@Composable
private fun NumberPermissionRow(state: HomeState, refresh: () -> Unit) {
    val blocked = !state.access.phone
    SettingRow(
        stringResource(R.string.read_numbers),
        when {
            !blocked -> stringResource(R.string.read_numbers_hint)
            state.numberAccess ->
                stringResource(R.string.number_inactive, stringResource(R.string.number_needs_sim))
            else -> stringResource(R.string.number_needs_sim)
        },
        index = 1,
        size = 4,
        icon = R.drawable.ic_call,
        disabledReason = if (blocked) stringResource(R.string.number_needs_sim) else null,
    ) {
        if (blocked) {
            Text(
                stringResource(if (state.numberAccess) R.string.granted else R.string.not_granted),
                style = Type.shortText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            OptionalPermissionAction(
                Manifest.permission.READ_PHONE_NUMBERS,
                state.numberAccess,
                refresh,
            )
        }
    }
}

@Composable
private fun OptionalPermissionAction(permission: String, granted: Boolean, refresh: () -> Unit) {
    val context = LocalContext.current
    var denied by rememberSaveable(granted) { mutableStateOf(false) }
    val request =
        rememberLauncherForActivityResult(RequestPermission()) {
            denied = !it
            refresh()
        }
    if (!granted && denied) {
        TextButton(onClick = context::openAppSettings) {
            Text(stringResource(R.string.settings), style = Type.label)
        }
    } else {
        PermissionAction(granted) { request.launch(permission) }
    }
}

@Composable
private fun PermissionAction(granted: Boolean, request: () -> Unit) {
    if (granted) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val color = MaterialTheme.colorScheme.success
            Symbol(CoreR.drawable.ic_check, 16, color)
            Text(stringResource(R.string.granted), style = Type.shortText, color = color)
        }
    } else {
        Action(
            stringResource(R.string.allow),
            request,
            background = warnContainer,
            foreground = onWarnContainer,
        )
    }
}

internal fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()),
    )
}
