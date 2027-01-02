package com.kotlinjsonui.dynamic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kotlinjsonui.data.CollectionDataSection
import com.kotlinjsonui.data.CollectionDataSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a component writes back to its layout root (DynamicRuntimeScope) stands until the data moves, and then is gone
 * for good (jsonui-cli ticket kjui-dynamic-runtime-override-returns-to-old-value). Through 2.69.1 it was only passed
 * over while the data held another value: a view model that came back to the value it held at the write got the old
 * write-back instead, so a pager swiped from page 3 to 2 could not be sent back to 3.
 *
 * The paging Collection's currentPage is the one writer in the library, so the scope is tested by itself and through it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DynamicRuntimeScopeTest {

    @get:Rule
    val rule = createComposeRule()

    // --- the scope by itself ---

    private var data by mutableStateOf<Map<String, Any>>(mapOf("a" to 3, "b" to 7))
    private var read: Map<String, Any> = emptyMap()
    private var compositions = 0
    private lateinit var write: (String, Any) -> Unit

    private fun showScope() {
        rule.setContent {
            DynamicRuntimeScope(data) {
                compositions++
                read = it
                write = LocalDynamicRuntimeWriter.current!!
            }
        }
        rule.waitForIdle()
    }

    private fun set(change: () -> Unit) {
        rule.runOnUiThread {
            change()
            Snapshot.sendApplyNotifications()
        }
        rule.waitForIdle()
    }

    private fun a(value: Int) = set { data = data + ("a" to value) }

    @Test
    fun aWriteIsSeenUntilTheDataMoves() {
        showScope()
        set { write("a", 1) }
        assertEquals(1, read["a"])
        set { data = data + ("b" to 8) }   // another key: the data has not caught up
        assertEquals(mapOf("a" to 1, "b" to 8), read)
    }

    @Test
    fun aWriteTheDataFollowedDoesNotComeBack() {
        showScope()
        set { write("a", 1) }
        a(1)
        assertEquals(1, read["a"])
        a(3)
        assertEquals(3, read["a"])
    }

    @Test
    fun aWriteTheDataOverruledDoesNotComeBack() {
        showScope()
        set { write("a", 1) }
        a(5)
        assertEquals(5, read["a"])
        a(3)
        assertEquals(3, read["a"])
    }

    /** A key the data did not hold at the write, and holds no more later. */
    @Test
    fun aWriteToAKeyTheDataGainsAndLosesDoesNotComeBack() {
        showScope()
        set { write("c", 1) }
        assertEquals(1, read["c"])
        set { data = data + ("c" to 2) }
        set { data = data - "c" }
        assertEquals(null, read["c"])
    }

    @Test
    fun aSecondWriteStandsAfterTheFirstIsGone() {
        showScope()
        set { write("a", 1) }
        a(1)
        set { write("a", 2) }
        assertEquals(2, read["a"])
        set { data = data + ("b" to 8) }
        assertEquals("the first one's end does not take it", 2, read["a"])
        a(2)
        a(1)
        assertEquals(1, read["a"])
    }

    /** The data moves and the component writes again in one frame, before the scope has seen either. */
    @Test
    fun aWriteInTheFrameTheDataMovesIn() {
        showScope()
        set { write("a", 1) }
        set {
            data = data + ("a" to 1)
            write("a", 2)
        }
        assertEquals("the view model's word wins", 1, read["a"])
        a(3)
        assertEquals(3, read["a"])
    }

    @Test
    fun aWriteThatEndsEndsAlone() {
        showScope()
        set {
            write("a", 1)
            write("b", 9)
        }
        a(5)
        assertEquals(mapOf("a" to 5, "b" to 9), read)
    }

    /** Taking it away draws the layout at most once more, and then is over. */
    @Test
    fun anEndedWriteDrawsNoLoop() {
        showScope()
        set { write("a", 1) }
        val before = compositions
        a(1)
        assertTrue("${compositions - before} compositions", compositions - before in 1..2)
        val settled = compositions
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(settled, compositions)
    }

    // --- a pager's page ---

    private var page by mutableStateOf(3)
    private var target by mutableStateOf("")
    private var follows = true
    private val told = mutableListOf<Int>()

    @Suppress("UNCHECKED_CAST")
    private fun rawLayouts(): MutableMap<String, JsonObject?> =
        DynamicLayoutLoader::class.java.getDeclaredField("rawLayoutCache").apply { isAccessible = true }
            .get(DynamicLayoutLoader) as MutableMap<String, JsonObject?>

    private fun json(text: String) = JsonParser.parseString(text).asJsonObject

    private val pager = """{"type":"Collection","id":"pager","layout":"horizontal","paging":true,"width":300,"height":80,
        "currentPage":"@{currentPage}","onValueChange":"@{onPage}","scrollTo":"@{target}","items":"@{items}",
        "sections":[{"cell":"runtime_scope_page"}]}"""
    private val pagerAndReader =
        """{"type":"View","orientation":"vertical","child":[$pager,{"type":"Label","text":"now @{currentPage}"}]}"""

    @Before
    fun setUp() {
        DynamicLayoutLoader.clearCache()
        rawLayouts()["runtime_scope_page"] = json("""{"type":"Label","text":"@{title}"}""")
        rawLayouts()["runtime_scope_cell"] = json(pagerAndReader)
    }

    @After
    fun tearDown() = DynamicLayoutLoader.clearCache()

    private fun source(cell: String, rows: List<Map<String, Any>>) = CollectionDataSource(
        sections = listOf(CollectionDataSection(cells = CollectionDataSection.CellData(cell, rows))))

    private val pages = source("runtime_scope_page", List(4) { mapOf<String, Any>("title" to "p$it") })
    private val onPage: (Int) -> Unit = {
        told += it
        if (follows) page = it
    }

    private fun pagerData() = mapOf("currentPage" to page, "onPage" to onPage, "target" to target, "items" to pages)

    private fun showPager(content: @Composable () -> Unit = {
        DynamicRuntimeScope(pagerData()) {
            DynamicView(json = json(pagerAndReader), data = it)
        }
    }) {
        rule.setContent { Box(Modifier.size(300.dp, 200.dp)) { content() } }
        rule.waitForIdle()
    }

    private fun swipe(back: Boolean) {
        rule.onNodeWithTag("pager").performTouchInput { if (back) swipeRight() else swipeLeft() }
        rule.waitForIdle()
    }

    /** The view model, the pager and the label beside it agree. */
    private fun assertAllOn(at: Int) {
        assertEquals("the view model", at, page)
        rule.onNodeWithText("p$at").assertExists()
        rule.onNodeWithText("now $at").assertExists()
    }

    /** In a Collection's cell, whose layout is a root of its own with its own scope. */
    private fun showPagerInACell() {
        val outer = json("""{"type":"Collection","id":"rows","width":300,"height":200,"items":"@{rows}","sections":[{"cell":"runtime_scope_cell"}]}""")
        showPager { DynamicView(json = outer, data = mapOf("rows" to source("runtime_scope_cell", listOf(pagerData())))) }
    }

    private fun swipedAwayAndSentBack() {
        swipe(back = true)
        assertAllOn(2)
        set { page = 3 }
        assertAllOn(3)
        assertEquals(listOf(2, 3), told)
    }

    @Test
    fun aPagerSwipedAwayIsSentBack() {
        showPager()
        swipedAwayAndSentBack()
    }

    @Test
    fun aPagerInACellSwipedAwayIsSentBack() {
        showPagerInACell()
        swipedAwayAndSentBack()
    }

    /** Through 2.69.1 it went to 2, told 2 and wrote it over the view model's 3. */
    private fun swipedAwaySentElsewhereAndBack() {
        swipe(back = true)
        set { page = 0 }
        assertAllOn(0)
        set { page = 3 }
        assertAllOn(3)
        assertEquals(listOf(2, 0, 3), told)
    }

    @Test
    fun aPagerSwipedAwayIsSentElsewhereAndBack() {
        showPager()
        swipedAwaySentElsewhereAndBack()
    }

    @Test
    fun aPagerInACellSwipedAwayIsSentElsewhereAndBack() {
        showPagerInACell()
        swipedAwaySentElsewhereAndBack()
    }

    private fun swipedThereAndBackAndSentThere() {
        swipe(back = true)
        swipe(back = false)
        set { page = 2 }
        assertAllOn(2)
        assertEquals(listOf(2, 3, 2), told)
    }

    @Test
    fun aPagerSwipedThereAndBackIsSentThere() {
        showPager()
        swipedThereAndBackAndSentThere()
    }

    @Test
    fun aPagerInACellSwipedThereAndBackIsSentThere() {
        showPagerInACell()
        swipedThereAndBackAndSentThere()
    }

    @Test
    fun aPagerScrolledAwayIsSentBack() {
        showPager()
        set { target = "1" }
        assertAllOn(1)
        set { page = 3 }
        assertAllOn(3)
        assertEquals(listOf(1, 3), told)
    }

    /** A view model that does not keep the page: the pager keeps it, and the label beside it follows. */
    private fun swipedWithNobodyFollowing() {
        for (at in listOf(2, 1)) {
            swipe(back = true)
            set { target = "nothing, $at" }   // another key moves
            assertEquals(3, page)
            rule.onNodeWithText("p$at").assertExists()
            rule.onNodeWithText("now $at").assertExists()
        }
        assertEquals(listOf(2, 1), told)
    }

    @Test
    fun aPagerNobodyFollowsKeepsItsPage() {
        follows = false
        showPager()
        swipedWithNobodyFollowing()
    }

    @Test
    fun aPagerInACellNobodyFollowsKeepsItsPage() {
        follows = false
        showPagerInACell()
        swipedWithNobodyFollowing()
    }
}
