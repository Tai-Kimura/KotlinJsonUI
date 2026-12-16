package com.kotlinjsonui.dynamic

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kotlinjsonui.dynamic.components.DynamicCollectionComponent
import com.kotlinjsonui.dynamic.components.DynamicContainerComponent
import com.kotlinjsonui.dynamic.components.maxFontScaleAttr
import com.kotlinjsonui.dynamic.helpers.ModifierBuilder
import com.kotlinjsonui.dynamic.helpers.ResourceResolver
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A number written as a string in a layout ("1.5") reads as that number, and
 * only a plain decimal does (JsonUINumber; ticket
 * jui-string-number-attributes-read-as-numbers). Each reader here used
 * `toFloatOrNull` — which took "1e3", "NaN", " 2 " and "1.5f" — or dropped
 * the string, or threw on it (Gson's asFloat / asInt).
 */
class StringNumberLayoutReadsTest {

    private fun obj(json: String): JsonObject = JsonParser.parseString(json).asJsonObject
    private fun el(json: String) = JsonParser.parseString(json)

    private val notNumbers = listOf(" 2 ", "1e3", "NaN", "Infinity", ".5", "1.", "+1", "1.5f", "1,5", "")

    @Test
    fun theReaderTakesAPlainDecimalOnly() {
        assertEquals(1.5, JsonUINumber.parse("1.5")!!, 0.0)
        assertEquals(-3.0, JsonUINumber.parse("-3")!!, 0.0)
        assertEquals(7.0, JsonUINumber.parse("007")!!, 0.0)
        notNumbers.forEach { assertNull(it, JsonUINumber.parse(it)) }
        assertNull(JsonUINumber.parse("@{x}"))
    }

    @Test
    fun aGsonElementIsANumberOrANumericString() {
        assertEquals(1.5f, JsonUINumber.float(el("1.5"))!!, 0f)
        assertEquals(1.5f, JsonUINumber.float(el("\"1.5\""))!!, 0f)
        // As Gson's asInt truncates a JSON number; "2.0" used to throw there.
        assertEquals(2, JsonUINumber.int(el("\"2.0\"")))
        assertEquals(2, JsonUINumber.int(el("2.0")))
        assertNull(JsonUINumber.float(el("\"1e3\"")))
        assertNull(JsonUINumber.float(el("true")))
        assertNull(JsonUINumber.float(el("[1]")))
        assertNull(JsonUINumber.float(null))
    }

    @Test
    fun aDimensionReadsTheStringAsTheNumberAndNothingLooser() {
        // ResourceResolver.resolveFloatElement, behind every dimen() read.
        assertEquals(1.5f, ModifierBuilder.dimen(el("\"1.5\""), emptyMap())!!, 0f)
        assertEquals(8f, ModifierBuilder.dimen(el("8"), emptyMap())!!, 0f)
        notNumbers.forEach { assertNull(it, ModifierBuilder.dimen(el("\"$it\""), emptyMap())) }
        // A binding still resolves through the data, numeric string included.
        assertEquals(4f, ModifierBuilder.dimen(el("\"@{gap}\""), mapOf("gap" to "4"))!!, 0f)
    }

    @Test
    fun aCollectionsInsetsReadEachWrittenNumber() {
        assertArrayEquals(
            floatArrayOf(1.5f, 2f, 1.5f, 2f),
            DynamicCollectionComponent.declaredCollectionSides(obj("""{"insets":"1.5|2"}""")), 0f
        )
        assertArrayEquals(
            floatArrayOf(8f, 16f, 8f, 16f),
            DynamicCollectionComponent.declaredCollectionSides(obj("""{"insets":["8",16]}""")), 0f
        )
        // An array with a part that is not a number is no value (as before for a word).
        assertNull(DynamicCollectionComponent.declaredCollectionSides(obj("""{"insets":["1e3",2]}""")))
        assertNull(DynamicCollectionComponent.declaredCollectionSides(obj("""{"insets":"1e3"}""")))
    }

    @Test
    fun aContainerChildsNumericSizeIsAPlainDecimal() {
        assertTrue(DynamicContainerComponent.declaresSizeAlong(obj("""{"width":"12"}"""), "width"))
        assertTrue(DynamicContainerComponent.declaresSizeAlong(obj("""{"width":12}"""), "width"))
        assertFalse(DynamicContainerComponent.declaresSizeAlong(obj("""{"width":"1e3"}"""), "width"))
        assertFalse(DynamicContainerComponent.declaresSizeAlong(obj("""{"width":"-1"}"""), "width"))
    }

    @Test
    fun aNestedNumberReadsTheStringToo() {
        // hintAttributes / labelAttributes / caretAttributes ... took a Number only.
        assertEquals(1.5, ResourceResolver.nestedNumber(mapOf("fontSize" to "1.5"), "fontSize")!!, 0.0)
        assertEquals(12.0, ResourceResolver.nestedNumber(mapOf("width" to 12), "width")!!, 0.0)
        assertNull(ResourceResolver.nestedNumber(mapOf("fontSize" to "1e3"), "fontSize"))
        assertNull(ResourceResolver.nestedNumber(mapOf("fontSize" to "@{size}"), "fontSize"))
        assertNull(ResourceResolver.nestedNumber(null, "fontSize"))
    }

    @Test
    fun maxFontScaleWrittenAsAStringIsRead() {
        // It was dropped: only a JSON number was taken.
        assertEquals(1.5f, obj("""{"maxFontScale":"1.5"}""").maxFontScaleAttr()!!, 0f)
        assertEquals(2f, obj("""{"maxFontScale":2}""").maxFontScaleAttr()!!, 0f)
        assertNull(obj("""{"maxFontScale":"1e3"}""").maxFontScaleAttr())
    }
}
