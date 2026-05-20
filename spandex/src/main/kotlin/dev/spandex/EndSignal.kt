package dev.spandex

@PublishedApi
internal data class EndSignal(
    val owner: SpanScope<*>,
    val result: Any? = null
) : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}
