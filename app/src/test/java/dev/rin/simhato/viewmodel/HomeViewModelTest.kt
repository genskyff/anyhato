package dev.rin.simhato.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelTest {
    @Test
    fun detailsStartCollapsedAndToggleInBothDirections() {
        val model = HomeViewModel()
        assertFalse(model.detailsVisible.value)

        model.toggleDetails()
        assertTrue(model.detailsVisible.value)

        model.toggleDetails()
        assertFalse(model.detailsVisible.value)
    }
}
