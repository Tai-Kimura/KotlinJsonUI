package com.kotlinjsonui.dynamic

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JsonUINumber reads what every JsonUI reader reads (jsonui-cli
 * `shared/core/numeric_string_vectors.json`, copied byte-identical into
 * src/test/resources; CI's vendored-fixture step compares the copy).
 */
class JsonUINumberVectorsTest {

    private val vectors: JsonObject by lazy {
        val stream = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("numeric_string_vectors.json")
        ) { "numeric_string_vectors.json missing from test resources" }
        stream.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
    }

    @Test
    fun everyAcceptedStringIsItsNumber() {
        val accept = vectors.getAsJsonArray("accept")
        assertTrue(accept.size() > 0)
        accept.forEach { case ->
            val c = case.asJsonObject
            val s = c.get("string").asString
            assertEquals(s, c.get("number").asDouble, JsonUINumber.parse(s)!!, 0.0)
        }
    }

    @Test
    fun everyRejectedStringIsNotANumber() {
        val reject = vectors.getAsJsonArray("reject")
        assertTrue(reject.size() > 0)
        reject.forEach { assertNull(it.asString, JsonUINumber.parse(it.asString)) }
    }

    @Test
    fun theReaderIsThePatternTheVectorsName() {
        assertEquals(JsonUINumber.PATTERN, vectors.get("pattern").asString)
    }
}
