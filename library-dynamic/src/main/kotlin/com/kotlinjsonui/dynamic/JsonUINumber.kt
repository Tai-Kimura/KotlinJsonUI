package com.kotlinjsonui.dynamic

import com.google.gson.JsonElement

/**
 * A number written in a layout, read the one way every JsonUI reader reads it
 * (ticket jui-string-number-attributes-read-as-numbers; the pattern and its
 * accept / reject vectors are shared/core/numeric_string_vectors.json in
 * jsonui-cli).
 *
 * A JSON number is that number. A string is a number only when it is a plain
 * decimal — `^-?[0-9]+(\.[0-9]+)?$`: "2", "1.5", "-3", "007". Everything else
 * is not a number and reads as the attribute being absent: " 2 " (no trimming),
 * "1e3", "NaN", "Infinity", ".5", "1.", "+1", "1.5f", "1,5", "". Until 2.68.0
 * the readers used `toFloatOrNull` / `toDoubleOrNull`, which took all of those,
 * and several readers dropped a numeric string or threw on it (Gson's
 * `asFloat` / `asInt`).
 *
 * A binding (`@{...}`) is not read here: it resolves through the data, as
 * before. Neither is an attribute whose string is a word of its own
 * (`stringIsLiteral` — fontWeight's "500").
 */
object JsonUINumber {
    /** The pattern, as shared/core/numeric_string_vectors.json names it. */
    internal const val PATTERN = "^-?[0-9]+(\\.[0-9]+)?$"
    private val DECIMAL = Regex(PATTERN)

    /** The number a written string is, or null when it is not one. */
    fun parse(s: String): Double? = if (DECIMAL.matches(s)) s.toDouble() else null

    /** A raw layout value — a Number, or a String [parse] reads — or null. */
    fun of(raw: Any?): Double? = when (raw) {
        is Number -> raw.toDouble()
        is String -> parse(raw)
        else -> null
    }

    /**
     * A Gson element that is a number or a numeric string, or null — a
     * binding string, a word, an object or an array are not numbers here.
     */
    fun of(element: JsonElement?): Double? {
        if (element == null || !element.isJsonPrimitive) return null
        val p = element.asJsonPrimitive
        return when {
            p.isNumber -> p.asDouble
            p.isString -> parse(p.asString)
            else -> null
        }
    }

    fun float(element: JsonElement?): Float? = of(element)?.toFloat()

    /** As an Int, as Gson's `asInt` truncates a JSON number ("2.0" and 2.0 -> 2). */
    fun int(element: JsonElement?): Int? = of(element)?.toInt()
}
