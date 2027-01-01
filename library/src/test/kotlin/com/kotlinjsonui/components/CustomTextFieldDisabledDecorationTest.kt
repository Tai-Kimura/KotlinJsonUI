package com.kotlinjsonui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A disabled field keeps its declared background, outline, text colour and hint colour (jsonui-cli ticket
 * kjui-outlined-textfield-disabled-loses-background-and-border). Material's own disabled colours drew no container and
 * a faint outline on the outlined field, a grey container on the other.
 *
 * Black behind, background red, outline green, text blue, hint cyan, the focused background yellow.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomTextFieldDisabledDecorationTest {
    @get:Rule
    val rule = createComposeRule()

    private var enabled by mutableStateOf(true)

    private fun show(outlined: Boolean, borderWidth: Dp? = null, text: String = "", hint: String? = null) {
        rule.setContent {
            Box(Modifier.size(200.dp, 80.dp).background(Color.Black).testTag("root")) {
                CustomTextField(
                    state = remember { TextFieldState(text) },
                    modifier = Modifier.fillMaxSize(),
                    placeholder = hint?.let { { Text(it, color = Color.Cyan, fontSize = 40.sp) } },
                    textStyle = TextStyle(color = Color.Blue, fontSize = 40.sp),
                    shape = RoundedCornerShape(0.dp),
                    backgroundColor = Color.Red,
                    highlightBackgroundColor = Color.Yellow,
                    borderColor = Color.Green,
                    isOutlined = outlined,
                    borderWidth = borderWidth,
                    enabled = enabled
                )
            }
        }
    }

    private fun pixels(on: Boolean): PixelMap {
        rule.runOnUiThread { enabled = on }
        rule.waitForIdle()
        return rule.onNodeWithTag("root").captureToImage().toPixelMap()
    }

    private fun PixelMap.edge() = this[1, height / 2]
    private fun PixelMap.inside() = this[width / 2, height / 2]
    private fun PixelMap.count(color: Color): Int {
        var n = 0
        for (x in 0 until width) for (y in 0 until height) if (this[x, y] == color) n++
        return n
    }

    @Test
    fun anOutlinedFieldKeepsItsBackgroundAndOutline() {
        show(outlined = true, borderWidth = 4.dp)
        for (on in listOf(true, false)) {
            val px = pixels(on)
            assertEquals("the outline, enabled=$on", Color.Green, px.edge())
            assertEquals("the background, enabled=$on", Color.Red, px.inside())
        }
    }

    @Test
    fun aFieldWithoutAnOutlineKeepsItsBackground() {
        show(outlined = false)
        for (on in listOf(true, false)) {
            val px = pixels(on)
            assertEquals("the edge, enabled=$on", Color.Red, px.edge())
            assertEquals("the background, enabled=$on", Color.Red, px.inside())
        }
    }

    @Test
    fun aZeroBorderWidthDrawsNoLine() {
        show(outlined = true, borderWidth = 0.dp)
        for (on in listOf(true, false)) {
            val px = pixels(on)
            assertEquals("every pixel is the background, enabled=$on", px.width * px.height, px.count(Color.Red))
        }
    }

    private fun theTextKeepsItsColour(outlined: Boolean) {
        show(outlined = outlined, text = "HHHH")
        val drawn = pixels(true).count(Color.Blue)
        assertTrue("the enabled field draws no blue text", drawn > 0)
        assertEquals("blue pixels while disabled", drawn, pixels(false).count(Color.Blue))
    }

    @Test fun theTextOfAnOutlinedFieldKeepsItsColour() = theTextKeepsItsColour(outlined = true)
    @Test fun theTextOfAFieldWithoutAnOutlineKeepsItsColour() = theTextKeepsItsColour(outlined = false)

    private fun theHintKeepsItsColour(outlined: Boolean) {
        show(outlined = outlined, hint = "HHHH")
        val drawn = pixels(true).count(Color.Cyan)
        assertTrue("the enabled field draws no cyan hint", drawn > 0)
        assertEquals("cyan pixels while disabled", drawn, pixels(false).count(Color.Cyan))
    }

    @Test fun theHintOfAnOutlinedFieldKeepsItsColour() = theHintKeepsItsColour(outlined = true)
    @Test fun theHintOfAFieldWithoutAnOutlineKeepsItsColour() = theHintKeepsItsColour(outlined = false)
}
