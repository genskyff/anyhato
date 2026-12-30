package dev.binwalker.anyhato.data

import android.content.Context
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.channel.ChannelConfig
import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.core.R as CoreR
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.forward.Target
import kotlinx.serialization.Polymorphic
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable

private const val SETTINGS_VERSION = 2

internal enum class NoticeMode {
    OFF,
    SHADE_ONLY,
    WITH_ICON;

    val showIcon
        get() = this == WITH_ICON
}

@Serializable
internal data class Settings(
    val channels: List<SavedChannel> = emptyList(),
    val rules: List<@Polymorphic SourceRule> = emptyList(),
    val profiles: List<@Polymorphic SourceProfile> = emptyList(),
    val noticeMode: NoticeMode = NoticeMode.SHADE_ONLY,
    val askedNotifications: Boolean = false,
    val dismissedNotificationReview: Boolean = false,
    val acceptedSources: Set<String> = emptySet(),
    val enabled: Boolean = false,
    val templates: List<MessageTemplate> = emptyList(),
) {
    @Required private val schemaVersion = SETTINGS_VERSION

    init {
        require(schemaVersion == SETTINGS_VERSION)
    }

    val agreed
        get() = acceptedSources.isNotEmpty()

    fun profile(source: Source) =
        profiles.singleOrNull { it.sourceId == source.id } ?: source.defaultProfile

    fun updateProfile(source: Source, transform: (SourceProfile) -> SourceProfile): Settings {
        val changed = transform(profile(source))
        require(changed.sourceId == source.id)
        return copy(profiles = profiles.replacing(changed) { it.sourceId })
    }

    fun accept(sourceId: String, allow: Boolean, startIfFirst: Boolean = false): Settings {
        val accepted = if (allow) acceptedSources + sourceId else acceptedSources - sourceId
        // Adding a source must not resume forwarding while paused
        val start = allow && startIfFirst && !agreed
        return copy(
            acceptedSources = accepted,
            enabled = start || (enabled && accepted.isNotEmpty()),
        )
    }

    fun targetsFor(event: SourceEvent, source: Source = event.source): List<SavedChannel> {
        if (!enabled || event.source.id !in acceptedSources) return emptyList()
        val ids = matchingTargets(event, channels.map { it.route }, rules, source)
        return channels.filter { it.id in ids }
    }

    fun deliveryTargets(
        context: Context,
        event: SourceEvent,
        source: Source = event.source,
    ): List<Target> =
        targetsFor(event, source).map { saved ->
            val type = saved.config.channel
            val channel = ForwardChannel { parts ->
                if (!type.granted(context)) Failure.Permission
                else saved.config.open(context).send(parts)
            }
            Target(
                saved.route,
                channel,
                patternFor(saved, source),
                type.requiresNetwork,
                type.templateFormat,
            )
        }

    fun patternFor(channel: SavedChannel, source: Source): String? {
        val id = channel.templateIds[source.id] ?: return null
        // A broken template reference must not fall back to sending the full message
        val pattern =
            templates
                .singleOrNull { it.id == id && it.matches(source.id, channel.config.channel.id) }
                ?.pattern
        return pattern?.takeIf { source.patternError(it) == null }.orEmpty()
    }

    fun save(template: MessageTemplate, registry: Registry = installed): Settings {
        val source = registry.sources.getValue(template.sourceId)
        require(template.channelType in registry.channels)
        require(
            templates.none {
                it.id == template.id && !it.matches(template.sourceId, template.channelType)
            },
        )
        require(
            template.nameProblem(templates) == null &&
                source.patternError(template.pattern) == null,
        )
        return copy(templates = templates.replacing(template) { it.id })
    }

    fun removeTemplate(id: String): Settings {
        require(channels.none { id in it.templateIds.values })
        return copy(templates = templates.filterNot { it.id == id })
    }

    fun nameProblem(id: String, name: String): Int? =
        when {
            !name.isValidName() -> R.string.target_name_error
            channels.any { it.id != id && it.name == name } -> R.string.target_duplicate_name
            else -> null
        }

    fun duplicateTarget(id: String, config: ChannelConfig) = channels.any {
        it.id != id && it.config.channel.id == config.channel.id && it.config.sameTarget(config)
    }

    fun channelProblem(channel: SavedChannel): Int? =
        nameProblem(channel.id, channel.name)
            ?: CoreR.string.target_duplicate.takeIf {
                duplicateTarget(channel.id, channel.config)
            }

    fun save(channel: SavedChannel): Settings {
        require(channelProblem(channel) == null)
        require(
            channel.templateIds.all { (source, id) ->
                templates.any { it.id == id && it.matches(source, channel.config.channel.id) }
            },
        )
        val changed = channels.replacing(channel) { it.id }
        return copy(channels = changed)
    }

    fun removeChannel(id: String): Settings {
        require(rules.none { id in it.targets })
        val kept = channels.filterNot { it.id == id }
        return if (kept.isEmpty())
            copy(channels = kept, acceptedSources = emptySet(), enabled = false)
        else copy(channels = kept)
    }

    fun validRule(rule: SourceRule) =
        rule.name.isValidName() &&
            rule.targets.isNotEmpty() &&
            rule.targets.all { id -> channels.any { it.id == id } } &&
            rule.isValid()

    fun save(rule: SourceRule): Settings {
        require(validRule(rule))
        require(
            rules.none {
                it.source.id == rule.source.id && it.id != rule.id && it.name == rule.name
            },
        )
        return copy(rules = rules.replacing(rule) { it.source.id to it.id })
    }

    private fun <T, K> List<T>.replacing(item: T, key: (T) -> K): List<T> {
        val index = indexOfFirst { key(it) == key(item) }
        return if (index < 0) this + item else toMutableList().also { it[index] = item }
    }
}

internal fun Registry.decodeSettings(data: String): Settings =
    json.decodeFromString<Settings>(data).apply {
        require(rules.all(::validRule))
        require(rules.distinctBy { it.source.id to it.name }.size == rules.size)
        require(rules.distinctBy { it.source.id to it.id }.size == rules.size)
        require(profiles.distinctBy { it.sourceId }.size == profiles.size)
        require(acceptedSources.all { it in sources })
    }

internal fun MessageTemplate.nameProblem(templates: List<MessageTemplate>): Int? =
    when {
        !name.isValidName() -> R.string.template_name_error
        templates.any { it.id != id && it.matches(sourceId, channelType) && it.name == name } ->
            R.string.template_duplicate
        else -> null
    }
