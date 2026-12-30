package dev.binwalker.anyhato.channel.telegram

import dev.binwalker.anyhato.forward.Failure
import dev.binwalker.anyhato.forward.ForwardChannel
import dev.binwalker.anyhato.forward.MessagePart
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

private val invalidToken =
    Failure("telegram.token", R.string.invalid_token, R.string.invalid_token_hint, true)
private val invalidChat =
    Failure("telegram.chat", R.string.invalid_chat, R.string.invalid_chat_hint, true)
private val telegramUnavailable =
    Failure("telegram.service", R.string.telegram_unavailable, R.string.telegram_unavailable_hint)
internal val telegramFailures = listOf(invalidToken, invalidChat, telegramUnavailable)

internal fun telegramFailure(code: Int) =
    when (code) {
        401,
        404 -> invalidToken
        400,
        403 -> invalidChat
        else -> telegramUnavailable
    }

@Serializable
private class Reply(val ok: Boolean, @SerialName("error_code") val errorCode: Int? = null)

private val json = Json { ignoreUnknownKeys = true }

private val http by lazy {
    OkHttpClient.Builder()
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()
}

internal class TelegramChannel(
    private val config: TelegramConfig,
    private val endpoint: HttpUrl = "https://api.telegram.org/".toHttpUrl(),
) : ForwardChannel {

    override suspend fun send(message: List<MessagePart>): Failure? {
        for (part in TelegramFormatter.parts(message)) {
            sendPart(part)?.let {
                return it
            }
        }
        return null
    }

    private suspend fun sendPart(text: String): Failure? {
        val url =
            endpoint
                .newBuilder()
                .addPathSegment("bot${config.token}")
                .addPathSegment("sendMessage")
                .build()
        val body =
            FormBody.Builder()
                .add("chat_id", config.chatId)
                .add("text", text)
                .add("parse_mode", "MarkdownV2")
                .add("link_preview_options", """{"is_disabled":true}""")
                .build()
        val request = Request.Builder().url(url).post(body).build()
        // Retrying after transmission starts can deliver the same message twice
        val started = AtomicBoolean()
        val client =
            http
                .newBuilder()
                .addNetworkInterceptor { chain ->
                    if (!started.compareAndSet(false, true)) throw IOException()
                    val response = chain.proceed(chain.request())
                    if (response.code == 503)
                        response.newBuilder().removeHeader("Retry-After").build()
                    else response
                }
                .build()
        var backoff = 500L
        while (true) {
            val code = client.newCall(request).responseCode()
            if (code != null) return if (code == 200) null else telegramFailure(code)
            if (started.get()) return Failure.Timeout
            delay(backoff)
            backoff = minOf(3000L, backoff * 2)
        }
    }

    private suspend fun Call.responseCode(): Int? = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resume(null)

                override fun onResponse(call: Call, response: Response) {
                    val code =
                        try {
                            response.use {
                                if (!it.isSuccessful) return@use it.code
                                val reply =
                                    json.decodeFromString<Reply>(it.peekBody(131072).string())
                                if (reply.ok) 200
                                else reply.errorCode?.takeIf { error -> error >= 400 } ?: 500
                            }
                        } catch (_: IOException) {
                            null
                        } catch (_: SerializationException) {
                            500
                        }
                    continuation.resume(code)
                }
            },
        )
    }
}
