package com.yq.travel.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 个人资料卡的等高线纹理。 */
@Composable
fun Contours(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        scale(size.width / 170, size.height / 120, Offset.Zero) {
            val contour = Brush.horizontalGradient(listOf(Color.Transparent, Ink.copy(.2f), Ink.copy(.09f)), 0f, 170f)
            for (n in 0 until 29) {
                val r = 8 + n * 4.15f
                val path = Path()
                for (i in 0..118) {
                    val theta = i * 2 * PI / 118
                    val w = (r * (1 + .18 * sin(theta * 3 + n * .12) + .07 * cos(theta * 5))).toFloat()
                    val x = 118 + w * cos(theta).toFloat() + .34f * w * sin(theta).toFloat()
                    val y = 62 + w * sin(theta).toFloat() * .85f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, contour, style = Stroke(.62f))
            }
        }
    }
}

@Composable
fun BudgetTicks(ratio: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val count = (size.width / 5.dp.toPx()).toInt().coerceAtLeast(1)
        repeat(count) { i ->
            val x = (i + .5f) * size.width / count
            drawLine(if (i < count * ratio) Pine else Line, Offset(x, 0f), Offset(x, size.height),
                2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
