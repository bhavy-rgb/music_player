package app.scorp.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Scorp's palette.
 *
 * Warm paper on ink, one ember accent. Deliberately no gradients, no neon and
 * no second accent colour: the library is the loudest thing on screen and the
 * chrome should stay quiet around it.
 */
object Ink {
    val base = Color(0xFF0E0E10)
    val raised = Color(0xFF16161A)
    val overlay = Color(0xFF1D1D22)
    val line = Color(0xFF2A2A30)
    val text = Color(0xFFEDE8DF)
    val muted = Color(0xFF9A948A)
    val faint = Color(0xFF6B6660)
    val ember = Color(0xFFC9714A)
    val emberDim = Color(0xFF7E4630)
    val sage = Color(0xFF8AA08C)
    val alert = Color(0xFFD2695E)
}

object Paper {
    val base = Color(0xFFF6F2EA)
    val raised = Color(0xFFEDE7DC)
    val overlay = Color(0xFFE3DCCC)
    val line = Color(0xFFD3CBB9)
    val text = Color(0xFF1B1A18)
    val muted = Color(0xFF6A6459)
    val faint = Color(0xFF8C8577)
    val ember = Color(0xFFA9502B)
    val emberDim = Color(0xFFC58B70)
    val sage = Color(0xFF4F6B54)
    val alert = Color(0xFFA63A2E)
}

val ScorpDarkScheme = darkColorScheme(
    primary = Ink.ember,
    onPrimary = Ink.base,
    background = Ink.base,
    onBackground = Ink.text,
    surface = Ink.raised,
    onSurface = Ink.text,
    surfaceVariant = Ink.overlay,
    onSurfaceVariant = Ink.muted,
    outline = Ink.line,
    error = Ink.alert,
)

val ScorpLightScheme = lightColorScheme(
    primary = Paper.ember,
    onPrimary = Paper.base,
    background = Paper.base,
    onBackground = Paper.text,
    surface = Paper.raised,
    onSurface = Paper.text,
    surfaceVariant = Paper.overlay,
    onSurfaceVariant = Paper.muted,
    outline = Paper.line,
    error = Paper.alert,
)

/** The colours in use, resolved once per theme change. */
data class ScorpPalette(
    val base: Color,
    val raised: Color,
    val overlay: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentDim: Color,
    val positive: Color,
    val alert: Color,
    val isDark: Boolean,
)

val DarkPalette = ScorpPalette(
    base = Ink.base, raised = Ink.raised, overlay = Ink.overlay, line = Ink.line,
    text = Ink.text, muted = Ink.muted, faint = Ink.faint, accent = Ink.ember,
    accentDim = Ink.emberDim, positive = Ink.sage, alert = Ink.alert, isDark = true,
)

val LightPalette = ScorpPalette(
    base = Paper.base, raised = Paper.raised, overlay = Paper.overlay, line = Paper.line,
    text = Paper.text, muted = Paper.muted, faint = Paper.faint, accent = Paper.ember,
    accentDim = Paper.emberDim, positive = Paper.sage, alert = Paper.alert, isDark = false,
)
