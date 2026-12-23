package com.kotlinjsonui.dynamic.helpers

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertArrayEquals
import org.junit.Test

/**
 * The intervals dashedBorder / dottedBorder hand to PathEffect.dashPathEffect, which takes pixels: dp turned into
 * pixels for the screen's density, as iOS draws them in points (dashed 6 and 3 whatever the width; dotted the
 * width and twice it). They were the dp numbers read as pixels, so at density 3 the dashes were a third as long
 * and the line looked solid.
 */
class BorderPatternTest {

    private val d1 = Density(1f)
    private val d3 = Density(3f)

    @Test
    fun dashedIs6And3DpAtDensity1() = assertArrayEquals(floatArrayOf(6f, 3f), BorderPattern.dashed(d1), 0f)

    @Test
    fun dashedIs6And3DpAtDensity3() = assertArrayEquals(floatArrayOf(18f, 9f), BorderPattern.dashed(d3), 0f)

    @Test
    fun dottedIsTheWidthAndTwiceItAtDensity1() =
        assertArrayEquals(floatArrayOf(2f, 4f), BorderPattern.dotted(2.dp, d1), 0f)

    @Test
    fun dottedIsTheWidthAndTwiceItAtDensity3() =
        assertArrayEquals(floatArrayOf(6f, 12f), BorderPattern.dotted(2.dp, d3), 0f)

    @Test
    fun dottedFollowsTheWidth() {
        assertArrayEquals(floatArrayOf(1.5f, 3f), BorderPattern.dotted(0.5.dp, d3), 0f)
        assertArrayEquals(floatArrayOf(12f, 24f), BorderPattern.dotted(4.dp, d3), 0f)
    }
}
