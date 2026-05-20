package dev.spandex

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

/**
 * Tests for suspend function support.
 *
 * Validates `coSpan` behavior and coroutine context preservation.
 */
class SuspendFunctionsTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `coSpan works with suspend functions`() = runTest {
        tracer.coSpan("suspend-span") {
            delay(10.milliseconds)
            attribute("delayed", true)
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.name).isEqualTo("suspend-span")
        assertThat(exportedSpan.attributes.get(AttributeKey.booleanKey("delayed"))).isEqualTo(true)
    }

    @Test
    fun `nested coSpan maintains context across suspensions`() = runTest {
        tracer.coSpan("parent") {
            delay(5.milliseconds)
            coSpan("child") {
                delay(5.milliseconds)
            }
        }

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans[0]
        val parentSpan = spans[1]

        assertThat(childSpan.parentSpanId).isEqualTo(parentSpan.spanId)
    }

    @Test
    fun `coSpan returns value passed to end`() = runTest {
        val result = tracer.coSpan("test-span") {
            end(42)
        }

        assertThat(result).isEqualTo(42)
    }

    @Test
    fun `exception in coSpan is recorded and rethrown`() = runTest {
        assertFailure {
            tracer.coSpan("test-span") {
                throw IllegalStateException("Async error")
            }
        }.isInstanceOf(IllegalStateException::class)

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(exportedSpan.status.description).isEqualTo("Span [test-span] failed to complete.")
        assertThat(exportedSpan.events).hasSize(1)
        assertThat(exportedSpan.events[0].name).isEqualTo("exception")
    }

    @Test
    fun `parent can catch child coSpan exception and continue`() = runTest {
        tracer.coSpan("parent") {
            assertFailure {
                coSpan("child") {
                    throw IllegalStateException("Child error")
                }
            }.isInstanceOf(IllegalStateException::class)
            markOk("Parent completed successfully")
        }

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans.first { it.name == "child" }
        val parentSpan = spans.first { it.name == "parent" }

        assertThat(childSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(parentSpan.status.statusCode).isEqualTo(StatusCode.OK)
    }

    @Test
    fun `try-catch inside coSpan block prevents rethrow and allows recovery`() = runTest {
        val result = tracer.coSpan("recoverable") {
            try {
                throw IllegalStateException("expected")
            } catch (e: IllegalStateException) {
                markError("recovered from: ${e.message}")
                end("fallback")
            }
        }

        assertThat(result).isEqualTo("fallback")

        val span = otelRule.spans.single()
        assertThat(span.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(span.status.description).isEqualTo("recovered from: expected")
        assertThat(span.events).hasSize(0)
    }

    @Test
    fun `cancelled coroutine still ends span`() = runTest {
        val job = launch {
            tracer.coSpan("test-span") {
                delay(Long.MAX_VALUE.milliseconds)
            }
        }

        delay(10.milliseconds)
        job.cancel()
        testScheduler.advanceUntilIdle()

        assertThat(otelRule.spans).hasSize(1)
        val span = otelRule.spans.single()
        assertThat(span.name).isEqualTo("test-span")
        // Cancellation is recorded as an exception
        assertThat(span.status.statusCode).isEqualTo(StatusCode.ERROR)
    }

    @Test
    fun `cancellation propagates through nested coSpans and ends both`() = runTest {
        val job = launch {
            tracer.coSpan("parent") {
                coSpan("child") {
                    delay(Long.MAX_VALUE.milliseconds)
                }
            }
        }

        delay(10.milliseconds)
        job.cancel()
        testScheduler.advanceUntilIdle()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans.first { it.name == "child" }
        val parentSpan = spans.first { it.name == "parent" }

        assertThat(childSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(parentSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
    }
}
