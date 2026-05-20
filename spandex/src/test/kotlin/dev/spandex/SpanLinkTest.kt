package dev.spandex

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for span links — the `links` parameter on span / coSpan builders.
 *
 * Validates that [SpanLink] entries are forwarded to OpenTelemetry's `SpanBuilder.addLink`
 * with their `SpanContext` and attributes intact, that multiple links are preserved, and
 * that an empty list is a no-op.
 */
class SpanLinkTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `span with no links has empty links list`() {
        tracer.span("test") {
            end("done")
        }

        val span = otelRule.spans.single()
        assertThat(span.links).isEmpty()
    }

    @Test
    fun `span with a single link records the linked span context`() {
        val linkedSpan = tracer.spanBuilder("linked").startSpan()
        linkedSpan.end()

        tracer.span(
            name = "test",
            links = listOf(SpanLink(linkedSpan.spanContext)),
        ) {
            end("done")
        }

        val test = otelRule.spans.first { it.name == "test" }
        assertThat(test.links).hasSize(1)
        assertThat(test.links[0].spanContext.traceId).isEqualTo(linkedSpan.spanContext.traceId)
        assertThat(test.links[0].spanContext.spanId).isEqualTo(linkedSpan.spanContext.spanId)
        assertThat(test.links[0].attributes.size()).isEqualTo(0)
    }

    @Test
    fun `span with multiple links records all linked span contexts`() {
        val a = tracer.spanBuilder("a").startSpan().also { it.end() }
        val b = tracer.spanBuilder("b").startSpan().also { it.end() }
        val c = tracer.spanBuilder("c").startSpan().also { it.end() }

        tracer.span(
            name = "test",
            links = listOf(SpanLink(a.spanContext), SpanLink(b.spanContext), SpanLink(c.spanContext)),
        ) {
            end("done")
        }

        val test = otelRule.spans.first { it.name == "test" }
        val linkedSpanIds = test.links.map { it.spanContext.spanId }
        assertThat(linkedSpanIds).containsExactlyInAnyOrder(a.spanContext.spanId, b.spanContext.spanId, c.spanContext.spanId)
    }

    @Test
    fun `link attributes are forwarded through the conversion`() {
        val linked = tracer.spanBuilder("linked").startSpan().also { it.end() }

        tracer.span(
            name = "test",
            links = listOf(
                SpanLink(
                    context = linked.spanContext,
                    attributes = mapOf(
                        "relationship" to "follows-from",
                        "correlation.id" to 42L,
                        "verified" to true,
                    ),
                ),
            ),
        ) {
            end("done")
        }

        val test = otelRule.spans.first { it.name == "test" }
        val linkAttrs = test.links.single().attributes
        assertThat(linkAttrs.get(AttributeKey.stringKey("relationship"))).isEqualTo("follows-from")
        assertThat(linkAttrs.get(AttributeKey.longKey("correlation.id"))).isEqualTo(42L)
        assertThat(linkAttrs.get(AttributeKey.booleanKey("verified"))).isEqualTo(true)
    }

    @Test
    fun `child span accepts links`() {
        val linked = tracer.spanBuilder("linked").startSpan().also { it.end() }

        tracer.span("parent") {
            span(
                name = "child",
                links = listOf(SpanLink(linked.spanContext)),
            ) {
                end("done")
            }
            end("done")
        }

        val child = otelRule.spans.first { it.name == "child" }
        assertThat(child.links).hasSize(1)
        assertThat(child.links[0].spanContext.spanId).isEqualTo(linked.spanContext.spanId)
    }

    @Test
    fun `coSpan accepts links`() = runTest {
        val linked = tracer.spanBuilder("linked").startSpan().also { it.end() }

        tracer.coSpan(
            name = "test",
            links = listOf(SpanLink(linked.spanContext)),
        ) {
            end("done")
        }

        val test = otelRule.spans.first { it.name == "test" }
        assertThat(test.links).hasSize(1)
        assertThat(test.links[0].spanContext.spanId).isEqualTo(linked.spanContext.spanId)
    }
}
