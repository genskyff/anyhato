package dev.binwalker.anyhato.forward

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import java.time.LocalDate

data class SetupGuide(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @StringRes val path: Int,
    @StringRes val note: Int? = null,
)

// 每个来源只接收自己的配置、规则和日志。
data class SourceState(
    val source: Source,
    val profile: SourceProfile,
    val routes: List<Route>,
    val rules: List<SourceRule>,
    val logs: List<LogEntry>,
    val granted: Boolean,
    val agreed: Boolean,
    val enabled: Boolean,
    val today: LocalDate = LocalDate.now(),
)

typealias ChangeProfile = ((SourceProfile) -> SourceProfile) -> Unit

class SourceActions(val refresh: () -> Unit, val change: ChangeProfile)

fun interface RuleForm {
    @Composable
    fun Content(state: SourceUi, back: () -> Unit, save: (SourceRule) -> Unit, delete: () -> Unit)
}

interface SourceUi {
    val state: SourceState
    val summary: ForwardingSummary
        get() = state.summary()

    @Composable fun rememberGrant(actions: SourceActions): () -> Unit = {}

    @Composable fun Permissions(grant: () -> Unit, actions: SourceActions) {}

    @Composable fun Preferences(change: ChangeProfile) {}

    @Composable fun LogOptions(change: ChangeProfile) {}

    @Composable fun Consent()

    @Composable fun Rules(back: () -> Unit, edit: (String?) -> Unit, toggle: (String) -> Unit)

    fun ruleForm(id: String?, defaultName: (Int) -> String): RuleForm

    @Composable fun Overview(expanded: Boolean, details: () -> Unit, toggle: () -> Unit)

    @Composable fun Paths(back: () -> Unit, edit: (String?) -> Unit, configure: (String?) -> Unit)

    @Composable
    fun logs(
        width: Dp,
        stuck: Boolean,
        expanded: Boolean,
        toggle: () -> Unit,
        resetScroll: (Boolean) -> Unit,
        configure: (String?) -> Unit,
    ): LazyListScope.() -> Unit
}
