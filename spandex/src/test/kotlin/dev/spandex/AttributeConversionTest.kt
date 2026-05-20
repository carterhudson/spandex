package dev.spandex

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.opentelemetry.api.common.AttributeKey
import org.junit.Test

/**
 * Tests for attribute type conversion.
 *
 * Validates `Map<String, Any>.toAttributes()` conversion logic for all supported types.
 */
class AttributeConversionTest {

    @Test
    fun `toAttributes converts string values correctly`() {
        val map = mapOf("key" to "value")
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.stringKey("key"))).isEqualTo("value")
    }

    @Test
    fun `toAttributes converts long values correctly`() {
        val map = mapOf("key" to 123L)
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.longKey("key"))).isEqualTo(123L)
    }

    @Test
    fun `toAttributes converts int to long`() {
        val map = mapOf("key" to 456)
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.longKey("key"))).isEqualTo(456L)
    }

    @Test
    fun `toAttributes converts double values correctly`() {
        val map = mapOf("key" to 7.89)
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.doubleKey("key"))).isEqualTo(7.89)
    }

    @Test
    fun `toAttributes converts boolean values correctly`() {
        val map = mapOf("key" to true)
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.booleanKey("key"))).isEqualTo(true)
    }

    @Test
    fun `toAttributes converts unsupported types to string`() {
        data class CustomObject(val value: String)
        val obj = CustomObject("test")
        val map = mapOf("key" to obj)
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.stringKey("key"))).isEqualTo(obj.toString())
    }

    @Test
    fun `toAttributes handles mixed types`() {
        val map = mapOf(
            "string" to "value",
            "long" to 123L,
            "int" to 456,
            "double" to 7.89,
            "boolean" to true
        )
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.stringKey("string"))).isEqualTo("value")
        assertThat(attributes.get(AttributeKey.longKey("long"))).isEqualTo(123L)
        assertThat(attributes.get(AttributeKey.longKey("int"))).isEqualTo(456L)
        assertThat(attributes.get(AttributeKey.doubleKey("double"))).isEqualTo(7.89)
        assertThat(attributes.get(AttributeKey.booleanKey("boolean"))).isEqualTo(true)
    }

    @Test
    fun `toAttributes handles empty map`() {
        val map = emptyMap<String, Any>()
        val attributes = map.toAttributes()

        assertThat(attributes.isEmpty).isEqualTo(true)
    }

    @Test
    fun `toAttributes converts list of strings to string array`() {
        val map = mapOf("tags" to listOf("kotlin", "otel", "tracing"))
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.stringArrayKey("tags")))
            .isEqualTo(listOf("kotlin", "otel", "tracing"))
    }

    @Test
    fun `toAttributes converts list of longs to long array`() {
        val map = mapOf("ids" to listOf(1L, 2L, 3L))
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.longArrayKey("ids")))
            .isEqualTo(listOf(1L, 2L, 3L))
    }

    @Test
    fun `toAttributes converts list of ints to long array`() {
        val map = mapOf("counts" to listOf(10, 20, 30))
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.longArrayKey("counts")))
            .isEqualTo(listOf(10L, 20L, 30L))
    }

    @Test
    fun `toAttributes converts list of doubles to double array`() {
        val map = mapOf("samples" to listOf(0.1, 0.2, 0.3))
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.doubleArrayKey("samples")))
            .isEqualTo(listOf(0.1, 0.2, 0.3))
    }

    @Test
    fun `toAttributes converts list of floats to double array`() {
        val map = mapOf("ratios" to listOf(0.5f, 1.5f))
        val attributes = map.toAttributes()

        val result = attributes.get(AttributeKey.doubleArrayKey("ratios"))
        assertThat(result?.get(0)).isEqualTo(0.5)
        assertThat(result?.get(1)).isEqualTo(1.5)
    }

    @Test
    fun `toAttributes converts list of booleans to boolean array`() {
        val map = mapOf("flags" to listOf(true, false, true))
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.booleanArrayKey("flags")))
            .isEqualTo(listOf(true, false, true))
    }

    @Test
    fun `toAttributes skips empty lists`() {
        val map = mapOf("empty" to emptyList<String>())
        val attributes = map.toAttributes()

        // No array key resolves; the scalar key also yields null.
        assertThat(attributes.get(AttributeKey.stringArrayKey("empty"))).isEqualTo(null)
        assertThat(attributes.get(AttributeKey.longArrayKey("empty"))).isEqualTo(null)
        assertThat(attributes.get(AttributeKey.stringKey("empty"))).isEqualTo(null)
    }

    @Test
    fun `toAttributes falls back to toString for lists of unsupported element types`() {
        data class CustomObject(val value: String)
        val list = listOf(CustomObject("a"), CustomObject("b"))
        val map = mapOf("custom" to list)
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.stringKey("custom"))).isEqualTo(list.toString())
    }

    @Test
    fun `toAttributes handles special numeric values`() {
        val map = mapOf(
            "zero" to 0,
            "negative" to -42,
            "maxInt" to Int.MAX_VALUE,
            "minInt" to Int.MIN_VALUE,
            "maxLong" to Long.MAX_VALUE,
            "minLong" to Long.MIN_VALUE,
            "infinity" to Double.POSITIVE_INFINITY,
            "negInfinity" to Double.NEGATIVE_INFINITY
        )
        val attributes = map.toAttributes()

        assertThat(attributes.get(AttributeKey.longKey("zero"))).isEqualTo(0L)
        assertThat(attributes.get(AttributeKey.longKey("negative"))).isEqualTo(-42L)
        assertThat(attributes.get(AttributeKey.longKey("maxInt"))).isEqualTo(Int.MAX_VALUE.toLong())
        assertThat(attributes.get(AttributeKey.longKey("minInt"))).isEqualTo(Int.MIN_VALUE.toLong())
        assertThat(attributes.get(AttributeKey.longKey("maxLong"))).isEqualTo(Long.MAX_VALUE)
        assertThat(attributes.get(AttributeKey.longKey("minLong"))).isEqualTo(Long.MIN_VALUE)
        assertThat(attributes.get(AttributeKey.doubleKey("infinity"))).isEqualTo(Double.POSITIVE_INFINITY)
        assertThat(attributes.get(AttributeKey.doubleKey("negInfinity"))).isEqualTo(Double.NEGATIVE_INFINITY)
    }
}
