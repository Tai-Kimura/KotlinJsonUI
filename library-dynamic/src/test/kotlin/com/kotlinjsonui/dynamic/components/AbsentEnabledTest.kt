package com.kotlinjsonui.dynamic.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.kotlinjsonui.dynamic.DynamicView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A bound `enabled` whose value is not there (no entry, or null) is false on every part, as the generated code reads it
 * (`data.on ?: false`, a `!` after it): jsonui-cli ticket ios-android-disabledbackground-four-older-differences. Each
 * part is operated, and its colour and its `disabled()` are read: the three agree. Undeclared, and a literal, as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AbsentEnabledTest {
    @get:Rule
    val rule = createComposeRule()

    private var layout by mutableStateOf("""{"type":"View"}""")
    private var data by mutableStateOf<Map<String, Any?>>(emptyMap())
    private var calls = 0
    private val grey = Color(0xFF999999)

    private val absent = emptyMap<String, Any?>()
    private val none = mapOf<String, Any?>("on" to null)
    private val yes = mapOf<String, Any?>("on" to true)
    private val no = mapOf<String, Any?>("on" to false)

    /** `enabled` as written, the data, and whether the part is enabled. */
    private val cases = listOf(
        Triple(null, absent, true),
        Triple("true", absent, true),
        Triple("false", absent, false),
        Triple("\"@{on}\"", yes, true),
        Triple("\"@{on}\"", no, false),
        Triple("\"@{on}\"", absent, false),
        Triple("\"@{on}\"", none, false),
        Triple("\"@{on ?? true}\"", absent, true),
        Triple("\"@{on ?? false}\"", absent, false),
        Triple("\"@{!on}\"", yes, false),
        Triple("\"@{!on}\"", no, true),
        Triple("\"@{!on}\"", absent, true),
        Triple("\"@{!on}\"", none, true),
    )

    private fun start() = rule.setContent {
        Box(Modifier.size(220.dp, 120.dp).background(Color.White).testTag("s")) {
            key(layout, data) {
                @Suppress("UNCHECKED_CAST")
                DynamicView(JsonParser.parseString(layout).asJsonObject, data as Map<String, Any>)
            }
        }
    }

    private fun roots() = rule.onAllNodes(isRoot()).fetchSemanticsNodes().size

    private fun theRows(type: String, extra: String, at: Offset = Offset(100f, 50f), coloured: Boolean = true) {
        start()
        for ((written, values, expected) in cases) {
            val name = "$type enabled=$written data=$values"
            rule.runOnUiThread {
                layout = """{"type":"$type","id":"f","width":200,"height":100,"background":"#0000FF",
                    "disabledBackground":"#999999","onClick":"@{go}"${written?.let { ""","enabled":$it""" } ?: ""}$extra}"""
                data = values + mapOf("go" to { calls++; Unit })
            }
            rule.waitForIdle()
            if (coloured) {
                val drawn = rule.onNodeWithTag("s").captureToImage().toPixelMap()[190, 90]
                assertEquals("$name: the colour", if (expected) Color.Blue else grey, drawn)
            }
            val marked = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
            assertEquals("$name: disabled()", !expected, marked)
            val operated = when (type) {
                "TextField", "TextView" -> runCatching { rule.onNode(hasSetTextAction()).performTextInput("z") }.isSuccess
                "SelectBox" -> {
                    val before = roots()
                    rule.onNodeWithTag("s").performTouchInput { click(at) }
                    rule.waitForIdle()
                    roots() > before
                }
                else -> {
                    val before = calls
                    rule.onNodeWithTag("s").performTouchInput { click(at) }
                    rule.waitForIdle()
                    calls > before
                }
            }
            assertEquals("$name: operated", expected, operated)
        }
    }

    @Test fun view() = theRows("View", "")
    @Test fun label() = theRows("Label", ""","text":"a"""")
    @Test fun button() = theRows("Button", ""","text":"a"""")
    @Test fun textField() = theRows("TextField", "")
    @Test fun textView() = theRows("TextView", "")
    @Test fun selectBox() = theRows("SelectBox", ""","items":["a","b"]""")
    @Test fun dateSelectBox() = theRows("SelectBox", ""","selectItemType":"Date"""")
    @Test fun switch() = theRows("Switch", "", Offset(100f, 50f), coloured = false)
    @Test fun labelledCheckBox() = theRows("CheckBox", ""","label":"a"""", Offset(20f, 50f), coloured = false)
    @Test fun checkBox() = theRows("CheckBox", "", Offset(100f, 50f), coloured = false)
    @Test fun radio() = theRows("Radio", ""","items":["a"]""", Offset(20f, 25f), coloured = false)
    @Test fun slider() = theRows("Slider", "", Offset(150f, 50f), coloured = false)
    @Test fun segment() = theRows("Segment", ""","items":["a","b"]""", Offset(150f, 24f), coloured = false)
}
