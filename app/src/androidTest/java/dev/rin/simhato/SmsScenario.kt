package dev.rin.simhato

import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.forward.*
import dev.rin.simhato.viewmodel.HomeState
import dev.rin.simhato.viewmodel.SmsUi

internal data class SmsScenario(
    val routes: List<Route>,
    val access: Access,
    val agreed: Boolean,
    val enabled: Boolean,
    val cards: List<Sim>,
    val logs: List<LogEntry>,
    val rules: List<Rule> = emptyList(),
    val showFullSender: Boolean = false,
    val receiverDisplay: ReceiverDisplay = ReceiverDisplay.HIDDEN,
    val noticeMode: NoticeMode = NoticeMode.WITH_ICON,
    val recordReceiver: Boolean = false,
    val numberAccess: Boolean = false,
    val currentSenderCards: Map<String, Sim> = emptyMap(),
) {
    private val profile = SmsProfile(showFullSender, receiverDisplay, recordReceiver)
    val ui =
        SmsUi(
            SourceState(SmsSource, profile, routes, rules, logs, access.sms, agreed, enabled),
            access,
            cards,
            numberAccess = numberAccess,
            currentSenderCards = currentSenderCards,
        )
    val home = HomeState(installed, listOf(ui), noticeMode = noticeMode)

    fun actions(change: (SmsScenario) -> Unit) =
        mapOf(
            SmsSource.id to
                SourceActions({}) { transform ->
                    val updated = transform(profile) as SmsProfile
                    change(
                        copy(
                            showFullSender = updated.showFullSender,
                            receiverDisplay = updated.receiverDisplay,
                            recordReceiver = updated.recordReceiver,
                        ),
                    )
                },
        )
}
