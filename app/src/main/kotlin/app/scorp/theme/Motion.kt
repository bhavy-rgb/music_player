package app.scorp.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween

/**
 * Motion tokens.
 *
 * Everything here is a decision, not a default: 160ms for state flips the eye
 * is already tracking, 240ms for panels that change layout, and a decelerating
 * curve because these are entrances. Reduced motion collapses every duration
 * to zero rather than swapping in a different animation.
 */
object Motion {
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Exit: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    const val Quick = 160
    const val Normal = 240
    const val Slow = 320

    fun <T> quick(reduced: Boolean) = tween<T>(durationMillis = if (reduced) 0 else Quick, easing = Standard)
    fun <T> normal(reduced: Boolean) = tween<T>(durationMillis = if (reduced) 0 else Normal, easing = Standard)
    fun <T> slow(reduced: Boolean) = tween<T>(durationMillis = if (reduced) 0 else Slow, easing = Standard)
}
