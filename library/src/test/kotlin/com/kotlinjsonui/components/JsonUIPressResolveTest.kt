package com.kotlinjsonui.components

import com.google.gson.JsonParser
import com.kotlinjsonui.core.Configuration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The press animation a node runs from its `animate` / `animation` and its kind's defaults (design §2.2): every
 * row for a Button and a View, with the kind's default animate on and off. A motion is shown by its pressed frame;
 * "-" is no motion.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JsonUIPressResolveTest {

    private val custom = JsonUIPressAnimation.Scale(0.9f, 0.5f, 200)

    @Before
    fun setUp() {
        JsonUIPress.unregisterAllForTest()
        JsonUIPress.register("wobble") { phase ->
            if (phase == JsonUIPressPhase.Pressed) JsonUIPressFrame(1.1f, 0.6f, 50) else JsonUIPressFrame(1f, 1f, 50)
        }
    }

    @After
    fun tearDown() {
        Configuration.Button.pressAnimate = false
        Configuration.Button.pressAnimation = JsonUIPressAnimation.Scale()
        Configuration.View.pressAnimate = false
        Configuration.View.pressAnimation = JsonUIPressAnimation.Scale()
        JsonUIPress.unregisterAllForTest()
    }

    private fun defaults(kind: JsonUIPressKind, animate: Boolean, animation: JsonUIPressAnimation = custom) {
        when (kind) {
            JsonUIPressKind.Button -> {
                Configuration.Button.pressAnimate = animate
                Configuration.Button.pressAnimation = animation
            }
            JsonUIPressKind.View -> {
                Configuration.View.pressAnimate = animate
                Configuration.View.pressAnimation = animation
            }
        }
    }

    private fun shown(animate: Boolean?, animation: JsonUIPressAnimation?, kind: JsonUIPressKind): String {
        val motion = JsonUIPress.resolve(animate, animation, kind) ?: return "-"
        val p = motion(JsonUIPressPhase.Pressed)
        val r = motion(JsonUIPressPhase.Released)
        assertEquals("released is at rest", 1f, r.scale)
        assertEquals("released is at rest", 1f, r.backgroundOpacity)
        return "${p.scale}/${p.backgroundOpacity}/${p.durationMillis}"
    }

    private val scale = JsonUIPressAnimation.Scale()
    private val none = JsonUIPressAnimation.None
    private val wobble = JsonUIPressAnimation.Named("wobble")
    private val missing = JsonUIPressAnimation.Named("not-registered")

    /** The table for one kind: (animate, animation) → shown, with the default animate [on]. */
    private fun table(kind: JsonUIPressKind, on: Boolean) {
        defaults(kind, on)
        val dflt = "0.9/0.5/200"
        val rows = listOf(
            // 1. animate false: nothing, whatever animation says
            Triple(false, null, "-"), Triple(false, scale, "-"), Triple(false, wobble, "-"),
            // 2. animate true: the animation, else the default animation; "none" is nothing
            Triple(true, null, dflt), Triple(true, scale, "0.95/0.8/100"), Triple(true, none, "-"),
            Triple(true, wobble, "1.1/0.6/50"), Triple(true, missing, dflt),
            // 3. animation without animate: as true
            Triple(null, scale, "0.95/0.8/100"), Triple(null, none, "-"), Triple(null, wobble, "1.1/0.6/50"),
            Triple(null, missing, dflt),
            // 4. neither: the defaults
            Triple(null, null, if (on) dflt else "-"),
        )
        val got = rows.map { (a, an, _) -> shown(a, an, kind) }
        assertEquals("$kind, default animate $on", rows.map { it.third }, got)
    }

    @Test fun buttonWithTheDefaultOff() = table(JsonUIPressKind.Button, false)
    @Test fun buttonWithTheDefaultOn() = table(JsonUIPressKind.Button, true)
    @Test fun viewWithTheDefaultOff() = table(JsonUIPressKind.View, false)
    @Test fun viewWithTheDefaultOn() = table(JsonUIPressKind.View, true)

    @Test
    fun theKindsReadTheirOwnDefaults() {
        defaults(JsonUIPressKind.Button, true)
        defaults(JsonUIPressKind.View, false)
        assertEquals("0.9/0.5/200", shown(null, null, JsonUIPressKind.Button))
        assertEquals("-", shown(null, null, JsonUIPressKind.View))
    }

    @Test
    fun theLibraryDefaultsAreTodaysLook() {
        tearDown()
        assertFalse(Configuration.Button.pressAnimate)
        assertFalse(Configuration.View.pressAnimate)
        assertEquals(JsonUIPressAnimation.Scale(0.95f, 0.8f, 100), Configuration.Button.pressAnimation)
        assertNull(JsonUIPress.resolve(null, null, JsonUIPressKind.Button))
        assertNull(JsonUIPress.resolve(null, null, JsonUIPressKind.View))
    }

    @Test
    fun aDefaultNamingAMissingMotionFallsBackToTheBuiltInScale() {
        defaults(JsonUIPressKind.Button, true, missing)
        assertEquals("0.95/0.8/100", shown(null, null, JsonUIPressKind.Button))
        assertEquals("0.95/0.8/100", shown(null, JsonUIPressAnimation.Named("other"), JsonUIPressKind.Button))
    }

    @Test
    fun builtInNamesCannotBeRegistered() {
        assertFalse(Configuration.registerPressAnimation("scale") { JsonUIPressFrame() })
        assertFalse(Configuration.registerPressAnimation("none") { JsonUIPressFrame() })
        assertFalse(Configuration.registerPressAnimation(" ") { JsonUIPressFrame() })
        assertTrue(Configuration.registerPressAnimation("mine") { phase ->
            if (phase == JsonUIPressPhase.Pressed) JsonUIPressFrame(0.5f) else JsonUIPressFrame()
        })
        assertEquals("0.5/1.0/100", shown(true, JsonUIPressAnimation.Named("mine"), JsonUIPressKind.View))
    }

    @Test
    fun theAttributeAsWritten() {
        fun p(json: String) = JsonUIPress.parse(JsonParser.parseString(json))
        assertEquals(JsonUIPressAnimation.Scale(), p("\"scale\""))
        assertEquals(JsonUIPressAnimation.None, p("\"none\""))
        assertEquals(JsonUIPressAnimation.Named("wobble"), p("\"wobble\""))
        assertEquals(JsonUIPressAnimation.Scale(0.9f, 0.5f, 250), p("""{"type":"scale","scale":0.9,"opacity":0.5,"duration":250}"""))
        assertEquals(JsonUIPressAnimation.Scale(0.95f, 0.6f, 100), p("""{"type":"scale","opacity":0.6}"""))
        assertEquals(JsonUIPressAnimation.None, p("""{"type":"none"}"""))
        // out of range is held to the range; no type, or an unknown one, is absent
        assertEquals(JsonUIPressAnimation.Scale(0.5f, 1f, 1000), p("""{"type":"scale","scale":0.1,"opacity":3,"duration":5000}"""))
        assertNull(p("""{"scale":0.9}"""))
        assertNull(p("""{"type":"spin"}"""))
        assertNull(p("\"\""))
        // a binding is not read (the validator names it), not a name that is missing
        assertNull(p("\"@{motion}\""))
        assertNull(JsonUIPress.parse("@{motion}" as Any))
        assertNull(JsonUIPress.parse(null as com.google.gson.JsonElement?))
        // as the generated attributes hold it
        assertEquals(JsonUIPressAnimation.Named("wobble"), JsonUIPress.parse("wobble" as Any))
        assertEquals(JsonUIPressAnimation.Scale(0.9f, 0.8f, 300),
            JsonUIPress.parse(mapOf("type" to "scale", "scale" to 0.9, "duration" to 300.0) as Any))
        assertNull(JsonUIPress.parse(42 as Any))
        assertNull(JsonUIPress.parse(null as Any?))
    }
}
