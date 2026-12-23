package com.kotlinjsonui.components

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

/**
 * The wheels of DateSelectBox (NumberPicker under TimeWheelPicker / DateWheelPicker) on the JVM.
 *
 * Before 2.68.2 each wheel reported range[1] as soon as it appeared (the stop-scrolling check ran on the first
 * frame and read firstVisibleItemIndex + 1 before the wheel was placed on the value), so the time sheet wrote
 * 1:<interval> and the date sheet the second year, February and the 2nd; the same index + 1 reading could not
 * reach the first row by a swipe. And a cancelled sheet left what the wheels held for the next opening.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimeWheelPickerTest {

    @get:Rule
    val rule = createComposeRule()

    private fun calendarAt(h: Int, m: Int): Calendar =
        Calendar.getInstance().apply { set(2026, Calendar.JUNE, 15, h, m, 0) }

    private fun openTime(h: Int, m: Int, interval: Int = 15): MutableList<String> {
        val calls = mutableListOf<String>()
        rule.setContent {
            TimeWheelPicker(selectedTime = calendarAt(h, m), onTimeSelected = { hh, mm ->
                calls += "%d:%02d".format(hh, mm)
            }, minuteInterval = interval)
        }
        rule.waitForIdle()
        return calls
    }

    /** The wheels in the order they are drawn (hour, minute / year, month, day). */
    private fun wheel(n: Int): SemanticsNodeInteraction = rule.onAllNodes(hasScrollAction())[n]

    private fun swipeToTop(n: Int) {
        repeat(12) { wheel(n).performTouchInput { swipeDown(durationMillis = 100) } }
        rule.waitForIdle()
    }

    private fun swipeToBottom(n: Int) {
        repeat(12) { wheel(n).performTouchInput { swipeUp(durationMillis = 100) } }
        rule.waitForIdle()
    }

    /** The row between the two lines: its middle within 1 px of the wheel's (the fling snapped to it). */
    private fun centeredRow(prefix: String, n: Int, values: Iterable<Int>): Int {
        val box = wheel(n).fetchSemanticsNode().boundsInRoot
        val hits = values.filter { v ->
            val nodes = rule.onAllNodesWithTag("${prefix}_$v").fetchSemanticsNodes()
            nodes.isNotEmpty() && kotlin.math.abs(nodes[0].boundsInRoot.center.y - box.center.y) <= 1f
        }
        assertEquals("one row between the lines", 1, hits.size)
        return hits[0]
    }

    // --- opening reports nothing ---

    @Test
    fun openingAt1800ReportsNothing() = assertEquals(emptyList<String>(), openTime(18, 0))

    @Test
    fun openingAt0230ReportsNothing() = assertEquals(emptyList<String>(), openTime(2, 30))

    @Test
    fun openingAt1145ReportsNothing() = assertEquals(emptyList<String>(), openTime(11, 45))

    @Test
    fun theWheelsOpenOnTheValueTheMinuteOnTheNearestStep() {
        openTime(11, 52)
        rule.onNodeWithTag("kjui_x7q_hour_11").assertExists()
        rule.onNodeWithTag("kjui_x7q_minute_45").assertExists()
    }

    @Test
    fun openingTheDateWheelsReportsNothing() {
        val calls = mutableListOf<String>()
        rule.setContent {
            DateWheelPicker(selectedDate = calendarAt(10, 0), onDateSelected = { y, mo, d ->
                calls += "$y-${mo + 1}-$d"
            }, dateFormat = "yyyy-MM-dd")
        }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), calls)
    }

    // --- either end by a swipe ---

    @Test
    fun theHourWheelReachesZeroAnd23ByASwipe() {
        val calls = openTime(12, 0)
        swipeToTop(0)
        assertEquals("0:00", calls.last())
        assertEquals(0, centeredRow("kjui_x7q_hour", 0, 0..23))
        swipeToBottom(0)
        assertEquals("23:00", calls.last())
        assertEquals(23, centeredRow("kjui_x7q_hour", 0, 0..23))
    }

    @Test
    fun aFlingStopsWithOneRowBetweenTheLinesAndReportsThatRow() {
        val calls = openTime(12, 0)
        for (swipe in 0 until 4) {
            wheel(0).performTouchInput { if (swipe % 2 == 0) swipeUp(durationMillis = 40) else swipeDown(durationMillis = 60) }
            rule.waitForIdle()
            val row = centeredRow("kjui_x7q_hour", 0, 0..23)
            assertEquals("%d:00".format(row), calls.last())
        }
        wheel(1).performTouchInput { swipeUp(durationMillis = 40) }
        rule.waitForIdle()
        val m = centeredRow("kjui_x7q_minute", 1, 0..45 step 15)
        assertEquals(m, calls.last().substringAfter(":").toInt())
    }


    @Test
    fun theMinuteWheelReaches00AndTheLastStepByASwipe() {
        val calls = openTime(12, 30)
        swipeToTop(1)
        assertEquals("12:00", calls.last())
        assertEquals(0, centeredRow("kjui_x7q_minute", 1, 0..45 step 15))
        swipeToBottom(1)
        assertEquals("12:45", calls.last())
        assertEquals(45, centeredRow("kjui_x7q_minute", 1, 0..45 step 15))
    }

    @Test
    fun theDateWheelsReachEitherEndByASwipe() {
        val calls = mutableListOf<String>()
        val min = Calendar.getInstance().apply { set(2020, Calendar.JANUARY, 1) }
        val max = Calendar.getInstance().apply { set(2030, Calendar.DECEMBER, 31) }
        rule.setContent {
            DateWheelPicker(selectedDate = Calendar.getInstance().apply { set(2025, Calendar.JULY, 15) },
                onDateSelected = { y, mo, d -> calls += "$y-${mo + 1}-$d" }, minDate = min, maxDate = max,
                dateFormat = "yyyy-MM-dd")
        }
        rule.waitForIdle()
        swipeToTop(0)
        assertEquals("2020-7-15", calls.last())
        swipeToBottom(0)
        assertEquals("2030-7-15", calls.last())
        swipeToTop(1)
        assertEquals("2030-1-15", calls.last())
        swipeToBottom(1)
        assertEquals("2030-12-15", calls.last())
        swipeToTop(2)
        assertEquals("2030-12-1", calls.last())
        swipeToBottom(2)
        assertEquals("2030-12-31", calls.last())
        assertEquals(31, centeredRow("kjui_x7q_day", 2, 1..31))
    }

    @Test
    fun aTapStillChooses() {
        val calls = openTime(12, 0)
        rule.onNodeWithTag("kjui_x7q_hour_13").performClick()
        rule.waitForIdle()
        assertEquals("13:00", calls.last())
    }

    // --- the sheet: Confirm untouched keeps the value, also after a cancelled sheet ---

    private fun timeBox(value: String, written: MutableList<String>) {
        rule.setContent {
            DateSelectBox(value = value, onValueChange = { written += it }, datePickerMode = "time",
                datePickerStyle = "wheels", dateFormat = "HH:mm", minuteInterval = 15)
        }
        rule.waitForIdle()
    }

    @Test
    fun confirmingTheSheetUntouchedKeepsTheValue() {
        val written = mutableListOf<String>()
        timeBox("18:00", written)
        rule.onNodeWithText("18:00").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("kjui_x7q_done").performClick()
        rule.waitForIdle()
        assertEquals(listOf("18:00"), written)
    }

    @Test
    fun aCancelledSheetIsNotKeptForTheNextOpening() {
        val written = mutableListOf<String>()
        timeBox("18:00", written)
        rule.onNodeWithText("18:00").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("kjui_x7q_hour_19").performClick()
        rule.onNodeWithTag("kjui_x7q_cancel").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("18:00")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("kjui_x7q_done").performClick()
        rule.waitForIdle()
        assertEquals(listOf("18:00"), written)
    }
}
