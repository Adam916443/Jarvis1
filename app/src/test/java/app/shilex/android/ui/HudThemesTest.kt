package app.shilex.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HudThemesTest {
    @Test
    fun fiveThemesWithDistinctLooks() {
        assertEquals(5, HudTheme.entries.size)
        assertEquals(5, HudTheme.entries.map { it.id }.toSet().size)
        assertEquals(5, HudTheme.entries.map { it.primary }.toSet().size)
        assertEquals(5, HudTheme.entries.map { it.order }.toSet().size)
    }

    @Test
    fun everyThemeShowsEveryHomeBlockExactlyOnce() {
        HudTheme.entries.forEach { t ->
            assertEquals(t.id, HomeBlock.entries.toSet(), t.order.toSet())
            assertEquals(t.id, HomeBlock.entries.size, t.order.size)
        }
    }

    @Test
    fun unknownIdFallsBackToJarvis() {
        assertEquals(HudTheme.Jarvis, HudTheme.of(null))
        assertEquals(HudTheme.Jarvis, HudTheme.of("nope"))
        assertEquals(HudTheme.Matrix, HudTheme.of("matrix"))
    }

    @Test
    fun textIsReadableOnEveryBackground() {
        fun lum(c: androidx.compose.ui.graphics.Color): Double {
            fun f(v: Float): Double = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
        }
        HudTheme.entries.forEach { t ->
            fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
                val l1 = maxOf(lum(a), lum(b)); val l2 = minOf(lum(a), lum(b)); return (l1 + 0.05) / (l2 + 0.05)
            }
            assertTrue("${t.id} text", ratio(t.text, t.background) >= 7.0)
            assertTrue("${t.id} muted", ratio(t.muted, t.background) >= 4.5)
            assertTrue("${t.id} accent", ratio(t.primary, t.background) >= 4.5)
        }
    }
}
