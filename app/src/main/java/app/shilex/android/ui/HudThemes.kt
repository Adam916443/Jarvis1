package app.shilex.android.ui

import android.content.Context
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.shilex.android.data.Settings as AppSettings

/** The blocks of the idle Home screen; each theme shows them in its own order. */
enum class HomeBlock { Clock, Orb, Wordmark, Status, Greeting, Suggestion, Vision, Quick, Features, Recent }

/**
 * Five looks for the app. A theme is colours + corner style + type + the order of the Home
 * cards, so each one feels different, not just recoloured.
 */
enum class HudTheme(
    val id: String,
    val label: String,
    val blurb: String,
    val primary: Color,
    val second: Color,
    /** The bright highlight (orb core, big clock). */
    val ice: Color,
    val background: Color,
    val panel: Color,
    val text: Color,
    val muted: Color,
    val warning: Color,
    val font: FontFamily,
    val corners: List<CornerBasedShape>,
    val order: List<HomeBlock>,
) {
    Jarvis(
        "jarvis", "Jarvis Cyan", "Cold cyan HUD, cut corners, clock first",
        Color(0xFF00E5FF), Color(0xFF2F8CFF), Color(0xFFE6FBFF), Color(0xFF020812), Color(0xFF071A2E),
        Color(0xFFD6F7FF), Color(0xFF6FA0AF), Color(0xFFFFB454), FontFamily.Monospace,
        listOf(CutCornerShape(6.dp), CutCornerShape(12.dp), CutCornerShape(18.dp)),
        listOf(HomeBlock.Clock, HomeBlock.Orb, HomeBlock.Wordmark, HomeBlock.Status, HomeBlock.Greeting,
            HomeBlock.Suggestion, HomeBlock.Vision, HomeBlock.Quick, HomeBlock.Features, HomeBlock.Recent),
    ),
    Stark(
        "stark", "Stark Gold", "Red and gold armour, orb on top, shortcuts right under it",
        Color(0xFFFFC53D), Color(0xFFE5382F), Color(0xFFFFF3D6), Color(0xFF0B0504), Color(0xFF1F0E0A),
        Color(0xFFFFEBD0), Color(0xFFB08A6A), Color(0xFF7CFFB2), FontFamily.SansSerif,
        listOf(CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp), CutCornerShape(topStart = 22.dp, bottomEnd = 22.dp), CutCornerShape(topStart = 30.dp, bottomEnd = 30.dp)),
        listOf(HomeBlock.Orb, HomeBlock.Status, HomeBlock.Quick, HomeBlock.Vision, HomeBlock.Wordmark,
            HomeBlock.Suggestion, HomeBlock.Greeting, HomeBlock.Clock, HomeBlock.Features, HomeBlock.Recent),
    ),
    Matrix(
        "matrix", "Matrix Green", "Terminal green, sharp square panels, status and activity first",
        Color(0xFF2BFF7A), Color(0xFF00B34A), Color(0xFFD8FFE6), Color(0xFF000A04), Color(0xFF062012),
        Color(0xFFCFFFE0), Color(0xFF5E9E78), Color(0xFFFFE14D), FontFamily.Monospace,
        listOf(RoundedCornerShape(0.dp), RoundedCornerShape(0.dp), RoundedCornerShape(0.dp)),
        listOf(HomeBlock.Status, HomeBlock.Orb, HomeBlock.Recent, HomeBlock.Quick, HomeBlock.Suggestion,
            HomeBlock.Features, HomeBlock.Clock, HomeBlock.Greeting, HomeBlock.Vision, HomeBlock.Wordmark),
    ),
    Nebula(
        "nebula", "Nebula Violet", "Violet and pink glow, soft round panels, greeting first",
        Color(0xFFB794FF), Color(0xFFFF4FD8), Color(0xFFF3EAFF), Color(0xFF080414), Color(0xFF1A0F33),
        Color(0xFFEDE3FF), Color(0xFF9A86C4), Color(0xFFFFC857), FontFamily.SansSerif,
        listOf(RoundedCornerShape(14.dp), RoundedCornerShape(24.dp), RoundedCornerShape(32.dp)),
        listOf(HomeBlock.Greeting, HomeBlock.Orb, HomeBlock.Status, HomeBlock.Suggestion, HomeBlock.Vision,
            HomeBlock.Quick, HomeBlock.Wordmark, HomeBlock.Clock, HomeBlock.Features, HomeBlock.Recent),
    ),
    Sunset(
        "sunset", "Sunset Ember", "Warm orange and rose, serif titles, quiet and minimal",
        Color(0xFFFF8A4C), Color(0xFFFF3D81), Color(0xFFFFEBDD), Color(0xFF110609), Color(0xFF2A1015),
        Color(0xFFFFE6D9), Color(0xFFB88478), Color(0xFF7DE3FF), FontFamily.Serif,
        listOf(RoundedCornerShape(10.dp), RoundedCornerShape(16.dp), RoundedCornerShape(20.dp)),
        listOf(HomeBlock.Wordmark, HomeBlock.Orb, HomeBlock.Status, HomeBlock.Clock, HomeBlock.Suggestion,
            HomeBlock.Quick, HomeBlock.Greeting, HomeBlock.Features, HomeBlock.Vision, HomeBlock.Recent),
    );

    fun colorScheme(): ColorScheme = darkColorScheme(
        primary = primary,
        onPrimary = background,
        primaryContainer = primary.copy(alpha = 0.22f).compositeOver(background),
        onPrimaryContainer = ice,
        secondary = muted,
        tertiary = warning,
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = panel,
        onSurfaceVariant = muted,
        surfaceContainer = panel.copy(alpha = 0.6f).compositeOver(background),
        outline = primary.copy(alpha = 0.45f).compositeOver(background),
        outlineVariant = primary.copy(alpha = 0.25f).compositeOver(background),
        error = Color(0xFFFF6E6E),
    )

    companion object {
        fun of(id: String?): HudTheme = entries.firstOrNull { it.id == id } ?: Jarvis
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

/**
 * The theme in use. Compose state, so changing it in Settings repaints every screen at once,
 * and plain code (canvas drawing) can read the second colour without being @Composable.
 */
object HudPalette {
    var current by mutableStateOf(HudTheme.Jarvis)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        current = HudTheme.of(AppSettings(context.applicationContext).theme)
    }

    fun choose(context: Context, theme: HudTheme) {
        loaded = true
        AppSettings(context.applicationContext).theme = theme.id
        current = theme
    }
}
