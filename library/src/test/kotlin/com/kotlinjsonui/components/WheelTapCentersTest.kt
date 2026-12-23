package com.kotlinjsonui.components

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

/**
 * A tapped wheel row moves between the two lines (ticket kjui-wheel-picker-tap-row-centers).
 *
 * Up to 2.68.3 a tap reported the row at once and left the wheel where it was, so the value was a row off the
 * middle. Now the tap scrolls the row to the middle and the value is reported at the stop, as for a drag: once,
 * and for the row between the lines. Opening still reports nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WheelTapCentersTest {

    @get:Rule
    val rule = createComposeRule()

    private fun at(y: Int, mo: Int, d: Int, h: Int, m: Int): Calendar =
        Calendar.getInstance().apply { clear(); set(y, mo - 1, d, h, m, 0) }

    private fun openTime(h: Int, m: Int): MutableList<String> {
        val calls = mutableListOf<String>()
        rule.setContent {
            TimeWheelPicker(selectedTime = at(2026, 6, 15, h, m), onTimeSelected = { hh, mm ->
                calls += "%d:%02d".format(hh, mm)
            }, minuteInterval = 15)
        }
        rule.waitForIdle()
        return calls
    }

    private fun openDate(d: Int): MutableList<String> {
        val calls = mutableListOf<String>()
        rule.setContent {
            DateWheelPicker(selectedDate = at(2026, 12, d, 10, 0), onDateSelected = { y, mo, dd ->
                calls += "$y-${mo + 1}-$dd"
            }, dateFormat = "yyyy-MM-dd")
        }
        rule.waitForIdle()
        return calls
    }

    private fun tap(tag: String) {
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    /** How far the row's middle is from the wheel's middle, in px (wheels in drawing order). */
    private fun offCenter(tag: String, wheel: Int): Float {
        val box = rule.onAllNodes(hasScrollAction())[wheel].fetchSemanticsNode().boundsInRoot
        val row = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().single().boundsInRoot
        return kotlin.math.abs(row.center.y - box.center.y)
    }

    private fun assertCentered(tag: String, wheel: Int) {
        val off = offCenter(tag, wheel)
        assertTrue("$tag is ${off}px off the middle", off < 0.5f)
    }

    @Test
    fun aTappedHourRowComesBetweenTheLinesAndIsReportedOnce() {
        val calls = openTime(12, 0)
        assertTrue("the row starts off the middle", offCenter("kjui_x7q_hour_13", 0) > 30f)
        tap("kjui_x7q_hour_13")
        assertCentered("kjui_x7q_hour_13", 0)
        assertEquals(listOf("13:00"), calls)
    }

    @Test
    fun aTappedMinuteRowComesBetweenTheLinesAndIsReportedOnce() {
        val calls = openTime(12, 15)
        tap("kjui_x7q_minute_0")
        assertCentered("kjui_x7q_minute_0", 1)
        assertEquals(listOf("12:00"), calls)
    }

    @Test
    fun aTappedDateRowComesBetweenTheLinesAndIsReportedOnce() {
        val calls = openDate(20)
        tap("kjui_x7q_day_21")
        assertCentered("kjui_x7q_day_21", 2)
        assertEquals(listOf("2026-12-21"), calls)
    }

    @Test
    fun theFirstHourComesBetweenTheLinesWhenTappedAndEachTapReportsOnce() {
        val calls = openTime(1, 0)
        tap("kjui_x7q_hour_0")
        assertCentered("kjui_x7q_hour_0", 0)
        assertEquals(listOf("0:00"), calls)
        tap("kjui_x7q_hour_1")
        tap("kjui_x7q_hour_2")
        assertCentered("kjui_x7q_hour_2", 0)
        assertEquals(listOf("0:00", "1:00", "2:00"), calls)
    }

    @Test
    fun theLastHourComesBetweenTheLinesWhenTapped() {
        val hours = openTime(22, 0)
        tap("kjui_x7q_hour_23")
        assertCentered("kjui_x7q_hour_23", 0)
        assertEquals(listOf("23:00"), hours)
    }

    @Test
    fun theFirstDayComesBetweenTheLinesWhenTapped() {
        val calls = openDate(2)
        tap("kjui_x7q_day_1")
        assertCentered("kjui_x7q_day_1", 2)
        assertEquals(listOf("2026-12-1"), calls)
    }

    @Test
    fun theLastDayComesBetweenTheLinesWhenTapped() {
        val calls = openDate(30)
        tap("kjui_x7q_day_31")
        assertCentered("kjui_x7q_day_31", 2)
        assertEquals(listOf("2026-12-31"), calls)
    }

    @Test
    fun openingStillReportsNothing() {
        assertEquals(emptyList<String>(), openTime(18, 0))
    }
}
