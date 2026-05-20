package dev.spandex

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.sdk.testing.junit4.OpenTelemetryRule
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [SpanScope.end] semantics.
 *
 * `end(...)` is terminal: each overload returns `Nothing` and throws [EndSignal], so code
 * after `end(...)` is unreachable. The enclosing `span` / `coSpan` catches the signal and
 * yields its payload as the span's result; signals whose `owner` does not match the
 * current scope are rethrown so an inner span cannot terminate an outer one by accident.
 */
class EndTest {

    @get:Rule
    val otelRule: OpenTelemetryRule = OpenTelemetryRule.create()

    private lateinit var tracer: Tracer

    @Before
    fun setup() {
        tracer = otelRule.openTelemetry.getTracer("test-tracer")
    }

    @Test
    fun `end with value sets the result`() {
        val result = tracer.span("test") {
            end("hello")
        }

        assertThat(result).isEqualTo("hello")
    }

    @Test
    fun `end with no arg returns null`() {
        val result = tracer.span("test") {
            end()
        }

        assertThat(result).isNull()
    }

    @Test
    fun `end with status sets span status and null result`() {
        val result = tracer.span("test") {
            end(StatusCode.ERROR, "failed")
        }

        assertThat(result).isNull()

        val span = otelRule.spans.single()
        assertThat(span.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(span.status.description).isEqualTo("failed")
    }

    @Test
    fun `end with status and value sets both`() {
        val result = tracer.span("test") {
            end(StatusCode.OK, "done", "value")
        }

        assertThat(result).isEqualTo("value")

        val span = otelRule.spans.single()
        assertThat(span.status.statusCode).isEqualTo(StatusCode.OK)
    }

    @Test
    fun `code after end is unreachable`() {
        var ran = false

        val result = tracer.span("test") {
            end("first")
            @Suppress("UNREACHABLE_CODE")
            ran = true
        }

        assertThat(ran).isFalse()
        assertThat(result).isEqualTo("first")
    }

    @Test
    fun `branching with end and when`() {
        fun classify(value: Int): String? = tracer.span("classify") {
            when {
                value < 0 -> end("negative")
                value == 0 -> end("zero")
                value > 100 -> end()
                else -> end("normal")
            }
        }

        assertThat(classify(-5)).isEqualTo("negative")
        assertThat(classify(0)).isEqualTo("zero")
        assertThat(classify(200)).isNull()
        assertThat(classify(50)).isEqualTo("normal")
    }

    @Test
    fun `end works with different value types`() {
        val stringResult = tracer.span("string-span") { end("hello") }
        assertThat(stringResult).isEqualTo("hello")

        val intResult = tracer.span("int-span") { end(42) }
        assertThat(intResult).isEqualTo(42)

        data class User(val name: String)
        val userResult = tracer.span("user-span") { end(User("Alice")) }
        assertThat(userResult).isEqualTo(User("Alice"))
    }

    @Test
    fun `inner span end does not terminate outer`() {
        var outerRan = false

        val result = tracer.span("outer") {
            span("inner") {
                end(StatusCode.ERROR, "inner error")
            }
            outerRan = true
            end("outer-result")
        }

        assertThat(outerRan).isTrue()
        assertThat(result).isEqualTo("outer-result")

        val spans = otelRule.spans
        val innerSpan = spans.first { it.name == "inner" }
        val outerSpan = spans.first { it.name == "outer" }

        assertThat(innerSpan.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(outerSpan.status.statusCode).isEqualTo(StatusCode.UNSET)
    }

    @Test
    fun `outer end called from inside inner span terminates outer`() {
        var innerCompleted = false
        var afterInner = false

        val result = tracer.span("outer") {
            val outerScope = this
            span("inner") {
                outerScope.end("from-inner")
                @Suppress("UNREACHABLE_CODE")
                innerCompleted = true
            }
            afterInner = true
            end("from-outer")
        }

        assertThat(innerCompleted).isFalse()
        assertThat(afterInner).isFalse()
        assertThat(result).isEqualTo("from-inner")
    }

    @Test
    fun `block last expression becomes the span result when end is not called`() {
        val result = tracer.span("test") { 42 }

        assertThat(result).isEqualTo(42)
    }

    @Test
    fun `coSpan end with value sets result`() = runTest {
        val result = tracer.coSpan("test") {
            end(42)
        }

        assertThat(result).isEqualTo(42)
    }

    @Test
    fun `outer end called from inside inner coSpan terminates outer`() = runTest {
        var innerCompleted = false
        var afterInner = false

        val result = tracer.coSpan("outer") {
            val outerScope = this
            coSpan("inner") {
                outerScope.end("from-inner")
                @Suppress("UNREACHABLE_CODE")
                innerCompleted = true
            }
            afterInner = true
            end("from-outer")
        }

        assertThat(innerCompleted).isFalse()
        assertThat(afterInner).isFalse()
        assertThat(result).isEqualTo("from-inner")
    }

    @Test
    fun `coSpan code after end is unreachable`() = runTest {
        var ran = false

        val result = tracer.coSpan("test") {
            end("first")
            @Suppress("UNREACHABLE_CODE")
            ran = true
        }

        assertThat(ran).isFalse()
        assertThat(result).isEqualTo("first")
    }
}
