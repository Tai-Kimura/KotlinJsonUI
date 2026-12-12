package com.kotlinjsonui.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * The value of a date SelectBox is fixed by datePickerMode on every platform —
 * date "yyyy-MM-dd", time "HH:mm", dateAndTime "yyyy-MM-dd HH:mm", Locale.ROOT,
 * 24-hour — apart from dateFormat, which shapes the label only; a value is read
 * with the fixed pattern first, then the label's pattern. DateSelectBox does
 * this through [DateFormats.value] and [DateFormats.parseValue] →
 * [DateFormats.parseDisplay]; this holds those to the shared cases.
 *
 * src/test/resources/select_box_date_value_vectors.json is jsonui-cli
 * shared/core/select_box_date_value_vectors.json byte for byte, the same copy
 * SwiftJsonUI tests against.
 */
class SelectBoxDateValueVectorsTest {
    private val vector: JsonObject = JsonParser.parseString(
        File("src/test/resources/select_box_date_value_vectors.json").readText()
    ).asJsonObject

    private val patterns: Map<String, String> =
        vector.getAsJsonObject("patterns").entrySet().associate { it.key to it.value.asString }

    /** The value patterns DateSelectBox writes with, by mode (its valuePattern). */
    private val selectBoxPatterns = mapOf(
        "date" to "yyyy-MM-dd",
        "time" to "HH:mm",
        "dateAndTime" to "yyyy-MM-dd HH:mm",
    )

    private val fields = listOf(Calendar.YEAR, Calendar.MONTH, Calendar.DAY_OF_MONTH, Calendar.HOUR_OF_DAY, Calendar.MINUTE)
    private val fieldNames = listOf("year", "month", "day", "hour", "minute")

    private fun stringOrNull(o: JsonObject, key: String): String? =
        o.get(key)?.takeUnless { it.isJsonNull }?.asString

    /** Local wall-clock fields [year, month, day, hour, minute] as a Date. */
    private fun dateOf(parts: JsonArray) = Calendar.getInstance().apply {
        clear()
        set(parts[0].asInt, parts[1].asInt - 1, parts[2].asInt, parts[3].asInt, parts[4].asInt)
    }.time

    private fun partsOf(date: java.util.Date): List<Int> {
        val c = Calendar.getInstance().apply { time = date }
        return fields.map { if (it == Calendar.MONTH) c.get(it) + 1 else c.get(it) }
    }

    /** Every case under the given app language, device locale and zone. */
    private fun failures(app: Locale, device: Locale, zone: TimeZone): List<String> {
        val savedLocale = Locale.getDefault()
        val savedZone = TimeZone.getDefault()
        val failures = mutableListOf<String>()
        try {
            Locale.setDefault(device)
            TimeZone.setDefault(zone)
            for (element in vector.getAsJsonArray("format")) {
                val case = element.asJsonObject
                val mode = case.get("mode").asString
                val got = DateFormats.value(patterns.getValue(mode)).format(dateOf(case.getAsJsonArray("parts")))
                if (got != case.get("value").asString) failures += "format $case: got $got"
            }
            for (element in vector.getAsJsonArray("parse")) {
                val case = element.asJsonObject
                val mode = case.get("mode").asString
                val text = case.get("text").asString
                val display = stringOrNull(case, "dateStringFormat")
                // DateSelectBox's read: the value pattern, then the label's.
                val date = DateFormats.parseValue(text, patterns.getValue(mode))
                    ?: display?.let { DateFormats.parseDisplay(text, it, app, device) }
                val expected = case.get("parts")?.takeUnless { it.isJsonNull }?.asJsonArray
                if (expected == null) {
                    if (date != null) failures += "parse $case: read $date, expected nothing"
                    continue
                }
                if (date == null) {
                    failures += "parse $case: did not read"
                    continue
                }
                val got = partsOf(date)
                val compared = vector.getAsJsonObject("compare").getAsJsonArray(mode).map { it.asString }
                for (name in compared) {
                    val i = fieldNames.indexOf(name)
                    if (got[i] != expected[i].asInt) failures += "parse $case: $name ${got[i]}"
                }
            }
        } finally {
            Locale.setDefault(savedLocale)
            TimeZone.setDefault(savedZone)
        }
        return failures.map { "[app $app, device $device, ${zone.id}] $it" }
    }

    @Test
    fun theVectorNamesThePatternsDateSelectBoxWrites() {
        assertEquals(selectBoxPatterns, patterns)
        assertTrue("format cases", vector.getAsJsonArray("format").size() >= 7)
        assertTrue("parse cases", vector.getAsJsonArray("parse").size() >= 9)
    }

    @Test
    fun everyCaseInJapanese() {
        val failures = failures(Locale.JAPAN, Locale.JAPAN, TimeZone.getTimeZone("Asia/Tokyo"))
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun everyCaseInEnglish() {
        val failures = failures(Locale.US, Locale.US, TimeZone.getTimeZone("America/Los_Angeles"))
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** A 12-hour clock and other digits on the device do not reach the value. */
    @Test
    fun everyCaseWithA12HourDeviceAndOtherDigits() {
        val failures = failures(
            Locale.US,
            Locale.forLanguageTag("ar-EG-u-nu-arab"),
            TimeZone.getTimeZone("Australia/Adelaide"),
        ) + failures(Locale.forLanguageTag("en-AU"), Locale.forLanguageTag("hi-IN-u-nu-deva"), TimeZone.getTimeZone("UTC"))
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
