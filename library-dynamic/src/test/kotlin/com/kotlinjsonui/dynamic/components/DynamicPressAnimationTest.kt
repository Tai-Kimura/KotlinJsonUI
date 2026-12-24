package com.kotlinjsonui.dynamic.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.materialize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.core.LocalKjuiReduceMotion
import com.kotlinjsonui.dynamic.DynamicLayoutLoader
import com.kotlinjsonui.dynamic.DynamicView
import com.kotlinjsonui.dynamic.IncludeExpander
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
        Configuration.Button.pressAnimation = com.kotlinjsonui.components.JsonUIPressAnimation.Scale()
        Configuration.View.pressAnimate = false
        IncludeExpander.layoutReader = null
        DynamicLayoutLoader.clearCache()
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
    fun aBoundTapBackgroundThatIsNilLeavesTheBackgroundFaded() {
        // "@{t}" with no t: nothing takes the background's place, which stays drawn and fades (generated code does
        // the same: jsonui-cli press_animation_places_spec, takeOrElse)
        show(view(""""animation":{"type":"scale","scale":1,"opacity":0.5},"tapBackground":"@{t}","""))
        val c = whilePressed()[middle()]
        // faded blue under the ripple; a background that went away would be the grey of the ripple over white
        assertTrue("the blue, faded: $c", c.red > 0.2f && c.blue > c.red * 1.5f)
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

    // --- a. a moving part inside an onClick View that does not move ---

    /** A green 160 × 120 onClick View that does not move, holding a blue 80 × 60 part at its middle. */
    private fun stillParent(part: String) = node(
        """{"type":"View","id":"p","width":160,"height":120,"background":"#00FF00","onClick":"tap",
           "child":[$part]}"""
    )

    private fun onlyThePartMoves(part: String) {
        show(stillParent(part))
        val rest = shot()
        val partEdge = px(60) + px(4) to px(100)
        val parentEdge = px(20) + px(4) to px(100)
        assertEquals(Color.Blue, rest[partEdge])
        val held = whilePressed("c")
        assertEquals("the part shrinks", rest[parentEdge], held[partEdge])
        assertEquals("the parent does not", rest[parentEdge], held[parentEdge])
        assertEquals(1, taps["child"])
        assertEquals(null, taps["tap"])
    }

    @Test
    fun aMovingViewInAStillOnClickViewMovesAlone() = onlyThePartMoves(
        """{"type":"View","id":"c","width":80,"height":60,"centerInParent":true,"background":"#0000FF",
            "onClick":"child","animation":{"type":"scale","scale":0.5,"opacity":1},"child":[]}"""
    )

    @Test
    fun aMovingButtonInAStillOnClickViewMovesAlone() = onlyThePartMoves(
        """{"type":"Button","id":"c","text":"","width":80,"height":60,"centerInParent":true,"background":"#0000FF",
            "cornerRadius":0,"onClick":"@{child}","animation":{"type":"scale","scale":0.5,"opacity":1}}"""
    )

    // --- b. a clear View (no background) holding a coloured circle ---

    private val clearWithCircle = node(
        """{"type":"View","id":"v","width":88,"height":88,"onClick":"tap",
           "animation":{"type":"scale","scale":0.5,"opacity":1},
           "child":[{"type":"View","width":64,"height":64,"cornerRadius":32,"centerInParent":true,"background":"#0000FF","child":[]}]}"""
    )

    @Test
    fun aClearViewShrinksWhenItsCircleIsPressed() {
        show(clearWithCircle)
        val rest = shot()
        val circleEdge = px(100) - px(28) to px(100)
        assertEquals(Color.Blue, rest[circleEdge])
        assertEquals(rest[0 to 0], whilePressed()[circleEdge])
        assertEquals(1, taps["tap"])
    }

    @Test
    fun aClearViewShrinksWhenItsEmptyCornerIsPressed() {
        show(clearWithCircle)
        val rest = shot()
        val circleEdge = px(100) - px(28) to px(100)
        // the corner is outside the circle: only the clear View is under it
        val held = whilePressed { _, _ -> Offset(px(3).toFloat(), px(3).toFloat()) }
        assertEquals(rest[0 to 0], held[circleEdge])
        assertEquals(1, taps["tap"])
    }

    // --- c. a moving part in a cell of a Collection that scrolls ---

    private fun collection(horizontal: Boolean): JsonObject {
        val cell = if (horizontal) """"width":80,"height":200""" else """"width":200,"height":80"""
        DynamicLayoutLoader.clearCache()
        rawLayouts()["press_cell"] = node(
            """{"type":"View",$cell,"background":"#0000FF","onClick":"tap",
               "animation":{"type":"scale","scale":0.5,"opacity":1},
               "child":[{"type":"Label","text":"@{name}","fontSize":12}]}"""
        )
        return node(
            """{"type":"Collection","id":"list","width":200,"height":200,"cellClasses":["PressCell"],"items":"@{rows}",
               ${if (horizontal) "\"layout\":\"horizontal\"," else ""} "lazy":"lazy"}"""
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun rawLayouts(): MutableMap<String, JsonObject?> =
        DynamicLayoutLoader::class.java.getDeclaredField("rawLayoutCache").apply { isAccessible = true }
            .get(DynamicLayoutLoader) as MutableMap<String, JsonObject?>

    private fun rows() = handlers("tap") + mapOf("rows" to List(10) { mapOf("name" to "r$it") })

    private fun aSwipeOverAMovingCellScrolls(horizontal: Boolean) {
        show(collection(horizontal), rows())
        val before = rule.onNodeWithText("r1").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("list").performTouchInput {
            if (horizontal) swipeLeft(startX = right - 10f, endX = left + 10f, durationMillis = 300)
            else swipeUp(startY = bottom - 10f, endY = top + 10f, durationMillis = 300)
        }
        rule.waitForIdle()
        val after = rule.onAllNodesWithText("r1").fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        assertTrue("the list scrolled: $before -> $after", after == null || (if (horizontal) after.left < before.left else after.top < before.top))
        assertEquals("a swipe is no tap", null, taps["tap"])
    }

    private fun aTapOnACellFires(horizontal: Boolean) {
        show(collection(horizontal), rows())
        // the first cell's edge across the scroll axis: blue at rest, the list's light surface while the cell is shrunk
        val edge = if (horizontal) px(40) to px(4) else px(4) to px(40)
        val rest = shot()
        assertEquals(Color.Blue, rest[edge])
        rule.onNodeWithText("r0").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        val held = shot()
        rule.onNodeWithText("r0").performTouchInput { up() }
        rule.waitForIdle()
        assertTrue("the cell shrinks off its edge: ${held[edge]}", held[edge].red > 0.9f && held[edge].green > 0.9f)
        assertEquals(1, taps["tap"])
    }

    @Test fun aVerticalCollectionScrollsOverAMovingCell() = aSwipeOverAMovingCellScrolls(horizontal = false)
    @Test fun aHorizontalCollectionScrollsOverAMovingCell() = aSwipeOverAMovingCellScrolls(horizontal = true)
    @Test fun aMovingCellOfAVerticalCollectionIsTapped() = aTapOnACellFires(horizontal = false)
    @Test fun aMovingCellOfAHorizontalCollectionIsTapped() = aTapOnACellFires(horizontal = true)

    // --- d. a bound background that changes when the View is tapped ---

    /** A View with its colour and its tap gate bound; its tap turns it green and shuts the gate. */
    private fun boundView() = node(
        """{"type":"View","id":"v","width":100,"height":60,"background":"@{bg}","canTap":"@{can}","onClick":"tap",
           "animation":{"type":"scale","scale":1,"opacity":0.5},"child":[]}"""
    )

    private fun showBound(): () -> Unit {
        var data by mutableStateOf<Map<String, Any>>(emptyMap())
        val shut = { data = data + mapOf("bg" to "#00FF00", "can" to false) }
        data = mapOf("bg" to "#0000FF", "can" to true, "tap" to { taps["tap"] = (taps["tap"] ?: 0) + 1; shut() })
        rule.setContent {
            Box(Modifier.testTag("slot").size(200.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                DynamicView(boundView(), data)
            }
        }
        rule.waitForIdle()
        return shut
    }

    @Test
    fun aBoundBackgroundFadesWhilePressedAndIsWholeAfterTheTap() {
        showBound()
        val held = whilePressed()[middle()]
        assertTrue("the bound blue fades: $held", held.red > 0.2f && held.blue > 0.4f)
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        assertEquals(1, taps["tap"])
        assertEquals("the new colour, not faded", Color.Green, shot()[middle()])
    }

    @Test
    fun aGateThatShutsWhilePressedLeavesTheNewColourWhole() {
        val shut = showBound()
        rule.onNodeWithTag("v").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle { shut() }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        val held = shot()[middle()]
        rule.onNodeWithTag("v").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals("not faded once it cannot be tapped", Color.Green, held)
        assertEquals(Color.Green, shot()[middle()])
    }

    // --- e. a moving part in an included layout ---

    @Test
    fun aMovingViewInAnIncludedLayoutShrinks() {
        IncludeExpander.layoutReader = { name ->
            if (name == "press_part") view(""""animation":{"type":"scale","scale":0.5,"opacity":1},""") else null
        }
        show(node("""{"type":"View","width":200,"height":200,"child":[{"include":"press_part","centerInParent":true}]}"""))
        val rest = shot()
        assertEquals(Color.Blue, rest[nearEdge()])
        assertEquals(rest[0 to 0], whilePressed()[nearEdge()])
        assertEquals(1, taps["tap"])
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

    /**
     * The stages of a moving View, in order, as text. jsonui-cli's kjui spec (press_animation_places_spec,
     * pressed_order) holds the same table for the generated chain, so a change to either face's order turns one of
     * the two red. "clip+border" is one row: this face clips before the border, the generated code draws the border
     * before the clip — the order inside it is a separate ticket (where the line is drawn), pinned on each side.
     */
    private val pressedOrder = listOf(
        "margins", "size", "testTag", "click", "shrink", "alpha", "shadow", "clip+border", "background", "ripple", "padding",
    )

    @Test
    fun aMovingViewsStagesAreTheTableTheGeneratedCodeHolds() {
        val full = node(
            """{"type":"View","id":"v","width":100,"height":60,"topMargin":4,"alpha":0.9,"shadow":{"color":"#000000","radius":4},
               "cornerRadius":8,"background":"#0000FF","borderColor":"#FF0000","borderWidth":2,"padding":6,"onClick":"tap",
               "animate":true,"child":[]}"""
        )
        // the pressed order is composed (it remembers its source): materialized, it is the chain a node gets
        var classes = emptyList<String>()
        val motion = com.kotlinjsonui.components.JsonUIPress.resolve(true, null, com.kotlinjsonui.components.JsonUIPressKind.View)
        rule.setContent {
            val m = androidx.compose.runtime.currentComposer.materialize(ModifierBuilder.buildModifier(full, handlers("tap"), pressMotion = motion))
            classes = m.foldIn(mutableListOf<String>()) { acc, e -> acc.apply { add(e.javaClass.simpleName) } }
        }
        rule.waitForIdle()
        var paddings = 0
        var layers = 0
        val stages = classes.map { c ->
            when (c) {
                "PaddingElement" -> if (paddings++ == 0) "margins" else "padding"
                "SizeElement" -> "size"
                "TestTagElement", "AppendedSemanticsElement" -> "testTag" // the tag and its resource id
                "ClickableElement" -> "click"
                "BlockGraphicsLayerElement" -> "shrink"
                "GraphicsLayerElement" -> if (layers++ == 0) "alpha" else "clip"
                "SimpleDropShadowElement" -> "shadow"
                "BorderModifierNodeElement" -> "border"
                "BackgroundElement" -> "background"
                "IndicationModifierElement" -> "ripple"
                else -> c
            }
        }
        assertEquals("inside clip+border, this face: clip, then border", listOf("clip", "border"),
            stages.filter { it == "clip" || it == "border" })
        val rows = stages.map { if (it == "clip" || it == "border") "clip+border" else it }
            .fold(mutableListOf<String>()) { acc, s -> acc.apply { if (lastOrNull() != s) add(s) } }
        assertEquals(pressedOrder, rows)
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
    fun aButtonThatWritesNeitherFollowsTheDefaultWhateverItsGate() {
        // the default turned on (an unwritten Button takes Configuration.Button.pressAnimation, scale 0.95: the edge
        // moves in by more than the 4 dp the point sits in only with a larger shrink, so the default is made 0.5)
        Configuration.Button.pressAnimate = true
        Configuration.Button.pressAnimation = com.kotlinjsonui.components.JsonUIPressAnimation.Scale(scale = 0.5f, opacity = 1f)
        show(button(""""canTap":false,"""))
        assertNotEquals("shrinks, as generated code (which passes it nothing) does", Color.Blue, whilePressed()[nearEdge()])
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
