package dev.rin.simhato.channel.telegram

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.rin.simhato.R
import dev.rin.simhato.forward.ForwardMessage
import dev.rin.simhato.forward.Sim
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramTest {
    private val token = "123456789:" + "A_b-".repeat(9)
    private val config = TelegramConfig(token, "-10000004821")

    private fun label(id: Int) =
        when (id) {
            R.string.sender -> "发件人"
            R.string.number_with_sim -> "%1\$s (SIM %2\$d)"
            R.string.sim -> "接收卡"
            R.string.sms_time -> "短信时间"
            R.string.received_time -> "接收时间"
            R.string.forward_time -> "转发时间"
            else -> error("unexpected label")
        }

    private val received = Instant.parse("2026-12-27T06:32:06Z").toEpochMilli()

    private fun message(text: String) =
        ForwardMessage(
            "+86 138-0000-2468",
            Sim(1, "A_卡"),
            received - 3000,
            received,
            received + 2000,
            text,
            ZoneOffset.ofHours(8),
            receiver = "139••••1357",
            senderSlot = 2,
        )

    @Test
    fun validateOnlyAtSubmissionAndMaskTarget() {
        assertNull(tokenError("  $token\n"))
        assertNull(chatError("  -12345 "))
        assertNull(chatError("1234567890123456"))
        listOf("", "bot", "12:short", "123456:a+b", token + "/bad").forEach {
            assertNotNull(tokenError(it))
        }
        listOf("", "1234", "+123456", "id", "12345678901234567").forEach {
            assertNotNull(chatError(it))
        }
        assertEquals("••••4821", config.destination.maskedTarget)
        assertFalse(config.toString().contains(token))
        assertFalse(config.destination.toString().contains(config.chatId))
    }

    @Test
    fun onlyConfigurationFailuresOfferARepair() {
        listOf(401, 404).forEach {
            assertEquals("telegram.token", telegramFailure(it).code)
            assertTrue(telegramFailure(it).checkConfig)
        }
        listOf(400, 403).forEach {
            assertEquals("telegram.chat", telegramFailure(it).code)
            assertTrue(telegramFailure(it).checkConfig)
        }
        listOf(301, 409, 429, 500, 502).forEach {
            assertEquals("telegram.service", telegramFailure(it).code)
            assertFalse(telegramFailure(it).checkConfig)
        }
    }

    private fun server(handler: (HttpExchange) -> Unit, test: suspend (TelegramChannel) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { it.use(handler) }
        server.start()
        try {
            val endpoint = "http://127.0.0.1:${server.address.port}/".toHttpUrl()
            runBlocking { withTimeout(8000) { test(TelegramChannel(config, ::label, endpoint)) } }
        } finally {
            server.stop(0)
        }
    }

    private fun HttpExchange.reply(code: Int, value: String) {
        val bytes = value.toByteArray()
        sendResponseHeaders(code, bytes.size.toLong())
        responseBody.write(bytes)
    }

    @Test
    fun localServerReceivesFormattedPartsWithLiteralUntrustedText() {
        val paths = mutableListOf<String>()
        val forms = mutableListOf<Map<String, String>>()
        val header = TelegramFormatter.parts(message(""), ::label).single()
        val text = "a".repeat(4095 - header.length) + "🕊️\n<&+= >你好*[test](url)~`#-_|!.{}\\"
        server({ exchange ->
            paths += exchange.requestMethod + " " + exchange.requestURI.path
            forms +=
                exchange.requestBody.reader().readText().split("&").associate {
                    it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
                }
            exchange.reply(200, """{"ok":true,"result":{"text":"not logged"}}""")
        }) { channel ->
            assertNull(channel.send(message(text)))
        }
        assertEquals(List(2) { "POST /bot$token/sendMessage" }, paths)
        forms.forEach {
            assertEquals("MarkdownV2", it["parse_mode"])
            assertEquals("""{"is_disabled":true}""", it["link_preview_options"])
            assertEquals(config.chatId, it["chat_id"])
        }
        val joined = forms.joinToString("") { it.getValue("text") }
        assertTrue(
            joined.startsWith(
                "*发件人*  \\+86 138••••2468 \\(SIM 2\\)\n*接收卡*  SIM 1 · A\\_卡 · 139••••1357\n",
            ),
        )
        assertFalse(joined.contains("0000"))
        assertTrue(joined.contains("*短信时间*  2026\\-12\\-27 14:32:03 UTC\\+08:00"))
        assertTrue(joined.contains("*接收时间*  2026\\-12\\-27 14:32:06 UTC\\+08:00"))
        assertTrue(joined.contains("*转发时间*  2026\\-12\\-27 14:32:08 UTC\\+08:00"))
        assertTrue(forms[1].getValue("text").startsWith("🕊️"))
        val escaped = joined.removePrefix(header)
        assertTrue(escaped.contains("\\*\\[test\\]\\(url\\)"))
        assertEquals(text, Regex("""\\(.)""").replace(escaped, "$1"))
    }

    @Test
    fun serverErrorsAndMalformedResponsesNeverExposeTheUrl() {
        val calls = AtomicInteger()
        server({ exchange ->
            assertTrue(exchange.requestBody.readBytes().isNotEmpty())
            when (calls.incrementAndGet()) {
                1 -> exchange.reply(404, token)
                2 -> exchange.reply(200, """{"ok":false,"error_code":403,"description":"$token"}""")
                3 -> exchange.reply(200, token)
                else -> {
                    exchange.responseHeaders.add("Location", "/wrong")
                    exchange.reply(302, "redirect")
                }
            }
        }) { channel ->
            assertEquals(telegramFailure(404), channel.send(message("test")))
            assertEquals(telegramFailure(403), channel.send(message("test")))
            assertEquals(telegramFailure(500), channel.send(message("test")))
            assertEquals(telegramFailure(302), channel.send(message("test")))
        }
        assertEquals(4, calls.get())
    }

    @Test
    fun brokenResponseIsNotPostedAgain() {
        val calls = AtomicInteger()
        server({ exchange ->
            assertTrue(exchange.requestBody.readBytes().isNotEmpty())
            calls.incrementAndGet()
        }) { channel ->
            assertEquals("timeout", channel.send(message("do not repeat"))?.code)
        }
        assertEquals(1, calls.get())
    }

    @Test
    fun serviceUnavailableIsNotRetriedEvenWithRetryAfterZero() {
        val calls = AtomicInteger()
        server({ exchange ->
            calls.incrementAndGet()
            assertTrue(exchange.requestBody.readBytes().isNotEmpty())
            exchange.responseHeaders.add("Retry-After", "0")
            exchange.reply(503, "unavailable")
        }) { channel ->
            assertEquals(telegramFailure(503), channel.send(message("only once")))
        }
        assertEquals(1, calls.get())
    }

    @Test
    fun connectionRefusedBeforeSubmissionCanRecover() = runBlocking {
        val addr =
            InetSocketAddress(
                "127.0.0.1",
                ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use {
                    it.localPort
                },
            )
        val calls = AtomicInteger()
        val channel = TelegramChannel(config, ::label, "http://127.0.0.1:${addr.port}/".toHttpUrl())
        val response = async { withTimeout(8000) { channel.send(message("once")) } }
        delay(3000)
        val server = HttpServer.create(addr, 0)
        server.createContext("/") { exchange ->
            exchange.use {
                calls.incrementAndGet()
                assertTrue(it.requestBody.readBytes().isNotEmpty())
                it.reply(200, """{"ok":true}""")
            }
        }
        server.start()
        try {
            assertNull(response.await())
            assertEquals(1, calls.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun independentMessagesDoNotReuseAnIdleConnection() {
        val clients = mutableSetOf<Int>()
        server({ exchange ->
            clients.add(exchange.remoteAddress.port)
            assertTrue(exchange.requestBody.readBytes().isNotEmpty())
            exchange.reply(200, """{"ok":true}""")
        }) { channel ->
            assertNull(channel.send(message("one")))
            assertNull(channel.send(message("two")))
        }
        assertEquals(2, clients.size)
    }
}
