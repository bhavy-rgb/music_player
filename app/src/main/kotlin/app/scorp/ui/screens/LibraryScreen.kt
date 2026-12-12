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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import app.scorp.model.Track
import app.scorp.state.ScorpViewModel
import app.scorp.theme.ScorpFonts
import app.scorp.ui.EmptyState
import app.scorp.ui.FolderPickerDialog
import app.scorp.ui.backdrop.BackdropMood
import app.scorp.ui.backdrop.CinematicBackdrop
import app.scorp.ui.backdrop.rememberLandingProgress
import app.scorp.ui.GhostButton
import app.scorp.ui.Hairline
import app.scorp.ui.Icon
import app.scorp.ui.LocalScorp
import app.scorp.ui.ScorpButton
import app.scorp.ui.ScorpIcon
import app.scorp.ui.ScorpTextField
import app.scorp.ui.SectionLabel
import app.scorp.ui.TransportIcon
import app.scorp.ui.formatTime

private enum class SortKey(val label: String) {
    Title("Title"),
    Artist("Artist"),
    Album("Album"),
    Added("Added"),
}

@Composable
fun LibraryScreen(vm: ScorpViewModel) {
    val palette = LocalScorp.current
    val library by vm.library.collectAsState()
    val playback by vm.playback.collectAsState()
    val scan by vm.scan.collectAsState()
    val settings by vm.settings.collectAsState()

    var query by remember { mutableStateOf("") }
    var sortKey by remember { mutableStateOf(SortKey.Title) }
    var pickerOpen by remember { mutableStateOf(false) }

    val shown = remember(library, query, sortKey) {
        val needle = query.trim().lowercase()
        val filtered = if (needle.isEmpty()) {
            library
        } else {
            library.filter {
                it.title.lowercase().contains(needle) ||
                    it.artist.lowercase().contains(needle) ||
                    it.album.lowercase().contains(needle)
            }
        }
        when (sortKey) {
            SortKey.Title -> filtered.sortedBy { it.title.lowercase() }
            SortKey.Artist -> filtered.sortedWith(
                compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.trackNumber ?: 0 }),
            )
            SortKey.Album -> filtered.sortedWith(
                compareBy({ it.album.lowercase() }, { it.trackNumber ?: 0 }),
            )
            SortKey.Added -> filtered.sortedByDescending { it.addedAt }
        }
    }

    val landing = rememberLandingProgress(
        target = 1f,
        durationMs = 4_400,
        reducedMotion = settings.reducedMotion,
    )
    val contentAlpha = (landing * 4f).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize()) {
        CinematicBackdrop(
            progress = landing,
            mood = BackdropMood.Home,
            modifier = Modifier.fillMaxWidth().height(360.dp).align(Alignment.TopCenter),
        )

    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = contentAlpha
                translationY = (1f - contentAlpha) * 18f
            }
            .padding(horizontal = 36.dp, vertical = 28.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Library", style = MaterialTheme.typography.displaySmall, color = palette.text)
                Text(
                    text = when {
                        scan.running -> "Scanning ${scan.current}"
                        library.isEmpty() -> "No tracks yet"
                        else -> "${library.size} tracks in ${settings.libraryRoots.size} folders"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ScorpTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search",
                    modifier = Modifier.width(230.dp),
                )
                ScorpButton(
                    label = if (scan.running) "Scanning" else "Add folder",
                    onClick = { pickerOpen = true },
                    icon = Icon.Folder,
                    enabled = !scan.running,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        if (library.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = "Point Scorp at your music",
                    body = "Scorp reads the files you already own. Pick a folder and it indexes titles, artists and albums, then plays them through its own C++ engine.",
                    action = {
                        ScorpButton(
                            label = "Choose a folder",
                            onClick = { pickerOpen = true },
                            primary = true,
                            icon = Icon.Folder,
                        )
                    },
                )
            }
            return@Column
        }

        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("#", Modifier.width(38.dp))
            SectionLabel("Title", Modifier.weight(1f))
            SectionLabel("Album", Modifier.weight(0.75f))
            SectionLabel("Time", Modifier.width(60.dp))
            Spacer(Modifier.width(34.dp))
        }
        Hairline()

        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(shown, key = { _, track -> track.id }) { index, track ->
                TrackRow(
                    index = index + 1,
                    track = track,
                    isCurrent = track.id == playback.trackId,
                    isPlaying = playback.isPlaying,
                    onPlay = { vm.playTrack(track, shown) },
                    onQueue = { vm.queueNext(track) },
                )
            }
        }
    }

    }

    if (pickerOpen) {
        FolderPickerDialog(
            onDismiss = { pickerOpen = false },
            onSelect = { path ->
                pickerOpen = false
                vm.addFolder(path)
            },
        )
    }
}

@Composable
private fun TrackRow(
    index: Int,
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(
                when {
                    isCurrent -> palette.overlay
                    hovered -> palette.raised
                    else -> Color.Transparent
                },
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onPlay)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(38.dp), contentAlignment = Alignment.CenterStart) {
            if (isCurrent) {
                ScorpIcon(
                    icon = if (isPlaying) Icon.Pause else Icon.Play,
                    size = 10.dp,
                    tint = palette.accent,
                )
            } else {
                Text(
                    index.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = ScorpFonts.numeric),
                    color = palette.faint,
                )
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) palette.accent else palette.text,
                maxLines = 1,
            )
            Text(
                track.displayArtist,
                style = MaterialTheme.typography.bodySmall,
                color = palette.faint,
                maxLines = 1,
            )
        }

        Text(
            track.displayAlbum,
            style = MaterialTheme.typography.bodySmall,
            color = palette.muted,
            maxLines = 1,
            modifier = Modifier.weight(0.75f),
        )

        Text(
            formatTime(track.durationMs),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = ScorpFonts.numeric),
            color = palette.faint,
            modifier = Modifier.width(60.dp),
        )

        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            if (hovered) {
                TransportIcon(icon = Icon.Queue, onClick = onQueue, size = 13.dp)
            }
        }
    }
}
