package app.scorp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A hand-built icon set.
 *
 * Drawn on a 24 unit grid with a single stroke weight so the whole interface
 * reads as one hand. No icon library, no mixed metaphors, no emoji.
 */
enum class Icon {
    Play, Pause, Next, Previous, Shuffle, Repeat, RepeatOne, Queue, Lyrics,
    Search, Folder, Settings, Import, Volume, Mute, Close, Check, Link, Chevron, Up, Trash,
}

@Composable
fun ScorpIcon(
    icon: Icon,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = Color.Unspecified,
    strokeWidth: Float = 1.6f,
    filled: Boolean = false,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val color = if (tint == Color.Unspecified) Color.Black else tint
        val stroke = Stroke(width = strokeWidth * s, cap = StrokeCap.Round)

        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, p(x1, y1), p(x2, y2), strokeWidth * s, StrokeCap.Round)

        fun path(build: Path.() -> Unit, filledShape: Boolean) {
            val path = Path().apply { build() }
            if (filledShape) drawPath(path, color) else drawPath(path, color, style = stroke)
        }

        when (icon) {
            Icon.Play -> path({
                moveTo(8 * s, 5 * s); lineTo(19 * s, 12 * s); lineTo(8 * s, 19 * s); close()
            }, filledShape = filled || true)

            Icon.Pause -> {
                drawRoundRect(color, p(8f, 5f), Size(2.6f * s, 14f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s))
                drawRoundRect(color, p(13.4f, 5f), Size(2.6f * s, 14f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s))
            }

            Icon.Next -> {
                path({ moveTo(6 * s, 5 * s); lineTo(15 * s, 12 * s); lineTo(6 * s, 19 * s); close() }, true)
                drawRoundRect(color, p(16.6f, 5f), Size(2.2f * s, 14f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s))
            }

            Icon.Previous -> {
                path({ moveTo(18 * s, 5 * s); lineTo(9 * s, 12 * s); lineTo(18 * s, 19 * s); close() }, true)
                drawRoundRect(color, p(5.2f, 5f), Size(2.2f * s, 14f * s), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * s))
            }

            Icon.Shuffle -> {
                line(3f, 7f, 8f, 7f); line(8f, 7f, 16f, 17f); line(16f, 17f, 21f, 17f)
                line(3f, 17f, 8f, 17f); line(8f, 17f, 16f, 7f); line(16f, 7f, 21f, 7f)
                line(18f, 4.6f, 21f, 7f); line(21f, 7f, 18f, 9.4f)
                line(18f, 14.6f, 21f, 17f); line(21f, 17f, 18f, 19.4f)
            }

            Icon.Repeat -> {
                path({
                    moveTo(6f * s, 8f * s); lineTo(17f * s, 8f * s)
                    moveTo(17f * s, 8f * s); lineTo(14.4f * s, 5.4f * s)
                }, false)
                line(14.6f, 5.6f, 17f, 8f); line(17f, 8f, 14.6f, 10.4f)
                line(18f, 16f, 7f, 16f)
                line(7f, 16f, 9.4f, 13.6f); line(7f, 16f, 9.4f, 18.4f)
            }

            Icon.RepeatOne -> {
                line(6f, 8f, 17f, 8f)
                line(14.6f, 5.6f, 17f, 8f); line(17f, 8f, 14.6f, 10.4f)
                line(18f, 16f, 7f, 16f)
                line(7f, 16f, 9.4f, 13.6f); line(7f, 16f, 9.4f, 18.4f)
                line(11.6f, 10.6f, 12.6f, 10.2f); line(12.6f, 10.2f, 12.6f, 13.8f)
            }

            Icon.Queue -> {
                line(3.5f, 7f, 13f, 7f); line(3.5f, 12f, 13f, 12f); line(3.5f, 17f, 9f, 17f)
                path({ moveTo(15.5f * s, 12.6f * s); lineTo(20.5f * s, 15.4f * s); lineTo(15.5f * s, 18.2f * s); close() }, true)
            }

            Icon.Lyrics -> {
                line(5f, 6f, 19f, 6f); line(5f, 10.5f, 15f, 10.5f); line(5f, 15f, 19f, 15f); line(5f, 19.5f, 12f, 19.5f)
            }

            Icon.Search -> {
                drawCircle(color, radius = 5.4f * s, center = p(10.5f, 10.5f), style = stroke)
                line(14.6f, 14.6f, 19.5f, 19.5f)
            }

            Icon.Folder -> {
                path({
                    moveTo(3.5f * s, 8f * s); lineTo(3.5f * s, 18.5f * s); lineTo(20.5f * s, 18.5f * s)
                    lineTo(20.5f * s, 8f * s); lineTo(11.5f * s, 8f * s); lineTo(9.5f * s, 5.5f * s); lineTo(3.5f * s, 5.5f * s); close()
                }, false)
            }

            Icon.Settings -> {
                line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f)
                drawCircle(color, radius = 2.1f * s, center = p(9f, 7f), style = Stroke(1.6f * s))
                drawCircle(color, radius = 2.1f * s, center = p(15f, 12f), style = Stroke(1.6f * s))
                drawCircle(color, radius = 2.1f * s, center = p(8f, 17f), style = Stroke(1.6f * s))
            }

            Icon.Import -> {
                line(12f, 4f, 12f, 14f); line(8.5f, 10.6f, 12f, 14f); line(15.5f, 10.6f, 12f, 14f)
                path({ moveTo(4.5f * s, 16f * s); lineTo(4.5f * s, 20f * s); lineTo(19.5f * s, 20f * s); lineTo(19.5f * s, 16f * s) }, false)
            }

            Icon.Volume -> {
                path({ moveTo(4f * s, 9.5f * s); lineTo(7f * s, 9.5f * s); lineTo(11f * s, 5.5f * s); lineTo(11f * s, 18.5f * s); lineTo(7f * s, 14.5f * s); lineTo(4f * s, 14.5f * s); close() }, true)
                drawArc(color, startAngle = -55f, sweepAngle = 110f, useCenter = false,
                    topLeft = p(9.5f, 6.5f), size = Size(7f * s, 11f * s), style = stroke)
            }

            Icon.Mute -> {
                path({ moveTo(4f * s, 9.5f * s); lineTo(7f * s, 9.5f * s); lineTo(11f * s, 5.5f * s); lineTo(11f * s, 18.5f * s); lineTo(7f * s, 14.5f * s); lineTo(4f * s, 14.5f * s); close() }, true)
                line(15f, 9.5f, 20f, 14.5f); line(20f, 9.5f, 15f, 14.5f)
            }

            Icon.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }

            Icon.Check -> { line(5f, 12.5f, 10f, 17.5f); line(10f, 17.5f, 19f, 6.5f) }

            Icon.Link -> {
                drawArc(color, startAngle = 130f, sweepAngle = 220f, useCenter = false,
                    topLeft = p(3.5f, 8f), size = Size(11f * s, 8f * s), style = stroke)
                drawArc(color, startAngle = 130f, sweepAngle = 220f, useCenter = false,
                    topLeft = p(9.5f, 8f), size = Size(11f * s, 8f * s), style = stroke)
            }

            Icon.Chevron -> { line(9f, 5.5f, 15.5f, 12f); line(15.5f, 12f, 9f, 18.5f) }

            Icon.Up -> { line(12f, 19f, 12f, 5.5f); line(12f, 5.5f, 6.5f, 11f); line(12f, 5.5f, 17.5f, 11f) }

            Icon.Trash -> {
                line(5f, 7f, 19f, 7f); line(9.5f, 7f, 9.5f, 4.5f); line(9.5f, 4.5f, 14.5f, 4.5f); line(14.5f, 4.5f, 14.5f, 7f)
                path({ moveTo(6.5f * s, 7f * s); lineTo(7.6f * s, 19.5f * s); lineTo(16.4f * s, 19.5f * s); lineTo(17.5f * s, 7f * s) }, false)
            }
        }
    }
}
