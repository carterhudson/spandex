package dev.spandex

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

/**
 * Tests to verify that [SpanScope] receiver propagates into launch blocks.
 */
class ReceiverPropagationTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `SpanScope receiver propagates into launch block`() = runTest {
        tracer.coSpan("parent-span") {
            launch {
                delay(10.milliseconds)
                // Compiles and works because SpanScope is captured
                coSpan("child-span") {
                    delay(10.milliseconds)
                }
            }
        }

        testScheduler.advanceUntilIdle()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans.first { it.name == "child-span" }
        val parentSpan = spans.first { it.name == "parent-span" }

        assertThat(childSpan.parentSpanId).isEqualTo(parentSpan.spanId)
    }

    @Test
    fun `SpanScope receiver propagates into nested launch`() = runTest {
        tracer.coSpan("parent-span") {
            launch {
                delay(10.milliseconds)
                coSpan("child-span") {
                    delay(10.milliseconds)
                }
            }
        }

        testScheduler.advanceUntilIdle()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans.first { it.name == "child-span" }
        val parentSpan = spans.first { it.name == "parent-span" }

        assertThat(childSpan.parentSpanId).isEqualTo(parentSpan.spanId)
    }

    @Test
    fun `SpanScope receiver propagates through async-await`() = runTest {
        tracer.coSpan("parent-span") {
            val deferred = async {
                delay(10.milliseconds)
                coSpan("child-span") {
                    delay(10.milliseconds)
                }
            }
            deferred.await()
        }

        testScheduler.advanceUntilIdle()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val childSpan = spans.first { it.name == "child-span" }
        val parentSpan = spans.first { it.name == "parent-span" }

        assertThat(childSpan.parentSpanId).isEqualTo(parentSpan.spanId)
    }
}
