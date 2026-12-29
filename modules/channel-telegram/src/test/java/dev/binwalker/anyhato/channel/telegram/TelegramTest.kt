package dev.binwalker.anyhato.channel.telegram

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.binwalker.anyhato.forward.MessagePart
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URLDecoder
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

    private fun message(text: String) =
        listOf(MessagePart("Label", bold = true), MessagePart("  Service\n\n"), MessagePart(text))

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
            runBlocking { withTimeout(8000) { test(TelegramChannel(config, endpoint)) } }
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
        val header = TelegramFormatter.parts(message("")).single()
        val text = "a".repeat(4095 - header.length + 2) + "🕊️\n<&+= >你好*[test](url)~`#-_||!.{}\\"
        server({ exchange ->
            paths += exchange.requestMethod + " " + exchange.requestURI.path
            forms +=
                exchange.requestBody.reader().readText().split("&").associate {
                    it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
                }
            exchange.reply(200, """{"ok":true,"result":{"text":"not logged"}}""")
        }) { channel ->
            assertNull(channel.send(message("") + MessagePart(text, spoiler = true)))
        }
        assertEquals(List(2) { "POST /bot$token/sendMessage" }, paths)
        forms.forEach {
            assertEquals("MarkdownV2", it["parse_mode"])
            assertEquals("""{"is_disabled":true}""", it["link_preview_options"])
            assertEquals(config.chatId, it["chat_id"])
        }
        assertEquals("*Label*  Service\n\n", header)
        assertTrue(forms.first().getValue("text").startsWith(header + "||"))
        assertTrue(forms.last().getValue("text").startsWith("||🕊️"))
        val escaped =
            forms.joinToString("") {
                val body = it.getValue("text").removePrefix(header)
                assertTrue(body.endsWith("||"))
                body.removeSurrounding("||")
            }
        assertTrue(escaped.contains("\\|\\|"))
        assertTrue(escaped.contains("\\*\\[test\\]\\(url\\)"))
        assertEquals(text, Regex("""\\(.)""").replace(escaped, "$1"))
    }

    @Test
    fun adjacentBoldSegmentsStayBalancedAcrossChunks() {
        val prefix = "A".repeat(4094)
        val message =
            listOf(
                MessagePart(prefix, true),
                MessagePart("_🕊*", true),
                MessagePart("!"),
            )
        assertEquals(
            listOf("*$prefix\\_*", "*🕊\\**\\!"),
            TelegramFormatter.parts(message).toList(),
        )
    }

    @Test
    fun spoilersAndBoldCloseInsideOutEvenAtTheMessageLimit() {
        val prefix = "A".repeat(4095)
        val parts =
            listOf(
                MessagePart("x", bold = true),
                MessagePart(prefix, bold = true, spoiler = true),
                MessagePart("|", bold = true, spoiler = true),
                MessagePart("b", spoiler = true),
                MessagePart("c", bold = true),
            )
        assertEquals(
            listOf("*x*||*$prefix*||", "||*\\|*b||*c*"),
            TelegramFormatter.parts(parts).toList(),
        )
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
        val channel = TelegramChannel(config, "http://127.0.0.1:${addr.port}/".toHttpUrl())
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
