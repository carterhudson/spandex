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
 * Tests for [SpanScope] helper functions.
 *
 * Validates DSL convenience methods: attribute, attributes, markOk/Error, addEvent, setStatus.
 */
class SpanScopeHelpersTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `attribute adds single attribute to current span`() {
        tracer.span("test-span") {
            attribute("key", "value")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("key"))).isEqualTo("value")
    }

    @Test
    fun `attributes builder adds multiple attributes`() {
        tracer.span("test-span") {
            attributes {
                put("user", "alice")
                put("count", 42L)
                put("enabled", true)
            }
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("user"))).isEqualTo("alice")
        assertThat(exportedSpan.attributes.get(AttributeKey.longKey("count"))).isEqualTo(42L)
        assertThat(exportedSpan.attributes.get(AttributeKey.booleanKey("enabled"))).isEqualTo(true)
    }

    @Test
    fun `attributes builder can be called multiple times`() {
        tracer.span("test-span") {
            attributes {
                put("first", "value1")
            }
            attributes {
                put("second", "value2")
            }
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("first"))).isEqualTo("value1")
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("second"))).isEqualTo("value2")
    }

    @Test
    fun `attributes from map adds entries to the current span`() {
        tracer.span("test-span") {
            attributes(
                mapOf(
                    "user.id" to "alice",
                    "count" to 42L,
                    "enabled" to true,
                    "tags" to listOf("kotlin", "otel"),
                )
            )
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.attributes.get(AttributeKey.stringKey("user.id"))).isEqualTo("alice")
        assertThat(exportedSpan.attributes.get(AttributeKey.longKey("count"))).isEqualTo(42L)
        assertThat(exportedSpan.attributes.get(AttributeKey.booleanKey("enabled"))).isEqualTo(true)
        assertThat(exportedSpan.attributes.get(AttributeKey.stringArrayKey("tags")))
            .isEqualTo(listOf("kotlin", "otel"))
    }

    @Test
    fun `markOk sets span status to OK`() {
        tracer.span("test-span") {
            markOk("Operation succeeded")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.OK)
    }

    @Test
    fun `markError sets span status to ERROR`() {
        tracer.span("test-span") {
            markError("Operation failed")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(exportedSpan.status.description).isEqualTo("Operation failed")
    }

    @Test
    fun `setStatus sets span status with custom status code`() {
        tracer.span("test-span") {
            setStatus(StatusCode.ERROR, "Custom error message")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(exportedSpan.status.description).isEqualTo("Custom error message")
    }

    @Test
    fun `setStatus can set OK status`() {
        tracer.span("test-span") {
            setStatus(StatusCode.OK, "")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.OK)
        // OpenTelemetry spec: OK status cannot have a description
        assertThat(exportedSpan.status.description).isEqualTo("")
    }

    @Test
    fun `setStatus can be called multiple times with last one winning`() {
        tracer.span("test-span") {
            setStatus(StatusCode.ERROR, "First status")
            setStatus(StatusCode.ERROR, "Final status")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(exportedSpan.status.description).isEqualTo("Final status")
    }

    @Test
    fun `addEvent adds event to span`() {
        tracer.span("test-span") {
            addEvent("user-action")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.totalRecordedEvents).isEqualTo(1)
        assertThat(exportedSpan.events[0].name).isEqualTo("user-action")
    }

    @Test
    fun `addEvent with attributes adds event with attributes`() {
        tracer.span("test-span") {
            addEvent(
                name = "button-clicked",
                attributes = mapOf(
                    "button-id" to "submit",
                    "screen" to "login"
                )
            )
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.totalRecordedEvents).isEqualTo(1)
        val event = exportedSpan.events[0]
        assertThat(event.name).isEqualTo("button-clicked")
        assertThat(event.attributes.get(AttributeKey.stringKey("button-id"))).isEqualTo("submit")
        assertThat(event.attributes.get(AttributeKey.stringKey("screen"))).isEqualTo("login")
    }

    @Test
    fun `addEvent with custom timestamp sets timestamp`() {
        val customTimestamp = System.currentTimeMillis() - 1000

        tracer.span("test-span") {
            addEvent(
                name = "past-event",
                timestamp = customTimestamp
            )
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.totalRecordedEvents).isEqualTo(1)
        val event = exportedSpan.events[0]
        val eventTimeMs = event.epochNanos / 1_000_000
        assertThat(eventTimeMs).isEqualTo(customTimestamp)
    }

    @Test
    fun `multiple events can be added to same span`() {
        tracer.span("test-span") {
            addEvent("event-1")
            addEvent("event-2")
            addEvent("event-3")
        }

        val exportedSpan = otelRule.spans.single()
        assertThat(exportedSpan.totalRecordedEvents).isEqualTo(3)
        assertThat(exportedSpan.events[0].name).isEqualTo("event-1")
        assertThat(exportedSpan.events[1].name).isEqualTo("event-2")
        assertThat(exportedSpan.events[2].name).isEqualTo("event-3")
    }

    @Test
    fun `updateName renames the current span`() {
        tracer.span("placeholder") {
            updateName("GET /users/:id")
        }

        assertThat(otelRule.spans.single().name).isEqualTo("GET /users/:id")
    }

    @Test
    fun `recordException records an exception event without changing status`() {
        val caught = IllegalStateException("expected and handled")

        tracer.span("test-span") {
            try {
                throw caught
            } catch (e: IllegalStateException) {
                recordException(e)
            }
        }

        val span = otelRule.spans.single()
        assertThat(span.status.statusCode).isEqualTo(StatusCode.UNSET)
        assertThat(span.events).hasSize(1)
        assertThat(span.events[0].name).isEqualTo("exception")
    }

    @Test
    fun `recordException forwards attributes`() {
        tracer.span("test-span") {
            recordException(
                throwable = RuntimeException("boom"),
                attributes = mapOf("recovery.strategy" to "fallback", "retry.count" to 2L),
            )
        }

        val event = otelRule.spans.single().events.single()
        assertThat(event.attributes.get(AttributeKey.stringKey("recovery.strategy"))).isEqualTo("fallback")
        assertThat(event.attributes.get(AttributeKey.longKey("retry.count"))).isEqualTo(2L)
    }
}
