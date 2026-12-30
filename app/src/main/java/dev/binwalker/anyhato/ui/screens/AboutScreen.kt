package dev.binwalker.anyhato.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.binwalker.anyhato.BuildConfig
import dev.binwalker.anyhato.R
import dev.binwalker.anyhato.data.GITHUB_URL
import dev.binwalker.anyhato.data.UpdateResult
import dev.binwalker.anyhato.data.checkForUpdate
import dev.binwalker.anyhato.ui.EditorPage
import dev.binwalker.anyhato.ui.Symbol
import dev.binwalker.anyhato.ui.theme.Type
import kotlinx.coroutines.launch

private class UpdateCheck : ViewModel() {
    var checking by mutableStateOf(false)
        private set

    var result by mutableStateOf<UpdateResult?>(null)
        private set

    fun start(check: suspend () -> UpdateResult) {
        if (checking) return
        checking = true
        result = null
        viewModelScope.launch {
            try {
                result = check()
            } finally {
                checking = false
            }
        }
    }
}

@Composable
internal fun AboutScreen(
    back: () -> Unit,
    check: suspend () -> UpdateResult = { checkForUpdate() },
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val links = LocalUriHandler.current
    val status = viewModel(rememberViewModelStoreOwner()) { UpdateCheck() }
    val result = status.result
    val update = result as? UpdateResult.Available
    var linkFailed by remember { mutableStateOf(false) }
    var autoOpen by remember { mutableStateOf(false) }

    fun open(url: String) {
        linkFailed = false
        try {
            links.openUri(url)
        } catch (_: IllegalArgumentException) {
            linkFailed = true
        }
    }

    // A pending result can be delivered after the user returns to the app
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { autoOpen = false }
    LaunchedEffect(update) {
        if (update != null && autoOpen && lifecycle.currentState == Lifecycle.State.RESUMED) {
            open(update.url)
        }
    }

    fun checkOrOpen() {
        if (update != null) return open(update.url)
        linkFailed = false
        autoOpen = true
        status.start(check)
    }

    EditorPage(stringResource(R.string.about), back) {
        Column(
            Modifier.align(Alignment.CenterHorizontally)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(top = 40.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painterResource(R.drawable.ic_mark),
                contentDescription = null,
                modifier =
                    Modifier.size(96.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colorResource(R.color.launcher_background)),
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.app_name), style = Type.brand)
            Text(
                stringResource(R.string.version_name, BuildConfig.DISPLAY_VERSION),
                Modifier.padding(top = 4.dp),
                style = Type.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            val button = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            Button(onClick = ::checkOrOpen, enabled = !status.checking, modifier = button) {
                val label =
                    when {
                        status.checking -> stringResource(R.string.checking_updates)
                        update == null -> stringResource(R.string.check_updates)
                        BuildConfig.DEBUG ->
                            stringResource(R.string.dev_open_release, update.version)
                        else -> stringResource(R.string.open_release, update.version)
                    }
                Text(label, style = Type.heading, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { open(GITHUB_URL) }, modifier = button) {
                Symbol(R.drawable.ic_github, 22)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.github_home),
                    style = Type.heading,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            val message =
                when {
                    linkFailed -> stringResource(R.string.cannot_open_link)
                    result == UpdateResult.Unpublished -> stringResource(R.string.no_releases)
                    result == UpdateResult.Failed -> stringResource(R.string.update_failed)
                    BuildConfig.DEBUG && result == UpdateResult.Current ->
                        stringResource(R.string.dev_same_release, BuildConfig.VERSION_NAME)
                    BuildConfig.DEBUG && result == UpdateResult.Ahead ->
                        stringResource(R.string.dev_ahead)
                    result == UpdateResult.Current || result == UpdateResult.Ahead ->
                        stringResource(R.string.up_to_date)
                    else -> null
                }
            message?.let {
                Text(
                    it,
                    modifier =
                        Modifier.padding(top = 16.dp).semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    style = Type.body,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
