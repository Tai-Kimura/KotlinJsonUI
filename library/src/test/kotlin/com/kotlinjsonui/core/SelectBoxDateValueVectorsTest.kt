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
 * this through [DateSelectBoxValue] — [DateFormats.value] with its pattern,
 * selectedDate read by readValue and minimumDate / maximumDate by readBound
 * (parseValue → parseDisplay) — and this holds each to its shared cases:
 * format, parse and bounds; and a time field's bounds in effect, timeRange and
 * clampTime, to timeBounds.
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

    private val modes = listOf("date", "time", "dateAndTime")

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

    /** The rows of [section] read with [read]; a row with no parts must not read. */
    private fun readCases(
        section: String,
        app: Locale,
        device: Locale,
        read: (text: String, mode: String, display: String?) -> java.util.Date?,
    ): List<String> {
        val failures = mutableListOf<String>()
        for (element in vector.getAsJsonArray(section)) {
            val case = element.asJsonObject
            val mode = case.get("mode").asString
            val date = read(case.get("text").asString, mode, stringOrNull(case, "dateStringFormat"))
            val expected = case.get("parts")?.takeUnless { it.isJsonNull }?.asJsonArray
            if (expected == null) {
                if (date != null) failures += "$section $case: read $date, expected nothing"
                continue
            }
            if (date == null) {
                failures += "$section $case: did not read"
                continue
            }
            val got = partsOf(date)
            val compared = vector.getAsJsonObject("compare").getAsJsonArray(mode).map { it.asString }
            for (name in compared) {
                val i = fieldNames.indexOf(name)
                if (got[i] != expected[i].asInt) failures += "$section $case: $name ${got[i]}"
            }
        }
        return failures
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
                val got = DateFormats.value(DateSelectBoxValue.pattern(mode)).format(dateOf(case.getAsJsonArray("parts")))
                if (got != case.get("value").asString) failures += "format $case: got $got"
            }
            failures += readCases("parse", app, device) { text, mode, display ->
                DateSelectBoxValue.readValue(text, mode, display, app, device)
            }
            failures += readCases("bounds", app, device) { text, mode, display ->
                DateSelectBoxValue.readBound(text, mode, display, app, device)
            }
            // timeBounds: the range in effect and where a pick lands; the
            // reported value is the landed time in the value's pattern.
            for (element in vector.getAsJsonArray("timeBounds")) {
                val case = element.asJsonObject
                val range = DateSelectBoxValue.timeRange(
                    stringOrNull(case, "minimumDate"), stringOrNull(case, "maximumDate"), null, app, device
                )
                val (pickHour, pickMinute) = case.get("pick").asString.split(":").map { it.toInt() }
                val (hour, minute) = DateSelectBoxValue.clampTime(pickHour, pickMinute, range)
                val landed = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                }.time
                val got = DateFormats.value(DateSelectBoxValue.pattern("time")).format(landed)
                if (got != case.get("value").asString) failures += "timeBounds $case: got $got"
            }
        } finally {
            Locale.setDefault(savedLocale)
            TimeZone.setDefault(savedZone)
        }
        return failures.map { "[app $app, device $device, ${zone.id}] $it" }
    }

    @Test
    fun theVectorNamesThePatternsDateSelectBoxWrites() {
        assertEquals(patterns.keys, modes.toSet())
        for (mode in modes) assertEquals(mode, patterns.getValue(mode), DateSelectBoxValue.pattern(mode))
        // countDown, and a mode the layout leaves out, write a date.
        assertEquals("yyyy-MM-dd", DateSelectBoxValue.pattern("countDown"))
        assertTrue("format cases", vector.getAsJsonArray("format").size() >= 7)
        assertTrue("parse cases", vector.getAsJsonArray("parse").size() >= 9)
        assertTrue("bounds cases", vector.getAsJsonArray("bounds").size() >= 9)
        assertTrue("timeBounds cases", vector.getAsJsonArray("timeBounds").size() >= 8)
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
