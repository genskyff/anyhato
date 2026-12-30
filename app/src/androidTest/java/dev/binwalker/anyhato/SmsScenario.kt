package dev.binwalker.anyhato

import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.data.NoticeMode
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.viewmodel.HomeState
import dev.binwalker.anyhato.viewmodel.SmsUi

internal fun testRoute(id: String, destination: Destination, enabled: Boolean = true) =
    Route(id, destination, Telegram.icon, Telegram.id, enabled)

internal data class SmsScenario(
    val routes: List<Route>,
    val agreed: Boolean,
    val enabled: Boolean,
    val cards: List<Sim>,
    val logs: List<LogEntry>,
    val granted: Boolean = true,
    val phoneAccess: Boolean = true,
    val rules: List<Rule> = emptyList(),
    val senderDisplay: NumberDisplay = SmsSource.defaultProfile.senderDisplay,
    val receiverDisplay: NumberDisplay = SmsSource.defaultProfile.receiverDisplay,
    val noticeMode: NoticeMode = NoticeMode.SHADE_ONLY,
    val recordReceiver: Boolean = false,
    val numberAccess: Boolean = false,
    val currentSenderCards: Map<String, Sim> = emptyMap(),
) {
    private val profile = SmsProfile(senderDisplay, receiverDisplay, recordReceiver)
    val ui =
        SmsUi(
            SourceState(SmsSource, profile, routes, rules, logs, granted, agreed, enabled),
            phoneAccess,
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
                            senderDisplay = updated.senderDisplay,
                            receiverDisplay = updated.receiverDisplay,
                            recordReceiver = updated.recordReceiver,
                        ),
                    )
                },
        )
}
