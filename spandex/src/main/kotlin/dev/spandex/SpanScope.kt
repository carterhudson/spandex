package dev.spandex

import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer

/**
 * Receiver type for spandex span blocks.
 *
 * Provides access to the current [Span] and the [Tracer] for creating child spans, plus the
 * `end(...)` API for terminating the block early with a value and/or status.
 *
 * Example:
 * ```
 * val user = tracer.coSpan("fetch") {
 *     attribute("user.id", userId)
 *     val raw = repo.get(userId) ?: end(StatusCode.ERROR, "not found")
 *     markOk("ok")
 *     end(raw)
 * }
 * ```
 *
 * Semantics:
 * - Each `end(...)` overload is declared `Nothing` and throws [EndSignal]; code after
 *   `end(...)` is unreachable.
 * - The enclosing `span` / `coSpan` catches the signal and yields its payload as the
 *   span's result. Signals whose `owner` does not match the current scope are rethrown so
 *   an inner span cannot terminate an outer one by accident.
 * - If the block completes without calling `end(...)`, the span's result is the block's
 *   last expression.
 *
 * @property tracer The OpenTelemetry tracer for creating child spans.
 * @property currentSpan The current active span, or `null` if no span is active.
 */
@SpanDsl
class SpanScope<ResultT> @PublishedApi internal constructor(
    val tracer: Tracer,
    val currentSpan: Span? = null,
) {

    /** Ends the span with no result; the span will yield `null`. */
    fun end(): Nothing {
        throw EndSignal(this)
    }

    /**
     * Sets the span's result without setting the status.
     * Equivalent to "return [result] from the span block".
     */
    fun end(result: ResultT): Nothing {
        throw EndSignal(this, result)
    }

    /** Sets the span's status and result. */
    fun end(
        status: StatusCode,
        description: String,
        result: ResultT? = null
    ): Nothing {
        currentSpan?.setStatus(status, description)
        throw EndSignal(this, result)
    }
}
