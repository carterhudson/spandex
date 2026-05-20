package dev.spandex

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for the `kind` parameter on `span` / `coSpan` builders.
 *
 * Verifies the [SpanKind] is forwarded to OpenTelemetry's `SpanBuilder.setSpanKind` and
 * defaults to [SpanKind.INTERNAL] when not specified.
 */
class SpanKindTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `default kind is INTERNAL`() {
        tracer.span("test") { end("done") }

        assertThat(otelRule.spans.single().kind).isEqualTo(SpanKind.INTERNAL)
    }

    @Test
    fun `each SpanKind is forwarded to the underlying span`() {
        SpanKind.entries.forEach { kind ->
            tracer.span(name = "test-$kind", kind = kind) { end("done") }
        }

        SpanKind.entries.forEach { kind ->
            val span = otelRule.spans.first { it.name == "test-$kind" }
            assertThat(span.kind).isEqualTo(kind)
        }
    }

    @Test
    fun `child span kind is independent of parent kind`() {
        tracer.span(name = "parent", kind = SpanKind.SERVER) {
            span(name = "child", kind = SpanKind.CLIENT) {
                end("done")
            }
            end("done")
        }

        val parent = otelRule.spans.first { it.name == "parent" }
        val child = otelRule.spans.first { it.name == "child" }

        assertThat(parent.kind).isEqualTo(SpanKind.SERVER)
        assertThat(child.kind).isEqualTo(SpanKind.CLIENT)
    }

    @Test
    fun `coSpan forwards kind`() = runTest {
        tracer.coSpan(name = "test", kind = SpanKind.PRODUCER) {
            end("done")
        }

        assertThat(otelRule.spans.single().kind).isEqualTo(SpanKind.PRODUCER)
    }
}
