package dev.spandex

/**
 * DslMarker for the spandex span DSL.
 *
 * Restricts implicit receivers within DSL blocks to a single [SpanScope], preventing
 * accidental references to outer scopes when nesting spans.
 */
@DslMarker
annotation class SpanDsl
