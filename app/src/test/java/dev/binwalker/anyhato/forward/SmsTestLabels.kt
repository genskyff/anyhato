package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.source.sms.R as SmsR

internal fun smsLabel(id: Int) =
    when (id) {
        SmsR.string.log_from -> "From"
        SmsR.string.log_to -> "To"
        SmsR.string.carrier_esim -> "%1\$s (eSIM)"
        SmsR.string.unknown_sender -> "Unknown sender"
        SmsR.string.unknown_sim -> "Unknown SIM"
        SmsR.string.sms_time -> "SMS timestamp"
        SmsR.string.received_time -> "Received"
        SmsR.string.forward_time -> "Forwarding started"
        else -> error("unexpected label")
    }
