package app.shilex.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import kotlin.math.sin
import kotlin.random.Random

/** The night sky behind everything: deep gradient, a soft glow and stars. */
@Composable
fun NightBackdrop(modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.background
    val glow = ElectricBlue
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(lerp(bg, glow, 0.22f), lerp(bg, glow, 0.07f), bg)))
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.30f), Color.Transparent), Offset(size.width * 0.5f, size.height * 0.6f), size.width * 0.6f),
            size.width * 0.6f, Offset(size.width * 0.5f, size.height * 0.6f))
        val rnd = Random(11)
        repeat(70) {
            drawCircle(Color.White.copy(alpha = 0.15f + rnd.nextFloat() * 0.45f), 0.6f + rnd.nextFloat() * 1.4f,
                Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height * 0.6f))
        }
    }
}

/**
 * The moon and the mountain ridges. Fractions are of this box, so inside the design canvas they
 * land exactly where the mock-up has them; on a phone the same box sits at the bottom.
 */
@Composable
fun NightHorizon(modifier: Modifier = Modifier, moonX: Float = 0.618f, moonY: Float = 0.173f, moonR: Float = 0.049f, ridgeTop: Float = 0.56f) {
    val bg = MaterialTheme.colorScheme.background
    val edge = ElectricBlue
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val c = Offset(w * moonX, h * moonY)
        val r = w * moonR
        drawCircle(Brush.radialGradient(listOf(edge.copy(alpha = 0.35f), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
        drawCircle(Brush.radialGradient(listOf(lerp(bg, Color.White, 0.55f), lerp(bg, edge, 0.35f), lerp(bg, Color.Black, 0.5f)), c - Offset(r * 0.5f, r * 0.4f), r * 1.7f), r, c)
        for ((i, k) in listOf(0.0f, 0.5f, 1.0f).withIndex()) {
            val top = h * (ridgeTop + 0.07f * i)
            val amp = h * (0.13f - 0.025f * i)
            val path = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w + 8f) {
                    val t = x / w
                    val y = top - amp * (0.5f + 0.5f * sin(t * (9f + 4f * i) + k * 3f) * 0.6f + 0.4f * sin(t * (23f + 5f * i) + k * 7f) * 0.5f) * (0.55f + 0.45f * sin(t * 3.1f + k))
                    lineTo(x, y)
                    x += 8f
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, Brush.verticalGradient(listOf(lerp(bg, edge, 0.22f - 0.05f * i), lerp(bg, Color.Black, 0.15f * (i + 1))), top - amp, h))
        }
    }
}
