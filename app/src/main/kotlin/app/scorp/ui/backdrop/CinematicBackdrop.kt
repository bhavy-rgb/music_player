package app.scorp.ui.backdrop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.scorp.theme.Motion
import app.scorp.ui.LocalScorp

enum class BackdropMood { Login, Home }

/**
 * The frame sequence, played behind the interface.
 *
 * Two treatments rather than one: the lock screen is full bleed with a heavy
 * left scrim, so the copy stays readable and the forest reads as depth; the
 * library shows a shorter band that fades into the page, so the backdrop never
 * competes with a list of track names.
 */
@Composable
fun CinematicBackdrop(
    progress: Float,
    mood: BackdropMood,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val palette = LocalScorp.current
    if (!BackdropFrames.available) {
        Box(modifier.background(palette.base))
        return
    }

    val lastIndex = BackdropFrames.count - 1
    val index = Landing.frameFor(progress, lastIndex)
    // Decode the first frame on the spot: the prefetch below is async, and an
    // empty first paint would flash the plain background.
    var frame by remember {
        mutableStateOf<ImageBitmap?>(BackdropCache.nearest(index) ?: BackdropCache.get(index))
    }

    LaunchedEffect(index) {
        BackdropCache.prefetch(index)
        frame = BackdropCache.get(index) ?: BackdropCache.nearest(index)
    }

    Box(modifier.background(palette.base)) {
        frame?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }

        when (mood) {
            BackdropMood.Login -> {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to palette.base.copy(alpha = 0.86f),
                                0.42f to palette.base.copy(alpha = 0.50f),
                                1.0f to palette.base.copy(alpha = 0.24f),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to palette.base.copy(alpha = 0.30f),
                                0.55f to Color.Transparent,
                                1.0f to palette.base.copy(alpha = 0.72f),
                            ),
                        ),
                )
            }

            BackdropMood.Home -> {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to palette.base.copy(alpha = 0.28f),
                                0.45f to palette.base.copy(alpha = 0.62f),
                                1.0f to palette.base,
                            ),
                        ),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to palette.base.copy(alpha = 0.55f),
                                0.7f to Color.Transparent,
                            ),
                        ),
                )
            }
        }
    }
}

/**
 * Runs the landing sweep once, then holds.
 *
 * [target] is where the camera comes to rest: the lock screen stops early so
 * the forest stays distant, the library runs to the end of the sequence.
 */
@Composable
fun rememberLandingProgress(
    target: Float = 1f,
    durationMs: Int = 4_200,
    reducedMotion: Boolean = false,
): Float {
    val progress = remember { Animatable(if (reducedMotion) target else 0f) }
    LaunchedEffect(target, reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(target)
        } else {
            progress.animateTo(target, tween(durationMs, easing = LinearOutSlowInEasing))
        }
    }
    return progress.value
}
