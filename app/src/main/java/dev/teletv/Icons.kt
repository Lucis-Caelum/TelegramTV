package dev.teletv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Иконки нарисованы на Canvas (сетка 24x24, обводка 2, круглые окончания),
 * поэтому не требуют внешних библиотек иконок.
 */
enum class TvIcon {
    SEARCH, SETTINGS, DOWNLOAD, SEND, CLOSE,
    CHEVRON_RIGHT, CHEVRON_LEFT, CHEVRON_UP, CHEVRON_DOWN, ARROW_DOWN,
    PLAY, PAUSE, SKIP_NEXT, SKIP_PREV, REPLAY_10, FORWARD_10,
    PIN, FOLDER, ARCHIVE, CHAT, USER, PLUS, FILE, TRASH, MIC,
    EYE, EYE_OFF, CHECK, LOGOUT, NOTE, QUALITY, SPEED, CAPTIONS
}

@Composable
fun TvIconView(icon: TvIcon, tint: Color, modifier: Modifier = Modifier, boxSize: Dp = dpx(34)) {
    Canvas(modifier.size(boxSize)) {
        val s = size.width / 24f
        val strokeWidth = 2f * s
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun pt(x: Float, y: Float) = Offset(x * s, y * s)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, pt(x1, y1), pt(x2, y2), strokeWidth = strokeWidth, cap = StrokeCap.Round)
        }

        fun poly(vararg points: Float, close: Boolean = false, fill: Boolean = false) {
            val path = Path()
            var i = 0
            while (i + 1 < points.size) {
                if (i == 0) path.moveTo(points[i] * s, points[i + 1] * s)
                else path.lineTo(points[i] * s, points[i + 1] * s)
                i += 2
            }
            if (close) path.close()
            drawPath(path, tint, style = if (fill) Fill else stroke)
        }

        when (icon) {
            TvIcon.SEARCH -> {
                drawCircle(tint, 7f * s, pt(10.5f, 10.5f), style = stroke)
                line(15.8f, 15.8f, 21f, 21f)
            }
            TvIcon.SETTINGS -> {
                drawCircle(tint, 3f * s, pt(12f, 12f), style = stroke)
                drawCircle(tint, 6.4f * s, pt(12f, 12f), style = stroke)
                for (i in 0 until 8) {
                    val angle = i * (Math.PI / 4).toFloat()
                    val c = cos(angle)
                    val d = sin(angle)
                    line(12f + 6.4f * c, 12f + 6.4f * d, 12f + 9.6f * c, 12f + 9.6f * d)
                }
            }
            TvIcon.DOWNLOAD -> {
                line(12f, 4f, 12f, 14.5f)
                poly(7.5f, 10.5f, 12f, 15f, 16.5f, 10.5f)
                poly(5f, 15.5f, 5f, 19.5f, 19f, 19.5f, 19f, 15.5f)
            }
            TvIcon.SEND -> {
                poly(3f, 11f, 21f, 3f, 14f, 21f, 11.5f, 13f, close = true, fill = true)
                poly(3f, 11f, 21f, 3f, 14f, 21f, 11.5f, 13f, close = true)
            }
            TvIcon.CLOSE -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
            TvIcon.CHEVRON_RIGHT -> poly(9f, 5f, 16f, 12f, 9f, 19f)
            TvIcon.CHEVRON_LEFT -> poly(15f, 5f, 8f, 12f, 15f, 19f)
            TvIcon.CHEVRON_UP -> poly(5f, 15f, 12f, 8f, 19f, 15f)
            TvIcon.CHEVRON_DOWN -> poly(5f, 9f, 12f, 16f, 19f, 9f)
            TvIcon.ARROW_DOWN -> {
                line(12f, 5f, 12f, 19f)
                poly(6f, 13f, 12f, 19f, 18f, 13f)
            }
            TvIcon.PLAY -> {
                poly(7f, 4.5f, 19.5f, 12f, 7f, 19.5f, close = true, fill = true)
                poly(7f, 4.5f, 19.5f, 12f, 7f, 19.5f, close = true)
            }
            TvIcon.PAUSE -> {
                drawRoundRect(tint, pt(6.2f, 4.5f), Size(4f * s, 15f * s), CornerRadius(1.4f * s))
                drawRoundRect(tint, pt(13.8f, 4.5f), Size(4f * s, 15f * s), CornerRadius(1.4f * s))
            }
            TvIcon.SKIP_NEXT -> {
                poly(6f, 5f, 15.5f, 12f, 6f, 19f, close = true, fill = true)
                poly(6f, 5f, 15.5f, 12f, 6f, 19f, close = true)
                line(18.5f, 5f, 18.5f, 19f)
            }
            TvIcon.SKIP_PREV -> {
                poly(18f, 5f, 8.5f, 12f, 18f, 19f, close = true, fill = true)
                poly(18f, 5f, 8.5f, 12f, 18f, 19f, close = true)
                line(5.5f, 5f, 5.5f, 19f)
            }
            TvIcon.REPLAY_10, TvIcon.FORWARD_10 -> {
                val forward = icon == TvIcon.FORWARD_10
                val start = if (forward) -45f else -135f
                val sweep = if (forward) 270f else -270f
                drawArc(tint, start, sweep, false, pt(4f, 5f), Size(16f * s, 16f * s), style = stroke)
                val endRad = Math.toRadians((start + sweep).toDouble()).toFloat()
                val ex = 12f + 8f * cos(endRad)
                val ey = 13f + 8f * sin(endRad)
                val tx = if (forward) -sin(endRad) else sin(endRad)
                val ty = if (forward) cos(endRad) else -cos(endRad)
                for (sign in listOf(1f, -1f)) {
                    val a = 0.75f * sign
                    val bx = -tx
                    val by = -ty
                    val rx = bx * cos(a) - by * sin(a)
                    val ry = bx * sin(a) + by * cos(a)
                    line(ex, ey, ex + rx * 3.6f, ey + ry * 3.6f)
                }
                val digit = Stroke(width = 1.5f * s, cap = StrokeCap.Round)
                drawLine(tint, pt(9.6f, 10.8f), pt(9.6f, 15.8f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
                drawOval(tint, pt(12f, 10.8f), Size(3.4f * s, 5f * s), style = digit)
            }
            TvIcon.PIN -> {
                // Канцелярская кнопка, повёрнутая на 40 градусов: узнаётся даже в мелком размере.
                rotate(40f, pivot = pt(12f, 12f)) {
                    drawRoundRect(tint, pt(8f, 2.2f), Size(8f * s, 2.8f * s), CornerRadius(1.2f * s))
                    poly(10f, 5f, 14f, 5f, 14.4f, 10f, 17.5f, 13f, 6.5f, 13f, 9.6f, 10f, close = true, fill = true)
                    line(12f, 13f, 12f, 21.5f)
                }
            }
            TvIcon.FOLDER -> poly(3f, 6.5f, 9.5f, 6.5f, 11.5f, 9f, 21f, 9f, 21f, 19f, 3f, 19f, close = true)
            TvIcon.ARCHIVE -> {
                drawRoundRect(tint, pt(3.5f, 4f), Size(17f * s, 5f * s), CornerRadius(1.5f * s), style = stroke)
                poly(5f, 9f, 5f, 19.5f, 19f, 19.5f, 19f, 9f)
                line(10f, 13f, 14f, 13f)
            }
            TvIcon.CHAT -> {
                drawRoundRect(
                    tint, pt(3.5f, 4.5f), Size(17f * s, 12f * s),
                    CornerRadius(3f * s), style = stroke
                )
                poly(8f, 16.5f, 8f, 20.5f, 12.5f, 16.5f)
            }
            TvIcon.USER -> {
                drawCircle(tint, 3.8f * s, pt(12f, 8f), style = stroke)
                drawArc(
                    tint, 180f, 180f, false, pt(5f, 14f), Size(14f * s, 12f * s), style = stroke
                )
            }
            TvIcon.PLUS -> {
                line(12f, 5f, 12f, 19f)
                line(5f, 12f, 19f, 12f)
            }
            TvIcon.FILE -> {
                poly(6f, 3f, 14f, 3f, 19f, 8f, 19f, 21f, 6f, 21f, close = true)
                poly(14f, 3f, 14f, 8f, 19f, 8f)
                line(9f, 13f, 16f, 13f)
                line(9f, 17f, 16f, 17f)
            }
            TvIcon.TRASH -> {
                line(4f, 7f, 20f, 7f)
                poly(9f, 7f, 9f, 4.5f, 15f, 4.5f, 15f, 7f)
                poly(6.5f, 7f, 7.5f, 20f, 16.5f, 20f, 17.5f, 7f)
            }
            TvIcon.MIC -> {
                drawRoundRect(
                    tint, pt(9f, 3f), Size(6f * s, 11f * s),
                    CornerRadius(3f * s), style = stroke
                )
                drawArc(
                    tint, 0f, 180f, false, pt(5.5f, 8f), Size(13f * s, 11f * s), style = stroke
                )
                line(12f, 19.5f, 12f, 22f)
                line(9f, 22f, 15f, 22f)
            }
            TvIcon.EYE -> {
                drawOval(tint, pt(2.5f, 7f), Size(19f * s, 10f * s), style = stroke)
                drawCircle(tint, 2.4f * s, pt(12f, 12f))
            }
            TvIcon.EYE_OFF -> {
                drawOval(tint, pt(2.5f, 7f), Size(19f * s, 10f * s), style = stroke)
                line(4f, 20f, 20f, 4f)
            }
            TvIcon.CHECK -> poly(5f, 12.5f, 10f, 17.5f, 19f, 7f)
            TvIcon.LOGOUT -> {
                poly(10f, 4f, 5f, 4f, 5f, 20f, 10f, 20f)
                line(10f, 12f, 20f, 12f)
                poly(16f, 8f, 20f, 12f, 16f, 16f)
            }
            TvIcon.NOTE -> {
                drawCircle(tint, 3f * s, pt(8f, 17.5f))
                line(11f, 17.5f, 11f, 5f)
                line(11f, 5f, 18f, 7.5f)
            }
            TvIcon.QUALITY -> {
                drawRoundRect(
                    tint, pt(2.5f, 5.5f), Size(19f * s, 13f * s),
                    CornerRadius(3f * s), style = stroke
                )
                line(7f, 9.5f, 7f, 14.5f)
                line(11f, 9.5f, 11f, 14.5f)
                line(7f, 12f, 11f, 12f)
                poly(13.5f, 9.5f, 15.5f, 9.5f, 17.5f, 11f, 17.5f, 13f, 15.5f, 14.5f, 13.5f, 14.5f, close = true)
            }
            TvIcon.SPEED -> {
                drawArc(
                    tint, 180f, 180f, false, pt(3f, 5f), Size(18f * s, 18f * s), style = stroke
                )
                line(12f, 14f, 16.5f, 9f)
                drawCircle(tint, 1.4f * s, pt(12f, 14f))
            }
            TvIcon.CAPTIONS -> {
                drawRoundRect(
                    tint, pt(2.5f, 5.5f), Size(19f * s, 13f * s),
                    CornerRadius(3f * s), style = stroke
                )
                line(6.5f, 11f, 10.5f, 11f)
                line(13f, 11f, 17.5f, 11f)
                line(6.5f, 14.5f, 13f, 14.5f)
            }
        }
    }
}
