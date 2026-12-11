package app.scorp.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.rememberDialogState
import app.scorp.theme.ScorpFonts
import java.io.File

/**
 * Folder chooser, drawn in Scorp's own language.
 *
 * The platform file dialog on Windows looks like a 1990s property sheet and
 * drops the user in an unfamiliar place, so the app carries its own: places on
 * the left, the current folder in the middle, and one button that means "use
 * this folder".
 */
@Composable
fun FolderPickerDialog(onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    Dialog(
        onCloseRequest = onDismiss,
        state = rememberDialogState(width = 760.dp, height = 560.dp),
        title = "Choose a folder",
    ) {
        FolderPickerContent(onDismiss = onDismiss, onSelect = onSelect)
    }
}

/** The dialog body, split out so it can be rendered and tested on its own. */
@Composable
fun FolderPickerContent(
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialFolder: File = startFolder(),
) {
    val palette = LocalScorp.current
    var current by remember { mutableStateOf(initialFolder) }
    val listing = remember(current) { readFolders(current) }
    val folders = listing.getOrNull().orEmpty()

        Row(modifier.fillMaxSize().background(palette.base)) {
            Column(
                Modifier
                    .width(190.dp)
                    .fillMaxHeight()
                    .background(palette.raised)
                    .padding(vertical = 16.dp),
            ) {
                Text(
                    "Places",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.faint,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                Spacer(Modifier.height(10.dp))
                places().forEach { (label, dir) ->
                    PlaceRow(
                        label = label,
                        selected = dir.absolutePath == current.absolutePath,
                        onClick = { current = dir },
                    )
                }
            }

            Box(Modifier.width(1.dp).fillMaxHeight().background(palette.line))

            Column(Modifier.weight(1f).fillMaxHeight().padding(20.dp)) {
                Text(
                    current.name.ifBlank { current.path },
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    breadcrumb(current),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = ScorpFonts.numeric),
                    color = palette.faint,
                    maxLines = 1,
                )

                Spacer(Modifier.height(16.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(
                        label = "Up one level",
                        onClick = { current.parentFile?.let { current = it } },
                        icon = Icon.Up,
                        enabled = current.parentFile != null,
                    )
                }

                Spacer(Modifier.height(10.dp))
                Hairline()

                if (listing.isFailure) {
                    Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 24.dp)) {
                        Text(
                            "This folder cannot be read. Try another place on the left.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.alert,
                        )
                    }
                } else if (folders.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 24.dp)) {
                        Text(
                            "No subfolders here. Use this folder, or go up a level.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                        items(folders, key = { it.absolutePath }) { folder ->
                            FolderRow(folder = folder, onClick = { current = folder })
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Hairline()
                Spacer(Modifier.height(14.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Scorp only reads audio files inside the folders you add.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.faint,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton("Cancel", onClick = onDismiss)
                    ScorpButton(
                        label = "Use this folder",
                        onClick = { onSelect(current.absolutePath) },
                        primary = true,
                        icon = Icon.Check,
                    )
                }
            }
        }
}

@Composable
private fun PlaceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) palette.overlay else if (hovered) palette.base else palette.raised)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        ScorpIcon(Icon.Folder, size = 13.dp, tint = if (selected) palette.accent else palette.muted)
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) palette.accent else palette.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun FolderRow(folder: File, onClick: () -> Unit) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(if (hovered) palette.raised else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScorpIcon(Icon.Folder, size = 14.dp, tint = palette.muted)
        Text(
            folder.name.ifBlank { folder.path },
            style = MaterialTheme.typography.titleSmall,
            color = palette.text,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        ScorpIcon(Icon.Chevron, size = 11.dp, tint = palette.faint)
    }
}

/** Home, the usual media folders, then the drives on Windows. */
private fun places(): List<Pair<String, File>> {
    val home = File(System.getProperty("user.home").orEmpty())
    val candidates = listOf(
        "Home" to home,
        "Music" to File(home, "Music"),
        "Desktop" to File(home, "Desktop"),
        "Documents" to File(home, "Documents"),
        "Downloads" to File(home, "Downloads"),
    ).filter { it.second.isDirectory }

    val roots = runCatching { File.listRoots().toList() }.getOrDefault(emptyList())
    val drives = roots.map { root ->
        val label = root.path.replace("\\", "").ifBlank { root.path }
        (if (drivesCount() > 1) "Drive $label" else "This PC") to root
    }

    return candidates + drives
}

private fun drivesCount(): Int =
    runCatching { File.listRoots().size }.getOrDefault(0)

private fun startFolder(): File {
    val home = File(System.getProperty("user.home").orEmpty())
    val music = File(home, "Music")
    return if (music.isDirectory) music else home
}

private fun readFolders(dir: File): Result<List<File>> = runCatching {
    (dir.listFiles() ?: emptyArray())
        .filter { it.isDirectory && it.canRead() && !it.isHidden }
        .sortedBy { it.name.lowercase() }
}

/** Short chain of the last three names, never the full path. */
private fun breadcrumb(dir: File): String {
    val names = generateSequence(dir) { it.parentFile }
        .map { it.name }
        .filter { it.isNotBlank() }
        .take(3)
        .toList()
        .reversed()
    val prefix = if (dir.parentFile?.parentFile?.parentFile != null) "..." else ""
    return (listOf(prefix) + names).filter { it.isNotEmpty() }.joinToString("  /  ")
}
