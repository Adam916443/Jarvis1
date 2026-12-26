package app.shilex.android.ui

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

enum class Ic { Home, Apps, Media, Browser, Settings, About, Wifi, Battery, Check, Bolt, Search, Music, Mic, Prev, Next, Pause, Play, Folder, Stop, Keyboard }

/** Flat line/solid icons drawn on a 24-unit grid, so they stay crisp at any size and take the theme colours. */
@Composable
fun HudIcon(kind: Ic, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        withTransform({ scale(u, u, pivot = Offset.Zero) }) { draw(kind, tint) }
    }
}

private fun poly(vararg p: Float): Path = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
    close()
}

private fun DrawScope.draw(kind: Ic, c: Color) {
    val line = Stroke(2.2f, cap = StrokeCap.Round)
    when (kind) {
        Ic.Home -> drawPath(poly(12f, 3f, 2.5f, 11f, 5f, 11f, 5f, 20.5f, 10f, 20.5f, 10f, 14f, 14f, 14f, 14f, 20.5f, 19f, 20.5f, 19f, 11f, 21.5f, 11f), c)
        Ic.Apps -> listOf(3f to 3f, 14f to 3f, 3f to 14f, 14f to 14f).forEach { (x, y) ->
            drawRoundRect(c, Offset(x, y), Size(7f, 7f), CornerRadius(1.6f))
        }
        Ic.Media, Ic.Play -> drawPath(poly(6.5f, 3.5f, 20.5f, 12f, 6.5f, 20.5f), c)
        Ic.Browser -> {
            drawCircle(c, 9f, Offset(12f, 12f), style = Stroke(1.8f))
            drawOval(c, Offset(8f, 3f), Size(8f, 18f), style = Stroke(1.6f))
            drawLine(c, Offset(3f, 12f), Offset(21f, 12f), 1.6f)
            drawLine(c, Offset(4.5f, 7.5f), Offset(19.5f, 7.5f), 1.4f)
            drawLine(c, Offset(4.5f, 16.5f), Offset(19.5f, 16.5f), 1.4f)
        }
        Ic.Settings -> {
            drawCircle(c, 3.2f, Offset(12f, 12f), style = Stroke(2.2f))
            drawCircle(c, 6.6f, Offset(12f, 12f), style = Stroke(2.4f))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                drawLine(c, Offset(12f + 7.9f * cos(a).toFloat(), 12f + 7.9f * sin(a).toFloat()),
                    Offset(12f + 10.6f * cos(a).toFloat(), 12f + 10.6f * sin(a).toFloat()), 3f, StrokeCap.Round)
            }
        }
        Ic.About -> {
            drawCircle(c, 9.5f, Offset(12f, 12f), style = Stroke(2f))
            drawCircle(c, 1.3f, Offset(12f, 7.6f))
            drawLine(c, Offset(12f, 11f), Offset(12f, 17f), 2.4f, StrokeCap.Round)
        }
        Ic.Wifi -> {
            for (r in listOf(15f, 10.5f, 6f)) {
                drawArc(c, -135f, 90f, false, Offset(12f - r, 19f - r), Size(2 * r, 2 * r), style = line)
            }
            drawCircle(c, 1.7f, Offset(12f, 19f))
        }
        Ic.Battery -> {
            drawRoundRect(c, Offset(2f, 7f), Size(17f, 10f), CornerRadius(2f))
            drawRoundRect(c, Offset(19.6f, 10f), Size(2.4f, 4f), CornerRadius(1f))
        }
        Ic.Check -> drawPath(Path().apply { moveTo(4.5f, 12.5f); lineTo(9.8f, 17.8f); lineTo(19.5f, 6.5f) }, c, style = Stroke(3f, cap = StrokeCap.Round))
        Ic.Bolt -> drawPath(poly(13.5f, 1.5f, 4.5f, 13.5f, 11f, 13.5f, 9.5f, 22.5f, 19.5f, 9.5f, 13f, 9.5f), c)
        Ic.Search -> {
            drawCircle(c, 6.6f, Offset(10f, 10f), style = Stroke(2.6f))
            drawLine(c, Offset(15.2f, 15.2f), Offset(21f, 21f), 2.8f, StrokeCap.Round)
        }
        Ic.Music -> {
            drawCircle(c, 3.2f, Offset(7.6f, 18f))
            drawCircle(c, 3.2f, Offset(17f, 16f))
            drawLine(c, Offset(10.6f, 18f), Offset(10.6f, 5f), 2.2f)
            drawLine(c, Offset(20f, 16f), Offset(20f, 3.5f), 2.2f)
            drawPath(poly(10.6f, 5f, 20f, 3.2f, 20f, 7f, 10.6f, 8.8f), c)
        }
        Ic.Mic -> {
            drawRoundRect(c, Offset(8.5f, 2.5f), Size(7f, 12.5f), CornerRadius(3.5f))
            drawArc(c, 0f, 180f, false, Offset(5f, 6f), Size(14f, 12f), style = Stroke(2f, cap = StrokeCap.Round))
            drawLine(c, Offset(12f, 18f), Offset(12f, 21.5f), 2f, StrokeCap.Round)
            drawLine(c, Offset(8.5f, 21.5f), Offset(15.5f, 21.5f), 2f, StrokeCap.Round)
        }
        Ic.Prev -> { drawRect(c, Offset(4.5f, 5f), Size(2.4f, 14f)); drawPath(poly(19.5f, 5f, 8.5f, 12f, 19.5f, 19f), c) }
        Ic.Next -> { drawRect(c, Offset(17.1f, 5f), Size(2.4f, 14f)); drawPath(poly(4.5f, 5f, 15.5f, 12f, 4.5f, 19f), c) }
        Ic.Pause -> { drawRoundRect(c, Offset(5.5f, 4.5f), Size(4.4f, 15f), CornerRadius(1.2f)); drawRoundRect(c, Offset(14.1f, 4.5f), Size(4.4f, 15f), CornerRadius(1.2f)) }
        Ic.Folder -> drawPath(poly(2.5f, 5.5f, 9.5f, 5.5f, 12f, 8f, 21.5f, 8f, 21.5f, 19.5f, 2.5f, 19.5f), c)
        Ic.Stop -> drawRoundRect(c, Offset(6f, 6f), Size(12f, 12f), CornerRadius(2f))
        Ic.Keyboard -> {
            drawRoundRect(c, Offset(2f, 5.5f), Size(20f, 13f), CornerRadius(2.5f), style = Stroke(1.8f))
            for (i in 0 until 4) drawCircle(c, 1f, Offset(6f + i * 4f, 10f))
            drawLine(c, Offset(7f, 14.5f), Offset(17f, 14.5f), 1.8f, StrokeCap.Round)
        }
    }
}
