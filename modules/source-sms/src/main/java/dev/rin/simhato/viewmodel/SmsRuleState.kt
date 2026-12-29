package dev.rin.simhato.viewmodel

import dev.rin.simhato.forward.Access
import dev.rin.simhato.forward.Route
import dev.rin.simhato.forward.Routing
import dev.rin.simhato.forward.Rule
import dev.rin.simhato.forward.Sim

interface SmsRuleState {
    val routes: List<Route>
    val access: Access
    val cards: List<Sim>
    val rules: List<Rule>
    val routing: Routing
    val slots: List<Int>
}
