package dev.rin.simhato.viewmodel

import dev.rin.simhato.control.NoticeAccess
import dev.rin.simhato.data.NoticeMode
import dev.rin.simhato.forward.Access
import dev.rin.simhato.forward.Destination
import dev.rin.simhato.forward.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelTest {
    @Test
    fun setupNeverReplacesLogsAfterFirstConsent() {
        val first =
            HomeState(emptyList(), Access(false, false), false, false, emptyList(), emptyList())
        assertEquals(1, first.setupStep)
        val configured = first.copy(routes = listOf(Route("a", Destination("channel", "••••1234"))))
        assertEquals(2, configured.setupStep)
        assertEquals(3, configured.copy(access = Access(true, false)).setupStep)
        assertEquals(2, configured.copy(access = Access(false, true)).setupStep)
        assertEquals(3, configured.copy(access = Access(true, true)).setupStep)
        assertNull(configured.copy(agreed = true, enabled = true).setupStep)
        assertNull(configured.copy(agreed = true, enabled = false).setupStep)
    }

    @Test
    fun statusNoticeIsOptionalAndPermissionIsPromptedOnlyOnceWhenRunning() {
        val active =
            HomeState(
                listOf(Route("a", Destination("Test", "••••1234"))),
                Access(true, true),
                true,
                true,
                emptyList(),
                emptyList(),
                noticeAccess = NoticeAccess.PERMISSION,
            )
        assertTrue(active.needsNotificationPrompt)
        assertFalse(active.copy(enabled = false).needsNotificationPrompt)
        assertFalse(active.copy(noticeMode = NoticeMode.OFF).needsNotificationPrompt)
        assertTrue(active.copy(noticeMode = NoticeMode.SHADE_ONLY).needsNotificationPrompt)
        assertFalse(active.copy(askedNotifications = true).needsNotificationPrompt)
        assertFalse(active.copy(noticeAccess = NoticeAccess.ALLOWED).needsNotificationPrompt)
        assertEquals(active.status, active.copy(noticeAccess = NoticeAccess.CHANNEL_BLOCKED).status)
    }
}
