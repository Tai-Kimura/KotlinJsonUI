package com.kotlinjsonui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

/**
 * The date wheels list only the months and days inside minimumDate / maximumDate (ticket
 * kjui-date-wheels-rows-not-narrowed-to-minimum-maximum).
 *
 * Up to 2.69.1 the bounds narrowed the years alone: in the first and the last year every month and day could be
 * scrolled to, and Confirm moved the day to the nearer end. Now a year or a month that leaves the month or the day
 * outside its rows moves it to the nearer end at once, on the wheel; the move by itself reports nothing, and the one
 * report of the wheel the user moved carries it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h1200dp")
class DateWheelRowsTest {

    @get:Rule
    val rule = createComposeRule()

    private val min = day(2024, 3, 10)
    private val max = day(2026, 10, 20)

    private fun day(y: Int, m: Int, d: Int, h: Int = 12, minute: Int = 0): Calendar =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, minute) }

    private fun open(value: Calendar, lo: Calendar? = min, hi: Calendar? = max): MutableList<String> {
        val got = mutableListOf<String>()
        rule.setContent {
            DateWheelPicker(selectedDate = value, onDateSelected = { y, m, d -> got += "$y-${m + 1}-$d" },
                minDate = lo, maxDate = hi, dateFormat = "yyyy-MM-dd")
        }
        rule.waitForIdle()
        return got
    }

    private fun wheel(n: Int): SemanticsNodeInteraction = rule.onAllNodes(hasScrollAction())[n]

    private fun toTop(n: Int) {
        repeat(14) { wheel(n).performTouchInput { swipeDown(durationMillis = 100) } }
        rule.waitForIdle()
    }

    private fun toBottom(n: Int) {
        repeat(14) { wheel(n).performTouchInput { swipeUp(durationMillis = 100) } }
        rule.waitForIdle()
    }

    private fun tap(tag: String) {
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private fun between(prefix: String, n: Int, values: Iterable<Int>): Int {
        val box = wheel(n).fetchSemanticsNode().boundsInRoot
        val hits = values.filter { v ->
            val nodes = rule.onAllNodesWithTag("${prefix}_$v").fetchSemanticsNodes()
            nodes.isNotEmpty() && kotlin.math.abs(nodes[0].boundsInRoot.center.y - box.center.y) <= 1f
        }
        assertEquals("one row of $prefix between the lines", 1, hits.size)
        return hits[0]
    }

    /** "year-month-day" the three wheels show. */
    private fun shown(): String = listOf(between("kjui_x7q_year", 0, 1900..2200),
        between("kjui_x7q_month", 1, 0..11) + 1, between("kjui_x7q_day", 2, 1..31)).joinToString("-")

    // --- the rows ---

    @Test
    fun theLastYearEndsOnTheMaximumsMonthAndThatMonthOnItsDay() {
        val got = open(day(2026, 8, 5))
        toBottom(1)
        assertEquals("2026-10-5", got.last())
        toBottom(2)
        assertEquals("2026-10-20", got.last())
        assertEquals("2026-10-20", shown())
        toTop(1)
        assertEquals("the year's first month is a month like any other", "2026-1-20", got.last())
    }

    @Test
    fun theFirstYearBeginsOnTheMinimumsMonthAndThatMonthOnItsDay() {
        val got = open(day(2024, 5, 25))
        toTop(1)
        assertEquals("2024-3-25", got.last())
        rule.onNodeWithText("Mar").assertExists()   // a narrowed wheel keeps each month's own name
        toTop(2)
        assertEquals("2024-3-10", got.last())
        assertEquals("2024-3-10", shown())
        toBottom(1)
        assertEquals("2024-12-10", got.last())
    }

    @Test
    fun aYearBetweenTheBoundsHasEveryMonthAndDay() {
        val got = open(day(2025, 7, 15))
        toTop(1)
        toTop(2)
        assertEquals("2025-1-1", got.last())
        toBottom(1)
        toBottom(2)
        assertEquals("2025-12-31", got.last())
    }

    @Test
    fun boundsInsideOneMonthLeaveItsDays() {
        val got = open(day(2026, 5, 12), day(2026, 5, 10), day(2026, 5, 14))
        toBottom(0)
        toBottom(1)
        toTop(2)
        assertEquals("2026-5-10", got.last())
        toBottom(2)
        assertEquals("2026-5-14", got.last())
    }

    @Test
    fun aMinimumAfterItsMaximumNarrowsNothing() {
        val got = open(day(2026, 5, 12), day(2026, 10, 1), day(2026, 3, 1))
        toTop(1)
        toBottom(2)
        assertEquals("2026-1-31", got.last())
    }

    // --- a month or a day left outside moves to the nearer end ---

    @Test
    fun theLastYearPullsAMonthAndADayBackToTheMaximumInOneReport() {
        val got = open(day(2025, 12, 31))
        tap("kjui_x7q_year_2026")
        assertEquals(listOf("2026-10-20"), got)
        assertEquals("2026-10-20", shown())
    }

    @Test
    fun theFirstYearPullsAMonthForwardAndKeepsADayThatIsInside() {
        val got = open(day(2025, 1, 15))
        tap("kjui_x7q_year_2024")
        assertEquals(listOf("2024-3-15"), got)
        assertEquals("2024-3-15", shown())
    }

    @Test
    fun aMonthPullsTheDayToTheMinimum() {
        val got = open(day(2024, 4, 2))
        tap("kjui_x7q_month_2")
        assertEquals(listOf("2024-3-10"), got)
        assertEquals("2024-3-10", shown())
    }

    @Test
    fun aShorterMonthPullsTheDayToItsLast() {
        val got = open(day(2025, 1, 31), null, null)
        tap("kjui_x7q_month_1")
        assertEquals(listOf("2025-2-28"), got)
        assertEquals("2025-2-28", shown())
    }

    @Test
    fun aWheelTheUserMovedBeforeReportsNothingWhenItIsPulled() {
        val got = open(day(2025, 11, 29))
        tap("kjui_x7q_day_30")
        tap("kjui_x7q_month_11")
        got.clear()
        tap("kjui_x7q_year_2026")
        assertEquals(listOf("2026-10-20"), got)
        assertEquals("2026-10-20", shown())
    }

    @Test
    fun aPulledWheelStillTurns() {
        val got = open(day(2025, 12, 31))
        tap("kjui_x7q_year_2026")
        tap("kjui_x7q_day_19")
        tap("kjui_x7q_month_8")
        assertEquals(listOf("2026-10-20", "2026-10-19", "2026-9-19"), got)
        tap("kjui_x7q_year_2025")
        assertEquals("2025-9-19", got.last())
        assertEquals("2025-9-19", shown())
    }

    @Test
    fun aWheelStillTurningWhenItsRowsChangeTurnsOnAndReportsWhereItStops() {
        val got = open(day(2025, 12, 2))
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("kjui_x7q_month_10").performClick()   // November: a day fewer
        rule.mainClock.advanceTimeBy(48)
        wheel(2).performTouchInput { swipeUp(durationMillis = 30) }
        val turned = mutableListOf<Int>()
        while (got.isEmpty() && turned.size < 200) {
            rule.mainClock.advanceTimeByFrame()
            turned += 1
        }
        assertEquals("the month stops first, the day still turning", "2025-11-2", got.first())
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(got.last(), shown())
        assertTrue("the day wheel kept its turn: $got", got.last().substringAfterLast("-").toInt() > 2)
    }

    // --- opening ---

    @Test
    fun aValueOutsideOpensOnTheNearerEndAndReportsNothing() {
        assertEquals(emptyList<String>(), open(day(2026, 12, 25)))
        assertEquals("2026-10-20", shown())
    }

    @Test
    fun aValueInsideOpensWhereItIs() {
        assertEquals(emptyList<String>(), open(day(2024, 3, 11)))
        assertEquals("2024-3-11", shown())
    }

    // --- the sheet: only Confirm writes ---

    private fun sheet(value: String, mode: String): MutableList<String> {
        val written = mutableListOf<String>()
        val time = if (mode == "date") "" else " 08:00"
        rule.setContent {
            var v by remember { mutableStateOf(value) }
            DateSelectBox(value = v, onValueChange = { v = it; written += it }, datePickerMode = mode,
                datePickerStyle = "wheels", dateFormat = if (time.isEmpty()) "yyyy-MM-dd" else "yyyy-MM-dd HH:mm",
                minimumDate = "2024-03-10$time", maximumDate = "2026-10-20$time")
        }
        rule.onNodeWithText(value).performClick()
        rule.waitForIdle()
        return written
    }

    private fun press(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    @Test
    fun aPulledDayIsWrittenByConfirmAlone() {
        val written = sheet("2025-12-31", "date")
        tap("kjui_x7q_year_2026")
        assertEquals(emptyList<String>(), written)
        press("kjui_x7q_done")
        assertEquals(listOf("2026-10-20"), written)
    }

    @Test
    fun cancelWritesNothingAfterAPull() {
        val written = sheet("2025-12-31", "date")
        tap("kjui_x7q_year_2026")
        press("kjui_x7q_cancel")
        assertEquals(emptyList<String>(), written)
    }

    @Test
    fun aShorterMonthIsWrittenAsThatMonth() {
        val written = sheet("2025-01-31", "date")
        tap("kjui_x7q_month_1")
        press("kjui_x7q_done")
        assertEquals(listOf("2025-02-28"), written)
    }

    @Test
    fun theDateAndTimeWheelsPullTheDayAndKeepTheTime() {
        val written = sheet("2025-12-31 09:30", "dateAndTime")
        tap("kjui_x7q_year_2026")
        press("kjui_x7q_done")
        assertEquals(listOf("2026-10-20 09:30"), written)
    }
}
