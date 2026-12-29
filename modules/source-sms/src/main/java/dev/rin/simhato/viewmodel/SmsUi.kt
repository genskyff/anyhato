package dev.rin.simhato.viewmodel

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import dev.rin.simhato.data.canReadInbox
import dev.rin.simhato.forward.*
import dev.rin.simhato.ui.screens.*

class SmsUi(
    override val state: SourceState,
    override val access: Access,
    override val cards: List<Sim>,
    val modemCount: Int = 0,
    val numberAccess: Boolean = false,
    val inboxAccess: Boolean = false,
    val currentSenderCards: Map<String, Sim> = emptyMap(),
) : SourceUi, SmsRuleState {
    val profile = state.profile as SmsProfile
    val observeCards
        get() = access.phone && (state.granted || state.agreed)

    val showFullSender
        get() = profile.showFullSender

    val receiverDisplay
        get() = profile.receiverDisplay

    val recordReceiver
        get() = profile.recordReceiver

    val logs
        get() = state.logs

    val today
        get() = state.today

    override val routes
        get() = state.routes

    override val rules = state.rules.map { it as Rule }
    override val routing = Routing(routes, rules)
    override val slots =
        ((1..modemCount).toList() + cards.mapNotNull { it.number }).distinct().sorted()
    override val summary = routing.summary(access, state.agreed, state.enabled, cards)
    val status
        get() = summary.status

    @Composable override fun rememberGrant(actions: SourceActions) = smsGrant(this, actions)

    @Composable
    override fun Permissions(grant: () -> Unit, actions: SourceActions) =
        SmsPermissions(this, grant, actions)

    @Composable override fun Preferences(change: ChangeProfile) = SmsPreferences(this, change)

    @Composable
    override fun LogOptions(change: ChangeProfile) {
        RecordReceiverRow(this) { value ->
            change { (it as SmsProfile).copy(recordReceiver = value) }
        }
    }

    @Composable override fun Consent() = SmsConsent(this)

    @Composable
    override fun Rules(back: () -> Unit, edit: (String?) -> Unit, toggle: (String) -> Unit) =
        RulesScreen(this, back, edit, toggle)

    override fun ruleForm(id: String?, defaultName: (Int) -> String): RuleForm {
        val draft = RuleDraft(rules.find { it.id == id }, this, defaultName)
        return RuleForm { ui, back, save, delete ->
            RuleEditor(draft, ui as SmsUi, back, save, delete)
        }
    }

    @Composable
    override fun Overview(expanded: Boolean, details: () -> Unit, toggle: () -> Unit) =
        HomePaths(this, expanded, details, toggle)

    @Composable
    override fun Paths(back: () -> Unit, edit: (String?) -> Unit, configure: (String?) -> Unit) =
        ForwardPathsScreen(this, back, edit, configure)

    @Composable
    override fun logs(
        width: Dp,
        stuck: Boolean,
        expanded: Boolean,
        toggle: () -> Unit,
        resetScroll: (Boolean) -> Unit,
        configure: (String?) -> Unit,
    ) = smsLogs(this, width, stuck, expanded, toggle, resetScroll, configure)

    companion object {
        fun load(context: Context, state: SourceState): SmsUi {
            val inspect = state.granted || state.agreed
            val subscriptions = if (inspect) context.subscriptions() else emptyList()
            val numbers = context.canReadNumbers()
            return SmsUi(
                state,
                context.access(),
                subscriptions.map { it.sim },
                if (inspect)
                    context.getSystemService(TelephonyManager::class.java)?.activeModemCount ?: 0
                else 0,
                numbers,
                context.canReadInbox(),
                if (numbers && subscriptions.isNotEmpty())
                    context.currentSenderCards(subscriptions, state.logs)
                else emptyMap(),
            )
        }
    }
}
