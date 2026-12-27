package dev.rin.simhato

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SimHatoAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchShowsTheSimHatoHomeScreen() {
        assertEquals("dev.rin.simhato", compose.activity.packageName)
        compose.onNodeWithText("SimHato").assertIsDisplayed()
        compose
            .onNodeWithText(compose.activity.getString(R.string.forwarding_inactive))
            .assertIsDisplayed()
    }

    @Test
    fun statusDetailsRemainVisibleAfterActivityRecreation() {
        val details =
            compose.onNodeWithText(compose.activity.getString(R.string.forwarding_details))
        compose.onNodeWithText(compose.activity.getString(R.string.show_details)).performClick()
        details.assertIsDisplayed()

        compose.activityRule.scenario.recreate()
        details.assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.hide_details)).performClick()
        details.assertDoesNotExist()
    }
}
