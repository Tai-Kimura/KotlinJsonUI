package com.kotlinjsonui.dynamic.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.kotlinjsonui.dynamic.DynamicView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A TextField and a TextView paint their disabledBackground while `enabled` is false, fixed or bound, and their own
 * background otherwise (jsonui-cli ticket textfield-textview-disabledbackground-narrower-than-common).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextInputDisabledBackgroundTest {
    @get:Rule
    val rule = createComposeRule()

    private var layout by mutableStateOf("""{"type":"View"}""")
    private var on by mutableStateOf(true)
    private val grey = Color(0xFF999999)

    private fun start() = rule.setContent {
        Box(Modifier.size(220.dp, 120.dp).background(Color.White).testTag("s")) {
            key(layout) {
                DynamicView(JsonParser.parseString(layout).asJsonObject, mapOf("on" to on, "bg" to "#0000FF", "dbg" to "#999999"))
            }
        }
    }

    private fun draw(type: String, extra: String, enabled: Boolean = true): PixelMap {
        rule.runOnUiThread {
            layout = """{"type":"$type","id":"f","width":200,"height":100${if (extra.isEmpty()) "" else ",$extra"}}"""
            on = enabled
        }
        rule.waitForIdle()
        return rule.onNodeWithTag("s").captureToImage().toPixelMap()
    }

    private fun middle(type: String, extra: String, enabled: Boolean = true): Color = draw(type, extra, enabled)[100, 50]

    private val blue = """"background":"#0000FF""""
    private val disabled = """"disabledBackground":"#999999""""

    private fun theRows(type: String) {
        start()
        assertEquals("a literal false", grey, middle(type, """$blue,$disabled,"enabled":false"""))
        assertEquals("no enabled", Color.Blue, middle(type, "$blue,$disabled"))
        for (colours in listOf("$blue,$disabled", """"background":"@{bg}","disabledBackground":"@{dbg}"""")) {
            val row = """$colours,"enabled":"@{on}""""
            assertEquals("enabled: $colours", Color.Blue, middle(type, row, true))
            assertEquals("disabled: $colours", grey, middle(type, row, false))
            assertEquals("enabled again: $colours", Color.Blue, middle(type, row, true))
        }
        // A margin takes the other wrapper (CustomTextFieldWithMargins).
        assertEquals("with a margin", grey, middle(type, """$blue,$disabled,"topMargin":4,"enabled":"@{on}"""", false))
        assertEquals("none declared: the base stays", Color.Blue, middle(type, """$blue,"enabled":"@{on}"""", false))
        assertNotEquals("no base, enabled", grey, middle(type, """$disabled,"enabled":"@{on}"""", true))
        assertEquals("no base, disabled", grey, middle(type, """$disabled,"enabled":"@{on}"""", false))
    }

    @Test fun aTextField() = theRows("TextField")
    @Test fun aTextView() = theRows("TextView")

    private fun nothingPastTheCorners(type: String) {
        start()
        val row = """$blue,$disabled,"enabled":"@{on}","borderWidth":2,"borderColor":"#00FF00","cornerRadius":20"""
        for (enabled in listOf(true, false)) {
            val px = draw(type, row, enabled)
            assertEquals("the field, enabled=$enabled", if (enabled) Color.Blue else grey, px[100, 50])
            for ((x, y) in listOf(1 to 1, 198 to 1, 1 to 98, 198 to 98)) assertEquals("corner $x,$y enabled=$enabled", Color.White, px[x, y])
        }
    }

    @Test fun aRoundedTextField() = nothingPastTheCorners("TextField")
    @Test fun aRoundedTextView() = nothingPastTheCorners("TextView")

    @Test
    fun aReadOnlyTextViewIsNotADisabledOne() {
        start()
        assertEquals(Color.Blue, middle("TextView", """$blue,$disabled,"editable":false"""))
        assertEquals(Color.Blue, middle("TextView", """$blue,$disabled,"editable":false,"enabled":"@{on}"""", true))
        assertEquals(grey, middle("TextView", """$blue,$disabled,"editable":false,"enabled":"@{on}"""", false))
    }
}
