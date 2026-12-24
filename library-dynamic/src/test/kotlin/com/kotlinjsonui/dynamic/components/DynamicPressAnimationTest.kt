package com.kotlinjsonui.dynamic.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.core.LocalKjuiReduceMotion
import com.kotlinjsonui.dynamic.DynamicView
import com.kotlinjsonui.dynamic.helpers.ModifierBuilder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The press animation on the dynamic face (design 2026-12-24-button-press-animation §3.4): a View with onClick that
 * moves takes the pressed order (the click, its semantics and the tag outside the shrink; the background, border
 * and ripple inside); a View that does not move keeps today's order. A Button passes the attributes to JsonUIButton.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DynamicPressAnimationTest {

    @get:Rule
    val rule = createComposeRule()

    @After
    fun tearDown() {
        Configuration.Button.pressAnimate = false
        Configuration.View.pressAnimate = false
    }

    private fun node(json: String): JsonObject = JsonParser.parseString(json).asJsonObject

    private var taps = mutableMapOf<String, Int>()
    private fun handlers(vararg names: String): Map<String, Any> =
        names.associateWith { n -> ({ taps[n] = (taps[n] ?: 0) + 1 }) as Any }

    /** A 100 × 60 View, blue with a red 2 dp border, inside a white 200 × 200 slot at its middle. */
    private fun view(extra: String, onClick: Boolean = true) = node(
        """{"type":"View","id":"v","width":100,"height":60,"background":"#0000FF",
           ${if (onClick) "\"onClick\":\"tap\"," else ""} $extra "child":[]}"""
    )

    private fun show(json: JsonObject, data: Map<String, Any> = handlers("tap", "child"), reduce: Boolean? = null) {
        rule.setContent {
            CompositionLocalProvider(LocalKjuiReduceMotion provides reduce) {
                Box(Modifier.testTag("slot").size(200.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    DynamicView(json, data)
                }
            }
        }
        rule.waitForIdle()
    }

    private fun shot() = rule.onNodeWithTag("slot").captureToImage().toPixelMap()

    /** Holds a press at the middle of [tag] and returns the slot's pixels while it is held. */
    private fun whilePressed(tag: String = "v", at: (Offset, Offset) -> Offset = { c, _ -> c }) =
        run {
            rule.onNodeWithTag(tag).performTouchInput { down(at(center, Offset(right, bottom))) }
            rule.mainClock.advanceTimeBy(500)
            rule.waitForIdle()
            val pixels = shot()
            rule.onNodeWithTag(tag).performTouchInput { up() }
            rule.waitForIdle()
            pixels
        }

    private fun density() = rule.density.density
    private fun px(dp: Int) = (dp * density()).toInt()

    // A point inside the View near its left edge, and its middle, in the slot's pixels.
    private fun nearEdge() = px(50) + px(4) to px(100)
    private fun middle() = px(100) to px(100)

    private operator fun androidx.compose.ui.graphics.PixelMap.get(p: Pair<Int, Int>) = this[p.first, p.second]

    // --- a View that moves ---

    @Test
    fun aMovingViewShrinksWithItsBackgroundAndFades() {
        show(view(""""animation":{"type":"scale","scale":0.5,"opacity":0.5},"""))
        val rest = shot()
        assertEquals(Color.Blue, rest[nearEdge()])
        val held = whilePressed()
        assertEquals("the edge is the slot's background while pressed", rest[0 to 0], held[nearEdge()])
        // half the blue over the white slot lets red in (a press overlay alone darkens the blue and adds none)
        assertTrue("the middle fades: ${held[middle()]}", held[middle()].red > 0.2f && held[middle()].blue > 0.4f)
        assertEquals(1, taps["tap"])
    }

    @Test
    fun reduceMotionKeepsTheSizeAndStillFades() {
        show(view(""""animation":{"type":"scale","scale":0.5,"opacity":0.5},"""), reduce = true)
        val held = whilePressed()
        assertNotEquals("does not shrink", shot()[0 to 0], held[nearEdge()])
        assertTrue("fades: ${held[middle()]}", held[middle()].red > 0.2f)
    }

    @Test
    fun aPress2PxInFromTheEdgeFiresOnce() {
        show(view(""""animate":true,"""))
        rule.onNodeWithTag("v").performTouchInput {
            down(Offset(2f, centerY))
            advanceEventTime(300)
            up()
        }
        rule.waitForIdle()
        assertEquals(1, taps["tap"])
    }

    @Test
    fun tapBackgroundIsDrawnWhilePressed() {
        show(view(""""animation":{"type":"scale","scale":1,"opacity":1},"tapBackground":"#FF0000","""))
        // red under the ripple, no longer blue
        val c = whilePressed()[middle()]
        assertTrue("$c", c.red > 0.6f && c.blue < 0.1f)
    }

    @Test
    fun tapBackgroundTakesThePlaceOfTheBackgroundAndFades() {
        // An opaque red tapBackground at opacity 0.5: the white slot shows through it (it is faded), and no blue
        // (it is not drawn over the background).
        show(view(""""animation":{"type":"scale","scale":1,"opacity":0.5},"tapBackground":"#FF0000","""))
        val c = whilePressed()[middle()]
        assertTrue("$c", c.red > c.green && c.green > 0.2f && kotlin.math.abs(c.blue - c.green) < 0.05f)
    }

    @Test
    fun theTagBoxKeepsItsSizeWhilePressed() {
        // The click, its semantics and the tag sit outside the shrink: what a test and TalkBack read does not shrink.
        show(view(""""animation":{"type":"scale","scale":0.5,"opacity":1},"""))
        val rest = rule.onNodeWithTag("v").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("v").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        val held = rule.onNodeWithTag("v").fetchSemanticsNode().boundsInRoot
        val pixels = shot()
        rule.onNodeWithTag("v").performTouchInput { up() }
        assertNotEquals("the View did shrink", Color.Blue, pixels[nearEdge()])
        assertEquals(rest, held)
    }

    // --- held and disabled taps do not move ---

    private fun staysStill(extra: String, data: Map<String, Any> = handlers("tap")) {
        show(view(""""animation":{"type":"scale","scale":0.5,"opacity":0.5},$extra"""), data)
        val rest = shot()
        val held = whilePressed()
        assertEquals("the edge", rest[nearEdge()], held[nearEdge()])
        assertEquals("the middle", rest[middle()], held[middle()])
    }

    @Test fun aClosedCanTapDoesNotMove() = staysStill(""""canTap":false,""")
    @Test fun noUserInteractionDoesNotMove() = staysStill(""""userInteractionEnabled":false,""")
    @Test fun aDisabledViewDoesNotMove() = staysStill(""""enabled":false,""")

    // --- a child pressed in a moving parent ---

    private fun nested(child: String) = node(
        """{"type":"View","id":"v","width":160,"height":120,"background":"#0000FF","onClick":"tap",
           "animation":{"type":"scale","scale":0.5,"opacity":1},
           "child":[$child]}"""
    )

    private fun parentStillWhenChildPressed(child: String) {
        show(nested(child))
        val rest = shot()
        val held = whilePressed("c")
        val edge = px(20) + px(4) to px(100)
        assertEquals("the parent does not shrink", rest[edge], held[edge])
        assertEquals(null, taps["tap"])
    }

    @Test
    fun aChildViewWithOnClickDoesNotPressItsParent() {
        parentStillWhenChildPressed("""{"type":"View","id":"c","width":40,"height":40,"onClick":"child","child":[]}""")
        assertEquals(1, taps["child"])
    }

    @Test
    fun aChildButtonDoesNotPressItsParent() {
        parentStillWhenChildPressed("""{"type":"Button","id":"c","text":"Go","onClick":"@{child}"}""")
        assertEquals(1, taps["child"])
    }

    // --- a View whose children are placed relatively (DynamicConstraintLayoutComponent) ---

    private fun relative() = node(
        """{"type":"View","id":"v","width":160,"height":120,"background":"#0000FF","onClick":"tap",
           "animation":{"type":"scale","scale":0.5,"opacity":1},
           "child":[{"type":"View","id":"a","width":40,"height":40,"child":[]},
                    {"type":"View","id":"c","width":40,"height":40,"alignLeftView":"a","onClick":"child","child":[]}]}"""
    )

    @Test
    fun aMovingViewWithRelativelyPlacedChildrenShrinks() {
        show(relative())
        val rest = shot()
        val edge = px(20) + px(4) to px(100)
        assertEquals(Color.Blue, rest[edge])
        assertEquals(rest[0 to 0], whilePressed()[edge])
        assertEquals(1, taps["tap"])
    }

    @Test
    fun aChildOfARelativeLayoutDoesNotPressItsParent() {
        show(relative())
        val rest = shot()
        val held = whilePressed("c")
        val edge = px(20) + px(4) to px(100)
        assertEquals(rest[edge], held[edge])
        assertEquals(1, taps["child"])
        assertEquals(null, taps["tap"])
    }

    // --- the order a View that does not move keeps, and the semantics ---

    /** The unmerged semantics tree of [json] (node ids, which count up, left out). */
    private fun trees(vararg jsons: JsonObject): List<String> {
        var shown by mutableStateOf(jsons.first())
        rule.setContent { key(shown) { DynamicView(shown, handlers("tap")) } }
        return jsons.map { j ->
            rule.runOnIdle { shown = j }
            rule.waitForIdle()
            rule.onRoot(useUnmergedTree = true).printToString(maxDepth = 30).replace(Regex("Node #\\d+"), "Node")
        }
    }

    private val labelled = """"child":[{"type":"Label","text":"Hi"}],"cornerRadius":8,"borderColor":"#FF0000","borderWidth":2,"""

    @Test
    fun theSemanticsTreeIsTheSameMovingOrNot() {
        val (still, moving) = trees(view(labelled), view(labelled + """"animate":true,"""))
        assertEquals(still, moving)
        assertTrue(still.contains("Role = 'Button'") || still.contains("OnClick"))
    }

    /** The class names of a modifier chain's elements, in order. */
    private fun chain(json: JsonObject, motionOn: Boolean): List<String> {
        val motion = com.kotlinjsonui.components.JsonUIPress.resolve(true, null, com.kotlinjsonui.components.JsonUIPressKind.View)
        return ModifierBuilder.buildModifier(json, handlers("tap"), pressMotion = if (motionOn) motion else null)
            .foldIn(mutableListOf<String>()) { acc, e -> acc.apply { add(e.javaClass.name) } }
    }

    @Test
    fun aViewThatDoesNotMoveKeepsTodaysOrder() {
        val base = view(labelled)
        val today = chain(base, motionOn = false)
        // the same chain, element for element, for every View that does not move
        for (j in listOf(view(labelled + """"canTap":false,"""), view(labelled + """"enabled":false,"""),
            view(labelled + """"userInteractionEnabled":false,"""), view(labelled, onClick = false))) {
            assertEquals(chain(j, motionOn = false), chain(j, motionOn = true))
        }
        assertNotEquals("a View that moves takes the pressed order", today, chain(base, motionOn = true))
    }

    @Test
    fun aViewWithNoPressAttributesIsBuiltAsBefore() {
        // animate / animation absent with the default off: the container passes no motion.
        assertEquals(null, com.kotlinjsonui.components.JsonUIPress.resolve(null, null, com.kotlinjsonui.components.JsonUIPressKind.View))
        Configuration.View.pressAnimate = true
        assertTrue(com.kotlinjsonui.components.JsonUIPress.resolve(null, null, com.kotlinjsonui.components.JsonUIPressKind.View) != null)
    }

    // --- the Button ---

    private fun button(extra: String) = node(
        """{"type":"Button","id":"v","text":"","width":100,"height":60,"background":"#0000FF","onClick":"@{tap}",
           $extra "cornerRadius":0}"""
    )

    @Test
    fun aMovingButtonShrinks() {
        show(button(""""animation":{"type":"scale","scale":0.5,"opacity":1},"""))
        val rest = shot()
        assertEquals(Color.Blue, rest[nearEdge()])
        assertNotEquals(Color.Blue, whilePressed()[nearEdge()])
        assertEquals(1, taps["tap"])
    }

    @Test
    fun aButtonWithAClosedCanTapDoesNotShrink() {
        show(button(""""animation":{"type":"scale","scale":0.5,"opacity":1},"canTap":false,"""))
        assertEquals(Color.Blue, whilePressed()[nearEdge()])
        assertEquals(null, taps["tap"])
    }

    @Test
    fun aMovingButtonsShadowShrinksWithIt() {
        // The shadow below the Button: drawn at rest, gone from there when the Button is pressed to half its size.
        show(button(""""animation":{"type":"scale","scale":0.5,"opacity":1},"shadow":{"color":"#000000","radius":4,"offsetY":8},"""))
        val rest = shot()
        val below = px(100) to px(100) + px(30) + px(4)
        val held = whilePressed()[below]
        assertTrue("a shadow at rest: ${rest[below]}, nearly none while pressed: $held",
            rest[below].red < 0.9f && held.red > 0.95f)
    }
}
