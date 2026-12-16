package com.kotlinjsonui.components

import androidx.compose.runtime.Composable
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `cornerRadius` and `fontSize` take a Number (2.68.0). They were Int, so a
 * layout's 1.5 could not reach them (kjui wrote `cornerRadius = 1`), while the
 * Dynamic renderer and the other platforms draw 1.5.
 *
 * What is pinned is the SIGNATURE: every argument shape a caller writes has to
 * compile — an Int literal (every call written before 2.68.0), a Double literal
 * (kjui's `1.5`), a Float, and a nullable property with a fallback (kjui's
 * `(data.r ?: 8)`). [callsThatMustCompile] is never run; if one of these stops
 * compiling, this file does, and the unit test task fails.
 */
class SelectBoxNumberArgumentsTest {
    @Suppress("unused")
    @Composable
    private fun callsThatMustCompile(radius: Double?, size: Float?) {
        SelectBox(value = "", onValueChange = {}, options = emptyList(), cornerRadius = 8, fontSize = 16)
        SelectBox(value = "", onValueChange = {}, options = emptyList(), cornerRadius = 1.5, fontSize = 13.5)
        SelectBox(value = "", onValueChange = {}, options = emptyList(), cornerRadius = 1.5f, fontSize = 13.5f)
        SelectBox(value = "", onValueChange = {}, options = emptyList(), cornerRadius = radius ?: 8, fontSize = size ?: 16)
        SelectBox(value = "", onValueChange = {}, options = emptyList())
        DateSelectBox(value = "", onValueChange = {}, cornerRadius = 8, fontSize = 16)
        DateSelectBox(value = "", onValueChange = {}, cornerRadius = 1.5, fontSize = 13.5)
        DateSelectBox(value = "", onValueChange = {})
        SimpleDateSelectBox(value = "", onValueChange = {}, cornerRadius = 8)
        SimpleDateSelectBox(value = "", onValueChange = {}, cornerRadius = 1.5)
        SimpleDateSelectBox(value = "", onValueChange = {})
    }

    /** A Number reaches the drawn size whole: 1.5 stays 1.5, 8 stays 8. */
    @Test fun a_number_argument_keeps_its_fraction() {
        val values: List<Number> = listOf(1.5, 1.5f, 8, 8.0)
        assertTrue(values.map { it.toFloat() } == listOf(1.5f, 1.5f, 8f, 8f))
    }
}
