package dev.binwalker.anyhato.forward.fake

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.unit.Dp
import dev.binwalker.anyhato.forward.*
import dev.binwalker.anyhato.ui.EditorPage
import java.util.UUID

internal class FakeUi(override val state: SourceState) : SourceUi {
    @Composable
    override fun Preferences(change: ChangeProfile) {
        TextButton(onClick = { change { FakeProfile(!(it as FakeProfile).upper) } }) {
            Text("Uppercase")
        }
    }

    @Composable override fun Consent() = Text("Local test only")

    @Composable
    override fun Rules(back: () -> Unit, edit: (String?) -> Unit, toggle: (String) -> Unit) {
        EditorPage("Fake rules", back) {
            TextButton(onClick = { edit(null) }) { Text("New fake rule") }
            state.rules.forEach { rule ->
                TextButton(onClick = { edit(rule.id) }) { Text(rule.name) }
                TextButton(onClick = { toggle(rule.id) }) { Text("Toggle " + rule.name) }
            }
        }
    }

    override fun ruleForm(id: String?, defaultName: (Int) -> String): RuleForm {
        val key = id ?: UUID.randomUUID().toString()
        return RuleForm { ui, back, save, delete ->
            EditorPage("Fake editor", back) {
                ui.state.routes.forEach { route ->
                    TextButton(onClick = { save(FakeRule(key, "Fake rule", setOf(route.id))) }) {
                        Text("Route to " + route.destination.name)
                    }
                }
                if (id != null) TextButton(onClick = delete) { Text("Remove") }
            }
        }
    }

    @Composable
    override fun Overview(expanded: Boolean, details: () -> Unit, toggle: () -> Unit) {
        TextButton(onClick = details) { Text("Fake overview") }
    }

    @Composable
    override fun Paths(back: () -> Unit, edit: (String?) -> Unit, configure: (String?) -> Unit) {
        EditorPage("Fake paths", back) {
            state.rules.forEach { rule ->
                TextButton(onClick = { edit(rule.id) }) { Text(rule.name) }
            }
        }
    }

    @Composable
    override fun logs(
        width: Dp,
        stuck: Boolean,
        expanded: Boolean,
        toggle: () -> Unit,
        resetScroll: (Boolean) -> Unit,
        configure: (String?) -> Unit,
    ): LazyListScope.() -> Unit = {
        item { TextButton(onClick = toggle) { Text("Fake logs") } }
        if (expanded)
            items(state.logs.size) { i ->
                val item = state.logs[i]
                val metadata = item.receipt.details as FakeDetails
                TextButton(onClick = { configure(item.receipt.channelId) }) {
                    Text(metadata.topic + " · " + (item.failure?.code ?: "ok"))
                }
            }
    }
}
