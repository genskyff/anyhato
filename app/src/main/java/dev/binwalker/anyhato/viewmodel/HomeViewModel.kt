package dev.binwalker.anyhato.viewmodel

import android.app.ActivityManager
import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.channel.ChannelDraft
import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.control.Controls
import dev.binwalker.anyhato.control.noticeAccess
import dev.binwalker.anyhato.data.NoticeMode
import dev.binwalker.anyhato.data.Settings
import dev.binwalker.anyhato.data.SettingsFailure
import dev.binwalker.anyhato.forward.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class HomeViewModel(private val controls: Controls) : ViewModel() {
    private val store = controls.store
    private val app
        get() = controls.app

    private val registry
        get() = store.registry

    val problems = store.problems

    val state =
        combine(store.settingsChanges, store.history.snapshots, store.listenerFailures) {
                _,
                logs,
                failures ->
                val settings = store.settings()
                HomeState(
                    registry,
                    settings.sourceStates(app, registry, logs.entries),
                    settings.templates,
                    settings.noticeMode,
                    settings.askedNotifications,
                    settings.dismissedNotificationReview,
                    app.noticeAccess(settings.noticeMode),
                    logs.incomplete,
                    failures,
                )
            }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun refresh() = store.refresh()

    fun setEnabled(enabled: Boolean) {
        update { it.copy(enabled = enabled && it.agreed) }
    }

    fun accept(id: String, allow: Boolean, start: Boolean) {
        val source = registry.sources.getValue(id)
        update {
            if (allow && (it.channels.isEmpty() || !source.granted(app))) it
            else it.accept(id, allow, startIfFirst = start)
        }
    }

    fun actions(id: String): SourceActions {
        val source = registry.sources.getValue(id)
        return SourceActions(::refresh) { change -> update { it.updateProfile(source, change) } }
    }

    fun askedNotifications() {
        update { it.copy(askedNotifications = true) }
    }

    fun dismissNotificationReview() {
        update { it.copy(dismissedNotificationReview = true) }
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
        update { it.copy(noticeMode = mode) }
    }

    fun toggleChannel(id: String) {
        update { s ->
            s.copy(
                channels =
                    s.channels.map { if (it.id == id) it.copy(enabled = !it.enabled) else it },
            )
        }
    }

    fun toggleRule(sourceId: String, id: String, confirmed: Boolean = false) {
        val source = registry.sources.getValue(sourceId)
        update { s ->
            val rules =
                s.rules.map {
                    if (it.source.id == sourceId && it.id == id) it.withEnabled(!it.enabled) else it
                }
            // Rapid taps can arrive before the UI reflects the last write
            if (!confirmed && source.sendsAll(rules) && !source.sendsAll(s.rules))
                throw SettingsFailure(R.string.rule_changed)
            s.copy(rules = rules)
        }
    }

    private var draft: ChannelDraft? = null

    suspend fun editChannel(id: String?, type: String): ChannelDraft {
        draft?.let { if (it.original?.id == id && it.channel.id == type) return it }
        val saved = controls.settings()
        return ChannelDraft(id, type, saved, registry, app::getString).also { draft = it }
    }

    private var ruleDraft: Pair<Pair<String, String?>, RuleForm>? = null

    fun editRule(id: String?, ui: SourceUi): RuleForm {
        val key = ui.state.source.id to id
        ruleDraft?.let { if (it.first == key) return it.second }
        return ui.ruleForm(id) { app.getString(R.string.default_rule, it) }
            .also { ruleDraft = key to it }
    }

    private var templateDraft: TemplateDraft? = null

    suspend fun editTemplate(sourceId: String, channelType: String, id: String?): TemplateDraft {
        templateDraft?.let {
            if (it.source.id == sourceId && it.channel.id == channelType && it.original?.id == id)
                return it
        }
        val source = registry.sources.getValue(sourceId)
        val saved = controls.settings()
        return TemplateDraft(
                source,
                registry.channels.getValue(channelType),
                id,
                saved,
                app::getString,
            )
            .also { templateDraft = it }
    }

    fun discardDraft() {
        templateDraft = null
        draft = null
        ruleDraft = null
    }

    suspend fun save(channel: SavedChannel) = controls.update { it.save(channel) }

    suspend fun save(rule: SourceRule) = controls.update { settings ->
        val current = settings.rules.find { it.source.id == rule.source.id && it.id == rule.id }
        settings.save(rule.withEnabled(current?.enabled ?: rule.enabled))
    }

    suspend fun save(template: MessageTemplate) = controls.update { it.save(template, registry) }

    suspend fun deleteTemplate(id: String) = controls.update { it.removeTemplate(id) }

    suspend fun deleteChannel(id: String) = controls.update { it.removeChannel(id) }

    suspend fun deleteRule(sourceId: String, id: String) = controls.update { s ->
        s.copy(rules = s.rules.filterNot { it.source.id == sourceId && it.id == id })
    }

    private fun update(transform: (Settings) -> Settings) {
        controls.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                controls.update(transform)
            } catch (e: SettingsFailure) {
                store.report(e.reason)
            }
        }
    }
}
