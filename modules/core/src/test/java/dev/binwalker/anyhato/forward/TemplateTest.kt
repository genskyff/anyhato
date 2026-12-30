package dev.binwalker.anyhato.forward

import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.modules.SerializersModuleBuilder
import org.junit.Assert.*
import org.junit.Test

class TemplateTest {
    private val rich = TemplateFormat(supportsBold = true, supportsSpoilers = true)

    private class Example(override val id: String) : Source {
        override val title = 0
        override val icon = 0
        override val defaultProfile: SourceProfile
            get() = error("unused")

        override fun ui(context: android.content.Context, state: SourceState): SourceUi =
            error("unused")

        override val examples = listOf(0)
        override val variables =
            listOf(
                object : TemplateVariable {
                    override val token = "{{value}}"
                    override val title = 0
                },
            )

        override fun defaultTemplate(format: TemplateFormat, text: (Int) -> String) = "{{value}}"

        override fun register(builder: SerializersModuleBuilder) = Unit
    }

    @Test
    fun unknownAndIncompleteMarkersAreRejected() {
        val source = Example("test")
        for (pattern in
            listOf(
                "",
                "   ",
                "{{typo}}",
                "{{value}",
                "{value}}",
                "{{}}",
                "{{ VALUE }}",
                "{{value}}{{other}}",
            )) assertNotNull(pattern, source.patternError(pattern))
        assertNull(source.patternError("Hello *{{value}}*"))
        assertNull(source.patternError("{{value}}\n{{value}}"))
    }

    @Test
    fun missingLinesAreDroppedAndUserContentCannotInvokeAnotherVariable() {
        val literal = "*hello* {{to}}\n{{sender}}"
        val parts =
            rich.renderTemplate("*A* {{missing}}\r\n*B* {{value}}\n\n{{value}}") {
                if (it == "{{value}}") literal else null
            }
        assertEquals("B $literal\n\n$literal", parts.joinToString("") { it.value })
        assertEquals(listOf("B"), parts.filter { it.bold }.map { it.value })
        assertFalse(parts.toString().contains(literal))
    }

    @Test
    fun onlySupportedFormattingIsInterpreted() {
        fun render(format: TemplateFormat) = format.renderTemplate("*A* ||{{value}}||") { "*B*" }
        val plain = render(TemplateFormat.Plain)
        assertEquals("*A* ||*B*||", plain.joinToString("") { it.value })
        assertTrue(plain.none { it.bold || it.spoiler })
        val bold = render(TemplateFormat(supportsBold = true))
        assertEquals("A ||*B*||", bold.joinToString("") { it.value })
        assertEquals("A", bold.single { it.bold }.value)
        val hidden = render(TemplateFormat(supportsSpoilers = true))
        assertEquals("*A* *B*", hidden.joinToString("") { it.value })
        assertEquals("*B*", hidden.single { it.spoiler }.value)
    }

    @Test
    fun spoilersCanWrapBoldVariablesAndSpanLinesWithoutParsingValues() {
        val payload = "A||B *raw*\n{{other}}"
        val parts =
            rich.renderTemplate("||*{{value}}*\r\n{{missing}}\ntext|| *a ||b|| c*") {
                if (it == "{{value}}") payload else null
            }
        assertEquals("$payload\ntext a b c", parts.joinToString("") { it.value })
        assertEquals("$payload\ntextb", parts.filter { it.spoiler }.joinToString("") { it.value })
        assertEquals(payload + "a b c", parts.filter { it.bold }.joinToString("") { it.value })
    }

    @Test
    fun unpairedPipesStayLiteralAndMissingSpoilersLeaveNoMarkers() {
        val parts = rich.renderTemplate("||{{missing}}||\nA | B ||C|D|| E ||") { null }
        assertEquals("A | B C|D E ||", parts.joinToString("") { it.value })
        assertEquals("C|D", parts.single { it.spoiler }.value)
    }

    @Test
    fun onlyRulesForTheIncomingSourceCanSelectTargets() {
        val first = Example("one")
        val second = Example("two")
        val event =
            object : SourceEvent {
                override val source = first
            }
        val dest = Destination("Example", "1234")
        val routes = listOf(Route("a", dest, 0, "test"), Route("b", dest, 0, "test", false))
        fun rule(owner: Source) =
            object : SourceRule {
                override val source = owner
                override val id = "r"
                override val name = "test"
                override val targets = setOf("a", "b")
                override val enabled = true

                override fun withEnabled(enabled: Boolean): SourceRule = error("not used")

                override fun matches(event: SourceEvent): Boolean {
                    check(event.source.id == owner.id)
                    return true
                }
            }
        assertTrue(matchingTargets(event, routes, emptyList()).isEmpty())
        assertTrue(matchingTargets(event, routes, listOf(rule(second))).isEmpty())
        assertEquals(
            setOf("a"),
            matchingTargets(
                event,
                routes,
                listOf(rule(Example(first.id)), rule(second), rule(Example(first.id))),
            ),
        )
    }

    @Test
    fun emptyResultFailsOnlyItsTargetAndNeverFallsBackToDefault() = runBlocking {
        val sent = mutableListOf<String>()
        val log = mutableMapOf<Long, Failure?>()
        val history =
            object : DeliveryLog {
                override fun begin(receipts: List<Receipt>) = receipts.indices.map { it.toLong() }

                override fun finish(
                    id: Long,
                    finishedAt: Long,
                    failure: Failure?,
                    startedAt: Long?,
                ) {
                    log[id] = failure
                }
            }
        val event =
            PreparedEvent(
                object : LogDetails {
                    override val sourceId = "test"
                },
                0,
                ZoneOffset.UTC,
            ) { _, pattern, format ->
                format.renderTemplate(pattern ?: "original") { null }
            }
        val channel = ForwardChannel { msg ->
            sent += msg.joinToString("") { it.value }
            null
        }
        val targets =
            listOf(null, "{{missing}}", "custom", "").mapIndexed { index, pattern ->
                Target(
                    Route(index.toString(), Destination("Test", "1234"), 0, "test"),
                    channel,
                    pattern,
                )
            }
        Delivery(history, event, targets).send(1000)
        assertEquals(listOf("original", "custom"), sent)
        assertEquals(
            mapOf(0L to null, 1L to Failure.Template, 2L to null, 3L to Failure.Template),
            log,
        )
    }
}
