package dev.spandex

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Integration tests for the spandex span DSL.
 *
 * Tests complex scenarios combining multiple DSL features.
 */
class SpanDslTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `complex span with all DSL features`() {
        val result = tracer.span("complex-operation") {
            attribute("initial-attr", "value")
            attributes {
                put("user.id", "test-user")
                put("session.id", 123L)
            }
            markOk("Starting complex task")
            addEvent("task-started")

            span("sub-task-1") {
                attribute("step", 1)
                Thread.sleep(10)
                markOk("Step 1 complete")
            }

            span("sub-task-2") {
                attribute("step", 2)
                Thread.sleep(20)
                markError("Step 2 failed")
            }

            end("final-result")
        }

        assertThat(result).isEqualTo("final-result")

        val spans = otelRule.spans
        assertThat(spans).hasSize(3)

        val subTask1 = spans.first { it.name == "sub-task-1" }
        assertThat(subTask1.parentSpanId).isEqualTo(spans.first { it.name == "complex-operation" }.spanId)
        assertThat(subTask1.status.statusCode).isEqualTo(StatusCode.OK)

        val subTask2 = spans.first { it.name == "sub-task-2" }
        assertThat(subTask2.parentSpanId).isEqualTo(spans.first { it.name == "complex-operation" }.spanId)
        assertThat(subTask2.status.statusCode).isEqualTo(StatusCode.ERROR)

        val complexSpan = spans.first { it.name == "complex-operation" }
        assertThat(complexSpan.attributes.get(AttributeKey.stringKey("initial-attr"))).isEqualTo("value")
        assertThat(complexSpan.attributes.get(AttributeKey.stringKey("user.id"))).isEqualTo("test-user")
        assertThat(complexSpan.attributes.get(AttributeKey.longKey("session.id"))).isEqualTo(123L)
        assertThat(complexSpan.totalRecordedEvents).isEqualTo(1)
        assertThat(complexSpan.events[0].name).isEqualTo("task-started")
    }

    @Test
    fun `id parameter works with child spans`() {
        val parentId = "parent-id"
        val childId = "child-id"

        tracer.span(
            name = "parent",
            id = parentId
        ) {
            span(
                name = "child",
                id = childId
            ) {
            }
        }

        val spans = otelRule.spans
        val childSpan = spans.first { it.name == "child" }
        val parentSpan = spans.first { it.name == "parent" }

        assertThat(childSpan.attributes.get(AttributeKey.stringKey("id"))).isEqualTo(childId)
        assertThat(parentSpan.attributes.get(AttributeKey.stringKey("id"))).isEqualTo(parentId)
    }

    @Test
    fun `initial attributes work with child spans`() {
        val parentAttrs = mapOf("parent.key" to "parent-value")
        val childAttrs = mapOf("child.key" to "child-value")

        tracer.span(
            name = "parent",
            attributes = parentAttrs
        ) {
            span(
                name = "child",
                attributes = childAttrs
            ) {
            }
        }

        val spans = otelRule.spans
        val childSpan = spans.first { it.name == "child" }
        val parentSpan = spans.first { it.name == "parent" }

        assertThat(parentSpan.attributes.get(AttributeKey.stringKey("parent.key"))).isEqualTo("parent-value")
        assertThat(childSpan.attributes.get(AttributeKey.stringKey("child.key"))).isEqualTo("child-value")
    }

    @Test
    fun `span with explicit parent creates parent-child relationship`() {
        val parentSpan = tracer.spanBuilder("manual-parent").startSpan()

        tracer.span("child-with-parent", parent = parentSpan.asParent()) {
            attribute("child-key", "child-value")
            end("child-result")
        }

        parentSpan.end()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans.first { it.name == "child-with-parent" }
        val parent = spans.first { it.name == "manual-parent" }

        assertThat(childSpan.parentSpanId).isEqualTo(parent.spanId)
        assertThat(childSpan.attributes.get(AttributeKey.stringKey("child-key"))).isEqualTo("child-value")
    }
}
