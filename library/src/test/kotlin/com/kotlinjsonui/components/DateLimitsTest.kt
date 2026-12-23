package com.kotlinjsonui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/**
 * minimumDate / maximumDate by the day (ticket kjui-date-selectbox-calendar-ignores-maximum-date-within-the-year).
 *
 * Up to 2.68.2 the calendar used the bounds for its year list only and the date wheels wrote any day, so a day after
 * maximumDate (or before minimumDate) in the boundary year could be confirmed. Now the calendar offers only the days
 * in the bounds (SelectableDates, the device's local day) and opens on the nearer end for a value outside them; the
 * date wheels and the date-and-time wheels write a day outside as the nearer end (the time as it is). The day must
 * not move with the device's time zone.
 */
@RunWith(RobolectricTestRunner::class)
// A tall window: the date-and-time sheet puts the time wheels below the date wheels, past the default height.
@Config(sdk = [35], qualifiers = "w400dp-h1200dp")
class DateLimitsTest {

    @get:Rule
    val rule = createComposeRule()

    private val zone: TimeZone = TimeZone.getDefault()

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private fun day(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Calendar =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }

    /** A day cell of the material3 calendar, by its full date text. */
    private fun cell(text: String): SemanticsNodeInteraction = rule.onNodeWithText(text, substring = true)

    private fun openCalendar(open: Calendar, min: Calendar?, max: Calendar?): MutableList<String> {
        val got = mutableListOf<String>()
        rule.setContent {
            DateCalendarPicker(selectedDate = open, onDateSelected = { y, m, d -> got += "%d-%02d-%02d".format(y, m + 1, d) },
                minDate = min, maxDate = max, dateFormat = "yyyy-MM-dd")
        }
        rule.waitForIdle()
        return got
    }

    private fun confirm() {
        // by its click action: below the calendar the button can lie outside the test's window
        rule.onNodeWithTag("kjui_x7q_done").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    // --- the calendar (①) ---

    private fun maximumIsToday() {
        val got = openCalendar(day(2026, 12, 20), null, day(2026, 12, 23))
        cell("Thursday, December 24, 2026").assertIsNotEnabled()
        cell("Thursday, December 31, 2026").assertIsNotEnabled()
        cell("Thursday, December 24, 2026").performClick()
        confirm()
        assertEquals("a day after the maximum is not chosen", listOf("2026-12-20"), got)
        cell("Wednesday, December 23, 2026").assertIsEnabled().performClick()
        confirm()
        assertEquals("2026-12-23", got.last())
    }

    @Test
    fun theCalendarOffersNoDayAfterTheMaximum() = maximumIsToday()

    @Test
    fun theCalendarOffersNoDayBeforeTheMinimum() {
        val got = openCalendar(day(2026, 12, 20), day(2026, 12, 10), null)
        cell("Wednesday, December 9, 2026").assertIsNotEnabled()
        cell("Tuesday, December 1, 2026").assertIsNotEnabled()
        cell("Thursday, December 10, 2026").assertIsEnabled().performClick()
        confirm()
        assertEquals(listOf("2026-12-10"), got)
    }

    @Test
    fun aRangeOverTheNewYearOffersItsDaysOnBothSides() {
        openCalendar(day(2026, 12, 31), day(2026, 12, 30), day(2027, 1, 2))
        cell("Tuesday, December 29, 2026").assertIsNotEnabled()
        cell("Wednesday, December 30, 2026").assertIsEnabled()
        cell("Thursday, December 31, 2026").assertIsEnabled()
    }

    @Test
    fun aRangeOverTheNewYearOffersJanuaryUpToTheMaximum() {
        openCalendar(day(2027, 1, 1), day(2026, 12, 30), day(2027, 1, 2))
        cell("Friday, January 1, 2027").assertIsEnabled()
        cell("Saturday, January 2, 2027").assertIsEnabled()
        cell("Sunday, January 3, 2027").assertIsNotEnabled()
    }

    @Test
    fun theDayDoesNotMoveEastOfUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        maximumIsToday()
    }

    @Test
    fun theDayDoesNotMoveWestOfUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        maximumIsToday()
    }

    @Test
    fun theBoundsAtTheEdgesOfTheLocalDayDoNotMoveEither() {
        // The bounds at 00:00 and 23:59 local, in a zone ahead of UTC: still those days.
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        openCalendar(day(2026, 12, 20), day(2026, 12, 10, 0, 0), day(2026, 12, 23, 23, 59))
        cell("Thursday, December 10, 2026").assertIsEnabled()
        cell("Wednesday, December 9, 2026").assertIsNotEnabled()
        cell("Wednesday, December 23, 2026").assertIsEnabled()
        cell("Thursday, December 24, 2026").assertIsNotEnabled()
    }

    // --- through DateSelectBox: what is written, and where the next opening starts ---

    private fun box(initial: String, mode: String, style: String, format: String, max: String,
                    written: MutableList<String>) {
        rule.setContent {
            var value by remember { mutableStateOf(initial) }
            DateSelectBox(value = value, onValueChange = { value = it; written += it }, datePickerMode = mode,
                datePickerStyle = style, dateFormat = format, maximumDate = max)
        }
        rule.waitForIdle()
    }

    private fun openBox(shown: String) {
        rule.onNodeWithText(shown).performClick()
        rule.waitForIdle()
    }

    @Test
    fun aValueAfterTheMaximumOpensTheCalendarOnTheMaximumAndConfirmWritesIt() {
        val written = mutableListOf<String>()
        box("2027-01-10", "date", "compact", "yyyy-MM-dd", "2026-12-23", written)
        openBox("2027-01-10")
        assertTrue(rule.onAllNodesWithContentDescription("Current selection: Wednesday, December 23, 2026")
            .fetchSemanticsNodes().isNotEmpty())
        confirm()
        assertEquals(listOf("2026-12-23"), written)
        // the next opening starts on the value written
        openBox("2026-12-23")
        assertTrue(rule.onAllNodesWithContentDescription("Current selection: Wednesday, December 23, 2026")
            .fetchSemanticsNodes().isNotEmpty())
    }

    /** The wheel row between the two lines (TimeWheelPickerTest's measure). */
    private fun centered(prefix: String, n: Int, values: Iterable<Int>): Int {
        val box = rule.onAllNodes(hasScrollAction())[n].fetchSemanticsNode().boundsInRoot
        val hits = values.filter { v ->
            val nodes = rule.onAllNodesWithTag("${prefix}_$v").fetchSemanticsNodes()
            nodes.isNotEmpty() && kotlin.math.abs(nodes[0].boundsInRoot.center.y - box.center.y) <= 1f
        }
        assertEquals(1, hits.size)
        return hits[0]
    }

    @Test
    fun theDateWheelsWriteADayAfterTheMaximumAsTheMaximum() {
        val written = mutableListOf<String>()
        box("2026-12-20", "date", "wheels", "yyyy-MM-dd", "2026-12-23", written)
        openBox("2026-12-20")
        repeat(6) { rule.onAllNodes(hasScrollAction())[2].performTouchInput { swipeUp(durationMillis = 100) } }
        rule.waitForIdle()
        confirm()
        assertEquals(listOf("2026-12-23"), written)
        openBox("2026-12-23")
        assertEquals(23, centered("kjui_x7q_day", 2, 1..31))
        assertEquals(11, centered("kjui_x7q_month", 1, 0..11))
    }

    @Test
    fun theDateAndTimeWheelsMoveTheDayAndKeepTheTime() {
        val written = mutableListOf<String>()
        box("2026-12-20 18:30", "dateAndTime", "wheels", "yyyy-MM-dd HH:mm", "2026-12-23 09:00", written)
        openBox("2026-12-20 18:30")
        repeat(6) { rule.onAllNodes(hasScrollAction())[2].performTouchInput { swipeUp(durationMillis = 100) } }
        rule.waitForIdle()
        confirm()
        assertEquals(listOf("2026-12-23 18:30"), written)
        openBox("2026-12-23 18:30")
        assertEquals(23, centered("kjui_x7q_day", 2, 1..31))
        assertEquals(18, centered("kjui_x7q_hour", 3, 0..23))
    }

    @Test
    fun aDayInsideTheBoundsIsWrittenAsItIs() {
        val written = mutableListOf<String>()
        box("2026-12-20", "date", "wheels", "yyyy-MM-dd", "2026-12-23", written)
        openBox("2026-12-20")
        rule.onNodeWithTag("kjui_x7q_day_22").performClick()
        rule.waitForIdle()
        confirm()
        assertEquals(listOf("2026-12-22"), written)
    }

    // --- the rule itself ---

    @Test
    fun aMinimumAfterItsMaximumAppliesNoBound() {
        assertTrue(PickerDayRange.contains(2026, 0, 1, day(2026, 12, 23), day(2026, 12, 1)))
        assertEquals(Triple(2026, 0, 1), PickerDayRange.clamp(2026, 0, 1, day(2026, 12, 23), day(2026, 12, 1)))
        assertEquals(Triple(2026, 11, 23), PickerDayRange.clamp(2027, 0, 5, null, day(2026, 12, 23)))
        assertEquals(Triple(2026, 11, 10), PickerDayRange.clamp(2026, 11, 9, day(2026, 12, 10), null))
    }
}
