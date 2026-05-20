package dev.spandex

import io.opentelemetry.api.common.AttributeKey.booleanArrayKey
import io.opentelemetry.api.common.AttributeKey.booleanKey
import io.opentelemetry.api.common.AttributeKey.doubleArrayKey
import io.opentelemetry.api.common.AttributeKey.doubleKey
import io.opentelemetry.api.common.AttributeKey.longArrayKey
import io.opentelemetry.api.common.AttributeKey.longKey
import io.opentelemetry.api.common.AttributeKey.stringArrayKey
import io.opentelemetry.api.common.AttributeKey.stringKey
import io.opentelemetry.api.common.Attributes
import io.opentelemetry.api.common.AttributesBuilder
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanBuilder
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.context.Context
import java.util.concurrent.TimeUnit

const val KEY_SPAN_ID: String = "id"

/**
 * Convenience extension to set span start time using milliseconds.
 *
 * OpenTelemetry's default API uses nanoseconds and [TimeUnit]. This extension simplifies the
 * common case of using milliseconds (e.g., from [System.currentTimeMillis]).
 *
 * @param timestamp Start time in milliseconds since epoch (wall time).
 * @return [SpanBuilder] for chaining.
 */
fun SpanBuilder.setStartTimestamp(timestamp: Long): SpanBuilder = setStartTimestamp(
    timestamp,
    TimeUnit.MILLISECONDS
)

/**
 * Sets a custom span id attribute on the builder when [id] is non-null.
 *
 * Stored under the attribute key [KEY_SPAN_ID]. Useful for correlation with external systems
 * (e.g., request IDs from a calling service).
 */
fun SpanBuilder.setId(id: String?): SpanBuilder = apply {
    id ?: return@apply

    setAttribute(KEY_SPAN_ID, id)
}

/**
 * Applies all entries in [attributeMap] to the builder.
 *
 * Type-mapped via [toAttributes].
 */
fun SpanBuilder.setAttributes(attributeMap: Map<String, Any>): SpanBuilder = apply {
    setAllAttributes(attributeMap.toAttributes())
}

/**
 * Sets the parent of the builder to the current OTel [Context] augmented with [parent].
 *
 * No-op if [parent] is null.
 *
 * Named distinctly from [SpanBuilder.setParent] (which takes a [Context]) to avoid
 * ambiguity when calling with a `null` argument.
 */
fun SpanBuilder.setParentSpan(parent: Span?): SpanBuilder = apply {
    parent ?: return@apply

    setParent(Context.current().with(parent))
}

/**
 * Sets the parent [Context] on the builder, or leaves the default (`Context.current()`)
 * when [parent] is null. Null-tolerant convenience wrapper around [SpanBuilder.setParent].
 */
fun SpanBuilder.setParentContext(parent: Context?): SpanBuilder = apply {
    parent ?: return@apply

    setParent(parent)
}

/**
 * Returns an OTel [Context] that holds this [Span], starting from the current context.
 *
 * Useful when passing a span as a parent into the spandex DSL's `parent: Context?`
 * parameter: `tracer.span("op", parent = mySpan.asParent()) { ... }`.
 */
fun Span.asParent(): Context = Context.current().with(this)

/**
 * Adds each [SpanLink] in [links] to the builder via [SpanBuilder.addLink], converting the
 * link's attribute map through [toAttributes].
 *
 * Empty list is a no-op.
 */
fun SpanBuilder.addLinks(links: List<SpanLink>): SpanBuilder = apply {
    links.forEach { link ->
        addLink(link.context, link.attributes.toAttributes())
    }
}

/**
 * Convenience extension to end a span with an explicit timestamp in milliseconds.
 *
 * @param timestamp End time in milliseconds since epoch (wall time).
 */
fun Span.end(timestamp: Long) {
    end(timestamp, TimeUnit.MILLISECONDS)
}

/**
 * Convenience extension to set span status and end it in one call.
 *
 * @param status The status code (OK or ERROR).
 * @param description Description for the status.
 */
fun Span.end(status: StatusCode, description: String) {
    setStatus(status, description)
    end()
}

/**
 * Sets multiple attributes on the [Span] from a [Map].
 */
fun Span.setAttributes(attributeMap: Map<String, Any>) {
    setAllAttributes(attributeMap.toAttributes())
}

/**
 * Converts a [Map] to OpenTelemetry [Attributes], using the same type mapping as
 * [Span.setAttribute].
 */
fun Map<String, Any>.toAttributes(): Attributes =
    Attributes
        .builder()
        .apply {
            forEach { (key, value) ->
                putValue(key, value)
            }
        }
        .build()

private fun AttributesBuilder.putValue(key: String, value: Any) {
    when (value) {
        is List<*> -> putList(key, value)

        is String -> put(stringKey(key), value)

        is Long -> put(longKey(key), value)
        is Int -> put(longKey(key), value.toLong())

        is Double -> put(doubleKey(key), value)
        is Float -> put(doubleKey(key), value.toDouble())

        is Boolean -> put(booleanKey(key), value)

        else -> put(key, value.toString())
    }
}

/**
 * Puts a homogeneous [list] under [key] using the appropriate OTel array attribute key.
 *
 * The list's first element determines the array's element type. Lists must be homogeneous;
 * mixed-element lists are not supported by the OTel attribute model and will fail at export.
 * Empty lists are skipped — element type cannot be determined.
 */
@Suppress("UNCHECKED_CAST")
private fun AttributesBuilder.putList(key: String, list: List<*>) {
    when (list.firstOrNull()) {
        null -> Unit // empty list — element type unknown, skip

        is String -> put(stringArrayKey(key), list as List<String>)

        is Long -> put(longArrayKey(key), list as List<Long>)
        is Int -> put(longArrayKey(key), (list as List<Int>).map { it.toLong() })

        is Double -> put(doubleArrayKey(key), list as List<Double>)
        is Float -> put(doubleArrayKey(key), (list as List<Float>).map { it.toDouble() })

        is Boolean -> put(booleanArrayKey(key), list as List<Boolean>)

        else -> put(key, list.toString())
    }
}
