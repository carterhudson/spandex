package dev.spandex

import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.context.Context
import io.opentelemetry.extension.kotlin.asContextElement
import kotlinx.coroutines.withContext

/**
 * Creates and executes a root span with suspend support.
 *
 * This is the suspend variant of [span]. Use it from suspend functions, or when the span
 * body needs to call other suspend functions.
 *
 * The span context is propagated across coroutine boundaries using [Span.asContextElement].
 * Child spans created within the block (via [SpanScope.coSpan]) automatically link as
 * children.
 *
 * **Error handling**
 *
 * Exceptions thrown inside [block] are recorded with [Span.recordException], the span
 * status is set to [StatusCode.ERROR], and the exception is re-thrown. This includes
 * [kotlinx.coroutines.CancellationException] — re-throwing preserves structured-concurrency
 * cancellation semantics.
 *
 * To recover, wrap the risky operation in a standard Kotlin `try`/`catch` inside the block.
 *
 * The span's return value comes from whichever [SpanScope.end] call short-circuits the
 * block; if the block completes without calling `end(...)`, the result is the block's
 * last expression. `end(...)` is declared `Nothing` and throws, so code after it is
 * unreachable.
 *
 * Example:
 * ```
 * val user = tracer.coSpan("fetch-user") {
 *     attribute("user.id", userId)
 *     val raw = userRepository.getUser(userId)
 *         ?: end(StatusCode.ERROR, "User not found")
 *     markOk("User fetched")
 *     end(raw)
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
 * @param block Suspend code block to execute within the span scope, with [SpanScope] as receiver.
 * @return The value passed to [SpanScope.end] inside the block, or the block's last
 *   expression if no `end(...)` call short-circuits.
 */
suspend inline fun <ResultT> Tracer.coSpan(
    name: String,
    parent: Context? = null,
    kind: SpanKind = SpanKind.INTERNAL,
    id: String? = null,
    attributes: Map<String, Any> = emptyMap(),
    links: List<SpanLink> = emptyList(),
    crossinline block: suspend SpanScope<ResultT>.() -> ResultT?,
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
        withContext(span.asContextElement()) {
            scope.block()
        }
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
 * Creates and executes a child span with suspend support.
 *
 * Always parented on the enclosing [SpanScope]. If you need a different parent inside a
 * span block, call the root [Tracer.coSpan] directly with `parent = otherSpan.asParent()`.
 * See [Tracer.coSpan] for error-handling semantics.
 *
 * Example:
 * ```
 * tracer.coSpan("process-order") {
 *     attribute("order.id", orderId)
 *
 *     coSpan("validate-order") {
 *         validateOrder(orderId)
 *     }
 *
 *     coSpan("charge-payment") {
 *         chargePayment(orderId)
 *     }
 *
 *     end("success")
 * }
 * ```
 *
 * @param ResultT The result type of the child span (can be nullable).
 * @param name Name of the span.
 * @param id Optional span ID for correlation.
 * @param attributes Initial span attributes as key-value pairs.
 * @param links Links to causally related spans. See [Tracer.coSpan] for semantics.
 * @param block Suspend code block to execute within the span scope, with [SpanScope] as receiver.
 * @return The value passed to [SpanScope.end] inside the block, or the block's last
 *   expression if no `end(...)` call short-circuits.
 */
suspend inline fun <ResultT> SpanScope<*>.coSpan(
    name: String,
    kind: SpanKind = SpanKind.INTERNAL,
    id: String? = null,
    attributes: Map<String, Any> = emptyMap(),
    links: List<SpanLink> = emptyList(),
    crossinline block: suspend SpanScope<ResultT>.() -> ResultT?,
): ResultT? = tracer.coSpan(
    name = name,
    parent = currentSpan?.asParent(),
    kind = kind,
    id = id,
    attributes = attributes,
    links = links,
    block = block,
)
