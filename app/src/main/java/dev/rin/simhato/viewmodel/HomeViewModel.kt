package dev.rin.simhato.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class HomeViewModel : ViewModel() {
    private val expanded = MutableStateFlow(false)
    val detailsVisible = expanded.asStateFlow()

    fun toggleDetails() {
        expanded.update { !it }
    }
}
