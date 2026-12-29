package dev.rin.simhato.forward

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.telephony.PhoneNumberUtils
import android.telephony.SubscriptionManager

internal const val UNKNOWN_CARRIER = ""

internal data class Sim(
    val number: Int?,
    val carrier: String,
    val embedded: Boolean = false,
    val subscriptionId: Int? = null,
) {
    val label
        get() = number?.let { "SIM $it" }
}

internal data class Subscription(
    val id: Int,
    val slot: Int,
    val carrier: String?,
    val embedded: Boolean,
    val countryIso: String = "",
) {
    val sim
        get() =
            Sim(
                slot + 1,
                carrier?.trim().takeUnless { it.isNullOrBlank() } ?: UNKNOWN_CARRIER,
                embedded,
                id,
            )
}

internal fun identifySim(cards: List<Subscription>, subscriptionId: Int?, slot: Int?): Sim {
    val byId = cards.find { it.id == subscriptionId }
    if (byId != null) return byId.sim
    if (slot != null && slot >= 0) {
        // 订阅 ID 过期时，不能把短信归给同槽的新卡。
        if (subscriptionId == null)
            cards
                .singleOrNull { it.slot == slot }
                ?.let {
                    return it.sim
                }
        return Sim(slot + 1, UNKNOWN_CARRIER)
    }
    if (subscriptionId == null)
        cards.singleOrNull()?.let {
            return it.sim
        }
    return Sim(null, UNKNOWN_CARRIER)
}

internal fun Context.access() =
    Access(
        sms = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PERMISSION_GRANTED,
        phone = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PERMISSION_GRANTED,
    )

internal fun Context.subscriptions(): List<Subscription> {
    if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PERMISSION_GRANTED)
        return emptyList()
    val manager = getSystemService(SubscriptionManager::class.java) ?: return emptyList()
    return try {
        manager.activeSubscriptionInfoList
            .orEmpty()
            .filter { it.simSlotIndex >= 0 }
            .sortedBy { it.simSlotIndex }
            .map {
                Subscription(
                    it.subscriptionId,
                    it.simSlotIndex,
                    it.carrierName?.toString(),
                    it.isEmbedded,
                    it.countryIso.orEmpty(),
                )
            }
    } catch (_: SecurityException) {
        // 查询期间电话权限可能被撤销。
        emptyList()
    }
}

internal fun Context.canReadNumbers() =
    checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) == PERMISSION_GRANTED

internal fun Context.phoneNumber(id: Int): String? {
    if (!canReadNumbers()) return null
    // 取不到本机号码时仍需转发。
    return try {
        getSystemService(SubscriptionManager::class.java)?.getPhoneNumber(id)?.trim()?.ifBlank {
            null
        }
    } catch (_: SecurityException) {
        null
    } catch (_: UnsupportedOperationException) {
        null
    } catch (_: IllegalStateException) {
        null
    }
}

private fun String.phoneAddress(): String? {
    val address = filterNot { it.isWhitespace() || it in "()-." }
    val digits = address.removePrefix("+")
    if (digits.isEmpty() || !digits.all(Char::isDigit)) return null
    return if (address.startsWith("00")) "+" + address.drop(2) else address
}

internal fun localSenderCard(
    sender: String,
    cards: List<Subscription>,
    numberOf: (Int) -> String?,
): Sim? {
    val address = sender.phoneAddress() ?: return null
    val digits = address.removePrefix("+")
    return cards
        .singleOrNull { card ->
            val number = numberOf(card.id)?.phoneAddress() ?: return@singleOrNull false
            val localDigits = number.removePrefix("+")
            if (digits == localDigits) return@singleOrNull true
            val iso = card.countryIso.uppercase()
            // 尾号仅用于排除不匹配的号码。
            if (iso.isBlank() || digits.takeLast(4) != localDigits.takeLast(4))
                return@singleOrNull false
            val local = PhoneNumberUtils.formatNumberToE164(number, iso)?.removePrefix("+")
            if (local == digits) return@singleOrNull true
            val origin =
                PhoneNumberUtils.formatNumberToE164(address, iso)?.removePrefix("+")
                    ?: return@singleOrNull false
            origin == localDigits || origin == local
        }
        ?.sim
}

internal fun Context.currentSenderCards(
    cards: List<Subscription>,
    logs: List<LogEntry>,
): Map<String, Sim> {
    if (cards.isEmpty() || logs.isEmpty()) return emptyMap()
    val numbers = cards.associate { it.id to phoneNumber(it.id) }
    if (numbers.values.all { it == null }) return emptyMap()
    return logs
        .asSequence()
        .map { it.receipt.sender }
        .distinct()
        .mapNotNull { sender ->
            localSenderCard(sender, cards, numbers::get)?.let { sender to it }
        }
        .toMap()
}
