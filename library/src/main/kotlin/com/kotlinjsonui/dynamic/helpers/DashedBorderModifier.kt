package com.kotlinjsonui.dynamic.helpers

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Extension function to draw dashed or dotted borders
 *
 * NOTE: Lives in the main `kotlinjsonui` module (not `kotlinjsonui-dynamic`) so that
 * generated static Compose views can reference it in Release builds where the dynamic
 * module is `debugImplementation`-only. The `com.kotlinjsonui.dynamic.helpers` package
 * name is preserved for source compatibility with existing generated code and
 * hand-written consumers.
 *
 * @param width The border width
 * @param color The border color
 * @param shape The shape of the border (used to determine corner radius)
 * @param dashPattern The dash pattern as [dashLength, gapLength], in pixels as PathEffect.dashPathEffect takes it
 *   (dashedBorder(width, color, shape) and dottedBorder(...) give theirs in dp)
 * @param cap The stroke cap style (use StrokeCap.Round for dotted borders)
 */
fun Modifier.dashedBorder(
    width: Dp,
    color: Color,
    shape: Shape?,
    dashPattern: FloatArray,
    cap: StrokeCap = StrokeCap.Butt
): Modifier = borderWithPattern(width, color, shape, cap) { dashPattern }

/**
 * The intervals of borderStyle dashed and dotted, in pixels for [density], as iOS draws them (StrokeStyle in
 * SwiftJsonUI and sjui_tools): dashed is 6 and 3 points whatever the width; dotted is the width and twice it,
 * with round caps. They were given as dp numbers but read as pixels, so at density 3 a dash was 2 dp long with a
 * 1 dp gap and the line looked solid, and a dotted line's dots were a third of its width apart.
 */
internal object BorderPattern {
    fun dashed(density: Density): FloatArray = with(density) { floatArrayOf(6.dp.toPx(), 3.dp.toPx()) }

    fun dotted(width: Dp, density: Density): FloatArray = with(density) {
        val w = width.toPx()
        floatArrayOf(w, w * 2)
    }
}

private fun Modifier.borderWithPattern(
    width: Dp,
    color: Color,
    shape: Shape?,
    cap: StrokeCap,
    pattern: DrawScope.() -> FloatArray
): Modifier = this.drawWithContent {
    drawContent()

    val cornerRadius = when (shape) {
        is RoundedCornerShape -> {
            // Get the corner radius from the shape
            val topStart = shape.topStart
            val radiusPx = topStart.toPx(Size(size.width, size.height), this)
            CornerRadius(radiusPx, radiusPx)
        }
        else -> CornerRadius.Zero
    }

    drawRoundRect(
        color = color,
        style = Stroke(
            width = width.toPx(),
            pathEffect = PathEffect.dashPathEffect(pattern()),
            cap = cap
        ),
        cornerRadius = cornerRadius
    )
}

/**
 * Dashed border: 6 dp dashes with 3 dp gaps, whatever the width (BorderPattern.dashed)
 */
fun Modifier.dashedBorder(
    width: Dp,
    color: Color,
    shape: Shape? = null
): Modifier = borderWithPattern(width, color, shape, StrokeCap.Butt) { BorderPattern.dashed(this) }

/**
 * Convenience function for dotted border
 * Dashes as long as the width with gaps twice it, and round caps, for dots (BorderPattern.dotted)
 */
fun Modifier.dottedBorder(
    width: Dp,
    color: Color,
    shape: Shape? = null
): Modifier = borderWithPattern(width, color, shape, StrokeCap.Round) { BorderPattern.dotted(width, this) }
