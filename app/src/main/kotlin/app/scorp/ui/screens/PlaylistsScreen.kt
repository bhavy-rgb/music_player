package app.scorp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import app.scorp.model.MatchStatus
import app.scorp.model.Playlist
import app.scorp.model.PlaylistItem
import app.scorp.state.ScorpViewModel
import app.scorp.theme.ScorpFonts
import app.scorp.ui.EmptyState
import app.scorp.ui.GhostButton
import app.scorp.ui.Hairline
import app.scorp.ui.Icon
import app.scorp.ui.LocalScorp
import app.scorp.ui.ScorpButton
import app.scorp.ui.ScorpIcon
import app.scorp.ui.SectionLabel
import app.scorp.ui.StatusPill
import app.scorp.ui.formatTime

@Composable
fun PlaylistsScreen(vm: ScorpViewModel) {
    val palette = LocalScorp.current
    val playlists by vm.playlists.collectAsState()
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = playlists.firstOrNull { it.id == selectedId } ?: playlists.firstOrNull()

    Column(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 28.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Playlists", style = MaterialTheme.typography.displaySmall, color = palette.text)
                Text(
                    "${playlists.size} saved · imported metadata only, never audio",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        if (playlists.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = "Nothing imported yet",
                    body = "Import a Spotify playlist and Scorp will line it up against the files you own. Rows without a local file stay as references you can open in the browser.",
                )
            }
            return@Column
        }

        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(280.dp).fillMaxHeight()) {
                SectionLabel("Saved")
                Spacer(Modifier.height(8.dp))
                LazyColumn {
                    itemsIndexed(playlists, key = { _, p -> p.id }) { _, playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            selected = playlist.id == selected?.id,
                            onClick = { selectedId = playlist.id },
                        )
                    }
                }
            }

            Box(Modifier.width(1.dp).fillMaxHeight().background(palette.line))

            if (selected == null) {
                Box(Modifier.weight(1f))
            } else {
                PlaylistDetail(
                    playlist = selected,
                    onPlay = { vm.playPlaylist(selected) },
                    onPlayItem = { id -> vm.playTrackById(id) },
                    onOpen = { url -> vm.openUrl(url) },
                    onDelete = {
                        vm.deletePlaylist(selected.id)
                        selectedId = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Column(
        Modifier
            .fillMaxWidth()
            .background(
                when {
                    selected -> palette.overlay
                    hovered -> palette.raised
                    else -> Color.Transparent
                },
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(playlist.name, style = MaterialTheme.typography.titleSmall, color = palette.text, maxLines = 1)
        Text(
            "${playlist.matchedCount} matched · ${playlist.referenceCount} references",
            style = MaterialTheme.typography.bodySmall,
            color = palette.faint,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlaylistDetail(
    playlist: Playlist,
    onPlay: () -> Unit,
    onPlayItem: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalScorp.current

    Column(modifier.fillMaxHeight().padding(start = 28.dp)) {
        Text(playlist.name, style = MaterialTheme.typography.headlineSmall, color = palette.text, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Text(
            listOfNotNull(playlist.ownerName, playlist.sourceUrl?.let { "Spotify" }).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = palette.faint,
            maxLines = 1,
        )

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScorpButton("Play matched", onClick = onPlay, primary = true, icon = Icon.Play)
            playlist.sourceUrl?.let { url ->
                ScorpButton("Open source", onClick = { onOpen(url) }, icon = Icon.Link)
            }
            GhostButton("Delete", onClick = onDelete, icon = Icon.Trash)
        }

        Spacer(Modifier.height(20.dp))
        Hairline()
        Spacer(Modifier.height(10.dp))

        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(playlist.items, key = { index, item -> "$index-${item.title}" }) { index, item ->
                ItemRow(
                    index = index + 1,
                    item = item,
                    onOpen = onOpen,
                    onPlay = { item.trackId?.let(onPlayItem) },
                )
            }
        }
    }
}

@Composable
private fun ItemRow(index: Int, item: PlaylistItem, onOpen: (String) -> Unit, onPlay: () -> Unit) {
    val palette = LocalScorp.current
    val matched = item.status == MatchStatus.MATCHED

    Row(
        Modifier.fillMaxWidth().height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            index.toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = ScorpFonts.numeric),
            color = palette.faint,
            modifier = Modifier.width(26.dp),
        )

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, color = palette.text, maxLines = 1)
            Text(item.artist, style = MaterialTheme.typography.bodySmall, color = palette.faint, maxLines = 1)
        }

        Text(
            formatTime(item.durationMs),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = ScorpFonts.numeric),
            color = palette.faint,
        )

        StatusPill(text = if (matched) "local" else "reference", positive = matched)

        Box(Modifier.width(58.dp), contentAlignment = Alignment.CenterEnd) {
            if (matched) {
                GhostButton("Play", onClick = onPlay)
            } else {
                item.sourceUrl?.let { url ->
                    GhostButton("Open", onClick = { onOpen(url) })
                }
            }
        }
    }
}
