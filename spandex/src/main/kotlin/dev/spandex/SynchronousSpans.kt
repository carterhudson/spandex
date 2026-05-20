package dev.spandex

import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.context.Context

/**
 * Creates and executes a root span (blocking variant).
 *
 * This is the blocking variant of [coSpan]. Use it from non-suspend contexts; prefer
 * [coSpan] when calling from suspend functions.
 *
 * The span is made current via [Span.makeCurrent] for automatic parent-child linking
 * through OpenTelemetry's context propagation. Child spans created within the block (via
 * [SpanScope.span]) will be linked as children.
 *
 * **Error handling**
 *
 * Exceptions thrown inside [block] are recorded with [Span.recordException], the span
 * status is set to [StatusCode.ERROR], and the exception is re-thrown.
 *
 * To recover, wrap the risky operation in a standard Kotlin `try`/`catch` inside the
 * block. Recovering inside the block lets you choose which exception types to handle and
 * keeps the handling co-located with the throw site.
 *
 * The span's return value comes from whichever [SpanScope.end] call short-circuits the
 * block; if the block completes without calling `end(...)`, the result is the block's
 * last expression. `end(...)` is declared `Nothing` and throws, so code after it is
 * unreachable.
 *
 * Example:
 * ```
 * val ok: Boolean? = tracer.span("validate-input") {
 *     attribute("input.length", input.length)
 *     if (input.isEmpty()) end(StatusCode.ERROR, "Empty input", false)
 *     else end(true)
 * }
 *
 * // Recovery via try/catch inside the block:
 * val user = tracer.span("fetch") {
 *     try {
 *         end(repo.get(id))
 *     } catch (e: IOException) {
 *         markError(e.message ?: "")
 *         end(null)
 *     }
 * }
 * ```
 *
 * @param ResultT The result type of the span (can be nullable).
 * @param name Name of the span.
 * @param parent Optional parent [Context]. If null, OTel's `Context.current()` is used.
 *   To parent on a specific [Span], use [Span.asParent].
 * @param kind Categorical hint for downstream tooling (SERVER, CLIENT, PRODUCER,
 *   CONSUMER, INTERNAL). Defaults to [SpanKind.INTERNAL].
 * @param id Optional span ID for correlation.
 * @param attributes Initial span attributes as key-value pairs.
 * @param links Links to causally related spans. Must be set at creation; OTel forbids
 *   adding links after the span has started.
 * @param block Code block to execute within the span scope, with [SpanScope] as receiver.
 * @return The value passed to [SpanScope.end], or the block's last expression if no
 *   `end(...)` call short-circuits.
 */
inline fun <ResultT> Tracer.span(
    name: String,
    parent: Context? = null,
    kind: SpanKind = SpanKind.INTERNAL,
    id: String? = null,
    attributes: Map<String, Any> = emptyMap(),
    links: List<SpanLink> = emptyList(),
    block: SpanScope<ResultT>.() -> ResultT?,
): ResultT? {
    val span = spanBuilder(name)
        .setParentContext(parent)
        .setSpanKind(kind)
        .setId(id)
        .setAttributes(attributes)
        .addLinks(links)
        .startSpan()

    val scope = SpanScope<ResultT>(this, span)

    return try {
        span.makeCurrent().use { scope.block() }
    } catch (e: EndSignal) {
        if (e.owner != scope) throw e

        @Suppress("UNCHECKED_CAST")
        e.result as ResultT?
    } catch (e: Throwable) {
        span.recordException(e)
        span.setStatus(StatusCode.ERROR, "Span [$name] failed to complete.")

        throw e
    } finally {
        span.end()
    }
}

/**
 * Creates and executes a child span (blocking variant).
 *
 * Always parented on the enclosing [SpanScope]. If you need a different parent inside a
 * span block, call the root [Tracer.span] directly with `parent = otherSpan.asParent()`.
 * See [Tracer.span] for error-handling semantics.
 *
 * Example:
 * ```
 * tracer.span("calculate-total") {
 *     attribute("items.count", items.size)
 *
 *     val subtotal = span("calculate-subtotal") {
 *         end(items.sumOf { it.price })
 *     } ?: 0.0
 *
 *     val tax = span("calculate-tax") {
 *         end(subtotal * TAX_RATE)
 *     } ?: 0.0
 *
 *     end(subtotal + tax)
 * }
 * ```
 *
 * @param ResultT The result type of the child span (can be nullable).
 * @param name Name of the span.
 * @param id Optional span ID for correlation.
 * @param attributes Initial span attributes as key-value pairs.
 * @param links Links to causally related spans. See [Tracer.span] for semantics.
 * @param block Code block to execute within the span scope, with [SpanScope] as receiver.
 * @return The value passed to [SpanScope.end] inside the block, or the block's last
 *   expression if no `end(...)` call short-circuits.
 */
inline fun <ResultT> SpanScope<*>.span(
    name: String,
    kind: SpanKind = SpanKind.INTERNAL,
    id: String? = null,
    attributes: Map<String, Any> = emptyMap(),
    links: List<SpanLink> = emptyList(),
    block: SpanScope<ResultT>.() -> ResultT?,
): ResultT? = tracer.span(
    name = name,
    parent = currentSpan?.asParent(),
    kind = kind,
    id = id,
    attributes = attributes,
    links = links,
    block = block,
)
