package app.shilex.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * A fixed design drawn in its own units (dp and sp as measured on the mock-up), scaled to fit the
 * screen and centred. Every layout and text size then keeps the exact proportions of the design.
 */
@Composable
fun DesignCanvas(designWidth: Float, designHeight: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val scale = minOf(constraints.maxWidth / (designWidth * density.density), constraints.maxHeight / (designHeight * density.density))
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, fontScale = 1f)) {
            Box(Modifier.size(designWidth.dp, designHeight.dp), content = content)
        }
    }
}
