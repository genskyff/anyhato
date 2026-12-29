package dev.rin.simhato.viewmodel

import android.app.ActivityManager
import android.database.sqlite.SQLiteException
import android.telephony.TelephonyManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.rin.simhato.R
import dev.rin.simhato.SimHato
import dev.rin.simhato.channel.ChannelDraft
import dev.rin.simhato.channel.SavedChannel
import dev.rin.simhato.control.noticeAccess
import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.data.Settings
import dev.rin.simhato.data.SettingsFailure
import dev.rin.simhato.data.canReadInbox
import dev.rin.simhato.forward.LogEntry
import dev.rin.simhato.forward.MessageTemplate
import dev.rin.simhato.forward.ReceiverDisplay
import dev.rin.simhato.forward.Rule
import dev.rin.simhato.forward.Sim
import dev.rin.simhato.forward.access
import dev.rin.simhato.forward.canReadNumbers
import dev.rin.simhato.forward.currentSenderCards
import dev.rin.simhato.forward.sources
import dev.rin.simhato.forward.subscriptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class HomeViewModel(private val app: SimHato) : ViewModel() {
    private val refreshes = MutableStateFlow(0L)
    private val store = app.store
    val problems = store.problems

    private class HistorySnapshot(
        val logs: List<LogEntry>,
        val cards: List<Sim>,
        val numberAccess: Boolean,
        val senderCards: Map<String, Sim>,
    )

    private val history =
        combine(
            store.history.changes.map {
                store.history.logs().filter {
                    it.receipt.details is dev.rin.simhato.forward.SmsDetails
                }
            },
            refreshes,
        ) { logs, _ ->
            val subscriptions = app.subscriptions()
            val numberAccess = app.canReadNumbers()
            HistorySnapshot(
                logs,
                subscriptions.map { it.sim },
                numberAccess,
                if (numberAccess) app.currentSenderCards(subscriptions, logs) else emptyMap(),
            )
        }

    val state =
        combine(store.settingsChanges, history) { _, snapshot ->
                val settings = store.settings()
                HomeState(
                    settings.channels.map { it.route },
                    app.access(),
                    settings.agreed,
                    settings.enabled,
                    snapshot.cards,
                    snapshot.logs,
                    settings.askedSms,
                    settings.askedPhone,
                    rules = settings.smsRules,
                    templates = settings.templates,
                    showFullSender = settings.showFullSender,
                    recordReceiver = settings.recordReceiver,
                    receiverDisplay = settings.receiverDisplay,
                    numberAccess = snapshot.numberAccess,
                    inboxAccess = app.canReadInbox(),
                    currentSenderCards = snapshot.senderCards,
                    noticeMode = settings.noticeMode,
                    askedNotifications = settings.askedNotifications,
                    noticeAccess = app.noticeAccess(settings.noticeMode),
                    modemCount =
                        app.getSystemService(TelephonyManager::class.java)?.activeModemCount ?: 0,
                )
            }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun refresh() {
        refreshes.update { it + 1 }
        viewModelScope.launch { app.controls.refresh() }
    }

    fun setEnabled(enabled: Boolean) {
        update { it.copy(agreed = it.agreed || enabled, enabled = enabled) }
    }

    fun asked(sms: Boolean) {
        update { if (sms) it.copy(askedSms = true) else it.copy(askedPhone = true) }
    }

    fun askedNotifications() {
        update { it.copy(askedNotifications = true) }
    }

    fun recordReceiver(enable: Boolean) {
        update { it.copy(recordReceiver = enable) }
    }

    suspend fun deleteLogs(): Boolean =
        withContext(Dispatchers.IO) {
            try {
                store.history.deleteLogs()
                true
            } catch (_: SQLiteException) {
                false
            }
        }

    fun clearAppData(): Boolean =
        try {
            checkNotNull(app.getSystemService(ActivityManager::class.java))
                .clearApplicationUserData()
        } catch (_: SecurityException) {
            false
        }

    fun setNoticeMode(mode: NoticeMode) {
        update { it.withNoticeMode(mode) }
    }

    fun setReceiverDisplay(display: ReceiverDisplay) {
        update { it.copy(receiverDisplay = display) }
    }

    fun toggleSender() {
        update { it.copy(showFullSender = !it.showFullSender) }
    }

    fun toggleChannel(id: String) {
        update { s ->
            s.copy(
                channels =
                    s.channels.map { if (it.id == id) it.copy(enabled = !it.enabled) else it },
            )
        }
    }

    fun toggleRule(id: String) {
        update { s ->
            s.copy(rules = s.rules.map { if (it.id == id) it.withEnabled(!it.enabled) else it })
        }
    }

    private var draft: ChannelDraft? = null

    suspend fun editChannel(id: String?): ChannelDraft {
        draft?.let { if (it.original?.id == id) return it }
        val saved = app.controls.settings()
        return ChannelDraft(id, saved).also { draft = it }
    }

    private var ruleDraft: RuleDraft? = null

    fun editRule(id: String?, state: HomeState): RuleDraft {
        ruleDraft?.let { if (it.original?.id == id) return it }
        return RuleDraft(state.rules.find { it.id == id }, state) {
                app.getString(R.string.default_rule, it)
            }
            .also { ruleDraft = it }
    }

    private var templateDraft: TemplateDraft? = null

    suspend fun editTemplate(sourceId: String, id: String?): TemplateDraft {
        templateDraft?.let { if (it.source.id == sourceId && it.original?.id == id) return it }
        val source = sources.keys.single { it.id == sourceId }
        val saved = app.controls.settings()
        return TemplateDraft(source, id, saved, app::getString).also { templateDraft = it }
    }

    fun discardDraft() {
        templateDraft = null
        draft = null
        ruleDraft = null
    }

    suspend fun save(channel: SavedChannel) = app.controls.update { it.save(channel) }

    suspend fun save(rule: Rule) =
        app.controls.update { settings ->
            val current = settings.rules.find { it.id == rule.id }
            settings.save(rule.copy(enabled = current?.enabled ?: rule.enabled))
        }

    suspend fun save(template: MessageTemplate) = app.controls.update { it.save(template) }

    suspend fun deleteTemplate(id: String) = app.controls.update { it.removeTemplate(id) }

    suspend fun deleteChannel(id: String) = app.controls.update { it.removeChannel(id) }

    suspend fun deleteRule(id: String) =
        app.controls.update { s -> s.copy(rules = s.rules.filterNot { it.id == id }) }

    private fun update(transform: (Settings) -> Settings) {
        app.scope.launch(Dispatchers.Main.immediate) {
            try {
                app.controls.update(transform)
            } catch (e: SettingsFailure) {
                store.report(e.reason)
            }
        }
    }
}
