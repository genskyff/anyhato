package dev.binwalker.anyhato.ui.screens

import android.Manifest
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
        stringResource(R.string.consent_intro, stringResource(state.senderDisplay.senderHint)),
        style = Type.paragraph,
        color = c.onSurfaceVariant,
    )
    if (state.receiverDisplay != NumberDisplay.HIDDEN) {
        Text(
            state.receiverNumberHint(state.receiverDisplay),
            style = Type.paragraph,
            color = c.onSurfaceVariant,
        )
    }
    Text(
        stringResource(
            if (state.routing.automatic) R.string.consent_no_rules else R.string.consent_rules,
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
        value = state.senderDisplay,
        options = NumberDisplay.entries,
        label = { stringResource(it.label) },
        change = { display -> change { (it as SmsProfile).copy(senderDisplay = display) } },
        icon = CoreR.drawable.ic_lock,
        size = 2,
    ) { display ->
        Hint(stringResource(display.senderHint))
    }
    ChoiceSetting(
        title = stringResource(R.string.receiving_number),
        value = state.receiverDisplay,
        options = NumberDisplay.entries,
        label = { stringResource(it.label) },
        change = { display -> change { (it as SmsProfile).copy(receiverDisplay = display) } },
        icon = R.drawable.ic_sim_card,
        index = 1,
        size = 2,
        inactive =
            state.receiverDisplay != NumberDisplay.HIDDEN && state.missingNumberPermission != null,
    ) { display ->
        Hint(state.receiverNumberHint(display))
    }
}

private val NumberDisplay.label
    get() =
        when (this) {
            NumberDisplay.HIDDEN -> R.string.number_hidden
            NumberDisplay.MASKED -> R.string.number_masked
            NumberDisplay.FULL -> R.string.number_full
        }

private val NumberDisplay.senderHint
    get() =
        when (this) {
            NumberDisplay.HIDDEN -> R.string.sender_hidden_hint
            NumberDisplay.MASKED -> R.string.consent_mask
            NumberDisplay.FULL -> R.string.consent_full
        }

private val SmsUi.missingNumberPermission: Int?
    get() =
        when {
            !phoneAccess && !numberAccess -> R.string.number_needs_both
            !phoneAccess -> R.string.number_needs_sim
            !numberAccess -> R.string.number_needs_read
            else -> null
        }

@Composable
internal fun SmsUi.receiverNumberHint(display: NumberDisplay): String {
    val description =
        when (display) {
            NumberDisplay.HIDDEN -> return stringResource(R.string.receiver_hidden_hint)
            NumberDisplay.MASKED -> stringResource(R.string.receiver_consent_mask)
            NumberDisplay.FULL -> stringResource(R.string.receiver_consent_full)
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
            if (observe && activity.canReadCards())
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
        PermissionAction(state.state.granted, requestSms)
    }
    SettingRow(
        stringResource(R.string.phone),
        stringResource(R.string.phone_hint),
        index = 1,
        size = 4,
        icon = R.drawable.ic_sim_card,
    ) {
        PermissionAction(
            state.phoneAccess,
            reviewedRequest(Manifest.permission.READ_PHONE_STATE, requestPhone),
        )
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
    val blocked = !state.phoneAccess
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
internal fun PermissionReview(permission: String, cancel: () -> Unit, proceed: () -> Unit) {
    val use = SmsSource.permissions.single { it.name == permission }
    val reason =
        when (permission) {
            Manifest.permission.READ_SMS -> R.string.log_body_hint
            Manifest.permission.READ_PHONE_NUMBERS -> R.string.number_access_review
            else -> R.string.phone_access_review
        }
    Confirm(
        stringResource(use.fallback),
        stringResource(reason),
        stringResource(CoreR.string.ok),
        cancel,
        confirm = proceed,
    )
}

@Composable
internal fun reviewedRequest(permission: String, request: () -> Unit): () -> Unit {
    var review by rememberSaveable { mutableStateOf(false) }
    if (review) {
        PermissionReview(permission, { review = false }) {
            review = false
            request()
        }
    }
    return { review = true }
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
    val explain =
        reviewedRequest(permission) {
            if (denied) context.openAppSettings() else request.launch(permission)
        }
    if (!granted && denied) {
        TextButton(onClick = explain) {
            Text(stringResource(CoreR.string.settings), style = Type.label)
        }
    } else {
        PermissionAction(granted, explain)
    }
}
