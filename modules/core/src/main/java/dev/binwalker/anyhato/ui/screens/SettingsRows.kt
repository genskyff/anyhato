package dev.binwalker.anyhato.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.binwalker.anyhato.core.R
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.ui.theme.digits
import dev.binwalker.anyhato.ui.theme.onWarnContainer
import dev.binwalker.anyhato.ui.theme.success
import dev.binwalker.anyhato.ui.theme.warnContainer

fun groupedRowShape(index: Int, size: Int): RoundedCornerShape {
    val top = if (index == 0) 12.dp else 4.dp
    val bottom = if (index == size - 1) 12.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun <T : Any> ChoiceSetting(
    title: String,
    value: T,
    options: List<T>,
    label: @Composable (T) -> String,
    change: (T) -> Unit,
    icon: Int,
    index: Int = 0,
    size: Int = 1,
    inactive: Boolean = false,
    hint: @Composable (T) -> Unit,
) {
    val current = label(value)
    var pending by rememberSaveable { mutableStateOf<T?>(null) }
    SettingRow(
        title,
        if (inactive) stringResource(R.string.inactive_option, current) else current,
        index,
        size,
        icon,
        click = { pending = value },
    )
    val selected = pending ?: return
    AppDialog(
        title,
        stringResource(R.string.ok),
        { pending = null },
        {
            pending = null
            if (selected != value) change(selected)
        },
    ) {
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                ChoiceOption(label(option), option == selected) { pending = option }
            }
        }
        hint(selected)
    }
}

@Composable
private fun ChoiceOption(label: String, selected: Boolean, choose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = choose),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Text(label, style = Type.body)
    }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    index: Int = 0,
    size: Int = 1,
    icon: Int,
    click: (() -> Unit)? = null,
    disabledReason: String? = null,
    end: @Composable (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    if (index != 0) Spacer(Modifier.height(2.dp))
    Row(
        Modifier.fillMaxWidth()
            .clip(groupedRowShape(index, size))
            .background(c.surfaceContainer)
            .then(
                when {
                    disabledReason != null ->
                        Modifier.clickable(role = Role.Button, onClickLabel = disabledReason) {
                            Toast.makeText(context, disabledReason, Toast.LENGTH_SHORT).show()
                        }
                    click != null -> Modifier.clickable(role = Role.Button, onClick = click)
                    else -> Modifier
                },
            )
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .then(if (disabledReason == null) Modifier else Modifier.alpha(.68f))
                .heightIn(min = if (subtitle == null) 56.dp else 72.dp)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Symbol(icon, 24, c.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.heading.copy(lineBreak = Type.shortText.lineBreak))
                if (subtitle != null)
                    Text(
                        subtitle,
                        modifier = Modifier.fillMaxWidth(),
                        style = Type.description.digits,
                        color = c.onSurfaceVariant,
                    )
            }
            if (click != null) Symbol(R.drawable.ic_chevron_right, 20, c.onSurfaceVariant)
        }
        end?.invoke()
    }
}

@Composable
fun SectionToggle(
    title: String,
    expanded: Boolean,
    toggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val action =
        stringResource(if (expanded) R.string.collapse_section else R.string.expand_section, title)
    Row(
        modifier
            .clickable(role = Role.Button, onClickLabel = action, onClick = toggle)
            .heightIn(min = 48.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = Type.heading, modifier = Modifier.weight(1f, fill = false))
        Box(Modifier.rotate(if (expanded) -90f else 90f)) {
            Symbol(R.drawable.ic_chevron_right, 18, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PermissionAction(granted: Boolean, request: () -> Unit) {
    if (granted) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val color = MaterialTheme.colorScheme.success
            Symbol(R.drawable.ic_check, 16, color)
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

fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()),
    )
}
