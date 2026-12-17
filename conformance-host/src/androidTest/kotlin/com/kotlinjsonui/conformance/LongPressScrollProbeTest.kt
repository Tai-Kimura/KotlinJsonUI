package com.kotlinjsonui.conformance

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import com.kotlinjsonui.dynamic.DynamicView
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * An onLongPress node inside a scrolling list — NOT part of the conformance
 * suite, and skipped unless requested:
 *
 *   adb shell am instrument -w \
 *     -e class com.kotlinjsonui.conformance.LongPressScrollProbeTest \
 *     -e longPressScrollProbe 1 \
 *     com.kotlinjsonui.conformance.test/androidx.test.runner.AndroidJUnitRunner
 *
 * The long press waits out longPressTimeoutMillis and is cancelled by the
 * rules detectTapGestures and combinedClickable keep: the finger lifts or
 * goes away, moves past the touch slop, leaves the node, or the event is
 * consumed by someone else (ticket kjui-long-press-fires-during-scroll: a
 * slow scroll over the node fired the press on time alone, and the consume
 * after it stopped the scroll).
 *
 * Codegen: what kjui_tools emits (ComposeBuilder) for a View with
 * onLongPress, pasted unchanged; `data` is the probe's. Dynamic: the same
 * nodes through DynamicView. Every node sits in the same LazyColumn of
 * 120 dp rows.
 */
@RunWith(AndroidJUnit4::class)
class LongPressScrollProbeTest {
    @get:Rule val rule = createComposeRule()

    @Before
    fun skipUnlessRequested() {
        val enabled = InstrumentationRegistry.getArguments().getString("longPressScrollProbe") == "1"
        Assume.assumeTrue("set -e longPressScrollProbe 1", enabled)
    }

    private val counts = ConcurrentHashMap<String, AtomicInteger>()
    private fun hit(k: String) { counts.getOrPut(k) { AtomicInteger() }.incrementAndGet() }
    private fun calls(k: String) = counts[k]?.get() ?: 0

    /** The codegen rows' data surface. */
    private inner class CodegenData {
        val onLpCgHold: (() -> Unit)? = { hit("lpCgHold") }
        val onLpCgEdge: (() -> Unit)? = { hit("lpCgEdge") }
    }

    // ---- Codegen (kjui_tools output, pasted unchanged) --------------------

    @Composable
    private fun CodegenHold(data: CodegenData) {
        Box(
            modifier = Modifier
                .requiredWidth(300.dp)
                .requiredHeight(120.dp)
                .testTag("lpCgHold")
                .semantics { testTagsAsResourceId = true }
                .background(Color(android.graphics.Color.parseColor("#3366CC")))
                .pointerInput(data) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val longPressed = try {
                            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                    if (change.isOutOfBounds(size, extendedTouchPadding)) break
                                    if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) break
                                }
                            }
                            false
                        } catch (_: PointerEventTimeoutCancellationException) {
                            true
                        }
                        if (longPressed) {
                            data.onLpCgHold?.invoke()
                            var event: PointerEvent
                            do {
                                event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                }
        ) {
        }
    }

    @Composable
    private fun CodegenEdge(data: CodegenData) {
        Box(
            modifier = Modifier
                .requiredWidth(120.dp)
                .requiredHeight(120.dp)
                .testTag("lpCgEdge")
                .semantics { testTagsAsResourceId = true }
                .background(Color(android.graphics.Color.parseColor("#3366CC")))
                .pointerInput(data) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val longPressed = try {
                            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                    if (change.isOutOfBounds(size, extendedTouchPadding)) break
                                    if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) break
                                }
                            }
                            false
                        } catch (_: PointerEventTimeoutCancellationException) {
                            true
                        }
                        if (longPressed) {
                            data.onLpCgEdge?.invoke()
                            var event: PointerEvent
                            do {
                                event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                }
        ) {
        }
    }

    // ---- Dynamic ------------------------------------------------------------

    private fun dynamicLeaf(id: String, width: Int, extra: String = "") =
        "{\"type\": \"View\", \"id\": \"$id\", \"onLongPress\": \"@{on_$id}\", \"width\": $width, " +
            "\"height\": 120, \"background\": \"#3366CC\"$extra}"

    private val dynamicData: Map<String, Any> by lazy {
        val m = HashMap<String, Any>()
        for (n in listOf("lpDynHold", "lpDynEdge", "lpDynTapHold")) m["on_$n"] = { hit(n) }
        m["on_lpDynTap"] = { hit("lpDynTap") }
        m
    }

    // ---- The list ----------------------------------------------------------

    private val rowDp = 120

    private lateinit var list: LazyListState

    private fun show() {
        val cg = CodegenData()
        rule.setContent {
            list = rememberLazyListState()
            LazyColumn(Modifier.height(720.dp).testTag("lpList"), state = list) {
                item { CodegenHold(cg) }
                item { CodegenEdge(cg) }
                item { Dyn(dynamicLeaf("lpDynHold", 300)) }
                item { Dyn(dynamicLeaf("lpDynEdge", 120)) }
                item { Dyn(dynamicLeaf("lpDynTapHold", 300, ", \"onClick\": \"@{on_lpDynTap}\"")) }
                items(20) { Box(Modifier.requiredWidth(300.dp).requiredHeight(rowDp.dp)) }
            }
        }
        rule.waitForIdle()
    }

    @Composable
    private fun Dyn(json: String) {
        DynamicView(json = JsonParser.parseString(json).asJsonObject, data = dynamicData)
    }

    /** How far the list has scrolled, in px (every row is rowDp tall). */
    private fun scrolledPx(): Float {
        var px = 0f
        rule.runOnIdle {
            val rowPx = rowDp * InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
            px = list.firstVisibleItemIndex * rowPx + list.firstVisibleItemScrollOffset
        }
        return px
    }

    private fun gesture(tag: String, block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(tag, true).performTouchInput(block)
        rule.waitForIdle()
    }

    // A: a slow scroll — 30 steps of 4 dp up, 30 ms apart (900 ms, past the
    // long-press timeout; 120 dp, far past the slop).
    private fun slowScroll(tag: String) = gesture(tag) {
        down(center)
        repeat(30) { moveBy(Offset(0f, -4.dp.toPx())); advanceEventTime(30) }
        up()
    }

    // B: hold still past the timeout.
    private fun hold(tag: String) = gesture(tag) {
        down(center)
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        up()
    }

    // C: hold past the timeout, wobbling 2 px — inside the slop.
    private fun wobble(tag: String) = gesture(tag) {
        down(center)
        repeat(10) {
            moveBy(Offset(0f, 2f)); advanceEventTime(30)
            moveBy(Offset(0f, -2f)); advanceEventTime(30)
        }
        up()
    }

    // D: go down 2 dp inside the right edge and move 4 dp right — out of the
    // node before the slop — then hold past the timeout. The node is 120 dp
    // wide, past the 48 dp touch target, so it has no extended touch padding.
    private fun leave(tag: String) = gesture(tag) {
        down(Offset(width - 2.dp.toPx(), centerY))
        moveBy(Offset(4.dp.toPx(), 0f))
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        up()
    }

    private fun slowScrollFiresNothing(tag: String) {
        show()
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val before = scrolledPx()
        slowScroll(tag)
        val movedDp = (scrolledPx() - before) / density
        // 120 dp moved, less the slop the list spends before it scrolls; a
        // press that fired at the timeout stopped it at about half of that.
        val wrong = listOfNotNull(
            "fired ${calls(tag)} long presses".takeIf { calls(tag) != 0 },
            "the list scrolled $movedDp dp, not about 120".takeIf { movedDp < 100 },
        )
        assertTrue("$tag during a slow scroll: $wrong", wrong.isEmpty())
    }

    @Test fun a_slow_scroll_over_the_codegen_node_fires_no_long_press_and_keeps_scrolling() =
        slowScrollFiresNothing("lpCgHold")

    @Test fun a_slow_scroll_over_the_dynamic_node_fires_no_long_press_and_keeps_scrolling() =
        slowScrollFiresNothing("lpDynHold")

    @Test fun holding_still_fires_the_long_press_once() {
        show()
        for (tag in listOf("lpCgHold", "lpDynHold", "lpDynTapHold")) {
            hold(tag)
            assertEquals("$tag: long presses after holding still", 1, calls(tag))
        }
        assertEquals("the tap of the node with both does not also fire", 0, calls("lpDynTap"))
    }

    @Test fun a_wobble_inside_the_slop_still_fires_the_long_press() {
        show()
        for (tag in listOf("lpCgHold", "lpDynHold", "lpDynTapHold")) {
            wobble(tag)
            assertEquals("$tag: long presses after a wobble inside the slop", 1, calls(tag))
        }
    }

    private fun leavingFiresNothing(tag: String) {
        show()
        leave(tag)
        assertEquals("$tag: long presses after leaving the node", 0, calls(tag))
    }

    @Test fun leaving_the_codegen_node_before_the_slop_fires_no_long_press() = leavingFiresNothing("lpCgEdge")

    @Test fun leaving_the_dynamic_node_before_the_slop_fires_no_long_press() = leavingFiresNothing("lpDynEdge")
}
