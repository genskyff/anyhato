package dev.binwalker.anyhato

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import dev.binwalker.anyhato.data.UpdateResult
import dev.binwalker.anyhato.ui.screens.AboutScreen
import dev.binwalker.anyhato.ui.theme.AppTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AboutScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val urls = mutableListOf<String>()
    private val handler =
        object : UriHandler {
            override fun openUri(uri: String) {
                urls.add(uri)
            }
        }

    private val pending = CompletableDeferred<UpdateResult>()
    private var requests = 0

    private fun showAbout(check: suspend () -> UpdateResult = { pending.await() }) {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                CompositionLocalProvider(LocalUriHandler provides handler) {
                    AppTheme {
                        AboutScreen(back = {}) {
                            requests++
                            check()
                        }
                    }
                }
            }
        }
    }

    @Test
    fun checksOnlyOnDemandAndOpensTheExactRelease() {
        showAbout {
            when (requests) {
                1 -> UpdateResult.Unpublished
                2 -> UpdateResult.Current
                3 -> UpdateResult.Ahead
                4 -> UpdateResult.Failed
                else -> pending.await()
            }
        }
        compose.onNodeWithText(resource(R.string.github_home)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("https://github.com/genskyff/anyhato"), urls)
            assertEquals(0, requests)
        }
        val check = compose.onNodeWithText(resource(R.string.check_updates))
        val messages =
            listOf(
                resource(R.string.no_releases),
                resource(R.string.dev_same_release, BuildConfig.VERSION_NAME),
                resource(R.string.dev_ahead),
                resource(R.string.update_failed),
            )
        for (message in messages) {
            check.performScrollTo().performClick()
            compose.onNodeWithText(message).assertExists()
        }
        check.performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.checking_updates)).assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1, urls.size)
            pending.complete(UpdateResult.Available("1.1.0"))
        }
        compose.onNodeWithText(resource(R.string.dev_open_release, "1.1.0")).assertExists()
        compose.runOnIdle {
            assertEquals(5, requests)
            assertEquals("https://github.com/genskyff/anyhato/releases/tag/1.1.0", urls[1])
        }
    }

    @Test
    fun rotationKeepsThePendingCheckWithoutOpeningTheBrowser() {
        showAbout()
        compose.onNodeWithText(resource(R.string.check_updates)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.checking_updates)).assertIsNotEnabled()
        compose.activityRule.scenario.recreate()
        showAbout()
        compose.onNodeWithText(resource(R.string.checking_updates)).assertIsNotEnabled()
        compose.runOnIdle { pending.complete(UpdateResult.Available("1.1.0")) }
        compose.onNodeWithText(resource(R.string.dev_open_release, "1.1.0")).assertExists()
        compose.runOnIdle {
            assertEquals(1, requests)
            assertEquals(emptyList<String>(), urls)
        }
    }

    @Test
    fun aBackgroundResultWaitsForTheUserToOpenIt() {
        showAbout()
        compose.onNodeWithText(resource(R.string.check_updates)).performScrollTo().performClick()
        compose.onNodeWithText(resource(R.string.checking_updates)).assertIsNotEnabled()
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.onActivity { pending.complete(UpdateResult.Available("1.1.0")) }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        scenario.onActivity {
            assertEquals(Lifecycle.State.STARTED, it.lifecycle.currentState)
            assertEquals(emptyList<String>(), urls)
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
        val release = compose.onNodeWithText(resource(R.string.dev_open_release, "1.1.0"))
        release.assertExists()
        compose.runOnIdle { assertEquals(emptyList<String>(), urls) }
        release.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("https://github.com/genskyff/anyhato/releases/tag/1.1.0"), urls)
        }
    }
}
