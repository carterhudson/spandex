package dev.spandex

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for the typed-key `attribute` overload on [SpanScope].
 *
 * Uses OpenTelemetry's [AttributeKey] directly — spandex does not wrap the OTel factory
 * methods. The primary motivation is array-valued attributes (`stringArrayKey`,
 * `longArrayKey`, …) which the runtime-dispatching `attribute(String, Any)` cannot
 * represent correctly due to type erasure.
 */
class TypedAttributeTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `typed string attribute`() {
        val key = AttributeKey.stringKey("user.id")

        tracer.span("op") {
            attribute(key, "alice")
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo("alice")
    }

    @Test
    fun `typed long attribute`() {
        val key = AttributeKey.longKey("count")

        tracer.span("op") {
            attribute(key, 42L)
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(42L)
    }

    @Test
    fun `typed double attribute`() {
        val key = AttributeKey.doubleKey("ratio")

        tracer.span("op") {
            attribute(key, 3.14)
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(3.14)
    }

    @Test
    fun `typed boolean attribute`() {
        val key = AttributeKey.booleanKey("enabled")

        tracer.span("op") {
            attribute(key, true)
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(true)
    }

    @Test
    fun `typed string array attribute`() {
        val key = AttributeKey.stringArrayKey("tags")

        tracer.span("op") {
            attribute(key, listOf("kotlin", "otel", "tracing"))
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(listOf("kotlin", "otel", "tracing"))
    }

    @Test
    fun `typed long array attribute`() {
        val key = AttributeKey.longArrayKey("ids")

        tracer.span("op") {
            attribute(key, listOf(1L, 2L, 3L))
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(listOf(1L, 2L, 3L))
    }

    @Test
    fun `typed double array attribute`() {
        val key = AttributeKey.doubleArrayKey("samples")

        tracer.span("op") {
            attribute(key, listOf(0.1, 0.2, 0.3))
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(listOf(0.1, 0.2, 0.3))
    }

    @Test
    fun `typed boolean array attribute`() {
        val key = AttributeKey.booleanArrayKey("flags")

        tracer.span("op") {
            attribute(key, listOf(true, false, true))
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(key)).isEqualTo(listOf(true, false, true))
    }

    @Test
    fun `typed and runtime attribute overloads coexist on same span`() {
        val typedKey = AttributeKey.stringKey("user.id")

        tracer.span("op") {
            attribute(typedKey, "alice")
            attribute("legacy.count", 42L)
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(typedKey)).isEqualTo("alice")
        assertThat(span.attributes.get(AttributeKey.longKey("legacy.count"))).isEqualTo(42L)
    }

    @Test
    fun `attributes block accepts typed keys via OTel AttributesBuilder`() {
        val userId = AttributeKey.stringKey("user.id")
        val tags = AttributeKey.stringArrayKey("tags")

        tracer.span("op") {
            attributes {
                put(userId, "alice")
                put(tags, listOf("a", "b"))
            }
        }

        val span = otelRule.spans.single()
        assertThat(span.attributes.get(userId)).isEqualTo("alice")
        assertThat(span.attributes.get(tags)).isEqualTo(listOf("a", "b"))
    }
}
