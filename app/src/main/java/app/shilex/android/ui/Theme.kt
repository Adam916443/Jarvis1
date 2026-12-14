package app.shilex.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun typeFor(theme: HudTheme): Typography {
    val f = theme.font
    return Typography(
        displaySmall = TextStyle(fontFamily = f, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Light, letterSpacing = 5.sp),
        headlineSmall = TextStyle(fontFamily = f, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Light, letterSpacing = 3.sp),
        titleLarge = TextStyle(fontFamily = f, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 6.sp),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
        titleSmall = TextStyle(fontFamily = f, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 2.5.sp),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = f, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.sp),
        labelMedium = TextStyle(fontFamily = f, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.5.sp),
    )
}

/** Always a dark HUD look (the user picks one of five in Settings → Theme). */
@Composable
fun ShilexTheme(content: @Composable () -> Unit) {
    HudPalette.load(LocalContext.current)
    val theme = HudPalette.current
    MaterialTheme(
        colorScheme = remember(theme) { theme.colorScheme() },
        typography = remember(theme) { typeFor(theme) },
        shapes = remember(theme) { Shapes(small = theme.corners[0], medium = theme.corners[1], large = theme.corners[2]) },
        content = content,
    )
}

// Short names the screens use; they follow the chosen theme.
val Accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
val Background: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
val Surface: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
val Muted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
/** The second HUD colour of the chosen theme, used with [Accent] in card borders and glows. */
val ElectricBlue: Color get() = HudPalette.current.second
/** The bright highlight of the chosen theme (orb core, clock digits). */
val Ice: Color get() = HudPalette.current.ice
val Warning: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.tertiary
