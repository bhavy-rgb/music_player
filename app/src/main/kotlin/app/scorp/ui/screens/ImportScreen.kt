package app.scorp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import app.scorp.model.MatchStatus
import app.scorp.state.ScorpViewModel
import app.scorp.theme.ScorpFonts
import app.scorp.ui.GhostButton
import app.scorp.ui.Hairline
import app.scorp.ui.Icon
import app.scorp.ui.LocalScorp
import app.scorp.ui.ScorpButton
import app.scorp.ui.ScorpTextField
import app.scorp.ui.SectionLabel
import app.scorp.ui.StatusPill
import app.scorp.ui.formatTime

@Composable
fun ImportScreen(vm: ScorpViewModel, onOpenSettings: () -> Unit) {
    val palette = LocalScorp.current
    val spotify by vm.spotify.collectAsState()
    val settings by vm.settings.collectAsState()
    val library by vm.library.collectAsState()

    var url by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf(settings.spotifyClientId) }

    Column(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 28.dp)) {
        Text("Import", style = MaterialTheme.typography.displaySmall, color = palette.text)
        Spacer(Modifier.height(6.dp))
        Text(
            "Scorp reads playlist metadata and matches it to files you already own. It never downloads audio.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.muted,
        )

        Spacer(Modifier.height(24.dp))

        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.raised, RoundedCornerShape(8.dp))
                .border(1.dp, palette.line, RoundedCornerShape(8.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Spotify", style = MaterialTheme.typography.headlineSmall, color = palette.text)
                    Text(
                        if (spotify.connected) "Account connected" else "Sign in with your own account",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.faint,
                    )
                }
                StatusPill(
                    text = if (spotify.connected) "connected" else "not connected",
                    positive = spotify.connected,
                )
            }

            Hairline()

            if (!spotify.connected) {
                Text(
                    "Create an app at developer.spotify.com, add http://127.0.0.1:43821/callback as a redirect URI, then paste the client id. No client secret is used: Scorp signs in with PKCE and never sees your password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScorpTextField(
                        value = clientId,
                        onValueChange = {
                            clientId = it
                            vm.setClientId(it)
                        },
                        placeholder = "Client id",
                        modifier = Modifier.weight(1f),
                        monospace = true,
                    )
                    ScorpButton(
                        label = if (spotify.busy) "Waiting" else "Connect",
                        onClick = { vm.connectSpotify() },
                        primary = true,
                        enabled = !spotify.busy,
                        icon = Icon.Link,
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScorpTextField(
                        value = url,
                        onValueChange = { url = it },
                        placeholder = "Paste a playlist link or a share link from the Spotify app",
                        modifier = Modifier.weight(1f),
                    )
                    ScorpButton(
                        label = if (spotify.busy) "Reading" else "Import",
                        onClick = { vm.importPlaylist(url) },
                        primary = true,
                        enabled = !spotify.busy,
                        icon = Icon.Import,
                    )
                    GhostButton("Disconnect", onClick = { vm.disconnectSpotify() })
                }
            }

            spotify.status?.let { status ->
                Text(status, style = MaterialTheme.typography.bodySmall, color = palette.faint)
            }
            spotify.progress?.let { (done, total) ->
                Text(
                    "Matched $done of $total",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = ScorpFonts.numeric),
                    color = palette.accent,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        val preview = spotify.preview
        if (preview == null) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text(
                    "Library: ${library.size} tracks available for matching.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.faint,
                )
            }
            return@Column
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionLabel("Review")
                Text(preview.name, style = MaterialTheme.typography.headlineSmall, color = palette.text)
                Text(
                    "${preview.matchedCount} matched · ${preview.referenceCount} references · ${preview.items.size} rows",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScorpButton("Save playlist", onClick = { vm.savePreviewPlaylist() }, primary = true, icon = Icon.Check)
                GhostButton("Discard", onClick = { vm.discardPreview() }, icon = Icon.Close)
            }
        }

        Spacer(Modifier.height(12.dp))
        Hairline()

        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(preview.items) { index, item ->
                val matched = item.status == MatchStatus.MATCHED
                Row(
                    Modifier.fillMaxWidth().height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        (index + 1).toString().padStart(2, '0'),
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
                    StatusPill(if (matched) "matched" else "reference", matched)
                }
            }
        }
    }
}
