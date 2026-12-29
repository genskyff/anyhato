package dev.rin.simhato.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.*
import dev.rin.simhato.source.sms.R
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.viewmodel.SmsUi

@Composable
internal fun SmsConsent(state: SmsUi) {
    val c = MaterialTheme.colorScheme
    Text(
        stringResource(
            R.string.consent_intro,
            stringResource(
                if (state.showFullSender) R.string.consent_full else R.string.consent_mask,
            ),
        ),
        style = Type.paragraph,
        color = c.onSurfaceVariant,
    )
    if (state.receiverDisplay != ReceiverDisplay.HIDDEN) {
        Text(
            state.receiverNumberHint(state.receiverDisplay),
            style = Type.paragraph,
            color = c.onSurfaceVariant,
        )
    }
    Text(
        stringResource(
            if (state.routing.activeRules.isEmpty()) R.string.consent_no_rules
            else R.string.consent_rules,
        ),
        style = Type.paragraph,
        color = c.onSurfaceVariant,
    )
}

@Composable
internal fun SmsPreferences(state: SmsUi, change: ChangeProfile) {
    SenderDisplayRow(state.showFullSender) {
        change {
            val profile = it as SmsProfile
            profile.copy(showFullSender = !profile.showFullSender)
        }
    }
    ReceiverDisplayRow(state) { value ->
        change { (it as SmsProfile).copy(receiverDisplay = value) }
    }
}

@Composable
private fun SenderDisplayRow(full: Boolean, toggle: () -> Unit) {
    val title = stringResource(R.string.sender_number)
    var selection by rememberSaveable { mutableStateOf<Boolean?>(null) }
    SettingRow(
        title,
        stringResource(if (full) R.string.number_full else R.string.number_masked),
        size = 2,
        icon = CoreR.drawable.ic_lock,
        click = { selection = full },
    )
    selection?.let { next ->
        AppDialog(
            title,
            stringResource(CoreR.string.ok),
            { selection = null },
            {
                selection = null
                if (full != next) toggle()
            },
        ) {
            Column(Modifier.selectableGroup()) {
                ChoiceOption(stringResource(R.string.number_masked), !next) { selection = false }
                ChoiceOption(stringResource(R.string.number_full), next) { selection = true }
            }
            Hint(stringResource(if (next) R.string.consent_full else R.string.consent_mask))
        }
    }
}

private val ReceiverDisplay.label
    get() =
        when (this) {
            ReceiverDisplay.HIDDEN -> R.string.number_hidden
            ReceiverDisplay.MASKED -> R.string.number_masked
            ReceiverDisplay.FULL -> R.string.number_full
        }

private val SmsUi.hasNumberPermissions
    get() = access.phone && numberAccess

@Composable
internal fun SmsUi.receiverNumberHint(display: ReceiverDisplay): String {
    val description =
        when (display) {
            ReceiverDisplay.HIDDEN -> return stringResource(R.string.receiver_hidden_hint)
            ReceiverDisplay.MASKED -> stringResource(R.string.receiver_consent_mask)
            ReceiverDisplay.FULL -> stringResource(R.string.receiver_consent_full)
        }
    return if (hasNumberPermissions) description
    else stringResource(R.string.receiver_pending, description)
}

@Composable
private fun ReceiverDisplayRow(state: SmsUi, change: (ReceiverDisplay) -> Unit) {
    val display = state.receiverDisplay
    val inactive = display != ReceiverDisplay.HIDDEN && !state.hasNumberPermissions
    var prompt by rememberSaveable { mutableStateOf<ReceiverDisplay?>(null) }
    val title = stringResource(R.string.receiving_number)
    val label = stringResource(display.label)
    SettingRow(
        title,
        if (inactive) stringResource(CoreR.string.inactive_option, label) else label,
        index = 1,
        size = 2,
        icon = R.drawable.ic_sim_card,
        click = { prompt = display },
    )
    prompt?.let { next ->
        AppDialog(
            title,
            stringResource(CoreR.string.ok),
            { prompt = null },
            {
                prompt = null
                if (next != display) change(next)
            },
        ) {
            Column(Modifier.selectableGroup()) {
                ReceiverDisplay.entries.forEach { option ->
                    ChoiceOption(stringResource(option.label), option == next) { prompt = option }
                }
            }
            Hint(state.receiverNumberHint(next))
        }
    }
}

@Composable
internal fun RecordReceiverRow(state: SmsUi, change: (Boolean) -> Unit) {
    val title = stringResource(R.string.record_receiver)
    val description =
        if (state.recordReceiver && !state.hasNumberPermissions) {
            val missing =
                when {
                    !state.access.phone && !state.numberAccess -> R.string.number_needs_both
                    !state.access.phone -> R.string.number_needs_sim
                    else -> R.string.number_needs_read
                }
            stringResource(R.string.number_inactive, stringResource(missing))
        } else stringResource(R.string.record_receiver_hint)
    SettingRow(title, description, icon = R.drawable.ic_sim_card) {
        ForwardSwitch(state.recordReceiver, true, false, { change(!state.recordReceiver) }, title)
    }
}

@Composable
private fun permissionRequest(permission: String, asked: Boolean, onAsked: () -> Unit): () -> Unit {
    val activity = checkNotNull(LocalActivity.current)
    val request = rememberLauncherForActivityResult(RequestPermission()) { onAsked() }
    return {
        if (asked && !activity.shouldShowRequestPermissionRationale(permission))
            activity.openAppSettings()
        else request.launch(permission)
    }
}

@Composable
internal fun smsGrant(state: SmsUi, actions: SourceActions): () -> Unit {
    val activity = checkNotNull(LocalActivity.current)
    val observe = state.observeCards
    LifecycleResumeEffect(observe) {
        val manager =
            if (
                observe &&
                    activity.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
                        PackageManager.PERMISSION_GRANTED
            )
                activity.getSystemService(SubscriptionManager::class.java)
            else null
        val listener =
            object : SubscriptionManager.OnSubscriptionsChangedListener() {
                override fun onSubscriptionsChanged() = actions.refresh()
            }
        manager?.addOnSubscriptionsChangedListener(activity.mainExecutor, listener)
        onPauseOrDispose { manager?.removeOnSubscriptionsChangedListener(listener) }
    }
    return permissionRequest(Manifest.permission.RECEIVE_SMS, state.profile.askedSms) {
        actions.change { (it as SmsProfile).copy(askedSms = true) }
    }
}

@Composable
internal fun SmsPermissions(state: SmsUi, requestSms: () -> Unit, actions: SourceActions) {
    val requestPhone =
        permissionRequest(Manifest.permission.READ_PHONE_STATE, state.profile.askedPhone) {
            actions.change { (it as SmsProfile).copy(askedPhone = true) }
        }
    val refreshPermissions = actions.refresh
    SettingRow(
        stringResource(R.string.sms),
        stringResource(R.string.sms_hint),
        icon = R.drawable.ic_sms,
    ) {
        PermissionAction(state.access.sms, requestSms)
    }
    SectionLabel(stringResource(CoreR.string.optional_permission))
    SettingRow(
        stringResource(R.string.phone),
        stringResource(R.string.phone_hint),
        size = 3,
        icon = R.drawable.ic_sim_card,
    ) {
        PermissionAction(state.access.phone, requestPhone)
    }
    NumberPermissionRow(state, refreshPermissions)
    SettingRow(
        stringResource(R.string.search_inbox),
        stringResource(R.string.search_inbox_hint),
        index = 2,
        size = 3,
        icon = R.drawable.ic_sms,
    ) {
        OptionalPermissionAction(
            Manifest.permission.READ_SMS,
            state.inboxAccess,
            refreshPermissions,
        )
    }
}

@Composable
private fun NumberPermissionRow(state: SmsUi, refresh: () -> Unit) {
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
        size = 3,
        icon = R.drawable.ic_call,
        disabledReason = if (blocked) stringResource(R.string.number_needs_sim) else null,
    ) {
        if (blocked) {
            Text(
                stringResource(
                    if (state.numberAccess) CoreR.string.granted else R.string.not_granted,
                ),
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
            Text(stringResource(CoreR.string.settings), style = Type.label)
        }
    } else {
        PermissionAction(granted) { request.launch(permission) }
    }
}
