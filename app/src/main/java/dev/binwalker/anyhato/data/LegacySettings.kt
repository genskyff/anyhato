package dev.binwalker.anyhato.data

import dev.binwalker.anyhato.channel.SavedChannel
import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramConfig
import dev.binwalker.anyhato.forward.*
import java.util.UUID
import kotlinx.serialization.json.*

internal fun decodeSettings(
    data: String,
    registry: Registry = installed,
    migrate: (Settings) -> Unit,
): Settings {
    val json = registry.json
    val original = json.parseToJsonElement(data).jsonObject
    val root = original.bindTemplateChannels()
    var current = json.decodeFromJsonElement<Settings>(root)
    require(current.rules.all { it.isValid() })
    require(current.rules.distinctBy { it.source.id to it.id }.size == current.rules.size)
    require(current.profiles.distinctBy { it.sourceId }.size == current.profiles.size)
    require(current.acceptedSources.all { it in registry.sources })
    val oldPreferences = "schemaVersion" !in root
    if (oldPreferences) current = current.upgradePreferences(root, json)
    val old = root["telegram"]
    if ("channels" !in root && old != null && old !is JsonNull) {
        val config = json.decodeFromJsonElement<TelegramConfig>(old)
        val channel = SavedChannel("original", config.destination.name, config)
        return current.copy(channels = listOf(channel)).also(migrate)
    }
    val ranges =
        root["channels"]
            ?.jsonArray
            .orEmpty()
            .mapNotNull { element ->
                val channel = element.jsonObject
                val legacy = channel["slots"] ?: return@mapNotNull null
                val slots = json.decodeFromJsonElement<Set<Int>>(legacy)
                require(slots.all { it > 0 })
                channel.getValue("id").jsonPrimitive.content to slots
            }
            .toMap()
    if (ranges.isEmpty())
        return if (oldPreferences || root !== original) current.also(migrate) else current
    if (ranges.values.all { it.isEmpty() }) return current.also(migrate)
    return current.moveSlotsToRules(ranges).also(migrate)
}

private fun Settings.upgradePreferences(root: JsonObject, json: Json): Settings {
    // 旧版省略默认值，升级不能自动附带接收卡号码或改变通知方式
    val mode =
        when {
            root["showStatus"]?.jsonPrimitive?.boolean == false -> NoticeMode.OFF
            root["showStatusIcon"]?.jsonPrimitive?.boolean == false -> NoticeMode.SHADE_ONLY
            else -> NoticeMode.WITH_ICON
        }
    val previous =
        "profiles" !in root &&
            "acceptedSources" !in root &&
            listOf(
                    "agreed",
                    "showFullSender",
                    "receiverDisplay",
                    "recordReceiver",
                    "askedSms",
                    "askedPhone",
                )
                .any { it in root }
    val saved =
        if (previous) root
        else
            root["profiles"]
                ?.jsonArray
                ?.firstOrNull {
                    it.jsonObject["type"]?.jsonPrimitive?.content == SmsSource.id
                }
                ?.jsonObject
    val settings = copy(noticeMode = mode)
    if (saved == null && SmsSource.id !in acceptedSources) return settings

    // 早期的同意只涵盖短信，不能授权后续新增的来源
    val accepted =
        if (previous && root["agreed"]?.jsonPrimitive?.boolean == true) setOf(SmsSource.id)
        else acceptedSources
    return settings.copy(acceptedSources = accepted).updateProfile(SmsSource) {
        val sms = if (previous) json.decodeFromJsonElement<SmsProfile>(root) else it as SmsProfile
        sms.copy(
            senderDisplay =
                if (saved?.get("showFullSender")?.jsonPrimitive?.boolean == true) NumberDisplay.FULL
                else NumberDisplay.MASKED,
            receiverDisplay =
                if (saved?.containsKey("receiverDisplay") == true) sms.receiverDisplay
                else NumberDisplay.HIDDEN,
        )
    }
}

// 旧版只发布过 Telegram 渠道，未绑定目标的模板也归入同一类型
private fun JsonObject.bindTemplateChannels(): JsonObject {
    val templates = get("templates")?.jsonArray ?: return this
    if (templates.all { "channelType" in it.jsonObject }) return this
    val migrated = templates.map { element ->
        val template = element.jsonObject
        if ("channelType" in template) template
        else JsonObject(template + ("channelType" to JsonPrimitive(Telegram.id)))
    }
    return JsonObject(this + ("templates" to JsonArray(migrated)))
}

// 空集合表示不限卡槽，不能用来表示无交集
private fun Settings.moveSlotsToRules(ranges: Map<String, Set<Int>>): Settings {
    val sms = rules.filterIsInstance<Rule>()
    val names = sms.mapTo(mutableSetOf()) { it.name }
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
    for (rule in sms) {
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
    if (sms.none { it.enabled }) {
        // 旧版即使未启用规则，也受目标的卡槽限制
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
    // 迁移后若所有启用规则失效，暂停转发以免误发到全部目标
    val updated = copy(rules = converted + rules.filterNot { it is Rule })
    return if (sms.any { it.enabled } && converted.none { it.enabled })
        updated.accept(SmsSource.id, false)
    else updated
}
