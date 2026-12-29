package dev.binwalker.anyhato.forward

import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.StringRes

enum class PermissionKind {
    REQUIRED,
    OPTIONAL,
    AUTOMATIC,
}

data class PermissionUse(
    val name: String,
    @StringRes val fallback: Int,
    @StringRes val purpose: Int,
    val kind: PermissionKind = PermissionKind.REQUIRED,
)

fun List<PermissionUse>.granted(context: Context): Boolean = all {
    it.kind != PermissionKind.REQUIRED ||
        context.checkSelfPermission(it.name) == PackageManager.PERMISSION_GRANTED
}
