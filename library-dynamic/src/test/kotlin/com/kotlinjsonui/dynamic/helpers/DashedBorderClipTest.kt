package com.kotlinjsonui.dynamic.helpers

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.kotlinjsonui.components.JsonUIPress
import com.kotlinjsonui.components.JsonUIPressAnimation
import com.kotlinjsonui.components.JsonUIPressKind
import com.kotlinjsonui.components.jsonUIPressScale
import com.kotlinjsonui.components.jsonUIPressedColor
import com.kotlinjsonui.components.rememberJsonUIPress
import com.kotlinjsonui.dynamic.DynamicView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A dashed or dotted line on a view with a cornerRadius, on the Dynamic face (ticket
 * kjui-border-line-position-solid-inside-dashed-on-edge-and-dynamic-clip-order): the line runs on the view's edge, and
 * through 2.69.1 the corner clip stood outside it and cut its outer half off. Each case is compared, pixel by pixel,
 * with the chain kjui generates for it (border, clip, background), and the ones that must not move with the chain
 * Dynamic has always drawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w200dp-h200dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashedBorderClipTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var shown by mutableStateOf<@Composable () -> Unit>({})
    private var started = false

    private fun draw(content: @Composable () -> Unit): Bitmap {
        shown = content
        if (!started) rule.setContent { Box(Modifier.fillMaxSize().background(Color.White).padding(30.dp)) { shown() } }
        started = true
        rule.waitForIdle()
        return capture()
    }

    private fun capture(): Bitmap = rule.runOnUiThread {
        val view = rule.activity.window.decorView
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    private fun dynamic(attributes: String, type: String = "View", child: String = "") = draw {
        DynamicView(json = JsonParser.parseString(
            """{"type":"$type","width":120,"height":60,$attributes${if (child.isEmpty()) "" else ""","child":[$child]"""}}"""
        ).asJsonObject, data = emptyMap())
    }

    /** The same box drawn by a chain of modifiers, a green child past its edges if [child]. */
    private fun chain(child: Boolean = false, modifier: Modifier.() -> Modifier) = draw {
        Box(Modifier.size(120.dp, 60.dp).modifier()) {
            if (child) Box(Modifier.requiredSize(160.dp, 100.dp).background(Color.Green))
        }
    }

    private fun differing(a: Bitmap, b: Bitmap): Int {
        assertEquals(a.width to a.height, b.width to b.height)
        return (0 until a.height).sumOf { y -> (0 until a.width).count { x -> a.getPixel(x, y) != b.getPixel(x, y) } }
    }

    private fun count(image: Bitmap, inside: Boolean, match: (Int) -> Boolean): Int {
        val d = rule.activity.resources.displayMetrics.density
        val origin = IntArray(2).also { rule.activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }
        val left = origin[0] + 30 * d
        val top = origin[1] + 30 * d
        return (0 until image.height).sumOf { y ->
            (0 until image.width).count { x ->
                (x + .5f > left && x + .5f < left + 120 * d && y + .5f > top && y + .5f < top + 60 * d) == inside &&
                    match(image.getPixel(x, y))
            }
        }
    }

    private val red = Color(0xFFFF0000)
    private val blue = Color(0xFF0000FF)
    private val round = RoundedCornerShape(16.dp)
    private val isRed = { c: Int -> c == 0xFFFF0000.toInt() }
    private val isGreen = { c: Int -> c == 0xFF00FF00.toInt() }
    private fun line(style: String, more: String = "\"cornerRadius\":16,") =
        """$more"borderWidth":8,"borderColor":"#FF0000","borderStyle":"$style","background":"#0000FF""""
    private val overflowing = """{"type":"View","width":160,"height":100,"background":"#00FF00"}"""

    @Test
    fun aDashedLineIsWholeOnARoundedView() {
        val drawn = dynamic(line("dashed"))
        assertTrue("red outside the view", count(drawn, inside = false, isRed) > 1000)
        assertEquals(0, differing(drawn, chain { dashedBorder(8.dp, red, round).clip(round).background(blue) }))
    }

    @Test
    fun aDottedLineIsWholeOnARoundedView() {
        val drawn = dynamic(line("dotted"))
        assertTrue("red outside the view", count(drawn, inside = false, isRed) > 1000)
        assertEquals(0, differing(drawn, chain { dottedBorder(8.dp, red, round).clip(round).background(blue) }))
    }

    /** The corners still cut what the view holds: no green outside the view, nor in its corners. */
    @Test
    fun aChildPastTheEdgesIsStillCutToTheCorners() {
        for (style in listOf("dashed", "dotted", "solid")) {
            val drawn = dynamic(line(style), child = overflowing)
            assertTrue("$style: the child is drawn", count(drawn, inside = true, isGreen) > 1000)
            assertEquals("$style: green outside", 0, count(drawn, inside = false, isGreen))
            val uncut = dynamic(line(style, more = ""), child = overflowing)
            assertTrue("control, no corners", count(uncut, inside = true, isGreen) > count(drawn, inside = true, isGreen))
        }
    }

    @Test
    fun aSolidLineIsAsItWas() = assertEquals(0, differing(
        dynamic(line("solid")), chain { clip(round).border(8.dp, red, round).background(blue) }))

    @Test
    fun aViewWithNoCornersIsAsItWas() {
        assertEquals(0, differing(dynamic(line("dashed", "")), chain { dashedBorder(8.dp, red, RectangleShape).background(blue) }))
        assertEquals(0, differing(dynamic(line("dotted", "")), chain { dottedBorder(8.dp, red, RectangleShape).background(blue) }))
        assertEquals(0, differing(dynamic(line("solid", "")), chain { border(8.dp, red, RectangleShape).background(blue) }))
    }

    @Test
    fun aViewThatMovesWhenPressedDrawsTheSameLine() = assertEquals(0, differing(
        dynamic(line("dashed") + ""","tapBackground":"#00FF00","onClick":"go""""),
        chain { dashedBorder(8.dp, red, round).clip(round).background(blue) }))

    /** [content] with a finger down in its middle, half a second into the press. */
    private fun drawPressed(content: @Composable () -> Unit): Bitmap {
        draw(content)
        rule.mainClock.autoAdvance = false
        rule.onNode(hasClickAction()).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        val image = capture()
        rule.onNode(hasClickAction()).performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        return image
    }

    private fun tappable(style: String, more: String): @Composable () -> Unit = {
        DynamicView(json = JsonParser.parseString(
            """{"type":"View","width":120,"height":60,${line(style)},"tapBackground":"#00FF00","onClick":"@{go}"$more}"""
        ).asJsonObject, data = mapOf("go" to {}))
    }

    /** While pressed, and shrunk by half: the line shrinks with the view, as in the chain kjui generates (copied). */
    @Test
    fun aViewThatShrinksWhilePressedKeepsTheWholeLine() {
        for (style in listOf("dashed", "dotted")) {
            val dynamic = tappable(style, ""","animate":true,"animation":{"type":"scale","scale":0.5,"opacity":0.5}""")
            val drawn = drawPressed(dynamic)
            val generated = drawPressed {
                Box(Modifier.requiredSize(120.dp, 60.dp).then(run {
                    val source = remember { MutableInteractionSource() }
                    val press = rememberJsonUIPress(source, JsonUIPress.resolve(true,
                        JsonUIPressAnimation.Scale(scale = 0.5f, opacity = 0.5f, durationMillis = 100), JsonUIPressKind.View))
                    val pressed by source.collectIsPressedAsState()
                    Modifier.clickable(interactionSource = source, indication = null) { }.jsonUIPressScale(press)
                        .edge(style).clip(round)
                        .background(jsonUIPressedColor(if (pressed) Color.Green else blue, press))
                        .indication(source, LocalIndication.current)
                }))
            }
            assertEquals(style, 0, differing(drawn, generated))
            assertTrue("$style: it is pressed", differing(drawn, draw(dynamic)) > 1000)
        }
    }

    /**
     * While pressed, with a pressed colour and no motion. Dynamic paints that colour over the background, where the
     * generated chain puts it in its place, so a rounded corner's blended pixels differ with or without a line; the
     * chain here paints it Dynamic's way, to compare the line.
     */
    @Test
    fun aViewWithAPressedColourKeepsTheWholeLineWhilePressed() {
        for (style in listOf("dashed", "dotted")) {
            val drawn = drawPressed(tappable(style, ""))
            val expected = drawPressed {
                Box(Modifier.requiredSize(120.dp, 60.dp).edge(style).clip(round).then(run {
                    val source = remember { MutableInteractionSource() }
                    val pressed by source.collectIsPressedAsState()
                    Modifier.background(blue).then(if (pressed) Modifier.background(Color.Green) else Modifier)
                        .clickable(interactionSource = source, indication = LocalIndication.current) { }
                }))
            }
            assertEquals(style, 0, differing(drawn, expected))
            assertEquals("$style: no blue left", 0, count(drawn, inside = true) { it == 0xFF0000FF.toInt() })
        }
    }

    private fun Modifier.edge(style: String) =
        if (style == "dashed") dashedBorder(8.dp, red, round) else dottedBorder(8.dp, red, round)

    /** The shadow is under the line, and no wider for it: cast by the view's shape. */
    @Test
    fun aViewWithAShadowDrawsTheLineOverIt() {
        val drawn = dynamic(line("dashed") + ""","shadow":{"radius":6,"color":"#000000","offsetX":4,"offsetY":4,"opacity":1}""")
        assertEquals(0, differing(drawn, chain {
            dropShadow(round, Shadow(radius = 6.dp, color = Color.Black, offset = DpOffset(4.dp, 4.dp)))
                .dashedBorder(8.dp, red, round).clip(round).background(blue)
        }))
        assertTrue("a shadow is drawn", differing(drawn, dynamic(line("dashed"))) > 1000)
    }

    /** A Segment draws in its capsule whatever its cornerRadius: the line is whole there too, as kjui generates it. */
    @Test
    fun aSegmentsLineIsWholeAroundItsCapsule() {
        val drawn = dynamic(""""borderWidth":8,"borderColor":"#FF0000","borderStyle":"dashed","items":["a","b"]""", "Segment")
        assertTrue("red outside the view", count(drawn, inside = false, isRed) > 1000)
    }

    /** CircleView has its own chain, which this did not touch. */
    @Test
    fun aCircleIsAsItWas() {
        for (style in listOf("solid", "dashed", "dotted")) {
            assertEquals(style, 0, differing(
                dynamic(""""borderWidth":8,"borderColor":"#FF0000","borderStyle":"$style","background":"#0000FF"""", "CircleView"),
                chain {
                    val cut = clip(CircleShape)
                    when (style) {
                        "dashed" -> cut.dashedBorder(8.dp, red, CircleShape)
                        "dotted" -> cut.dottedBorder(8.dp, red, CircleShape)
                        else -> cut.border(8.dp, red, CircleShape)
                    }.background(blue, CircleShape)
                }))
        }
    }
}
