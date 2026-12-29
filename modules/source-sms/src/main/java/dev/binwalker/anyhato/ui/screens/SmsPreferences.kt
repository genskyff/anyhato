package dev.binwalker.anyhato.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.source.sms.R
import dev.binwalker.anyhato.ui.*
import dev.binwalker.anyhato.ui.theme.Type
import dev.binwalker.anyhato.viewmodel.SmsUi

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
    SectionLabel(stringResource(R.string.sms_settings))
    ChoiceSetting(
        title = stringResource(R.string.sender_number),
        value = state.showFullSender,
        options = listOf(false, true),
        label = { stringResource(if (it) R.string.number_full else R.string.number_masked) },
        change = { full -> change { (it as SmsProfile).copy(showFullSender = full) } },
        icon = CoreR.drawable.ic_lock,
        size = 2,
    ) { full ->
        Hint(stringResource(if (full) R.string.consent_full else R.string.consent_mask))
    }
    ChoiceSetting(
        title = stringResource(R.string.receiving_number),
        value = state.receiverDisplay,
        options = ReceiverDisplay.entries,
        label = { stringResource(it.label) },
        change = { display -> change { (it as SmsProfile).copy(receiverDisplay = display) } },
        icon = R.drawable.ic_sim_card,
        index = 1,
        size = 2,
        inactive =
            state.receiverDisplay != ReceiverDisplay.HIDDEN &&
                state.missingNumberPermission != null,
    ) { display ->
        Hint(state.receiverNumberHint(display))
    }
}

private val ReceiverDisplay.label
    get() =
        when (this) {
            ReceiverDisplay.HIDDEN -> R.string.number_hidden
            ReceiverDisplay.MASKED -> R.string.number_masked
            ReceiverDisplay.FULL -> R.string.number_full
        }

private val SmsUi.missingNumberPermission: Int?
    get() =
        when {
            !access.phone && !numberAccess -> R.string.number_needs_both
            !access.phone -> R.string.number_needs_sim
            !numberAccess -> R.string.number_needs_read
            else -> null
        }

@Composable
internal fun SmsUi.receiverNumberHint(display: ReceiverDisplay): String {
    val description =
        when (display) {
            ReceiverDisplay.HIDDEN -> return stringResource(R.string.receiver_hidden_hint)
            ReceiverDisplay.MASKED -> stringResource(R.string.receiver_consent_mask)
            ReceiverDisplay.FULL -> stringResource(R.string.receiver_consent_full)
        }
    val missing = missingNumberPermission ?: return description
    return stringResource(R.string.receiver_pending, description, stringResource(missing))
}

@Composable
internal fun RecordReceiverRow(state: SmsUi, change: (Boolean) -> Unit) {
    val title = stringResource(R.string.record_receiver)
    val missing = state.missingNumberPermission
    val description =
        if (state.recordReceiver && missing != null)
            stringResource(R.string.number_inactive, stringResource(missing))
        else stringResource(R.string.record_receiver_hint)
    SettingRow(title, description, icon = R.drawable.ic_sim_card) {
        ForwardSwitch(state.recordReceiver, true, { change(!state.recordReceiver) }, title)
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
        size = 4,
    ) {
        PermissionAction(state.access.sms, requestSms)
    }
    SettingRow(
        stringResource(R.string.phone),
        stringResource(R.string.phone_hint),
        index = 1,
        size = 4,
        icon = R.drawable.ic_sim_card,
    ) {
        PermissionAction(state.access.phone, requestPhone)
    }
    NumberPermissionRow(state, refreshPermissions)
    SettingRow(
        stringResource(R.string.search_inbox),
        stringResource(R.string.search_inbox_hint),
        index = 3,
        size = 4,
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
        index = 2,
        size = 4,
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
