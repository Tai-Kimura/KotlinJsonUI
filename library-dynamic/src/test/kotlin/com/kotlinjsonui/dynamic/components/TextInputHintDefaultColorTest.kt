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
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.kotlinjsonui.core.Configuration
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
 * A hint with no hintColor is drawn in Configuration.TextField.defaultPlaceholderColor in a TextView too, enabled,
 * disabled and read-only (jsonui-cli ticket kjui-textview-hint-without-hintcolor-takes-material-default).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextInputHintDefaultColorTest {
    @get:Rule
    val rule = createComposeRule()

    private var layout by mutableStateOf("""{"type":"View"}""")

    /** The colour the hint's glyphs are filled with: the most frequent one inside the outline that is not the white behind them. */
    private fun hint(type: String, extra: String): Color {
        rule.runOnUiThread {
            layout = """{"type":"$type","id":"f","width":200,"height":100,"hint":"HHHH","hintFontSize":32$extra}"""
        }
        rule.waitForIdle()
        val px = rule.onNodeWithTag("s").captureToImage().toPixelMap()
        val seen = HashMap<Color, Int>()
        for (y in 6 until 94) for (x in 6 until 194) px[x, y].let { if (it != Color.White) seen[it] = (seen[it] ?: 0) + 1 }
        return seen.maxBy { it.value }.key
    }

    @Test
    fun bothInputsTakeTheDefaultPlaceholderColour() {
        rule.setContent {
            Box(Modifier.size(200.dp, 100.dp).background(Color.White).testTag("s")) {
                key(layout) { DynamicView(JsonParser.parseString(layout).asJsonObject, emptyMap()) }
            }
        }
        val default = Configuration.TextField.defaultPlaceholderColor
        for (type in listOf("TextField", "TextView")) for (state in listOf("", ""","enabled":false""")) {
            assertEquals("$type$state", default, hint(type, state))
            assertEquals("$type$state, declared", Color.Red, hint(type, """$state,"hintColor":"#FF0000""""))
        }
        assertEquals("TextView read-only", default, hint("TextView", ""","editable":false"""))
        assertNotEquals(Color.Red, default)
    }
}
