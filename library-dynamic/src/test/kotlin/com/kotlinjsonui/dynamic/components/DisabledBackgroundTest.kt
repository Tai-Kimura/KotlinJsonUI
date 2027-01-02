package com.kotlinjsonui.dynamic.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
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
 * disabledBackground is the background while `enabled` is false, fixed or bound, on a View (and every node that takes
 * the common background stage) and on a SelectBox, as the generated code draws it (jsonui-cli ticket
 * ios-android-disabledbackground-four-older-differences). The text inputs: TextInputDisabledBackgroundTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DisabledBackgroundTest {
    @get:Rule
    val rule = createComposeRule()

    private var layout by mutableStateOf("""{"type":"View"}""")
    private var on by mutableStateOf(true)
    private val grey = Color(0xFF999999)
    private val blue = """"background":"#0000FF""""
    private val disabled = """"disabledBackground":"#999999""""
    private val round = """"borderWidth":2,"borderColor":"#00FF00","cornerRadius":20"""

    private fun start() = rule.setContent {
        Box(Modifier.size(220.dp, 120.dp).background(Color.White).testTag("s")) {
            key(layout) {
                DynamicView(
                    JsonParser.parseString(layout).asJsonObject,
                    mapOf("on" to on, "bg" to "#0000FF", "dbg" to "#999999", "go" to {})
                )
            }
        }
    }

    private fun draw(type: String, extra: String, enabled: Boolean = true): PixelMap {
        rule.runOnUiThread {
            layout = """{"type":"$type","id":"f","width":200,"height":100,$extra}"""
            on = enabled
        }
        rule.waitForIdle()
        return rule.onNodeWithTag("s").captureToImage().toPixelMap()
    }

    private fun middle(type: String, extra: String, enabled: Boolean = true): Color = draw(type, extra, enabled)[100, 70]

    private fun theRows(type: String) {
        start()
        assertEquals("a literal false", grey, middle(type, """$blue,$disabled,"enabled":false"""))
        assertEquals("no enabled", Color.Blue, middle(type, "$blue,$disabled"))
        for (colours in listOf("$blue,$disabled", """"background":"@{bg}","disabledBackground":"@{dbg}"""")) {
            val row = """$colours,"enabled":"@{on}""""
            for (enabled in listOf(true, false, true)) {
                assertEquals("enabled=$enabled: $colours", if (enabled) Color.Blue else grey, middle(type, row, enabled))
            }
        }
        // (a Button with none fades the one it has, by its own rule)
        if (type != "Button") for (enabled in listOf("false", "\"@{on}\"")) {
            assertEquals("none declared, enabled $enabled: the base stays", Color.Blue, middle(type, """$blue,"enabled":$enabled""", false))
        }
        assertNotEquals("no base, enabled", grey, middle(type, """$disabled,"enabled":"@{on}"""", true))
        assertEquals("no base, disabled", grey, middle(type, """$disabled,"enabled":"@{on}"""", false))
        for (enabled in listOf(true, false)) {
            val px = draw(type, """$blue,$disabled,"enabled":"@{on}",$round""", enabled)
            assertEquals("rounded, enabled=$enabled", if (enabled) Color.Blue else grey, px[100, 70])
            for ((x, y) in listOf(1 to 1, 198 to 1, 1 to 98, 198 to 98)) assertEquals("corner $x,$y enabled=$enabled", Color.White, px[x, y])
        }
    }

    @Test fun aView() = theRows("View")
    @Test fun aLabel() = theRows("Label")
    @Test fun aSelectBox() = theRows("SelectBox")
    @Test fun aButton() = theRows("Button")

    @Test
    fun aDateSelectBox() {
        start()
        val row = """"selectItemType":"Date",$blue,$disabled,"enabled":"@{on}""""
        for (enabled in listOf(true, false, true)) assertEquals(if (enabled) Color.Blue else grey, middle("SelectBox", row, enabled))
    }

    @Test
    fun aHighlightedViewIsDisabledFirst() {
        start()
        val row = """$blue,$disabled,"highlighted":true,"highlightBackground":"#00FF00","enabled":"@{on}""""
        assertEquals(Color.Green, middle("View", row, true))
        assertEquals(grey, middle("View", row, false))
    }

    /** A tap with a pressed colour, still and moving: held while disabled, the disabled colour stays. */
    @Test
    fun noPressedColourWhileDisabled() {
        start()
        for (extra in listOf("", ""","animate":true""")) {
            val row = """$blue,$disabled,"enabled":"@{on}","onClick":"@{go}","tapBackground":"#FF0000"$extra"""
            for (enabled in listOf(true, false)) {
                draw("View", row, enabled)
                rule.mainClock.autoAdvance = false
                rule.onNodeWithTag("s").performTouchInput { down(Offset(100f, 50f)) }
                rule.mainClock.advanceTimeBy(600)
                val held = rule.onNodeWithTag("s").captureToImage().toPixelMap()[100, 70]
                rule.onNodeWithTag("s").performTouchInput { up() }
                rule.mainClock.autoAdvance = true
                rule.waitForIdle()
                if (enabled) assertNotEquals("$extra held, enabled", Color.Blue, held) else assertEquals("$extra held, disabled", grey, held)
            }
        }
    }
}
