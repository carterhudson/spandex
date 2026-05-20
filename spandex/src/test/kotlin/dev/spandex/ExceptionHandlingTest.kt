package dev.spandex

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for default exception handling in blocking spans.
 *
 * The DSL records the exception with `recordException`, sets the span status to ERROR,
 * and re-throws. Users that want to recover should wrap the risky operation in a
 * `try`/`catch` inside the span block.
 */
class ExceptionHandlingTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `exception in span is recorded with ERROR status and rethrown`() {
        assertFailure {
            tracer.span("test-span") {
                throw IllegalStateException("Test error")
            }
        }.isInstanceOf(IllegalStateException::class)

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(exportedSpan.events).hasSize(1)
        assertThat(exportedSpan.events[0].name).isEqualTo("exception")
    }

    @Test
    fun `parent can catch child exception and continue`() {
        tracer.span("parent") {
            assertFailure {
                span("child") {
                    throw IllegalStateException("Child error")
                }
            }.isInstanceOf(IllegalStateException::class)
            markOk("Parent completed successfully")
        }

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans[0]
        val parentSpan = spans[1]

        assertThat(childSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(parentSpan.status.statusCode).isEqualTo(StatusCode.OK)
    }

    @Test
    fun `try-catch inside block prevents rethrow and allows recovery`() {
        val result = tracer.span("recoverable") {
            try {
                throw IllegalStateException("expected")
            } catch (e: IllegalStateException) {
                markError("recovered from: ${e.message}")
                end("fallback")
            }
        }

        assertThat(result).isEqualTo("fallback")

        val span = otelRule.spans.single()
        // The DSL never saw the exception because the user caught it.
        // The span has the user-set ERROR status but no DSL-recorded exception event.
        assertThat(span.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(span.status.description).isEqualTo("recovered from: expected")
        assertThat(span.events).hasSize(0)
    }
}
