package com.kotlinjsonui.dynamic.helpers

import com.kotlinjsonui.dynamic.JsonUINumber
import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.google.gson.JsonObject
import androidx.compose.ui.unit.TextUnit
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.core.FontSpec
import com.kotlinjsonui.core.ResolvedFont
import com.kotlinjsonui.dynamic.DataBindingContext
import com.kotlinjsonui.dynamic.ResourceCache
import com.kotlinjsonui.dynamic.UnresolvedResource

/**
 * Runtime equivalent of resource_resolver.rb in kjui_tools.
 * Resolves text, colors, and drawables from JSON with binding + resource support.
 */
object ResourceResolver {

    /**
     * process_text equivalent: resolve text from JSON with binding + string resource support.
     *
     * Resolution order:
     *   1. Binding: @{prop} → data map value (toString)
     *   2. Binding with default: @{prop ?? "default"} → data map or default
     *   3. String resource: key name → ResourceCache.resolveString
     *   4. Literal string
     */
    fun resolveText(
        json: JsonObject,
        key: String,
        data: Map<String, Any>,
        context: Context?
    ): String {
        val raw = json.get(key)?.asString ?: return ""
        return resolveTextValue(raw, data, context)
    }

    /**
     * Resolve a raw text value (not from JSON, but a standalone string).
     */
    fun resolveTextValue(
        value: String,
        data: Map<String, Any>,
        context: Context?
    ): String {
        // Binding expression
        if (value.contains("@{")) {
            return processDataBinding(value, data, context)
        }

        // String resource resolution
        if (context != null) {
            return ResourceCache.resolveString(value, context)
        }

        return value
    }

    /**
     * process_color equivalent: resolve color from JSON key.
     * Delegates to ColorParser.parseColorWithBinding.
     */
    fun resolveColor(
        json: JsonObject,
        key: String,
        data: Map<String, Any>,
        context: Context?
    ): androidx.compose.ui.graphics.Color? {
        return ColorParser.parseColorWithBinding(json, key, data, context)
    }

    /**
     * Resolve color from a raw string value.
     */
    fun resolveColorValue(
        value: String?,
        data: Map<String, Any>,
        context: Context?
    ): androidx.compose.ui.graphics.Color? {
        return ColorParser.parseColorStringWithBinding(value, data, context)
    }

    /**
     * The drawable NAME a value means: a binding — canonical whole-value
     * string resolution (flat-first, dot paths, `?? default`) — resolves
     * first; an unresolved binding, or no value, is null. [resolveDrawable]
     * looks up this name, and CircleImage checks this name for a URL.
     */
    /**
     * The drawable named *name* in the current colour mode: the mode's own
     * picture `<name>__<mode>` if the app carries one, else `<name>`; 0 when
     * neither. Every Dynamic image lookup by name comes here.
     */
    fun drawableIdNamed(name: String, context: Context): Int {
        val res = context.resources
        val modeResId = res.getIdentifier("${name}__${modeSuffix(Configuration.currentThemeMode)}", "drawable", context.packageName)
        return if (modeResId != 0) modeResId else res.getIdentifier(name, "drawable", context.packageName)
    }

    /** A mode as jui build spells it in a drawable's name: `[a-z0-9_]`. */
    internal fun modeSuffix(mode: String): String = mode.lowercase().replace(Regex("[^a-z0-9_]"), "_")

    internal fun drawableName(value: String?, data: Map<String, Any>): String? {
        if (value == null) return null
        return if (value.startsWith("@{") && value.endsWith("}")) {
            DataBindingContext.resolveString(value, data)
        } else {
            value
        }
    }

    /**
     * process_drawable equivalent: resolve drawable resource ID.
     *
     * Resolution order:
     *   1. Static resource name → context.resources.getIdentifier (R.drawable.xxx)
     *   2. Binding: @{prop} → data map value (String → getIdentifier)
     *   3. 0 if not found
     */
    fun resolveDrawable(
        value: String?,
        data: Map<String, Any>,
        context: Context
    ): Int {
        val resolved = drawableName(value, data) ?: return 0

        // A colour mode's own picture first: jui build writes
        // `<name>.<mode>.svg` as the drawable `<name>__<mode>` (the mode
        // spelled as a resource name). The mode is the library's label,
        // which the generated ColorManager sets; it is state, so a composable
        // that resolves here draws again when the mode changes. A name with
        // no picture for the mode is drawn as it always was.
        val resId = drawableIdNamed(resolved, context)
        // 0 still comes back — the caller's behaviour and the consumer's
        // rendering are unchanged. It just stops being silent in a debuggable
        // build: the codegen path spells the same name as R.drawable.<name>
        // and fails to BUILD, so only one of the two paths used to say
        // anything about a name the app does not ship.
        if (resId == 0) UnresolvedResource.report("drawable", resolved, context)
        return resId
    }

    /**
     * Process data binding expressions in text.
     * Replaces @{key} with values from data map.
     * Supports @{key ?? default} for default values.
     * Also resolves string resources via ResourceCache.
     */
    fun processDataBinding(
        text: String,
        data: Map<String, Any>,
        context: Context? = null
    ): String {
        if (!text.contains("@{")) {
            return context?.let { ResourceCache.resolveString(text, it) } ?: text
        }

        // DataBindingContext is the canonical resolver: flat-key-first
        // lookup, dot paths ("profile.name"), bracket array access
        // ("items[0].title"), `?? default` and canonical stringification
        // (integral numbers render without a decimal point). Unresolved
        // occurrences render as empty strings.
        val result = DataBindingContext.processBindings(text, data)

        // Resolve string resources on the result
        return context?.let { ResourceCache.resolveString(result, it) } ?: result
    }

    /**
     * Resolve a boolean value from JSON with binding support.
     * Used for enabled, hidden, etc.
     */
    fun resolveBoolean(
        json: JsonObject,
        key: String,
        data: Map<String, Any>,
        default: Boolean = false
    ): Boolean {
        val element = json.get(key) ?: return default
        if (element.isJsonPrimitive) {
            val p = element.asJsonPrimitive
            if (p.isBoolean) return p.asBoolean
            if (p.isString) {
                val s = p.asString
                if (s.startsWith("@{") && s.endsWith("}")) {
                    // Canonical boolean value context: dot paths, `??`
                    // default, negation (@{!prop}) and bool coercion
                    // (bool / integral number / "true"/"1"/"false"/"0").
                    return DataBindingContext.resolveBoolean(s, data) ?: default
                }
                return s.equals("true", ignoreCase = true)
            }
        }
        return default
    }

    /**
     * Resolve a float value from JSON with binding support.
     * Used for dimensions, alpha, etc.
     */
    fun resolveFloat(
        json: JsonObject,
        key: String,
        data: Map<String, Any>,
        default: Float? = null
    ): Float? {
        return resolveFloatElement(json.get(key), data, default)
    }

    /**
     * [resolveFloat] over an already-extracted element — array items and the
     * fields of object-shaped attributes (`shadow`, `paddings`) need the same
     * treatment and cannot name a key.
     *
     * EVERY numeric read of a layout value must come through here. A bare
     * `element.asFloat` throws `NumberFormatException` on `"@{expr}"`, and on
     * the dynamic path that is not a compile error but a CRASH: the 3PF
     * re-measurement's android lane died on `@{boundCornerRadius}` and never
     * produced a results file. The codegen side has the same guard in
     * `BoundValue.dp` / `.float` / `.int`.
     *
     * An unresolved binding yields [default] (null unless the caller asks for
     * one) — never an exception, so a value this map does not carry degrades
     * to "attribute absent" instead of taking the screen down.
     */
    fun resolveFloatElement(
        element: com.google.gson.JsonElement?,
        data: Map<String, Any>,
        default: Float? = null
    ): Float? {
        if (element == null || element.isJsonNull) return default
        if (element.isJsonPrimitive) {
            val p = element.asJsonPrimitive
            if (p.isNumber) return p.asFloat
            if (p.isString) {
                val s = p.asString
                if (s.startsWith("@{") && s.endsWith("}")) {
                    // Canonical number value context: dot paths, `??`
                    // default, number-or-numeric-string coercion.
                    return DataBindingContext.resolveNumber(s, data)?.toFloat() ?: default
                }
                // A plain decimal only (JsonUINumber): "1e3", "NaN", " 2 " are
                // not numbers; they read as the attribute being absent.
                return JsonUINumber.parse(s)?.toFloat() ?: default
            }
        }
        return default
    }

    /**
     * Resolve a string value from JSON with binding support.
     * Unlike resolveText, this does NOT do string resource resolution.
     * Used for raw values like visibility, contentMode, etc.
     */
    fun resolveString(
        json: JsonObject,
        key: String,
        data: Map<String, Any>,
        default: String? = null
    ): String? {
        val element = json.get(key) ?: return default
        if (!element.isJsonPrimitive) return default
        val s = element.asString
        if (s.startsWith("@{") && s.endsWith("}")) {
            // Canonical string value context: dot paths, `?? default`,
            // canonical stringification (objects/arrays stay unresolved).
            return DataBindingContext.resolveString(s, data) ?: default
        }
        return s
    }

    // ── Font vocabulary ──────────────────────────────────────────────
    //
    // `font` carries a WEIGHT name (bold / semibold / …) on every component
    // that reads it, and a family name otherwise; `fontFamily` always names a
    // family. Both spellings resolve against the app's `res/font` resources.
    // This lives here rather than in each component because a duplicated
    // vocabulary drifts — the Label copy was the only one for a long time and
    // TextView/TextField silently had none.

    /** Weight spellings shared by every component that reads `font`. */
    val WEIGHT_NAMES: Map<String, FontWeight> = mapOf(
        "thin" to FontWeight.Thin,
        "extralight" to FontWeight.ExtraLight,
        "light" to FontWeight.Light,
        "normal" to FontWeight.Normal,
        "regular" to FontWeight.Normal,
        "medium" to FontWeight.Medium,
        "semibold" to FontWeight.SemiBold,
        "bold" to FontWeight.Bold,
        "extrabold" to FontWeight.ExtraBold,
        "heavy" to FontWeight.ExtraBold,
        "black" to FontWeight.Black
    )

    /**
     * The numeric weights `font_weight_mapping.json`'s css column names,
     * inverted: the SSoT declares `fontWeight` as `["string","number"]` on all
     * three platforms, and the numeric spellings are the css column of the
     * SAME table the string names come from — 600 IS semibold, not a tenth
     * vocabulary (run 6: ios drew 600, android and web dropped it; 49-E routed
     * the fix through the shared table so the implementations cannot diverge).
     * `400`/`700` are the css keywords `normal`/`bold` in numeric form. A
     * number outside the table is unknown → null, and the caller falls back to
     * regular exactly as the table's own comment prescribes for unknown names.
     */
    val NUMERIC_WEIGHTS: Map<Int, FontWeight> = mapOf(
        100 to FontWeight.Thin,
        200 to FontWeight.ExtraLight,
        300 to FontWeight.Light,
        400 to FontWeight.Normal,
        500 to FontWeight.Medium,
        600 to FontWeight.SemiBold,
        700 to FontWeight.Bold,
        900 to FontWeight.Black
    )

    /**
     * The weight a `font` / `fontWeight` / `hintFont` spelling names — by
     * name, or by the numeric css spelling — or null if it is a family.
     */
    fun fontWeightFor(name: String?): FontWeight? =
        name?.let { WEIGHT_NAMES[it.lowercase()] ?: it.trim().toIntOrNull()?.let(NUMERIC_WEIGHTS::get) }

    /** [fontWeightFor] over the raw `string|number` shapes the typed rows carry. */
    fun fontWeightOf(raw: Any?): FontWeight? = when (raw) {
        is Number -> NUMERIC_WEIGHTS[raw.toInt()]
        is String -> fontWeightFor(raw)
        else -> null
    }

    /**
     * The generic families every platform understands. A consumer writing
     * `fontFamily: "serif"` means the platform's serif face, not a font file
     * called `serif` — resolving these against `res/font` finds nothing and
     * silently falls back to the default, which is how a declared `serif`
     * used to render identically to no declaration at all.
     */
    private val GENERIC_FAMILIES: Map<String, FontFamily> = mapOf(
        "sans-serif" to FontFamily.SansSerif,
        "sansserif" to FontFamily.SansSerif,
        "serif" to FontFamily.Serif,
        "monospace" to FontFamily.Monospace,
        "mono" to FontFamily.Monospace,
        "cursive" to FontFamily.Cursive,
        "default" to FontFamily.Default
    )

    /**
     * The platform face a generic family name asks for, or null when the name
     * is not one. Context-free on purpose: this branch must short-circuit
     * before any resource lookup, and being callable without a Context is what
     * lets it be pinned on the JVM.
     */
    fun genericFontFamily(name: String?): FontFamily? {
        if (name.isNullOrBlank()) return null
        return GENERIC_FAMILIES[name.trim().lowercase()]
    }

    /** Resolve a family name: a generic family first, then `res/font`. */
    fun resolveFontResource(name: String?, context: Context): FontFamily? {
        if (name.isNullOrBlank()) return null
        genericFontFamily(name)?.let { return it }
        val resName = name.replace("-", "_").replace(" ", "_").lowercase()
        val resId = context.resources.getIdentifier(resName, "font", context.packageName)
        return if (resId != 0) FontFamily(Font(resId)) else null
    }

    // ── Nested attribute bags ────────────────────────────────────────
    //
    // `hintAttributes` / `labelAttributes` scope a bag of styling to one part
    // of a component. The nested key OUTRANKS the flat spelling
    // (`hintColor` / `hintFont` / `hintFontSize`): a bag scoped to the hint is
    // the more specific statement, which is the ordinary cascade rule and what
    // all four readers do — written into the SSoT on 2026-08-05 after the one
    // converter that had it backwards was found contradicting its own comment.
    //
    // The FLAT spelling stays a literal at the call site so the coverage scans
    // that grep for attribute names keep seeing it.

    /** A nested bag's key as String, or null when absent or another type. */
    fun nestedString(bag: Map<String, Any?>?, key: String): String? = bag?.get(key) as? String

    /** A nested bag's key as Double, or null when absent or another type. */
    fun nestedNumber(bag: Map<String, Any?>?, key: String): Double? =
        // A number, or a string JsonUINumber reads ("1.5"); it took a Number only.
        JsonUINumber.of(bag?.get(key))

    /**
     * The app's font for a Dynamic text, whatever the component declares (the requester's P1, ticket
     * jui-font-provider-not-reached-without-font-attributes-android-web): Configuration.Font.resolve of the
     * family name, weight and size it declares (all null when it declares none), as the generated code calls it.
     * A family the provider leaves null falls to [fallbackFamily] (the `res/font` lookup the component did before);
     * the other null slots are the component's own, as before.
     */
    fun providerFont(
        family: String? = null,
        weight: FontWeight? = null,
        size: TextUnit? = null,
        fallbackFamily: FontFamily? = null,
    ): ResolvedFont {
        val resolved = Configuration.Font.resolve(FontSpec(family = family, weight = weight, size = size, italic = false))
        return if (resolved.family == null && fallbackFamily != null) resolved.copy(family = fallbackFamily) else resolved
    }

    /**
     * The family for a component declaring `fontFamily` and/or `font`:
     * `fontFamily` wins, and `font` contributes only when it is NOT a weight
     * spelling (sjui `textview_converter.rb:146` reads the same order).
     */
    fun resolveFontFamily(fontFamily: String?, font: String?, context: Context): FontFamily? {
        resolveFontResource(fontFamily, context)?.let { return it }
        if (font != null && fontWeightFor(font) == null) {
            return resolveFontResource(font, context)
        }
        return null
    }
}
