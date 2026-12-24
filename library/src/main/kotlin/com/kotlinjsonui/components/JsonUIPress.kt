package com.kotlinjsonui.components

import android.util.Log
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import com.google.gson.JsonElement
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.core.rememberKjuiReduceMotion

/**
 * How a Button, or a View with onClick, changes while it is pressed: the `animate` and `animation` attributes and
 * the app's defaults (Configuration.Button, Configuration.View).
 *
 * - [Scale]: the node shrinks to [Scale.scale] and its background's opacity is multiplied by [Scale.opacity], over
 *   [Scale.durationMillis] both ways (ease-out). The touch area does not shrink.
 * - [None]: nothing moves or fades.
 * - [Named]: a motion the app registered (Configuration.registerPressAnimation), one registry for Button and
 *   View. A name not registered falls back to the default animation of the node's kind (logged once).
 */
sealed interface JsonUIPressAnimation {
    data class Scale(
        val scale: Float = 0.95f,
        val opacity: Float = 0.8f,
        val durationMillis: Int = 100,
    ) : JsonUIPressAnimation

    data object None : JsonUIPressAnimation

    data class Named(val name: String) : JsonUIPressAnimation
}

/** Whether the node is pressed, for a registered motion. */
enum class JsonUIPressPhase { Released, Pressed }

/**
 * What a registered motion gives for a phase: the size as a multiple, the background's opacity as a multiple of
 * its rest opacity, and how long and along which curve the change to it runs. Reduce motion keeps the size at 1.
 */
data class JsonUIPressFrame(
    val scale: Float = 1f,
    val backgroundOpacity: Float = 1f,
    val durationMillis: Int = 100,
    val easing: Easing = JsonUIPress.EaseOut,
)

/** The node's kind: Button and View take their defaults from different settings. */
enum class JsonUIPressKind { Button, View }

object JsonUIPress {
    /** CSS / SwiftUI ease-out, so the three platforms run the same curve. */
    val EaseOut: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)

    private val builtIn = setOf("scale", "none")
    private val registry = LinkedHashMap<String, (JsonUIPressPhase) -> JsonUIPressFrame>()
    private val warned = HashSet<String>()

    /**
     * Registers [motion] under [name] for `"animation": "<name>"`. A built-in name ("scale", "none") or an empty
     * one is refused (false, logged once); registering a name again replaces it.
     */
    fun register(name: String, motion: (JsonUIPressPhase) -> JsonUIPressFrame): Boolean {
        if (name.isBlank() || name in builtIn) {
            logOnce("refused:$name") { "press animation \"$name\" is a built-in name; not registered" }
            return false
        }
        registry[name] = motion
        return true
    }

    internal fun unregisterAllForTest() {
        registry.clear()
        warned.clear()
    }

    /**
     * The motion a node runs, or null when it does not move or fade (attribute_definitions `animate`, `animation`):
     * 1. animate false: none. 2. animate true: [animation], else the kind's default animation. 3. [animation]
     * without animate: as true. 4. Neither: the kind's defaults. "none" is none even with animate true.
     */
    fun resolve(
        animate: Boolean?,
        animation: JsonUIPressAnimation?,
        kind: JsonUIPressKind,
    ): ((JsonUIPressPhase) -> JsonUIPressFrame)? {
        val (defaultAnimate, defaultAnimation) = when (kind) {
            JsonUIPressKind.Button -> Configuration.Button.pressAnimate to Configuration.Button.pressAnimation
            JsonUIPressKind.View -> Configuration.View.pressAnimate to Configuration.View.pressAnimation
        }
        val moves = animate ?: (animation != null || defaultAnimate)
        if (!moves) return null
        return motionOf(animation ?: defaultAnimation, defaultAnimation)
    }

    private fun motionOf(
        animation: JsonUIPressAnimation,
        fallback: JsonUIPressAnimation,
    ): ((JsonUIPressPhase) -> JsonUIPressFrame)? = when (animation) {
        JsonUIPressAnimation.None -> null
        is JsonUIPressAnimation.Scale -> { phase ->
            if (phase == JsonUIPressPhase.Pressed) {
                JsonUIPressFrame(animation.scale, animation.opacity, animation.durationMillis)
            } else {
                JsonUIPressFrame(1f, 1f, animation.durationMillis)
            }
        }
        is JsonUIPressAnimation.Named -> registry[animation.name] ?: run {
            logOnce("missing:${animation.name}") {
                "press animation \"${animation.name}\" is not registered; the default animation is used"
            }
            // The fallback is the app's default; a default that names a missing motion is the built-in scale.
            if (fallback is JsonUIPressAnimation.Named) motionOf(JsonUIPressAnimation.Scale(), fallback)
            else motionOf(fallback, JsonUIPressAnimation.Scale())
        }
    }

    /**
     * An `animation` attribute as written: "scale", "none" or a registered name, or {type: "scale", scale, opacity,
     * duration}. Null when absent or not one of these (the default is then used). A binding (`@{…}`) is not read —
     * the layout validator names it — and is null too, as the generated code takes it: it is not a name to look up.
     */
    fun parse(element: JsonElement?): JsonUIPressAnimation? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
            return when (val name = element.asString.trim()) {
                "" -> null
                "scale" -> JsonUIPressAnimation.Scale()
                "none" -> JsonUIPressAnimation.None
                else -> if (name.startsWith("@{") && name.endsWith("}")) null else JsonUIPressAnimation.Named(name)
            }
        }
        if (!element.isJsonObject) return null
        val obj = element.asJsonObject
        fun num(key: String): Float? = obj.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat
        return when (obj.get("type")?.takeIf { it.isJsonPrimitive }?.asString) {
            "none" -> JsonUIPressAnimation.None
            "scale" -> {
                val d = JsonUIPressAnimation.Scale()
                JsonUIPressAnimation.Scale(
                    scale = num("scale")?.coerceIn(0.5f, 1.5f) ?: d.scale,
                    opacity = num("opacity")?.coerceIn(0f, 1f) ?: d.opacity,
                    durationMillis = num("duration")?.coerceIn(0f, 1000f)?.toInt() ?: d.durationMillis,
                )
            }
            else -> null
        }
    }

    /**
     * An `animation` value as the generated attributes hold it (ButtonAttributes / ViewAttributes.animation): a
     * String, a Map of the object's keys, or a JsonElement. Null when absent or not an animation.
     */
    fun parse(value: Any?): JsonUIPressAnimation? = when (value) {
        null -> null
        is JsonElement -> parse(value)
        is String -> parse(com.google.gson.JsonPrimitive(value) as JsonElement)
        is Map<*, *> -> parse(com.google.gson.Gson().toJsonTree(value))
        else -> null
    }

    // Once per name and process. Not gated on a debug flag: the library's own BuildConfig.DEBUG is false in the
    // published AAR whatever the app's build, and the once keeps a release log to one line.
    private inline fun logOnce(key: String, message: () -> String) {
        if (warned.add(key)) Log.w("KotlinJsonUI", message())
    }
}

/** The pressed values of one node, animated: its size and its background's opacity, both multiples. */
@Stable
class JsonUIPressValues internal constructor(scale: State<Float>, opacity: State<Float>) {
    val scale: Float by scale
    val opacity: Float by opacity
}

/**
 * The press values of the node whose clicks go through [source], for [motion] (JsonUIPress.resolve); null when the
 * node does not move. With reduce motion on (Android: remove animations) the size stays 1 and the opacity changes.
 */
@Composable
fun rememberJsonUIPress(
    source: InteractionSource,
    motion: ((JsonUIPressPhase) -> JsonUIPressFrame)?,
): JsonUIPressValues? {
    if (motion == null) return null
    val pressed by source.collectIsPressedAsState()
    val reduce = rememberKjuiReduceMotion()
    val frame = motion(if (pressed) JsonUIPressPhase.Pressed else JsonUIPressPhase.Released)
    val spec = tween<Float>(durationMillis = frame.durationMillis.coerceAtLeast(0), easing = frame.easing)
    val scale = animateFloatAsState(if (reduce) 1f else frame.scale, spec, label = "jsonUIPressScale")
    val opacity = animateFloatAsState(frame.backgroundOpacity, spec, label = "jsonUIPressOpacity")
    return JsonUIPressValues(scale, opacity)
}

/** The shrink: a graphics layer scaled by [press] (nothing when it is null). */
fun Modifier.jsonUIPressScale(press: JsonUIPressValues?): Modifier =
    if (press == null) this else graphicsLayer {
        scaleX = press.scale
        scaleY = press.scale
    }

/**
 * [color] with its alpha multiplied by the pressed opacity, held to 0..1 (a registered motion or a Scale made in
 * code can give more than 1); unspecified colours and a null [press] as they are.
 */
fun jsonUIPressedColor(color: Color, press: JsonUIPressValues?): Color =
    if (press == null || !color.isSpecified) color
    else color.copy(alpha = (color.alpha * press.opacity).coerceIn(0f, 1f))
