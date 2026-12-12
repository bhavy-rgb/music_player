package app.scorp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import app.scorp.state.ScorpViewModel
import app.scorp.theme.ScorpFonts

@Composable
fun QueuePanel(vm: ScorpViewModel, onClose: () -> Unit) {
    val palette = LocalScorp.current
    val queue by vm.queue.collectAsState()
    val library by vm.library.collectAsState()
    val tracks = remember(library) { library.associateBy { it.id } }

    Column(Modifier.width(340.dp).fillMaxHeight().background(palette.base)) {
        PanelHeader(
            title = "Queue",
            subtitle = if (queue.trackIds.isEmpty()) "empty" else "${queue.index + 1} of ${queue.trackIds.size}",
            onClose = onClose,
        )
        Hairline()

        if (queue.trackIds.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp)) {
                Text(
                    "Play something and it lands here. Queue a track from the library with the plus action.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            return@Column
        }

        LazyColumn(Modifier.fillMaxHeight()) {
            itemsIndexed(queue.trackIds, key = { index, id -> "$id-$index" }) { index, id ->
                val track = tracks[id]
                val isCurrent = index == queue.index
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.jumpToQueue(index) }
                        .background(if (isCurrent) palette.overlay else palette.base)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = ScorpFonts.numeric),
                        color = if (isCurrent) palette.accent else palette.faint,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            track?.title ?: "Missing file",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isCurrent) palette.accent else palette.text,
                            maxLines = 1,
                        )
                        Text(
                            track?.displayArtist ?: " ",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.faint,
                            maxLines = 1,
                        )
                    }
                    Text(
                        formatTime(track?.durationMs ?: 0),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = ScorpFonts.numeric),
                        color = palette.faint,
                    )
                    Box(Modifier.width(22.dp).height(22.dp)) {
                        TransportIcon(
                            icon = Icon.Close,
                            onClick = { vm.removeFromQueue(index) },
                            size = 11.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LyricsPanel(vm: ScorpViewModel, onClose: () -> Unit) {
    val palette = LocalScorp.current
    val lyrics by vm.lyrics.collectAsState()
    val playback by vm.playback.collectAsState()
    val listState = rememberLazyListState()
    val active = lyrics?.activeIndex(playback.positionMs) ?: -1

    LaunchedEffect(active) {
        if (active >= 0 && lyrics != null && lyrics!!.isSynced) {
            listState.animateScrollToItem(active.coerceAtMost((lyrics?.lines?.size ?: 1) - 1))
        }
    }

    Column(Modifier.width(340.dp).fillMaxHeight().background(palette.base)) {
        PanelHeader(
            title = "Lyrics",
            subtitle = when {
                lyrics == null -> "none found"
                lyrics!!.isSynced -> "synced"
                else -> "plain text"
            },
            onClose = onClose,
        )
        Hairline()

        val current = lyrics
        if (current == null || current.lines.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp)) {
                Text(
                    "No lyrics for this track. Drop a .lrc file beside the audio file and press reload.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            Box(Modifier.padding(horizontal = 18.dp)) {
                GhostButton("Reload", onClick = { vm.reloadLyrics() }, icon = Icon.Link)
            }
            return@Column
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxHeight().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(current.lines) { index, line ->
                val isActive = index == active
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = if (isActive) MaterialTheme.typography.titleMedium.fontSize else MaterialTheme.typography.bodyMedium.fontSize,
                        fontStyle = if (current.isSynced) FontStyle.Normal else FontStyle.Italic,
                    ),
                    color = when {
                        !current.isSynced -> palette.muted
                        isActive -> palette.text
                        else -> palette.faint
                    },
                )
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun PanelHeader(title: String, subtitle: String, onClose: () -> Unit) {
    val palette = LocalScorp.current
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 20.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = palette.text)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.faint)
        }
        TransportIcon(icon = Icon.Close, onClick = onClose, size = 13.dp)
    }
}
