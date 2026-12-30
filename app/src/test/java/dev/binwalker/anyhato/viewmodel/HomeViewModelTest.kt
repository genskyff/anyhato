package dev.binwalker.anyhato.viewmodel

import dev.binwalker.anyhato.control.NoticeAccess
import dev.binwalker.anyhato.data.NoticeMode
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.forward.Destination
import dev.binwalker.anyhato.forward.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelTest {
    private val route = Route("a", Destination("Test", "••••1234"), 0, "test")

    private fun state(
        configured: Boolean = true,
        sms: Boolean = false,
        phone: Boolean = false,
        agreed: Boolean = false,
        enabled: Boolean = false,
    ): HomeState {
        val state =
            SourceState(
                SmsSource,
                SmsProfile(),
                if (configured) listOf(route) else emptyList(),
                emptyList(),
                emptyList(),
                sms,
                agreed,
                enabled,
            )
        return HomeState(
            installed,
            listOf(SmsUi(state, phone, emptyList())),
            noticeAccess = NoticeAccess.PERMISSION,
        )
    }

    private val HomeState.setupStep
        get() = setupStep(sources.single())

    @Test
    fun setupNeverReplacesLogsAfterFirstConsent() {
        assertEquals(1, state(configured = false).setupStep)
        assertEquals(2, state().setupStep)
        assertEquals(3, state(sms = true).setupStep)
        assertEquals(2, state(phone = true).setupStep)
        assertEquals(3, state(sms = true, phone = true).setupStep)
        assertNull(state(agreed = true, enabled = true).setupStep)
        assertNull(state(agreed = true).setupStep)
    }

    @Test
    fun statusNoticeIsOptionalAndPermissionIsPromptedOnlyOnceWhenRunning() {
        val active = state(sms = true, phone = true, agreed = true, enabled = true)
        assertTrue(active.needsNotificationPrompt)
        assertFalse(state(sms = true, phone = true, agreed = true).needsNotificationPrompt)
        assertFalse(active.copy(noticeMode = NoticeMode.OFF).needsNotificationPrompt)
        assertTrue(active.copy(noticeMode = NoticeMode.WITH_ICON).needsNotificationPrompt)
        assertFalse(active.copy(askedNotifications = true).needsNotificationPrompt)
        assertFalse(active.copy(dismissedNotificationReview = true).needsNotificationPrompt)
        assertFalse(active.copy(noticeAccess = NoticeAccess.ALLOWED).needsNotificationPrompt)
        assertEquals(
            active.summary,
            active.copy(noticeAccess = NoticeAccess.CHANNEL_BLOCKED).summary,
        )
    }
}
