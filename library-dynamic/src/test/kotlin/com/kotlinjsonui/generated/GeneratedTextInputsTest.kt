package com.kotlinjsonui.generated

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
import com.kotlinjsonui.core.Configuration
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The text inputs kjui generates (GeneratedTextInputs.kt, jsonui-cli's own output), in pixels: the same scenes as
 * TextInputDisabledBackgroundTest and TextInputHintDefaultColorTest read from Dynamic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GeneratedTextInputsTest {
    @get:Rule
    val rule = createComposeRule()

    private val grey = Color(0xFF999999)
    private var case by mutableStateOf("")
    private var on by mutableStateOf(true)

    @Before
    fun content() = rule.setContent {
        Box(Modifier.size(200.dp, 100.dp).background(Color.White).testTag("s")) {
            key(case) { GeneratedTextInputs(case, GeneratedTextInputsData(on, grey)) }
        }
    }

    private fun draw(name: String, enabled: Boolean): PixelMap {
        rule.runOnUiThread {
            case = name
            on = enabled
        }
        rule.waitForIdle()
        return rule.onNodeWithTag("s").captureToImage().toPixelMap()
    }

    @Test
    fun disabledBackgroundIsDrawnWhileDisabled() {
        for (type in listOf("TextField", "TextView")) {
            assertEquals("$type literal", grey, draw("$type.literal", true)[100, 80])
            for (case in listOf("bound", "boundColour")) for (enabled in listOf(true, false, true)) {
                assertEquals("$type $case $enabled", if (enabled) Color.Blue else grey, draw("$type.$case", enabled)[100, 80])
            }
            assertEquals("$type undeclared", Color.Blue, draw("$type.undeclared", false)[100, 80])
        }
    }

    @Test
    fun aHintWithoutHintColorTakesTheDefaultPlaceholderColour() {
        for (type in listOf("TextField", "TextView")) for (enabled in listOf(true, false)) {
            val px = draw("$type.hint", enabled)
            val seen = HashMap<Color, Int>()
            for (y in 6 until 94) for (x in 6 until 194) px[x, y].let { if (it != Color.White) seen[it] = (seen[it] ?: 0) + 1 }
            assertEquals("$type $enabled", Configuration.TextField.defaultPlaceholderColor, seen.maxBy { it.value }.key)
        }
    }
}
