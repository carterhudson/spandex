package dev.spandex

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Tests for Span extension functions.
 *
 * Validates runtime span manipulation: setAttribute, setAttributes, and end variants.
 */
class SpanExtensionsTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `Span setAttributes sets multiple attributes from map`() {
        val span = tracer.spanBuilder("test-span").startSpan()

        span.setAttributes(
            mapOf(
                "key1" to "value1",
                "key2" to 123,
                "key3" to true
            )
        )
        span.end()

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("key1"))).isEqualTo("value1")
        assertThat(exportedSpan.attributes.get(AttributeKey.longKey("key2"))).isEqualTo(123L)
        assertThat(exportedSpan.attributes.get(AttributeKey.booleanKey("key3"))).isEqualTo(true)
    }

    @Test
    fun `Span end with timestamp sets custom end time`() {
        val startTime = System.currentTimeMillis() - 5000
        val endTime = System.currentTimeMillis() - 1000

        val span = tracer.spanBuilder("test-span")
            .setStartTimestamp(startTime, TimeUnit.MILLISECONDS)
            .startSpan()

        span.end(endTime)

        val exportedSpan = otelRule.spans.single()
        val spanEndTimeMs = exportedSpan.endEpochNanos / 1_000_000

        assertThat(spanEndTimeMs).isEqualTo(endTime)
    }

    @Test
    fun `Span end with status sets status and ends span`() {
        val span = tracer.spanBuilder("test-span").startSpan()
        span.end(StatusCode.ERROR, "Something went wrong")

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(exportedSpan.status.description).isEqualTo("Something went wrong")
    }

    @Test
    fun `Span end with OK status sets status correctly`() {
        val span = tracer.spanBuilder("test-span").startSpan()
        span.end(StatusCode.OK, "Success")

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.OK)
        // Note: OpenTelemetry spec only preserves description for ERROR status
    }
}
