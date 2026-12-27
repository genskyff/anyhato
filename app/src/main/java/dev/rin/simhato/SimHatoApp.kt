package dev.rin.simhato

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.rin.simhato.ui.screens.HomeScreen
import dev.rin.simhato.viewmodel.HomeViewModel
import kotlinx.serialization.Serializable

@Serializable internal data object Home : NavKey

@Composable
internal fun SimHatoApp() {
    val backStack = rememberNavBackStack(Home)
    NavDisplay(
        backStack = backStack,
        entryProvider =
            entryProvider {
                entry<Home> {
                    val model: HomeViewModel = viewModel()
                    val detailsVisible by model.detailsVisible.collectAsStateWithLifecycle()
                    HomeScreen(detailsVisible, model::toggleDetails)
                }
            },
    )
}
