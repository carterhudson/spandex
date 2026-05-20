package dev.spandex

import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.common.Attributes
import io.opentelemetry.api.common.AttributesBuilder
import io.opentelemetry.api.trace.StatusCode
import java.util.concurrent.TimeUnit

/**
 * Adds multiple attributes to the current span using a builder DSL.
 *
 * Example:
 * ```
 * tracer.span("operation") {
 *     attributes {
 *         put("user.id", userId)
 *         put("request.size", requestSize)
 *         put("feature.enabled", isEnabled)
 *     }
 * }
 * ```
 */
fun SpanScope<*>.attributes(block: AttributesBuilder.() -> Unit) {
    currentSpan?.setAllAttributes(
        Attributes
            .builder()
            .apply(block)
            .build()
    )
}

/**
 * Sets all entries from [map] on the current span.
 *
 * Mirrors the `attributes` parameter on the span builders for in-block use. Values are
 * dispatched via [toAttributes] (same runtime-type mapping; supports homogeneous lists).
 *
 * Example:
 * ```
 * tracer.span("op") {
 *     attributes(
 *         mapOf(
 *             "user.id" to userId,
 *             "request.size" to size,
 *             "tags" to listOf("kotlin", "otel"),
 *         )
 *     )
 * }
 * ```
 */
fun SpanScope<*>.attributes(map: Map<String, Any>) {
    currentSpan?.setAllAttributes(map.toAttributes())
}

/**
 * Adds a single attribute to the current span.
 *
 * Dispatches on the value's runtime type via [toAttributes]: [String], [Long], [Int]
 * (converted to [Long]), [Float] (converted to [Double]), [Double], [Boolean], and
 * homogeneous [List]s of any of those. Other types are converted via [toString].
 *
 * For compile-time-checked attribute values, use the [AttributeKey] overload.
 *
 * @param key Attribute key.
 * @param value Attribute value.
 */
fun SpanScope<*>.attribute(key: String, value: Any) {
    currentSpan?.setAllAttributes(mapOf(key to value).toAttributes())
}

/**
 * Adds a typed attribute to the current span using an OpenTelemetry [AttributeKey].
 *
 * Required for typed list attributes (`List<String>`, `List<Long>`, etc.) — the
 * runtime-dispatching [attribute] overload cannot reliably represent them due to type
 * erasure and falls back to [toString], which loses the list structure.
 *
 * Example:
 * ```
 * private val USER_ID = AttributeKey.stringKey("user.id")
 * private val TAGS = AttributeKey.stringArrayKey("post.tags")
 *
 * tracer.span("op") {
 *     attribute(USER_ID, "alice")
 *     attribute(TAGS, listOf("kotlin", "otel"))
 * }
 * ```
 *
 * @param key Typed attribute key.
 * @param value Value of type [ValueT].
 */
fun <ValueT : Any> SpanScope<*>.attribute(key: AttributeKey<ValueT>, value: ValueT) {
    currentSpan?.setAttribute(key, value)
}

/**
 * Marks the current span as successful with an [StatusCode.OK] status.
 */
fun SpanScope<*>.markOk(description: String) {
    currentSpan?.setStatus(StatusCode.OK, description)
}

/**
 * Marks the current span as failed with an [StatusCode.ERROR] status.
 */
fun SpanScope<*>.markError(description: String) {
    currentSpan?.setStatus(StatusCode.ERROR, description)
}

/**
 * Sets the status of the current span.
 */
fun SpanScope<*>.setStatus(statusCode: StatusCode, description: String) {
    currentSpan?.setStatus(statusCode, description)
}

/**
 * Adds an event to the current span.
 *
 * Events are timestamped log messages attached to a span.
 *
 * @param name Event name.
 * @param timestamp Optional timestamp in milliseconds (defaults to current time).
 * @param attributes Optional event attributes.
 */
fun SpanScope<*>.addEvent(
    name: String,
    timestamp: Long = System.currentTimeMillis(),
    attributes: Map<String, Any> = emptyMap(),
) {
    currentSpan?.addEvent(
        name,
        attributes.toAttributes(),
        timestamp,
        TimeUnit.MILLISECONDS,
    )
}

/**
 * Renames the current span.
 *
 * Useful when the span starts with a placeholder name and becomes specific after the work
 * begins (e.g., `"http-request"` → `"GET /users/:id"`).
 */
fun SpanScope<*>.updateName(name: String) {
    currentSpan?.updateName(name)
}

/**
 * Records [throwable] as an exception event on the current span without changing the span
 * status or rethrowing.
 *
 * Use this when you catch and recover from an exception inside the span block but still
 * want it captured on the span. The DSL auto-records uncaught exceptions; use this helper
 * only for handled ones.
 *
 * @param throwable The exception to record.
 * @param attributes Additional attributes to attach to the exception event.
 */
fun SpanScope<*>.recordException(
    throwable: Throwable,
    attributes: Map<String, Any> = emptyMap(),
) {
    currentSpan?.recordException(throwable, attributes.toAttributes())
}
