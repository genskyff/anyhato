package dev.binwalker.anyhato.data

import dev.binwalker.anyhato.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val REPOSITORY = "genskyff/anyhato"
internal const val GITHUB_URL = "https://github.com/$REPOSITORY"
private const val LATEST_RELEASE = "https://api.github.com/repos/$REPOSITORY/releases/latest"

internal sealed interface UpdateResult {
    data object Unpublished : UpdateResult

    data object Current : UpdateResult

    data object Ahead : UpdateResult

    data object Failed : UpdateResult

    data class Available(val version: String) : UpdateResult {
        val url
            get() = "$GITHUB_URL/releases/tag/$version"
    }
}

@Serializable private data class Release(@SerialName("tag_name") val tag: String)

private val json = Json { ignoreUnknownKeys = true }

private fun compareRelease(body: String, currentCode: Int): UpdateResult {
    val tag = json.decodeFromString<Release>(body).tag
    if (!tag.matches(Regex("""(0|[1-9][0-9]{0,2})(\.(0|[1-9][0-9]{0,2})){2}""")))
        return UpdateResult.Failed
    // Match the base-1000 versionCode in app/build.gradle.kts
    val code = tag.split('.').fold(0) { value, part -> value * 1000 + part.toInt() }
    return when {
        code == 0 -> UpdateResult.Failed
        code > currentCode -> UpdateResult.Available(tag)
        code < currentCode -> UpdateResult.Ahead
        else -> UpdateResult.Current
    }
}

internal suspend fun checkForUpdate(
    endpoint: String = LATEST_RELEASE,
    currentCode: Int = BuildConfig.VERSION_CODE,
): UpdateResult =
    withContext(Dispatchers.IO) {
        val request = URI.create(endpoint).toURL().openConnection() as HttpURLConnection
        try {
            request.connectTimeout = 5000
            request.readTimeout = 8000
            request.instanceFollowRedirects = false
            request.useCaches = false
            request.setRequestProperty("User-Agent", "AnyHato")
            request.setRequestProperty("Accept", "application/vnd.github+json")
            when (request.responseCode) {
                HttpURLConnection.HTTP_OK ->
                    request.inputStream.bufferedReader().use {
                        compareRelease(it.readText(), currentCode)
                    }
                HttpURLConnection.HTTP_NOT_FOUND -> UpdateResult.Unpublished
                else -> UpdateResult.Failed
            }
        } catch (_: IOException) {
            UpdateResult.Failed
        } catch (_: SerializationException) {
            UpdateResult.Failed
        } finally {
            request.disconnect()
        }
    }
