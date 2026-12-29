package dev.rin.simhato.viewmodel

import dev.rin.simhato.control.NoticeAccess
import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.forward.Access
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.MessageTemplate
import dev.rin.simhato.forward.ReceiverDisplay
import dev.rin.simhato.forward.Route
import dev.rin.simhato.forward.Routing
import dev.rin.simhato.forward.Rule
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.summary
import java.time.LocalDate

internal data class HomeState(
    override val routes: List<Route>,
    override val access: Access,
    val agreed: Boolean,
    val enabled: Boolean,
    override val cards: List<Sim>,
    val logs: List<LogEntry>,
    val askedSms: Boolean = false,
    val askedPhone: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    override val rules: List<Rule> = emptyList(),
    val modemCount: Int = 0,
    val showFullSender: Boolean = false,
    val receiverDisplay: ReceiverDisplay = ReceiverDisplay.HIDDEN,
    val noticeMode: NoticeMode = NoticeMode.WITH_ICON,
    val askedNotifications: Boolean = false,
    val noticeAccess: NoticeAccess = NoticeAccess.ALLOWED,
    val recordReceiver: Boolean = false,
    val numberAccess: Boolean = false,
    val inboxAccess: Boolean = false,
    val currentSenderCards: Map<String, Sim> = emptyMap(),
    val templates: List<MessageTemplate> = emptyList(),
) : SmsRuleState {
    override val routing = Routing(routes, rules)
    override val slots =
        ((1..modemCount).toList() + cards.mapNotNull { it.number }).distinct().sorted()

    val summary = routing.summary(access, agreed, enabled, cards)
    val status
        get() = summary.status

    val needsNotificationPrompt
        get() =
            enabled &&
                agreed &&
                noticeMode != NoticeMode.OFF &&
                !askedNotifications &&
                noticeAccess == NoticeAccess.PERMISSION

    val setupStep
        get() =
            when {
                routes.isEmpty() -> 1
                agreed -> null
                !access.sms -> 2
                else -> 3
            }
}
