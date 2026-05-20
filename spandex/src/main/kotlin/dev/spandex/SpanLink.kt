package dev.spandex

import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanContext

/**
 * A link from this span to another causally related span.
 *
 * Links are an OpenTelemetry mechanism for relating spans that aren't in a strict
 * parent-child relationship — e.g., a batch worker processing items from multiple
 * upstream traces, or correlating between independently traced async workflows. Use the
 * `links` parameter on [Tracer.span] / [Tracer.coSpan] (and the nested variants on
 * [SpanScope]) to attach links at span creation; OpenTelemetry forbids adding links
 * after the span has started.
 *
 * @property context The [SpanContext] of the linked span. Get one via [Span.getSpanContext]
 *   or from a propagated trace context.
 * @property attributes Optional attributes describing the link itself (e.g., a relationship
 *   type or correlation id), distinct from the linked span's own attributes.
 */
data class SpanLink(
    val context: SpanContext,
    val attributes: Map<String, Any> = emptyMap(),
)
