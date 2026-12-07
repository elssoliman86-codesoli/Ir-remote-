package com.nexus.remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import com.nexus.remote.domain.DeviceCategory
import com.nexus.remote.ui.theme.NexusColors

/**
 * Hand-drawn illustrations for the device categories (100 x 100 design grid), so the home screen
 * shows recognisable devices instead of a text list.
 */
@Composable
fun CategoryIcon(
    category: DeviceCategory,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    accent: Color = NexusColors.Accent
) {
    Canvas(modifier) {
        val unit = size.minDimension / 100f
        scale(unit, unit, pivot = Offset.Zero) {
            when (category) {
                DeviceCategory.TV -> drawTv(tint, accent)
                DeviceCategory.AC -> drawAc(tint, accent)
                DeviceCategory.SATELLITE -> drawSatellite(tint, accent)
                DeviceCategory.TV_BOX -> drawTvBox(tint, accent)
                DeviceCategory.PROJECTOR -> drawProjector(tint, accent)
                DeviceCategory.AUDIO -> drawAudio(tint, accent)
                DeviceCategory.DVD -> drawDvd(tint, accent)
                DeviceCategory.FAN -> drawFan(tint, accent)
                DeviceCategory.OTHER -> drawOther(tint, accent)
            }
        }
    }
}

private fun line(tint: Color) = Stroke(width = 5f, cap = StrokeCap.Round)

private fun DrawScope.drawTv(tint: Color, accent: Color) {
    drawRoundRect(accent.copy(alpha = 0.18f), Offset(13f, 23f), Size(74f, 44f), CornerRadius(4f))
    drawRoundRect(tint, Offset(8f, 18f), Size(84f, 54f), CornerRadius(8f), style = line(tint))
    drawLine(tint, Offset(34f, 87f), Offset(66f, 87f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(tint, Offset(50f, 74f), Offset(50f, 86f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawCircle(accent, 3f, Offset(80f, 64f))
}

private fun DrawScope.drawAc(tint: Color, accent: Color) {
    drawRoundRect(tint, Offset(6f, 20f), Size(88f, 38f), CornerRadius(9f), style = line(tint))
    drawLine(tint, Offset(18f, 46f), Offset(82f, 46f), strokeWidth = 4f, cap = StrokeCap.Round)
    drawCircle(accent, 3f, Offset(80f, 32f))
    drawLine(accent, Offset(26f, 68f), Offset(26f, 84f), strokeWidth = 4.5f, cap = StrokeCap.Round)
    drawLine(accent, Offset(50f, 68f), Offset(50f, 92f), strokeWidth = 4.5f, cap = StrokeCap.Round)
    drawLine(accent, Offset(74f, 68f), Offset(74f, 84f), strokeWidth = 4.5f, cap = StrokeCap.Round)
}

private fun DrawScope.drawSatellite(tint: Color, accent: Color) {
    drawArc(
        color = tint, startAngle = 10f, sweepAngle = 150f, useCenter = false,
        topLeft = Offset(10f, 20f), size = Size(60f, 60f), style = line(tint)
    )
    drawLine(tint, Offset(40f, 50f), Offset(76f, 20f), strokeWidth = 4f, cap = StrokeCap.Round)
    drawCircle(accent, 5f, Offset(78f, 18f))
    drawLine(tint, Offset(36f, 76f), Offset(36f, 92f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(tint, Offset(22f, 92f), Offset(50f, 92f), strokeWidth = 5f, cap = StrokeCap.Round)
}

private fun DrawScope.drawTvBox(tint: Color, accent: Color) {
    drawRoundRect(tint, Offset(8f, 34f), Size(84f, 34f), CornerRadius(8f), style = line(tint))
    drawCircle(accent, 4f, Offset(24f, 51f))
    drawLine(tint, Offset(46f, 51f), Offset(78f, 51f), strokeWidth = 4f, cap = StrokeCap.Round)
    drawLine(accent, Offset(30f, 22f), Offset(50f, 14f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    drawLine(accent, Offset(70f, 22f), Offset(50f, 14f), strokeWidth = 3.5f, cap = StrokeCap.Round)
}

private fun DrawScope.drawProjector(tint: Color, accent: Color) {
    drawRoundRect(tint, Offset(6f, 38f), Size(70f, 34f), CornerRadius(9f), style = line(tint))
    drawCircle(accent.copy(alpha = 0.25f), 11f, Offset(56f, 55f))
    drawCircle(tint, 11f, Offset(56f, 55f), style = line(tint))
    drawLine(accent, Offset(82f, 46f), Offset(97f, 34f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    drawLine(accent, Offset(82f, 64f), Offset(97f, 76f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    drawLine(tint, Offset(20f, 78f), Offset(20f, 84f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(tint, Offset(62f, 78f), Offset(62f, 84f), strokeWidth = 5f, cap = StrokeCap.Round)
}

private fun DrawScope.drawAudio(tint: Color, accent: Color) {
    drawRoundRect(tint, Offset(24f, 8f), Size(52f, 84f), CornerRadius(9f), style = line(tint))
    drawCircle(accent, 6f, Offset(50f, 26f))
    drawCircle(tint, 17f, Offset(50f, 64f), style = line(tint))
    drawCircle(accent, 6f, Offset(50f, 64f))
}

private fun DrawScope.drawDvd(tint: Color, accent: Color) {
    drawCircle(tint, 41f, Offset(50f, 50f), style = line(tint))
    drawCircle(tint, 11f, Offset(50f, 50f), style = line(tint))
    drawCircle(accent, 3.5f, Offset(50f, 50f))
    drawArc(
        color = accent, startAngle = 200f, sweepAngle = 55f, useCenter = false,
        topLeft = Offset(22f, 22f), size = Size(56f, 56f), style = Stroke(width = 4f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawFan(tint: Color, accent: Color) {
    drawCircle(tint, 44f, Offset(50f, 50f), style = Stroke(width = 4f))
    for (angle in listOf(0f, 120f, 240f)) {
        rotate(angle, pivot = Offset(50f, 50f)) {
            drawOval(tint.copy(alpha = 0.9f), Offset(42f, 10f), Size(16f, 34f))
        }
    }
    drawCircle(accent, 7f, Offset(50f, 50f))
}

private fun DrawScope.drawOther(tint: Color, accent: Color) {
    val coords = listOf(24f, 50f, 76f)
    for ((i, y) in coords.withIndex()) {
        for ((j, x) in coords.withIndex()) {
            drawCircle(if ((i + j) % 2 == 0) tint else accent, 6f, Offset(x, y))
        }
    }
}
