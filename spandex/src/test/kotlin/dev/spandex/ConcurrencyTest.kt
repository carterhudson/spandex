package dev.spandex

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for concurrent span creation and isolation.
 *
 * Validates that spans created in different coroutines maintain proper isolation and don't
 * interfere with each other.
 */
class ConcurrencyTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `concurrent coroutines maintain separate span contexts`() = runTest {
        val job1 = launch {
            tracer.coSpan("span-1") {
                attribute("job", 1)
                delay(50)
            }
        }

        val job2 = launch {
            tracer.coSpan("span-2") {
                attribute("job", 2)
                delay(50)
            }
        }

        job1.join()
        job2.join()

        val spans = otelRule.spans
        assertThat(spans).hasSize(2)

        val span1 = spans.first { it.name == "span-1" }
        val span2 = spans.first { it.name == "span-2" }

        assertThat(span1.attributes.get(AttributeKey.longKey("job"))).isEqualTo(1)
        assertThat(span2.attributes.get(AttributeKey.longKey("job"))).isEqualTo(2)

        assertThat(span1.parentSpanId).isEqualTo(span2.parentSpanId)
    }

    @Test
    fun `multiple concurrent spans with same name are isolated`() = runTest {
        val jobs = (1..5).map { index ->
            launch {
                tracer.coSpan("concurrent-span") {
                    attribute("index", index)
                    delay(10)
                }
            }
        }

        jobs.joinAll()

        val spans = otelRule.spans
        assertThat(spans).hasSize(5)

        val indices = spans.mapNotNull { it.attributes.get(AttributeKey.longKey("index")) }.sorted()
        assertThat(indices).isEqualTo(listOf(1L, 2L, 3L, 4L, 5L))
    }
}
