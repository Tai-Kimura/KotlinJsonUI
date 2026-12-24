package com.kotlinjsonui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.dp
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.core.LocalKjuiReduceMotion
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The press animation on a running composition: the pressed values with reduce motion on and off for a Button and
 * a View, the Button whose layout writes no background, a press 2 px in from the edge, and the semantics tree.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JsonUIButtonPressTest {

    @get:Rule
    val rule = createComposeRule()

    @After
    fun tearDown() {
        Configuration.Button.pressAnimate = false
        Configuration.View.pressAnimate = false
    }

    /** The values while pressed, for [kind] with its default on, and with reduce motion [reduce]. */
    private fun pressedValues(kind: JsonUIPressKind, reduce: Boolean): Pair<Float, Float> {
        val source = MutableInteractionSource()
        var values: JsonUIPressValues? = null
        rule.setContent {
            CompositionLocalProvider(LocalKjuiReduceMotion provides reduce) {
                values = rememberJsonUIPress(source, JsonUIPress.resolve(true, null, kind))
            }
        }
        rule.waitForIdle()
        assertEquals("at rest", 1f to 1f, values!!.scale to values!!.opacity)
        runBlocking { source.emit(PressInteraction.Press(Offset.Zero)) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        return values!!.scale to values!!.opacity
    }

    @Test fun aButtonShrinksAndFades() = assertEquals(0.95f to 0.8f, pressedValues(JsonUIPressKind.Button, false))
    @Test fun aViewShrinksAndFades() = assertEquals(0.95f to 0.8f, pressedValues(JsonUIPressKind.View, false))
    @Test fun reduceMotionKeepsAButtonsSizeAndFadesIt() =
        assertEquals(1f to 0.8f, pressedValues(JsonUIPressKind.Button, true))
    @Test fun reduceMotionKeepsAViewsSizeAndFadesIt() =
        assertEquals(1f to 0.8f, pressedValues(JsonUIPressKind.View, true))

    @Test
    fun thePressedColourStaysWithinOpaque() {
        // A motion can give an opacity over 1 (registered, or a Scale made in code): the alpha is held to 0..1.
        val source = MutableInteractionSource()
        var values: JsonUIPressValues? = null
        rule.setContent {
            values = rememberJsonUIPress(source) { JsonUIPressFrame(1f, 3f, 0) }
        }
        rule.waitForIdle()
        assertEquals(1f, jsonUIPressedColor(Color.Blue.copy(alpha = 0.6f), values).alpha)
        assertEquals(Color.Unspecified, jsonUIPressedColor(Color.Unspecified, values))
    }

    // --- the Button ---

    private fun pixelAt(tag: String, x: Int, y: Int): Color = rule.onNodeWithTag(tag).captureToImage().toPixelMap()[x, y]

    @Test
    fun aButtonWithNoBackgroundFadesMaterialsContainerColour() {
        // No containerColor (Color.Unspecified): the colour that fades is material3's own, resolved first.
        val source = MutableInteractionSource()
        var expected = Color.Unspecified
        rule.setContent {
            MaterialTheme {
                expected = ButtonDefaults.buttonColors().containerColor
                Box(Modifier.testTag("slot")) {
                    JsonUIButton({}, Modifier.size(120.dp, 48.dp), interactionSource = source, pressAnimate = true,
                        pressAnimation = JsonUIPressAnimation.Scale(scale = 1f, opacity = 0.5f), elevation = null) {}
                }
            }
        }
        rule.waitForIdle()
        val rest = pixelAt("slot", 60, 24)
        runBlocking { source.emit(PressInteraction.Press(Offset.Zero)) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        val pressed = pixelAt("slot", 60, 24)
        assertEquals("at rest it is material3's colour", expected.copy(alpha = 1f).toString(), rest.copy(alpha = 1f).toString())
        // half the container over the white window: a colour between the two, not the container and not nothing
        assertTrue("pressed $pressed vs rest $rest", pressed != rest && pressed.red > rest.red && pressed.green > rest.green)
    }

    @Test
    fun aPressedButtonShrinksWithItsBackground() {
        // A Button scaled to half: a point near its left edge is the container at rest and the window when pressed.
        val source = MutableInteractionSource()
        rule.setContent {
            Box(Modifier.testTag("slot")) {
                JsonUIButton({}, Modifier.size(120.dp, 48.dp), interactionSource = source, containerColor = Color.Blue,
                    shape = androidx.compose.ui.graphics.RectangleShape, elevation = null,
                    pressAnimation = JsonUIPressAnimation.Scale(scale = 0.5f, opacity = 1f)) {}
            }
        }
        rule.waitForIdle()
        val x = 10
        assertEquals(Color.Blue.toString(), pixelAt("slot", x, 24).toString())
        runBlocking { source.emit(PressInteraction.Press(Offset.Zero)) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        assertTrue("pressed: ${pixelAt("slot", x, 24)}", pixelAt("slot", x, 24) != Color.Blue)
        assertEquals("the middle is still the button", Color.Blue.toString(), pixelAt("slot", 60, 24).toString())
    }

    private fun edgePress(animate: Boolean): Int {
        var clicks = 0
        rule.setContent {
            Box(Modifier.size(300.dp)) {
                JsonUIButton({ clicks++ }, Modifier.testTag("button").size(160.dp, 48.dp), pressAnimate = animate) {
                    Text("Go")
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("button").performTouchInput {
            down(Offset(2f, centerY))
            advanceEventTime(300)
            up()
        }
        rule.waitForIdle()
        return clicks
    }

    @Test fun aPress2PxInFromTheEdgeFiresOnceWhenTheButtonShrinks() = assertEquals(1, edgePress(true))
    @Test fun aPress2PxInFromTheEdgeFiresOnceAsBefore() = assertEquals(1, edgePress(false))

    /** The unmerged semantics tree for each value of animate, from one composition. */
    private fun trees(vararg animates: Boolean?): List<String> {
        var animate by mutableStateOf(animates.first())
        rule.setContent {
            key(animate) { JsonUIButton({}, Modifier.testTag("button"), pressAnimate = animate) { Text("Go") } }
        }
        return animates.map { a ->
            rule.runOnIdle { animate = a }
            rule.waitForIdle()
            // node ids count up with each composition; the tree is the rest
            rule.onRoot(useUnmergedTree = true).printToString(maxDepth = 20).replace(Regex("Node #\\d+"), "Node")
        }
    }

    @Test
    fun theSemanticsTreeIsTheSameMovingOrNot() {
        val (still, moving) = trees(null, true)
        assertEquals(still, moving)
        assertTrue(still.contains("Role = 'Button'"))
    }

    @Test
    fun aButtonThatDoesNotMoveHasTheSameTreeAsBefore() {
        // animate false and the default off: the same Button (its pixels are JsonUIMaterialControlsSameDrawingTest's).
        val (absent, off) = trees(null, false)
        assertEquals(absent, off)
    }
}
