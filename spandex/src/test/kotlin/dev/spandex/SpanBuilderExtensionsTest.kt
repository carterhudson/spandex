package dev.spandex

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for SpanBuilder extension functions.
 *
 * Validates span builder configuration: setId, setParent, setStartTimestamp, setAttributes.
 */
class SpanBuilderExtensionsTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `SpanBuilder setId adds id attribute when provided`() {
        tracer.spanBuilder("test-span")
            .setId("custom-id-123")
            .startSpan()
            .end()

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey(KEY_SPAN_ID))).isEqualTo("custom-id-123")
    }

    @Test
    fun `SpanBuilder setId does nothing when id is null`() {
        tracer.spanBuilder("test-span")
            .setId(null)
            .startSpan()
            .end()

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey(KEY_SPAN_ID))).isNull()
    }

    @Test
    fun `SpanBuilder setAttributes adds multiple attributes`() {
        tracer.spanBuilder("test-span")
            .setAttributes(
                mapOf(
                    "attr1" to "value1",
                    "attr2" to 42,
                    "attr3" to true
                )
            )
            .startSpan()
            .end()

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("attr1"))).isEqualTo("value1")
        assertThat(exportedSpan.attributes.get(AttributeKey.longKey("attr2"))).isEqualTo(42L)
        assertThat(exportedSpan.attributes.get(AttributeKey.booleanKey("attr3"))).isEqualTo(true)
    }

    @Test
    fun `SpanBuilder setAttributes handles empty map`() {
        tracer.spanBuilder("test-span")
            .setAttributes(emptyMap())
            .startSpan()
            .end()

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.name).isEqualTo("test-span")
    }

    @Test
    fun `SpanBuilder setParentSpan creates parent-child relationship`() {
        val parentSpan = tracer.spanBuilder("parent-span").startSpan()

        tracer.spanBuilder("child-span")
            .setParentSpan(parentSpan)
            .startSpan()
            .end()

        parentSpan.end()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans[0]
        val parent = spans[1]

        assertThat(childSpan.name).isEqualTo("child-span")
        assertThat(parent.name).isEqualTo("parent-span")
        assertThat(childSpan.parentSpanId).isEqualTo(parent.spanId)
    }

    @Test
    fun `SpanBuilder setParentSpan does nothing when parent is null`() {
        tracer.spanBuilder("test-span")
            .setParentSpan(null)
            .startSpan()
            .end()

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.name).isEqualTo("test-span")
    }

    @Test
    fun `SpanBuilder setStartTimestamp sets custom start time`() {
        val startTime = System.currentTimeMillis() - 5000

        tracer.spanBuilder("test-span")
            .setStartTimestamp(startTime)
            .startSpan()
            .end()

        val exportedSpan = otelRule.spans.single()
        val spanStartTimeMs = exportedSpan.startEpochNanos / 1_000_000

        assertThat(spanStartTimeMs).isEqualTo(startTime)
    }

    @Test
    fun `chaining multiple SpanBuilder extensions works correctly`() {
        val parentSpan = tracer.spanBuilder("parent").startSpan()
        val startTime = System.currentTimeMillis() - 1000

        tracer.spanBuilder("complex-span")
            .setParentSpan(parentSpan)
            .setId("custom-123")
            .setAttributes(
                mapOf(
                    "user" to "alice",
                    "count" to 42
                )
            )
            .setStartTimestamp(startTime)
            .startSpan()
            .end()

        parentSpan.end()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val complexSpan = spans[0]
        assertThat(complexSpan.name).isEqualTo("complex-span")
        assertThat(complexSpan.attributes.get(AttributeKey.stringKey(KEY_SPAN_ID))).isEqualTo("custom-123")
        assertThat(complexSpan.attributes.get(AttributeKey.stringKey("user"))).isEqualTo("alice")
        assertThat(complexSpan.attributes.get(AttributeKey.longKey("count"))).isEqualTo(42L)
        assertThat(complexSpan.parentSpanId).isEqualTo(spans[1].spanId)
    }
}
