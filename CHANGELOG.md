# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### 0.1.0

Initial release. A Kotlin DSL for OpenTelemetry tracing.

**Span builders**

- `Tracer.span` / `Tracer.coSpan` — root span builders (blocking and suspend). Accept `parent: Context? = null` for explicit parenting (defaults to `Context.current()`).
- `SpanScope.span` / `SpanScope.coSpan` — child span builders that always parent on the enclosing scope. No `parent` parameter; if you need a custom parent inside a block, use the root form with `parent = otherSpan.asParent()`. Nested children survive `launch { }` / `async { }` boundaries because the parent context is forwarded explicitly rather than relying on coroutine-context propagation.
- All four accept `kind: SpanKind = SpanKind.INTERNAL`, `id: String? = null`, `attributes: Map<String, Any> = emptyMap()`, `links: List<SpanLink> = emptyList()`. The block parameter is `() -> ResultT?`; type inference picks `ResultT` from `end(value)` or the block's last expression.

**Terminal `end(...)`**

- Each `end(...)` overload is declared `Nothing` and throws an internal `EndSignal` that the enclosing builder catches and unwraps as the span's result. Code after `end(...)` is unreachable, enabling Elvis-style short-circuits: `val v = repo.get(id) ?: end(StatusCode.ERROR, "not found")`.
- Owner check on `EndSignal` prevents an inner span from accidentally consuming an outer span's `end(...)` — `outerScope.end(...)` invoked from inside an inner block walks up to the right owner.
- If the block completes without calling `end(...)`, the span's result is the block's last expression.

**SpanScope helpers**

- `attribute(key, value)` — runtime-dispatched scalar attributes.
- `attribute(AttributeKey<T>, value)` — type-safe scalar and list attributes via OTel's `AttributeKey`.
- `attributes { put(...) }` — `AttributesBuilder` block.
- `attributes(Map<String, Any>)` — bulk set.
- `markOk(description)` / `markError(description)` / `setStatus(StatusCode, description)`.
- `addEvent(name, timestamp, attributes)`.
- `updateName(name)` — rename an in-flight span.
- `recordException(throwable, attributes)` — record a caught-and-handled exception without changing status or rethrowing. Distinct from the automatic recording of uncaught exceptions.

**Span links**

- `SpanLink(context: SpanContext, attributes: Map<String, Any> = emptyMap())` — pair a `SpanContext` with optional link attributes. Pass via the `links` parameter on any builder. Must be set at creation; OTel forbids adding links after the span has started.

**Exception handling**

- Uncaught exceptions inside a block are recorded with `recordException()`, the span status is set to `ERROR`, and the exception is re-thrown. Symmetric across blocking and suspend variants. Users recover via standard `try`/`catch` inside the block — handling stays co-located with the throw site.

**`SpanBuilder` / `Span` extensions**

- `SpanBuilder.setId(String?)` — adds an `id` attribute when non-null.
- `SpanBuilder.setAttributes(Map<String, Any>)` — bulk attribute via the type-mapping `toAttributes()` conversion.
- `SpanBuilder.setParentSpan(Span?)` — null-tolerant wrapper that resolves to `setParent(Context.current().with(span))`.
- `SpanBuilder.setParentContext(Context?)` — null-tolerant wrapper around `setParent`.
- `SpanBuilder.addLinks(List<SpanLink>)`.
- `SpanBuilder.setStartTimestamp(Long)` — milliseconds overload.
- `Span.end(Long)` — milliseconds overload.
- `Span.end(StatusCode, String)` — sets status and ends in one call.
- `Span.setAttributes(Map<String, Any>)`.
- `Span.asParent(): Context` — wraps a span as `Context.current().with(this)` for the `parent: Context?` parameter.
- `Map<String, Any>.toAttributes()` — type-dispatched conversion to OTel `Attributes` (string, long, int, double, float, boolean scalars and lists of same).

**Annotation**

- `@SpanDsl` — `DslMarker` for the span DSL. Prevents accidental cross-scope receiver capture.

Zero non-OpenTelemetry / non-coroutines runtime dependencies.
