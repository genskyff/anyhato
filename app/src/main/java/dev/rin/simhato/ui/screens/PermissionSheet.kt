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
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.PermissionKind
import dev.rin.simhato.forward.PermissionUse
import dev.rin.simhato.forward.Registry
import dev.rin.simhato.ui.theme.Type

internal data class Disclosure(val name: String, val fallback: Int, val purposes: List<Int>)

internal fun permissionGroups(registry: Registry): List<Pair<Int, List<Disclosure>>> {
    val uses =
        registry.sources.values.flatMap { it.permissions } +
            registry.channels.values.flatMap { it.permissions } +
            listOf(
                PermissionUse(
                    permission.POST_NOTIFICATIONS,
                    R.string.notice_permission,
                    R.string.notice_permission_hint,
                    PermissionKind.OPTIONAL,
                ),
                PermissionUse(
                    permission.ACCESS_NETWORK_STATE,
                    R.string.network_state,
                    R.string.network_state_purpose,
                    PermissionKind.AUTOMATIC,
                ),
                PermissionUse(
                    permission.RECEIVE_BOOT_COMPLETED,
                    R.string.boot_access,
                    R.string.boot_purpose,
                    PermissionKind.AUTOMATIC,
                ),
                PermissionUse(
                    permission.FOREGROUND_SERVICE,
                    R.string.service_access,
                    R.string.service_purpose,
                    PermissionKind.AUTOMATIC,
                ),
                PermissionUse(
                    permission.WAKE_LOCK,
                    R.string.wake_access,
                    R.string.wake_purpose,
                    PermissionKind.AUTOMATIC,
                ),
            )
    // 同一权限可能被多个模块使用，保留所有用途，并按最高要求归类。
    val groups =
        uses
            .groupBy { it.name }
            .values
            .groupBy({ group -> group.minOf { it.kind } }) { group ->
                val main = group.minWith(compareBy({ it.kind }, { it.fallback }))
                Disclosure(main.name, main.fallback, group.map { it.purpose }.distinct().sorted())
            }
    return PermissionKind.entries.mapNotNull { kind ->
        val title =
            when (kind) {
                PermissionKind.REQUIRED -> R.string.permissions
                PermissionKind.OPTIONAL -> CoreR.string.optional_permission
                PermissionKind.AUTOMATIC -> R.string.automatic_permissions
            }
        groups[kind]?.let { title to it }
    }
}

@Composable
internal fun PermissionSheet(registry: Registry, close: () -> Unit) {
    val pm = LocalContext.current.packageManager
    val locales = LocalConfiguration.current.locales
    InfoSheet(R.string.all_permissions, R.string.permissions_intro, close) {
        permissionGroups(registry).forEach { (title, uses) ->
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
                PermissionLine(label ?: stringResource(use.fallback), use.purposes)
            }
        }
        PermissionLine(
            stringResource(R.string.internal_permission),
            listOf(R.string.internal_purpose),
        )
    }
}

@Composable
private fun PermissionLine(label: String, purposes: List<Int>) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(label, style = Type.body)
        Text(
            purposes.map { stringResource(it) }.joinToString("\n"),
            style = Type.description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
