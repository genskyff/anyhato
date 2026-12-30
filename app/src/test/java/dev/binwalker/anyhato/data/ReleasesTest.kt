package dev.binwalker.anyhato.data

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleasesTest {
    private fun check(body: String, status: Int = 200): UpdateResult {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/latest") { exchange ->
            exchange.use {
                val bytes = body.toByteArray()
                it.sendResponseHeaders(status, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        server.start()
        return try {
            runBlocking {
                checkForUpdate(
                    "http://127.0.0.1:${server.address.port}/latest",
                    currentCode = 1_009_002,
                )
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun comparesNumericVersionsAndOnlyOpensTheProjectRelease() {
        val latest = check("""{"tag_name":"1.10.0","html_url":"https://example.org/"}""")
        assertEquals(
            "https://github.com/genskyff/anyhato/releases/tag/1.10.0",
            (latest as UpdateResult.Available).url,
        )
        assertEquals(UpdateResult.Available("1.9.3"), check("""{"tag_name":"1.9.3"}"""))
        assertEquals(UpdateResult.Current, check("""{"tag_name":"1.9.2"}"""))
        assertEquals(UpdateResult.Current, check("""{"tag_name":"1.8.999"}"""))
    }

    @Test
    fun distinguishesUnpublishedReleasesFromNetworkAndFormatErrors() {
        assertEquals(UpdateResult.Unpublished, check("{}", 404))
        assertEquals(UpdateResult.Failed, check("{}", 403))
        assertEquals(UpdateResult.Failed, check("not JSON"))
        assertEquals(UpdateResult.Failed, check("{}"))
        for (tag in listOf("0.0.0", "1.999.1000", "2.01.0", "2.0.0/other", "2.0.0-rc1", "v2.0.0")) {
            assertEquals(tag, UpdateResult.Failed, check("""{"tag_name":"$tag"}"""))
        }
    }
}
