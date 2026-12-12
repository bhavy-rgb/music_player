package app.scorp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.scorp.queue.RepeatMode
import app.scorp.state.ScorpViewModel
import app.scorp.theme.ScorpFonts

@Composable
fun TransportBar(
    vm: ScorpViewModel,
    onToggleQueue: () -> Unit,
    onToggleLyrics: () -> Unit,
    activePanel: SidePanel,
) {
    val palette = LocalScorp.current
    val playback by vm.playback.collectAsState()
    val queue by vm.queue.collectAsState()

    Column(Modifier.fillMaxWidth().background(palette.raised)) {
        Hairline()
        SeekBar(
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            enabled = playback.trackId != null,
            onSeek = { vm.seekTo(it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )

        Row(
            Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NowPlaying(playback.trackId != null, playback.title, playback.artist)

            Spacer(Modifier.width(24.dp))

            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportIcon(
                    icon = Icon.Shuffle,
                    active = queue.shuffle,
                    onClick = { vm.toggleShuffle() },
                )
                Spacer(Modifier.width(6.dp))
                TransportIcon(icon = Icon.Previous, onClick = { vm.previous() }, size = 18.dp)
                Spacer(Modifier.width(6.dp))

                Box(
                    Modifier
                        .size(42.dp)
                        .background(palette.accent, CircleShape)
                        .clickable(onClick = { vm.togglePlay() })
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    ScorpIcon(
                        if (playback.isPlaying) Icon.Pause else Icon.Play,
                        size = 17.dp,
                        tint = if (palette.isDark) palette.base else palette.base,
                    )
                }

                Spacer(Modifier.width(6.dp))
                TransportIcon(icon = Icon.Next, onClick = { vm.next() }, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                TransportIcon(
                    icon = if (queue.repeatMode == RepeatMode.ONE) Icon.RepeatOne else Icon.Repeat,
                    active = queue.repeatMode != RepeatMode.OFF,
                    onClick = { vm.cycleRepeat() },
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScorpIcon(
                        if (playback.volume <= 0.01f) Icon.Mute else Icon.Volume,
                        size = 15.dp,
                        tint = palette.muted,
                    )
                    VolumeSlider(volume = playback.volume, onChange = { vm.setVolume(it) })
                }

                TransportIcon(
                    icon = Icon.Lyrics,
                    active = activePanel == SidePanel.Lyrics,
                    onClick = onToggleLyrics,
                )
                TransportIcon(
                    icon = Icon.Queue,
                    active = activePanel == SidePanel.Queue,
                    onClick = onToggleQueue,
                )
            }
        }
    }
}

@Composable
private fun NowPlaying(hasTrack: Boolean, title: String, artist: String) {
    val palette = LocalScorp.current

    Row(
        Modifier.width(268.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(46.dp)
                .background(palette.overlay, RoundedCornerShape(5.dp))
                .border(1.dp, palette.line, RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (hasTrack && title.isNotBlank()) title.take(1).uppercase() else "·",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = ScorpFonts.display),
                color = palette.faint,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (hasTrack) title else "Nothing playing",
                style = MaterialTheme.typography.titleMedium,
                color = if (hasTrack) palette.text else palette.muted,
                maxLines = 1,
            )
            Text(
                text = if (hasTrack) artist else "Pick a track to begin",
                style = MaterialTheme.typography.bodySmall,
                color = palette.faint,
                maxLines = 1,
            )
        }
    }
}

private fun Icon.label(): String = when (this) {
    Icon.Play -> "Play"
    Icon.Pause -> "Pause"
    Icon.Next -> "Next track"
    Icon.Previous -> "Previous track"
    Icon.Shuffle -> "Shuffle"
    Icon.Repeat -> "Repeat"
    Icon.RepeatOne -> "Repeat one"
    Icon.Queue -> "Queue"
    Icon.Lyrics -> "Lyrics"
    Icon.Volume -> "Volume"
    Icon.Mute -> "Muted"
    Icon.Close -> "Close"
    else -> name
}

@Composable
fun TransportIcon(
    icon: Icon,
    onClick: () -> Unit,
    active: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 15.dp,
    enabled: Boolean = true,
) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()

    val tint = when {
        !enabled -> palette.faint
        active -> palette.accent
        hovered -> palette.text
        else -> palette.muted
    }

    Box(
        Modifier
            .size(32.dp)
            .background(if (hovered) palette.overlay else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(5.dp))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .border(
                1.dp,
                if (focused) palette.accent else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(5.dp),
            )
            .semantics { contentDescription = icon.label() },
        contentAlignment = Alignment.Center,
    ) {
        ScorpIcon(icon, size = size, tint = tint)
    }
}

@Composable
private fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalScorp.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(1f) }

    val progress = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val shown = if (dragging) dragFraction else progress

    Box(
        modifier
            .height(20.dp)
            .fillMaxWidth()
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, durationMs) {
                if (!enabled || durationMs <= 0) return@pointerInput
                detectTapGestures { offset ->
                    onSeek(((offset.x / width) * durationMs).toLong())
                }
            }
            .pointerInput(enabled, durationMs) {
                if (!enabled || durationMs <= 0) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFraction = (offset.x / width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragging = false
                        onSeek((dragFraction * durationMs).toLong())
                    },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    dragFraction = (change.position.x / width).coerceIn(0f, 1f)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val barHeight = 3.dp.toPx()
            val y = (size.height - barHeight) / 2f
            val radius = CornerRadius(barHeight / 2f)
            drawRoundRect(palette.line, Offset(0f, y), Size(size.width, barHeight), radius)
            if (shown > 0f) {
                drawRoundRect(palette.accent, Offset(0f, y), Size(size.width * shown, barHeight), radius)
            }
        }
    }
}

@Composable
private fun VolumeSlider(volume: Float, onChange: (Float) -> Unit) {
    val palette = LocalScorp.current
    var width by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(volume) }
    val shown = if (dragging) dragFraction else volume

    Box(
        Modifier
            .width(78.dp)
            .height(20.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFraction = (offset.x / width).coerceIn(0f, 1f)
                        onChange(dragFraction)
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    dragFraction = (change.position.x / width).coerceIn(0f, 1f)
                    onChange(dragFraction)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / width).coerceIn(0f, 1f)
                    onChange(fraction)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val barHeight = 3.dp.toPx()
            val y = (size.height - barHeight) / 2f
            val radius = CornerRadius(barHeight / 2f)
            drawRoundRect(palette.line, Offset(0f, y), Size(size.width, barHeight), radius)
            drawRoundRect(palette.muted, Offset(0f, y), Size(size.width * shown, barHeight), radius)
        }
    }
}
