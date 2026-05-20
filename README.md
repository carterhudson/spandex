# Spandex (Span DSL Extensions)

A Kotlin DSL for OpenTelemetry tracing.

The OTel Java API works from Kotlin, but it's kind of ugly to me:
```kotlin
val span = tracer.spanBuilder("fetch-user").startSpan()
val user: User? = try {
    span.makeCurrent().use {
        span.setAttribute("user.id", userId)
        val fetched = userRepository.getUser(userId)
        if (fetched == null) {
            span.setStatus(StatusCode.ERROR, "User not found")
            return@use null
        }

        val prefSpan = tracer.spanBuilder("hydrate-preferences").startSpan()
        try {
            prefSpan.makeCurrent().use {
                fetched.preferences = prefService.load(fetched.id)
            }
        } catch (e: Throwable) {
            prefSpan.recordException(e)
            prefSpan.setStatus(StatusCode.ERROR)
            throw e
        } finally {
            prefSpan.end()
        }
        span.setStatus(StatusCode.OK, "User fetched")
        fetched
    }
} catch (e: Throwable) {
    span.recordException(e)
    span.setStatus(StatusCode.ERROR)
    throw e
} finally {
    span.end()
}
```

All that for two spans :(

Dsl makes it a little better:
```kotlin
import dev.spandex.*

val user: User? = tracer.span("fetch-user") {
    attribute("user.id", userId)

    val fetched = userRepository.getUser(userId)
        ?: end(StatusCode.ERROR, "User not found")

    span("hydrate-preferences") {
        fetched.preferences = prefService.load(fetched.id)
    }
    markOk("User fetched")
    end(fetched)
}
```

### API

`Tracer.span` and `Tracer.coSpan` create root spans (blocking and suspend respectively). Inside them, the receiver is a `SpanScope`, which gives you `span` / `coSpan` for nested children. Parent-child linking happens through OTel's own context propagation. The suspend variant wraps the block in `withContext(span.asContextElement())` so the context follows the coroutine across dispatcher switches.

`end(value)` terminates the block and yields `value` as the span's result. There are also `end()` (yields null), `end(status, description)` (sets status, yields null), and `end(status, description, value)` (sets status and yields the value). Every `end(...)` overload is declared `Nothing` and throws — code after `end(...)` is unreachable, so use it like a `return` to short-circuit branches. If the block completes without calling `end(...)`, the span's result is the block's last expression. The underlying OTel span is closed either way.

By default, unhandled exceptions are recorded with `recordException()` and a status of ERROR. The exception is re-thrown.

Attribute helpers: `attribute("k", v)`, `attributes { put("k", v) }`, `attributes(map)`, `addEvent("name")`, `markOk(...)`, `markError(...)`, `setStatus(...)`, `updateName(...)`, `recordException(...)`. For type-safe scalar attributes and list attributes (which the string-keyed overload can't distinguish under erasure), use OTel's `AttributeKey<T>`:

```kotlin
import io.opentelemetry.api.common.AttributeKey.stringKey
import io.opentelemetry.api.common.AttributeKey.stringArrayKey

attribute(stringKey("user.id"), "alice")
attribute(stringArrayKey("tags"), listOf("kotlin", "otel"))
```

Every builder accepts optional `kind: SpanKind`, `id: String?`, `attributes: Map<String, Any>`, and `links: List<SpanLink>` parameters. The root builders (`Tracer.span` / `Tracer.coSpan`) additionally accept `parent: Context?` — the nested `SpanScope` variants always parent on the enclosing span, so they don't expose the parameter. If you need a custom parent inside an existing span block, drop down to the root form with `tracer.span("name", parent = otherSpan.asParent()) { ... }`. Use `Span.asParent()` to wrap an existing span as a `Context` for the parameter.

### Install

```kotlin
repositories { mavenCentral() }

dependencies {
    implementation("io.github.carterhudson:spandex:0.1.0")
    implementation("io.opentelemetry:opentelemetry-api:1.43.0")
    // plus your SDK and exporter
}
```

Requires Kotlin 2.0+, JVM 11+, OpenTelemetry API 1.40+, kotlinx-coroutines 1.8+.

## License

[Apache-2.0](LICENSE)
