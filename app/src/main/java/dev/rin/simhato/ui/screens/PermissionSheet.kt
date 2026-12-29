package dev.rin.simhato.ui.screens

import android.Manifest.permission
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.ui.theme.Type

internal class PermissionUse(val name: String, val fallback: Int, val purpose: Int)

internal val permissionGroups =
    listOf(
        R.string.permissions to
            listOf(PermissionUse(permission.RECEIVE_SMS, R.string.sms, R.string.sms_hint)),
        R.string.optional_permission to
            listOf(
                PermissionUse(permission.READ_PHONE_STATE, R.string.phone, R.string.phone_hint),
                PermissionUse(
                    permission.READ_PHONE_NUMBERS,
                    R.string.read_numbers,
                    R.string.read_numbers_hint,
                ),
                PermissionUse(
                    permission.READ_SMS,
                    R.string.search_inbox,
                    R.string.search_inbox_hint,
                ),
                PermissionUse(
                    permission.POST_NOTIFICATIONS,
                    R.string.notice_permission,
                    R.string.notice_permission_hint,
                ),
            ),
        R.string.automatic_permissions to
            listOf(
                PermissionUse(
                    permission.INTERNET,
                    R.string.network_access,
                    R.string.network_purpose,
                ),
                PermissionUse(
                    permission.ACCESS_NETWORK_STATE,
                    R.string.network_state,
                    R.string.network_state_purpose,
                ),
                PermissionUse(
                    permission.RECEIVE_BOOT_COMPLETED,
                    R.string.boot_access,
                    R.string.boot_purpose,
                ),
                PermissionUse(
                    permission.FOREGROUND_SERVICE,
                    R.string.service_access,
                    R.string.service_purpose,
                ),
                PermissionUse(permission.WAKE_LOCK, R.string.wake_access, R.string.wake_purpose),
            ),
    )

@Composable
internal fun PermissionSheet(close: () -> Unit) {
    val pm = LocalContext.current.packageManager
    val locales = LocalConfiguration.current.locales
    InfoSheet(R.string.all_permissions, R.string.permissions_intro, close) {
        permissionGroups.forEach { (title, uses) ->
            Text(
                stringResource(title),
                Modifier.padding(top = 20.dp).semantics { heading() },
                style = Type.heading,
                color = MaterialTheme.colorScheme.primary,
            )
            uses.forEach { use ->
                val label =
                    remember(use, locales) {
                        try {
                            pm.getPermissionInfo(use.name, 0).loadLabel(pm).toString().takeUnless {
                                it.isBlank() || it == use.name
                            }
                        } catch (_: PackageManager.NameNotFoundException) {
                            null
                        }
                    }
                PermissionLine(label ?: stringResource(use.fallback), use.purpose)
            }
        }
        PermissionLine(stringResource(R.string.internal_permission), R.string.internal_purpose)
    }
}

@Composable
private fun PermissionLine(label: String, purpose: Int) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(label, style = Type.body)
        Text(
            stringResource(purpose),
            style = Type.description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
