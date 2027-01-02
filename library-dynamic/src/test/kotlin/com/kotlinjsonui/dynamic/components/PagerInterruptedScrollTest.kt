package com.kotlinjsonui.dynamic.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kotlinjsonui.components.ProvideCollectionScrollMemory
import com.kotlinjsonui.data.CollectionDataSection
import com.kotlinjsonui.data.CollectionDataSource
import com.kotlinjsonui.dynamic.DynamicLayoutLoader
import com.kotlinjsonui.dynamic.DynamicRuntimeScope
import com.kotlinjsonui.dynamic.DynamicView
import com.kotlinjsonui.generated.GeneratedPager
import com.kotlinjsonui.generated.GeneratedPagerData
import com.kotlinjsonui.generated.GeneratedPagerViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * A paging Collection whose programmatic scroll is interrupted (jsonui-cli ticket
 * kjui-paging-collection-interrupted-tab-animation-stays-between-pages), on both faces: Dynamic's pager, and the pager
 * kjui generates (GeneratedPager.kt, the generator's own output). Whatever cuts the scroll — another bound page, a
 * scrollTo, a finger, the pages going away — the pager rests ON a page, the bound page is the page it shows, and the
 * page-change handler hears the landing once if it is not the page last told, and nothing if it is — unless a finger left
 * it off the bound page: a ViewModel that keeps its own page has to hear that the one it asked for did not come.
 *
 * Each case is cut after 1 to [FRAMES] frames of the animation, because what goes wrong depends on where it is cut:
 * before the middle of a page, in the frame that crosses it, or after it. The pager's state is its own, so the place is
 * read from the cells as they are drawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PagerInterruptedScrollTest {

    @get:Rule
    val rule = createComposeRule()

    /** The page the ViewModel holds (null: it has none yet): a tab sets it, and the page-change handler does. */
    protected var page by mutableStateOf<Int?>(0)
    private var target by mutableStateOf<Any>("")
    private var pages by mutableStateOf(PAGES)
    private var run by mutableStateOf(0)

    /** The bound page as the layout reads it, the pager's write-back included. */
    protected var bound: Int? = null
    protected val calls = mutableListOf<Int>()

    /** The pager under test, its page-change handler [onPage]; it keeps [bound]. */
    @Composable
    protected abstract fun Pager(items: CollectionDataSource, target: Any, onPage: (Int) -> Unit)

    protected fun items(count: Int) = CollectionDataSource(
        sections = listOf(
            CollectionDataSection(
                cells = CollectionDataSection.CellData("pager_interrupt_cell", List(count) { mapOf<String, Any>("title" to "p$it") })
            )
        )
    )

    private fun show() {
        val onPage: (Int) -> Unit = {
            calls += it
            page = it
        }
        rule.setContent {
            key(run) { Box(Modifier.size(WIDTH.dp, 120.dp)) { Pager(items(pages), target, onPage) } }
        }
        rule.waitForIdle()
    }

    /** Where the pager is, in pages: 1.25 is a quarter of the way from page 1 to page 2. */
    private fun position(): Float {
        val width = WIDTH * rule.density.density
        return (0 until pages).flatMap { i ->
            rule.onAllNodesWithText("p$i").fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
                .map { i - (it.positionInRoot.x + it.size.width / 2f - width / 2f) / width }
        }.also { assertTrue("a cell is drawn", it.isNotEmpty()) }.first()
    }

    protected fun set(change: () -> Unit) {
        rule.runOnUiThread {
            change()
            Snapshot.sendApplyNotifications()
        }
        rule.waitForIdle()
    }

    private fun tab(to: Int) = set { page = to }
    private fun scrollTo(cell: Int) = set { target = cell }

    private fun frames(count: Int) = repeat(count) {
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }

    /** A finger down at [from] that moves by each [dx], rests there for [hold] ms and lets go. */
    protected fun drag(from: Float, vararg dx: Float, hold: Long = 200) {
        val pager = rule.onNodeWithTag("pager")
        pager.performTouchInput {
            down(Offset(from, 60f))
            dx.forEach { moveBy(Offset(it, 0f)) }
        }
        rule.mainClock.advanceTimeBy(hold)
        pager.performTouchInput { up() }
    }

    private fun rest() {
        rule.mainClock.advanceTimeBy(5_000)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    private fun fresh() {
        rule.mainClock.autoAdvance = true
        rule.runOnUiThread {
            page = 0
            target = ""
            pages = PAGES
            run++
        }
        rule.waitForIdle()
        calls.clear()
        rule.mainClock.autoAdvance = false
    }

    /** What is wrong with the pager at rest, [told] the calls it should have made (null: the landing, if it moved off page 0). */
    private fun faults(want: Int?, told: List<Int>?): List<String> {
        val at = position()
        val shown = Math.round(at)
        return listOfNotNull(
            "between pages (${"%.2f".format(at)})".takeIf { abs(at - shown) > 0.01f },
            "bound $bound, shows $shown".takeIf { bound != shown },
            "wrong page".takeIf { want != null && shown != want },
            "told $calls".takeIf { calls != (told ?: listOf(shown).filter { it != 0 }) },
        )
    }

    /**
     * Starts a scroll from page 0 with [start], cuts it with [cut] after each number of frames, and lets it come to
     * rest. [want] is the page it must rest on; null: whichever the finger left it on. [told] as in [faults].
     * [finger]: a finger cuts it, so a landing off the bound page (the one the scroll was for) is told, page 0 too.
     */
    protected fun sweep(want: Int?, start: () -> Unit, told: List<Int>? = null, finger: Boolean = false, after: () -> List<String> = { emptyList() }, cut: () -> Unit) {
        show()
        val wrong = mutableListOf<String>()
        val places = mutableListOf<Float>()
        for (count in 1..FRAMES) {
            fresh()
            start()
            frames(count)
            val at = position()
            places += at
            cut()
            rest()
            val faults = faults(want, if (finger) listOf(Math.round(position())) else told) + after()
            println("PAGER ${javaClass.simpleName} want=$want cut after $count frames at ${"%.2f".format(at)}: bound $bound told $calls ${faults.ifEmpty { listOf("ok") }}")
            if (faults.isNotEmpty()) wrong += "cut after $count frames at ${"%.2f".format(at)}: ${faults.joinToString()}"
        }
        // The cuts fell inside the scroll, before a page's middle and past it.
        assertTrue("cut before a middle: $places", places.any { it % 1f in 0.01f..0.49f })
        assertTrue("cut past a middle: $places", places.any { it % 1f in 0.51f..0.99f })
        assertEquals("${wrong.size} of $FRAMES cuts\n${wrong.joinToString("\n")}\n", 0, wrong.size)
    }

    /** An ordinary swipe to the next page, after the case: one call. A quiet flag left behind makes it none. */
    protected fun aSwipeIsToldOnce(): List<String> {
        calls.clear()
        val next = bound!! + 1
        rule.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        return faults(next, listOf(next)).map { "then a swipe: $it" }
    }

    // --- another bound page ---

    @Test
    fun aTabBackToThePageItLeft() = sweep(want = 0, start = { tab(1) }) { tab(0) }

    @Test
    fun aTabToAThirdPage() = sweep(want = 2, start = { tab(1) }) { tab(2) }

    @Test
    fun aTabBackFromAFarPage() = sweep(want = 0, start = { tab(3) }) { tab(0) }

    @Test
    fun aTabToThePageItIsPassing() = sweep(want = 2, start = { tab(3) }) { tab(2) }

    // --- a finger ---

    @Test
    fun aFingerThatDragsItBack() = sweep(want = null, finger = true, start = { tab(1) }) { drag(50f, 30f, 150f) }

    @Test
    fun aFingerThatStopsItOnTheWay() = sweep(want = null, finger = true, start = { tab(3) }) { drag(50f, 30f, 5f) }

    @Test
    fun aFingerThatCarriesItOn() = sweep(want = null, finger = true, start = { tab(1) }) { drag(250f, -30f, -60f) }

    @Test
    fun aFingerThatFlingsItOn() = sweep(want = null, finger = true, start = { tab(1) }) { drag(250f, -30f, -30f, hold = 0) }

    /** A scrollTo that comes while the finger holds the pager: two scrolls wait for the finger, and one of them tells. */
    @Test
    fun aScrollToWhileAFingerHoldsIt() = sweep(want = null, finger = true, start = { tab(1) }, after = ::aSwipeIsToldOnce) {
        val pager = rule.onNodeWithTag("pager")
        pager.performTouchInput {
            down(Offset(50f, 60f))
            moveBy(Offset(30f, 0f))
            moveBy(Offset(5f, 0f))
        }
        frames(2)
        scrollTo(2)
        frames(2)
        pager.performTouchInput { up() }
    }

    /** A finger that brings a scrollTo back to the bound page: nothing the ViewModel holds is wrong, and nothing is told. */
    @Test
    fun aFingerThatDragsAScrollToBack() = sweep(want = null, start = { scrollTo(1) }) { drag(50f, 30f, 150f) }

    // --- scrollTo, which shares the scroll ---

    @Test
    fun aTabDuringAScrollTo() = sweep(want = 1, start = { scrollTo(3) }) { tab(1) }

    @Test
    fun aScrollToDuringATab() = sweep(want = 1, start = { tab(3) }) { scrollTo(1) }

    @Test
    fun aScrollToBackDuringATab() = sweep(want = 0, start = { tab(1) }) { scrollTo(0) }

    @Test
    fun aScrollToDuringAScrollTo() = sweep(want = 0, start = { scrollTo(3) }) { scrollTo(0) }

    /** A value that names no cell leaves the scroll in flight alone, and quiet. */
    @Test
    fun aScrollToOutOfRangeDuringATab() = sweep(want = 3, start = { tab(3) }) { scrollTo(99) }

    @Test
    fun aScrollToOutOfRangeDuringAScrollTo() = sweep(want = 3, start = { scrollTo(3) }) { scrollTo(99) }

    // --- the pages ---

    /**
     * No pages is no page change (jsonui-cli ticket kjui-generated-pager-loses-bound-page-when-pages-go-to-zero): nothing
     * is written or told, and a new pager appears on the bound page when they come back. The next swipe is told.
     */
    @Test
    fun thePagesGoAndComeBack() = sweep(want = 1, start = { tab(1) }, told = emptyList(), after = ::aSwipeIsToldOnce) {
        set { pages = 0 }
        frames(5)
        set { pages = PAGES }
    }

    /** The same in a scrollTo, whose bound page is 0 all along. */
    private fun thePagesGoAndComeBackDuringAScrollTo(gone: Int) = sweep(
        want = 0, start = { scrollTo(3) }, told = emptyList(), after = ::aSwipeIsToldOnce
    ) {
        set { pages = 0 }
        frames(gone)
        set { pages = PAGES }
    }

    @Test
    fun thePagesGoAndComeBackAFrameLaterDuringAScrollTo() = thePagesGoAndComeBackDuringAScrollTo(gone = 1)

    @Test
    fun thePagesGoAndComeBackLaterDuringAScrollTo() = thePagesGoAndComeBackDuringAScrollTo(gone = 5)

    @Test
    fun morePagesDuringAScrollTo() = sweep(want = 3, start = { scrollTo(3) }) { set { pages = PAGES + 2 } }

    // --- no pages for a while, and nothing in flight ---

    /** [count] pages on page [at], at rest, and nothing told yet. */
    private fun showAt(at: Int, count: Int) {
        page = at
        pages = count
        show()
        calls.clear()
    }

    private fun assertOn(on: Int, told: List<Int>, step: String) {
        println("PAGER ${javaClass.simpleName} $step: bound $bound told $calls at ${position()}")
        assertEquals(step, emptyList<String>(), faults(on, told))
    }

    private fun assertEmpty(held: Int, told: List<Int> = emptyList()) =
        assertEquals("no pages: the bound page and what was told", held to told, bound to calls.toList())

    private fun swipeBack(on: Int, told: List<Int>) {
        rule.onNodeWithTag("pager").performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertOn(on, told, "a swipe back")
    }

    @Test
    fun pagesThatComeBackWithTheBoundPageShowIt() {
        showAt(3, PAGES)
        set { pages = 0 }
        assertEmpty(held = 3)
        set { pages = PAGES + 1 }
        assertOn(3, emptyList(), "${PAGES + 1} pages back")
        swipeBack(2, listOf(2))
    }

    /** Too few for the bound page: the last one, written back (the bound page is what is shown) and told to no one. */
    @Test
    fun fewerPagesThatComeBackShowTheLast() {
        showAt(3, PAGES)
        set { pages = 0 }
        assertEmpty(held = 3)
        set { pages = 2 }
        assertOn(1, emptyList(), "2 pages back")
        set { pages = PAGES }
        assertOn(1, emptyList(), "then $PAGES")
        swipeBack(0, listOf(0))
    }

    @Test
    fun thePagesGoTwice() {
        showAt(3, PAGES)
        repeat(2) {
            set { pages = 0 }
            assertEmpty(held = 3)
            set { pages = PAGES }
            assertOn(3, emptyList(), "back, time ${it + 1}")
        }
        set { pages = 0 }
        set { pages = 2 }
        assertOn(1, emptyList(), "back with 2")
        set { pages = 0 }
        assertEmpty(held = 1)
        set { pages = PAGES }
        assertOn(1, emptyList(), "back with $PAGES")
        swipeBack(0, listOf(0))
    }

    @Test
    fun pagesThatArriveLaterShowTheBoundPage() {
        showAt(3, 0)
        assertEmpty(held = 3)
        set { pages = PAGES }
        assertOn(3, emptyList(), "$PAGES pages arrive")
        swipeBack(2, listOf(2))
    }

    @Test
    fun fewerPagesThatArriveLaterShowTheLast() {
        showAt(3, 0)
        set { pages = 2 }
        assertOn(1, emptyList(), "2 pages arrive")
        swipeBack(0, listOf(0))
    }

    @Test
    fun aTabWithNoPagesIsWhereTheyComeBack() {
        showAt(3, PAGES)
        set { pages = 0 }
        tab(1)
        assertEmpty(held = 1)
        set { pages = PAGES }
        assertOn(1, emptyList(), "back")
        swipeBack(0, listOf(0))
    }

    /** The pages come back in the very frame that asks for another cell: the scrollTo is taken, and its landing told. */
    @Test
    fun aScrollToThatComesWithThePages() {
        showAt(3, PAGES)
        set { pages = 0 }
        set {
            pages = PAGES
            target = 1
        }
        assertOn(1, listOf(1), "back with a scrollTo")
        swipeBack(0, listOf(1, 0))
    }

    /** [meanwhile] happens while there are no pages; then [back] of them come, and the pager is on [on], having told [told]. */
    private fun whileThereAreNone(on: Int, told: List<Int>, back: Int = PAGES, meanwhile: () -> Unit) {
        showAt(3, PAGES)
        set { pages = 0 }
        meanwhile()
        assertEquals("nothing is told while there are none", emptyList<Int>(), calls)
        set { pages = back }
        assertOn(on, told, "back")
    }

    /** A scrollTo made while there are no pages waits for them, and its landing is written back and told once. */
    @Test
    fun aScrollToWithNoPagesIsTakenWhenTheyComeBack() {
        whileThereAreNone(on = 1, told = listOf(1)) { scrollTo(1) }
        swipeBack(0, listOf(1, 0))
    }

    @Test
    fun theLastOfTwoScrollTosWithNoPagesIsTaken() = whileThereAreNone(on = 2, told = listOf(2)) {
        scrollTo(1)
        scrollTo(2)
    }

    /** The scrollTo wins over the bound page, whichever was set last. */
    @Test
    fun aScrollToThenATabWithNoPages() = whileThereAreNone(on = 1, told = listOf(1)) {
        scrollTo(1)
        tab(2)
    }

    @Test
    fun aTabThenAScrollToWithNoPages() = whileThereAreNone(on = 1, told = listOf(1)) {
        tab(2)
        scrollTo(1)
    }

    /** It names no page of those that came: the bound page, here clamped to the last. */
    @Test
    fun aScrollToWithNoPagesPastTheOnesThatCome() = whileThereAreNone(on = 1, told = emptyList(), back = 2) { scrollTo(2) }

    /** The value they went away with, again when they come: no request. */
    @Test
    fun aScrollToTakenBackWithNoPages() = whileThereAreNone(on = 3, told = emptyList()) {
        scrollTo(1)
        set { target = "" }
    }

    /** Taken once: pages that go and come again do not ask for it again. */
    @Test
    fun aScrollToTakenIsNotTakenAgain() {
        whileThereAreNone(on = 1, told = listOf(1)) { scrollTo(1) }
        swipeBack(0, listOf(1, 0))
        set { pages = 0 }
        set { pages = PAGES }
        assertOn(0, listOf(1, 0), "gone and back again")
    }

    /** A pager that has had no pages yet is opening: what it holds when they first come scrolls nowhere. */
    @Test
    fun aScrollToBeforeTheFirstPagesScrollsNowhere() {
        showAt(3, 0)
        scrollTo(1)
        set { pages = PAGES }
        assertOn(3, emptyList(), "the first pages")
    }

    /** A scrollTo, a tab and a finger on the pager that has just come back, before it has had more than a frame. */
    @Test
    fun aScrollToRightAfterTheyComeBack() = rightAfter(on = 1) { scrollTo(1) }

    @Test
    fun aTabRightAfterTheyComeBack() = rightAfter(on = 0) { tab(0) }

    @Test
    fun aFingerRightAfterTheyComeBack() = rightAfter(on = 2) { drag(50f, 30f, 200f) }

    private fun rightAfter(on: Int, act: () -> Unit) {
        showAt(3, PAGES)
        set { pages = 0 }
        rule.mainClock.autoAdvance = false
        set { pages = PAGES }
        frames(1)
        act()
        rest()
        assertOn(on, listOf(on), "right after")
    }

    /** Not by way of none: the page the pager falls back to is a change, written back and told, as it always was. */
    @Test
    fun fewerPagesAtOnceAreAPageChange() {
        showAt(3, PAGES)
        set { pages = 2 }
        assertOn(1, listOf(1), "$PAGES pages, then 2")
    }

    /** A first appearance with pages is as it was: a bound page past the last is written back, and told to no one. */
    @Test
    fun aBoundPagePastTheLastAtFirst() {
        showAt(9, PAGES)
        assertOn(3, emptyList(), "bound to 9 of $PAGES")
    }

    // --- not interrupted ---

    @Test
    fun aFarScrollThenASwipe() {
        show()
        rule.mainClock.autoAdvance = false
        tab(2)
        rest()
        assertEquals(emptyList<String>(), faults(2, listOf(2)) + aSwipeIsToldOnce())
    }

    /**
     * A finger takes page 1 past its middle (told, and written back) and flicks back: the fling is the finger's, and
     * lands on 0. The write-back must not start a scroll of its own between the drag and the fling.
     */
    @Test
    fun aFlickBackPastTheMiddle() {
        show()
        for (hold in 0..3) {
            fresh()
            val pager = rule.onNodeWithTag("pager")
            pager.performTouchInput { down(Offset(280f, 60f)) }
            repeat(9) { pager.performTouchInput { moveBy(Offset(-25f, 0f)) } }
            frames(hold)
            assertTrue("past the middle: ${position()}", position() > 0.5f)
            repeat(3) { pager.performTouchInput { moveBy(Offset(15f, 0f)) } }
            pager.performTouchInput { up() }
            rest()
            println("PAGER ${javaClass.simpleName} flick hold=$hold bound $bound told $calls at ${position()}")
            assertEquals("held $hold frames", emptyList<String>(), faults(0, listOf(1, 0)))
        }
    }

    /** The same flick in one burst: the write-back of page 1 and the finger's end fall in one frame. */
    @Test
    fun aFlickBackInOneBurst() {
        show()
        val wrong = mutableListOf<String>()
        for (back in 1..6) for (past in 7..9) {
            fresh()
            rule.onNodeWithTag("pager").performTouchInput {
                down(Offset(280f, 60f))
                repeat(past) { moveBy(Offset(-25f, 0f)) }
                repeat(back) { moveBy(Offset(8f, 0f)) }
                up()
            }
            rest()
            val at = position()
            println("PAGER ${javaClass.simpleName} burst past=$past back=$back bound $bound told $calls at $at")
            val landed = Math.round(at)
            val told = if (landed == 0) listOf(listOf(), listOf(1, 0)) else listOf(listOf(1))
            if (abs(at - landed) > 0.01f || bound != landed || calls !in told) wrong += "past=$past back=$back: at $at bound $bound told $calls"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    protected companion object {
        const val WIDTH = 300
        const val PAGES = 4
        const val FRAMES = 14
    }
}

class DynamicPagerInterruptedScrollTest : PagerInterruptedScrollTest() {
    private fun json(text: String): JsonObject = JsonParser.parseString(text).asJsonObject

    @Suppress("UNCHECKED_CAST")
    private fun rawLayouts(): MutableMap<String, JsonObject?> =
        DynamicLayoutLoader::class.java.getDeclaredField("rawLayoutCache").apply { isAccessible = true }
            .get(DynamicLayoutLoader) as MutableMap<String, JsonObject?>

    @Before
    fun setUp() {
        DynamicLayoutLoader.clearCache()
        rawLayouts()["pager_interrupt_cell"] = json("""{"type":"Label","text":"@{title}"}""")
    }

    @After
    fun tearDown() = DynamicLayoutLoader.clearCache()

    private val layout = json(
        """{"type":"Collection","id":"pager","layout":"horizontal","paging":true,"width":$WIDTH,"height":120,
           "currentPage":"@{currentPage}","onValueChange":"@{onPage}","scrollTo":"@{target}","items":"@{items}",
           "sections":[{"cell":"pager_interrupt_cell"}]}"""
    )

    /** False: a DynamicView outside a DynamicRuntimeScope, which has nowhere to write the page back to. */
    private var writesBack = true

    @Composable
    override fun Pager(items: CollectionDataSource, target: Any, onPage: (Int) -> Unit) {
        val own = mapOf("onPage" to onPage, "target" to target, "items" to items)
        if (!writesBack) {
            bound = page
            DynamicView(json = layout, data = own + ("currentPage" to page!!))
            return
        }
        DynamicRuntimeScope(page?.let { own + ("currentPage" to it) } ?: own) { data ->
            bound = data["currentPage"] as Int?
            DynamicView(json = layout, data = data)
        }
    }

    /** With no write-back the handler is the only way the bound page comes to agree. */
    @Test
    fun aFingerThatDragsItBackWithNoWriteBack() {
        writesBack = false
        sweep(want = null, start = { set { page = 1 } }, finger = true) { drag(50f, 30f, 150f) }
    }

    /** No bound page, and a handler the data holds only later: the swipe back to the page it first showed is told. */
    @Test
    fun aHandlerSetLaterHearsTheSwipeBack() {
        val unbound = layout.deepCopy().apply { remove("currentPage") }
        var handler by mutableStateOf<((Int) -> Unit)?>(null)
        val cells = items(PAGES)
        rule.setContent {
            val data = mapOf<String, Any>("items" to cells, "target" to "")
            Box(Modifier.size(WIDTH.dp, 120.dp)) { DynamicView(json = unbound, data = handler?.let { data + ("onPage" to it) } ?: data) }
        }
        rule.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        set { handler = { calls += it } }
        rule.onNodeWithTag("pager").performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertEquals(listOf(0), calls)
    }

    /** The bound page goes away in mid-scroll (the data holds none): it rests on a page, and the next swipe is told. */
    @Test
    fun theBoundPageGoesAway() = sweep(want = null, start = { set { page = 1 } }, after = ::aSwipeIsToldOnce) { set { page = null } }
}

class GeneratedPagerInterruptedScrollTest : PagerInterruptedScrollTest() {
    private val writes = mutableListOf<Int>()
    private val viewModel = GeneratedPagerViewModel { updates -> (updates["currentPage"] as Int).let { writes += it; page = it } }

    @Composable
    override fun Pager(items: CollectionDataSource, target: Any, onPage: (Int) -> Unit) {
        bound = page
        // A generated screen provides the memory around its content (compose_builder), as DynamicView does.
        ProvideCollectionScrollMemory { GeneratedPager(GeneratedPagerData(page!!, items, target, onPage), viewModel) }
    }

    /** What reaches the ViewModel: nothing while there are no pages, and the page shown only if it is not the bound one. */
    @Test
    fun noPagesWriteNothing() {
        page = 3
        rule.setContent { Box(Modifier.size(WIDTH.dp, 120.dp)) { Pager(items(count), "") { calls += it } } }
        rule.waitForIdle()
        for ((next, wrote) in listOf(0 to listOf(), 5 to listOf(), 0 to listOf(), 2 to listOf(1), 0 to listOf(), 4 to listOf<Int>())) {
            writes.clear()
            set { count = next }
            assertEquals("$next pages", wrote, writes)
        }
        assertEquals(emptyList<Int>(), calls)
    }

    /** One update that brings the first pages and a scrollTo: taken, as it always was here. (Dynamic's pager stays.) */
    @Test
    fun aScrollToThatComesWithTheFirstPages() {
        var cells by mutableStateOf(0)
        var target by mutableStateOf("")
        page = 3
        rule.setContent { Box(Modifier.size(WIDTH.dp, 120.dp)) { Pager(items(cells), target) { calls += it } } }
        rule.waitForIdle()
        set {
            cells = PAGES
            target = "1"
        }
        assertEquals(1 to listOf(1), bound to calls.toList())
    }

    private var count by mutableStateOf(PAGES)
}
