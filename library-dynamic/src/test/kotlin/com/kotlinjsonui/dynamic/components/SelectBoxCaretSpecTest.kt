package com.kotlinjsonui.dynamic.components

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.kotlinjsonui.dynamic.TypedAttrs
import com.kotlinjsonui.dynamic.generated.SelectBoxAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `SelectBox.caretAttributes` on the dynamic path (SSoT: a cross-platform
 * object since jsonui-cli 1.8.101; this converter parsed it and never read it).
 *
 * What is pinned here is the pure half — which keys reach the library's
 * SelectBoxCaret and with what defaults. The drawable and colour resolution,
 * and the picture, are Compose and belong to the conformance host
 * (`SelectBox/caretAttributes__static`).
 */
class SelectBoxCaretSpecTest {

    private fun attrs(json: String): SelectBoxAttributes =
        SelectBoxAttributes.parse(TypedAttrs.toAttrMap(Gson().fromJson(json, JsonObject::class.java)))

    @Test
    fun absentObjectMeansTheNativeCaretAndNoSpec() {
        // The `__control/SelectBox` shape — every existing layout.
        val a = attrs("""{"type":"SelectBox","items":["One","Two","Three"]}""")
        assertNull(DynamicSelectBoxComponent.caretSpecOf(a))
    }

    @Test
    fun theFixtureObjectReachesTheSpecVerbatim() {
        // The `SelectBox/caretAttributes__static` fixture value.
        val a = attrs(
            """{"type":"SelectBox","items":["One","Two","Three"],
                "caretAttributes":{"width":32,"height":32,"tintColor":"#FF0000","background":"#00AA00","rightMargin":24}}"""
        )
        assertEquals(
            SelectBoxCaretSpec(
                src = null, width = 32, height = 32,
                tintColor = "#FF0000", background = "#00AA00", rightMargin = 24
            ),
            DynamicSelectBoxComponent.caretSpecOf(a)
        )
    }

    @Test
    fun anEmptyObjectIsPresentWithEveryDefaultAndNoRightMargin() {
        // `{"rightMargin": 12}` alone is the SSoT's motivating shape; `{}` is
        // its limit: the face draws its own caret where the default arrow sits
        // (ticket jui-selectbox-caret-right-margin-absent-differs-by-face).
        val a = attrs("""{"type":"SelectBox","items":["One"],"caretAttributes":{}}""")
        assertEquals(
            SelectBoxCaretSpec(null, null, null, null, null, rightMargin = null),
            DynamicSelectBoxComponent.caretSpecOf(a)
        )
    }

    @Test
    fun srcIsKeptAsTheRawNameForTheComposableToResolve() {
        val a = attrs("""{"type":"SelectBox","items":["One"],"caretAttributes":{"src":"my_arrow","rightMargin":12}}""")
        val spec = DynamicSelectBoxComponent.caretSpecOf(a)!!
        assertEquals("my_arrow", spec.src)
        assertEquals(12, spec.rightMargin)
    }

    @Test
    fun aKeyOfTheWrongTypeIsAbsentNotZero() {
        // A string that is not a plain decimal is not a number (JsonUINumber): "32px", "1e3".
        val a = attrs("""{"type":"SelectBox","items":["One"],"caretAttributes":{"width":"32px","src":"  ","rightMargin":"1e3"}}""")
        val spec = DynamicSelectBoxComponent.caretSpecOf(a)!!
        assertNull(spec.width)
        assertNull("a blank src is no src", spec.src)
        assertNull("rightMargin is absent: the library's default place", spec.rightMargin)
    }

    @Test
    fun aNumberWrittenAsAStringIsTheNumber() {
        // jui-string-number-attributes-read-as-numbers: "32" is 32, as 32 is.
        val a = attrs("""{"type":"SelectBox","items":["One"],"caretAttributes":{"width":"32","height":"16","rightMargin":"24"}}""")
        val spec = DynamicSelectBoxComponent.caretSpecOf(a)!!
        assertEquals(32, spec.width)
        assertEquals(16, spec.height)
        assertEquals(24, spec.rightMargin)
    }
}
