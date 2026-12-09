package app.scorp.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.scorp.ui.LocalScorp

/**
 * Applies the palette and the type scale once, at the root.
 *
 * Screens read colours from [LocalScorp] rather than MaterialTheme's scheme so
 * that a widget never accidentally picks up a default Material tint.
 */
@Composable
fun ScorpTheme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalScorp provides palette) {
        MaterialTheme(
            colorScheme = if (dark) ScorpDarkScheme else ScorpLightScheme,
            typography = ScorpTypography,
            content = content,
        )
    }
}
