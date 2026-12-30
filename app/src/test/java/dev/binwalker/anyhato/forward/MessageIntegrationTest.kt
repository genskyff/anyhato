package dev.binwalker.anyhato.forward

import dev.binwalker.anyhato.channel.telegram.Telegram
import dev.binwalker.anyhato.channel.telegram.TelegramFormatter
import dev.binwalker.anyhato.source.sms.R as SmsR
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageIntegrationTest {
    private val received = Instant.parse("2026-12-27T06:32:06Z").toEpochMilli()

    private fun message(text: String) =
        ForwardMessage(
            "+86 138-0000-2468",
            Sim(1, "A_Mobile"),
            received - 3000,
            received,
            received + 2000,
            text,
            ZoneOffset.ofHours(8),
            receiver = "139••••1357",
            senderSim = Sim(2, "B_Mobile", embedded = true),
        )

    @Test
    fun defaultFormatPreservesBothCardsAndAllTimestamps() {
        val joined =
            TelegramFormatter.parts(formatSms(message("test"), ::smsLabel, Telegram.templateFormat))
                .single()
        assertTrue(
            joined.startsWith(
                "*From*  SIM 2 · B\\_Mobile \\(eSIM\\) · \\+86 138••••2468\n" +
                    "*To*  SIM 1 · A\\_Mobile · 139••••1357\n",
            ),
        )
        assertEquals("||test||", joined.substringAfterLast("\n\n"))
        assertFalse(joined.substringBeforeLast("\n\n").contains("||"))
        assertFalse(joined.contains("0000"))
        assertTrue(joined.contains("*SMS timestamp*  2026\\-12\\-27 14:32:03 UTC\\+08:00"))
        assertTrue(joined.contains("*Received*  2026\\-12\\-27 14:32:06 UTC\\+08:00"))
        assertTrue(joined.contains("*Forwarding started*  2026\\-12\\-27 14:32:08 UTC\\+08:00"))
    }

    @Test
    fun absentFieldsLeaveNoGapsOrDanglingSeparators() {
        fun parties(sender: String, sim: Sim, receiver: String? = null): String {
            val sms = ForwardMessage(sender, sim, null, 1L, 2L, "test", receiver = receiver)
            return TelegramFormatter.parts(formatSms(sms, ::smsLabel, Telegram.templateFormat))
                .single()
                .substringBefore("\n\n")
        }
        assertEquals("*From*  10010\n*To*  SIM 2", parties("10010", Sim(2, "")))
        assertEquals("*From*  Unknown sender\n*To*  Unknown SIM", parties("", Sim(null, "")))
        assertEquals(
            "*From*  Service\n*To*  SIM 1 · 139••••1357",
            parties("Service", Sim(1, ""), "139••••1357"),
        )
    }

    @Test
    fun hiddenNumbersLeaveOnlyKnownSimDetailsInTemplatesAndPreviews() {
        val profile = SmsProfile(NumberDisplay.HIDDEN, NumberDisplay.HIDDEN)
        val pattern =
            "From {{from}}\nNumber {{sender_number}}\nTo {{to}}\nNumber {{receiver_number}}\n{{body}}"
        val sms = IncomingSms("10010", Sim(2, "Nagi"), received, "Sample")
        fun render(card: Sim?) =
            profile
                .prepare(sms, ::smsLabel, "13900001357", card)
                .render(received, pattern, Telegram.templateFormat)
                .joinToString("") { it.value }
        assertEquals("To SIM 2 · Nagi\nSample", render(null))
        assertEquals("From SIM 1 · Sora\nTo SIM 2 · Nagi\nSample", render(Sim(1, "Sora")))
        for (example in SmsSource.examples) {
            val preview =
                profile
                    .preview(example, pattern, Telegram.templateFormat) {
                        if (it == SmsR.string.carrier_esim) smsLabel(it) else "Sample"
                    }
                    .joinToString("") { it.value }
            assertFalse(preview.contains("Number"))
            assertFalse(
                preview.contains("10010") || preview.contains("0123") || preview.contains("0198"),
            )
            assertEquals(
                example == SmsR.string.sample_local_sms,
                preview.startsWith("From SIM 1 · Sora\n"),
            )
        }
    }

    @Test
    fun variableListRespectsPrivacyAndNeverInterpretsSmsAsMarkup() {
        val payload = "{{sender_number}} *raw* [link](url) ||literal||"
        val sms =
            IncomingSms(
                "+86 138-0000-2468",
                Sim(2, "B_Mobile", true, 101),
                received,
                payload,
                received - 3000,
                ZoneOffset.ofHours(8),
            )
        val pattern = SmsSource.variables.joinToString("\n") { it.token }
        val profile = SmsProfile(recordReceiver = true)
        val event =
            profile.prepare(sms, ::smsLabel, "13900001357", Sim(1, "A_Mobile", subscriptionId = 33))
        val parts = event.render(received + 2000, pattern, Telegram.templateFormat)
        assertEquals(
            listOf(
                "SIM 1 · A_Mobile · +86 138••••2468",
                "SIM 2 · B_Mobile (eSIM) · 139••••1357",
                payload,
                "+86 138••••2468",
                "SIM 1",
                "A_Mobile",
                "139••••1357",
                "SIM 2",
                "B_Mobile",
                "2026-12-27 14:32:03 UTC+08:00",
                "2026-12-27 14:32:06 UTC+08:00",
                "2026-12-27 14:32:08 UTC+08:00",
            ),
            parts.joinToString("") { it.value }.lines(),
        )
        val encoded = TelegramFormatter.parts(parts).single()
        assertTrue(encoded.contains("\\*raw\\*"))
        assertTrue(encoded.contains("\\|\\|literal\\|\\|"))
        assertFalse(encoded.contains("||"))
        assertTrue(encoded.contains("\\{\\{sender\\_number\\}\\}"))
        assertFalse(encoded.contains("0000"))
        assertFalse(encoded.contains("13900001357"))
        assertFalse(event.details.toString().contains(payload))
        val full =
            SmsProfile(NumberDisplay.FULL, NumberDisplay.FULL)
                .prepare(sms, ::smsLabel, "13900001357")
        assertEquals(
            "+86 138-0000-2468\n13900001357",
            full
                .render(received, "{{sender_number}}\n{{receiver_number}}", Telegram.templateFormat)
                .joinToString("") {
                    it.value
                },
        )
    }
}
