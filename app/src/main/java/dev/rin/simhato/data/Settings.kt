package dev.rin.simhato.data

import dev.rin.simhato.R
import dev.rin.simhato.channel.SavedChannel
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.ForwardChannel
import dev.rin.simhato.forward.MessageTemplate
import dev.rin.simhato.forward.ReceiverDisplay
import dev.rin.simhato.forward.Rule
import dev.rin.simhato.forward.Source
import dev.rin.simhato.forward.SourceEvent
import dev.rin.simhato.forward.SourceRule
import dev.rin.simhato.forward.Target
import dev.rin.simhato.forward.matchingTargets
import dev.rin.simhato.forward.originalChannel
import dev.rin.simhato.forward.patternError
import dev.rin.simhato.forward.settingsJson
import dev.rin.simhato.forward.sources
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    val rules: List<@kotlinx.serialization.Polymorphic SourceRule> = emptyList(),
    val showFullSender: Boolean = false,
    val receiverDisplay: ReceiverDisplay = ReceiverDisplay.HIDDEN,
    val showStatus: Boolean = true,
    val showStatusIcon: Boolean = true,
    val recordReceiver: Boolean = false,
    val askedNotifications: Boolean = false,
    val agreed: Boolean = false,
    val enabled: Boolean = false,
    val askedSms: Boolean = false,
    val askedPhone: Boolean = false,
    val templates: List<MessageTemplate> = emptyList(),
) {
    val smsRules
        get() = rules.filterIsInstance<Rule>()

    val noticeMode: NoticeMode
        get() =
            when {
                !showStatus -> NoticeMode.OFF
                showStatusIcon -> NoticeMode.WITH_ICON
                else -> NoticeMode.SHADE_ONLY
            }

    fun withNoticeMode(mode: NoticeMode): Settings =
        if (mode == NoticeMode.OFF) copy(showStatus = false)
        else copy(showStatus = true, showStatusIcon = mode.showIcon)

    fun targetsFor(event: SourceEvent): List<SavedChannel> {
        if (!enabled || !agreed) return emptyList()
        val ids = matchingTargets(event, channels.map { it.route }, rules)
        return channels.filter { it.id in ids }
    }

    fun deliveryTargets(event: SourceEvent): List<Target> =
        targetsFor(event).map { saved ->
            val channel = ForwardChannel { parts -> saved.config.open().send(parts) }
            Target(saved.route, channel, patternFor(saved, event.source))
        }

    fun patternFor(channel: SavedChannel, source: Source): String? {
        val id = channel.templateIds[source.id] ?: return null
        // 仅未指定模板时使用内置格式，失效的引用不能意外发出正文。
        val pattern = templates.singleOrNull { it.id == id && it.sourceId == source.id }?.pattern
        return pattern?.takeIf { source.patternError(it) == null }.orEmpty()
    }

    fun save(template: MessageTemplate): Settings {
        val source = sources.keys.single { it.id == template.sourceId }
        require(templates.none { it.id == template.id && it.sourceId != template.sourceId })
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
            name.isBlank() || name.length > 24 -> R.string.target_name_error
            channels.any { it.id != id && it.name == name } -> R.string.target_duplicate_name
            else -> null
        }

    fun channelProblem(channel: SavedChannel): Int? =
        nameProblem(channel.id, channel.name)
            ?: CoreR.string.target_duplicate.takeIf {
                channels.any { it.id != channel.id && it.config.sameTarget(channel.config) }
            }

    fun save(channel: SavedChannel): Settings {
        require(channelProblem(channel) == null)
        require(
            channel.templateIds.all { (source, id) ->
                templates.any { it.id == id && it.sourceId == source }
            },
        )
        val changed = channels.replacing(channel) { it.id }
        return copy(channels = changed)
    }

    fun removeChannel(id: String): Settings {
        require(rules.none { id in it.targets })
        val kept = channels.filterNot { it.id == id }
        return if (kept.isEmpty()) copy(channels = kept, agreed = false, enabled = false)
        else copy(channels = kept)
    }

    fun save(rule: SourceRule): Settings {
        require(rule.name.isNotBlank() && rule.name.length <= 24)
        require(
            rule.targets.isNotEmpty() && rule.targets.all { id -> channels.any { it.id == id } },
        )
        require(rule.isValid())
        return copy(rules = rules.replacing(rule) { it.id })
    }

    private fun <T> List<T>.replacing(item: T, key: (T) -> String): List<T> {
        val index = indexOfFirst { key(it) == key(item) }
        return if (index < 0) this + item else toMutableList().also { it[index] = item }
    }
}

internal fun MessageTemplate.nameProblem(templates: List<MessageTemplate>): Int? =
    when {
        name.isBlank() || name.length > 24 -> R.string.template_name_error
        templates.any { it.id != id && it.sourceId == sourceId && it.name == name } ->
            R.string.template_duplicate
        else -> null
    }

internal fun decodeSettings(data: String, migrate: (Settings) -> Unit): Settings {
    val root = settingsJson.parseToJsonElement(data).jsonObject
    val current = settingsJson.decodeFromJsonElement<Settings>(root)
    val old = root["telegram"]
    if ("channels" !in root && old != null && old !is JsonNull) {
        return current.copy(channels = listOf(originalChannel(old))).also(migrate)
    }
    require(current.rules.all { it.isValid() })
    val ranges =
        root["channels"]
            ?.jsonArray
            .orEmpty()
            .mapNotNull { element ->
                val channel = element.jsonObject
                val legacy = channel["slots"] ?: return@mapNotNull null
                val slots = settingsJson.decodeFromJsonElement<Set<Int>>(legacy)
                require(slots.all { it > 0 })
                channel.getValue("id").jsonPrimitive.content to slots
            }
            .toMap()
    if (ranges.isEmpty()) return current
    if (ranges.values.all { it.isEmpty() }) return current.also(migrate)
    return current.moveSlotsToRules(ranges).also(migrate)
}

// 空集合表示不限卡槽，不能用来表示无交集。
private fun Settings.moveSlotsToRules(ranges: Map<String, Set<Int>>): Settings {
    val names = rules.mapTo(mutableSetOf()) { it.name }
    fun unique(base: String): String {
        var candidate = base
        var suffix = 2
        while (!names.add(candidate)) {
            val tail = " · " + suffix++
            candidate = base.take(24 - tail.length).trimEnd() + tail
        }
        return candidate
    }
    val converted = mutableListOf<Rule>()
    for (rule in smsRules) {
        val grouped =
            rule.targets.groupBy { id ->
                val range = ranges[id].orEmpty()
                when {
                    range.isEmpty() -> rule.slots
                    rule.slots.isEmpty() -> range
                    else -> rule.slots.intersect(range).ifEmpty { null }
                }
            }
        grouped.entries
            .sortedBy { it.key == null }
            .forEachIndexed { i, (slots, targets) ->
                converted +=
                    rule.copy(
                        id = if (i == 0) rule.id else UUID.randomUUID().toString(),
                        name = if (i == 0) rule.name else unique(rule.name),
                        targets = targets.toSet(),
                        slots = slots ?: rule.slots,
                        enabled = rule.enabled && slots != null,
                    )
            }
    }
    if (rules.none { it.enabled }) {
        // 旧版即使未启用规则，也受目标的卡槽限制。
        for ((slots, group) in channels.groupBy { ranges[it.id].orEmpty() }) {
            converted +=
                Rule(
                    UUID.randomUUID().toString(),
                    unique(group.first().name),
                    group.mapTo(linkedSetOf()) { it.id },
                    slots,
                )
        }
    }
    // 迁移后若所有启用规则失效，暂停转发以免误发到全部目标。
    return if (rules.any { it.enabled } && converted.none { it.enabled })
        copy(rules = converted, enabled = false, agreed = false)
    else copy(rules = converted)
}
