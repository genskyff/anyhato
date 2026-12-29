package dev.binwalker.anyhato.viewmodel

import dev.binwalker.anyhato.forward.Access
import dev.binwalker.anyhato.forward.Route
import dev.binwalker.anyhato.forward.Routing
import dev.binwalker.anyhato.forward.Rule
import dev.binwalker.anyhato.forward.Sim

interface SmsRuleState {
    val routes: List<Route>
    val access: Access
    val cards: List<Sim>
    val rules: List<Rule>
    val routing: Routing
    val slots: List<Int>
}
