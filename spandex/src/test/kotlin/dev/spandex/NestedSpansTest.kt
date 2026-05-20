package dev.spandex

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThanOrEqualTo
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for nested span behavior.
 *
 * Validates parent-child relationships, hierarchy, and sibling spans.
 */
class NestedSpansTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `nested span creates proper parent-child relationship`() {
        tracer.span("parent") {
            span("child") {
            }
        }

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans[0]
        val parentSpan = spans[1]

        assertThat(childSpan.name).isEqualTo("child")
        assertThat(parentSpan.name).isEqualTo("parent")
        assertThat(childSpan.parentSpanId).isEqualTo(parentSpan.spanId)
    }

    @Test
    fun `deeply nested spans maintain hierarchy`() {
        tracer.span("level-1") {
            attribute("level", 1)
            span("level-2") {
                attribute("level", 2)
                span("level-3") {
                    attribute("level", 3)
                }
            }
        }

        val spans = otelRule.spans
        assertThat(spans).hasSize(3)

        val level3 = spans[0]
        val level2 = spans[1]
        val level1 = spans[2]

        assertThat(level3.parentSpanId).isEqualTo(level2.spanId)
        assertThat(level2.parentSpanId).isEqualTo(level1.spanId)

        assertThat(level3.attributes.get(AttributeKey.longKey("level"))).isEqualTo(3L)
        assertThat(level2.attributes.get(AttributeKey.longKey("level"))).isEqualTo(2L)
        assertThat(level1.attributes.get(AttributeKey.longKey("level"))).isEqualTo(1L)
    }

    @Test
    fun `sibling spans share same parent`() {
        tracer.span("parent") {
            span("child-1") {
            }
            span("child-2") {
            }
        }

        val spans = otelRule.spans
        assertThat(spans).hasSize(3)

        val child1 = spans[0]
        val child2 = spans[1]
        val parent = spans[2]

        assertThat(child1.name).isEqualTo("child-1")
        assertThat(child2.name).isEqualTo("child-2")
        assertThat(parent.name).isEqualTo("parent")

        assertThat(child1.parentSpanId).isEqualTo(parent.spanId)
        assertThat(child2.parentSpanId).isEqualTo(parent.spanId)
    }

    @Test
    fun `nested spans each have their own timing`() {
        val outerResult = tracer.span("outer") {
            Thread.sleep(20)
            span("inner") {
                Thread.sleep(10)
                end("inner-result")
            }
            end("outer-result")
        }

        assertThat(outerResult).isEqualTo("outer-result")

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val innerSpan = spans[0]
        val outerSpan = spans[1]

        val innerElapsedMs = (innerSpan.endEpochNanos - innerSpan.startEpochNanos) / 1_000_000
        val outerElapsedMs = (outerSpan.endEpochNanos - outerSpan.startEpochNanos) / 1_000_000

        assertThat(innerElapsedMs).isGreaterThanOrEqualTo(10L)
        assertThat(outerElapsedMs).isGreaterThanOrEqualTo(20L)
    }
}
