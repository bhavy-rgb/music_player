package app.scorp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.scorp.state.ScorpViewModel
import app.scorp.theme.Motion
import app.scorp.theme.ScorpFonts
import app.scorp.ui.screens.ImportScreen
import app.scorp.ui.screens.LibraryScreen
import app.scorp.ui.screens.PlaylistsScreen
import app.scorp.ui.screens.SettingsScreen

enum class Screen(val label: String, val icon: Icon) {
    Library("Library", Icon.Folder),
    Playlists("Playlists", Icon.Queue),
    Import("Import", Icon.Import),
    Settings("Settings", Icon.Settings),
}

enum class SidePanel { None, Queue, Lyrics }

@Composable
fun Shell(vm: ScorpViewModel, initialScreen: Screen = Screen.Library) {
    var screen by remember { mutableStateOf(initialScreen) }
    var panel by remember { mutableStateOf(SidePanel.None) }
    val palette = LocalScorp.current
    val settings by vm.settings.collectAsState()

    // Keyboard first: the pointer is optional here, and a player that needs a
    // mouse to pause is a worse player.
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { rootFocus.requestFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .background(palette.base)
            .focusRequester(rootFocus)
            .focusable()
            .onKeyEvent { event -> shortcut(event, vm) { panel = SidePanel.None } },
    ) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            NavRail(selected = screen, onSelect = { screen = it })

            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (screen) {
                    Screen.Library -> LibraryScreen(vm)
                    Screen.Playlists -> PlaylistsScreen(vm)
                    Screen.Import -> ImportScreen(vm, onOpenSettings = { screen = Screen.Settings })
                    Screen.Settings -> SettingsScreen(vm)
                }
            }

            AnimatedVisibility(
                visible = panel != SidePanel.None,
                enter = fadeIn(Motion.normal(settings.reducedMotion)) +
                    slideInHorizontally(Motion.normal(settings.reducedMotion)) { it / 3 },
                exit = fadeOut(Motion.quick(settings.reducedMotion)) +
                    slideOutHorizontally(Motion.quick(settings.reducedMotion)) { it / 3 },
            ) {
                Row(Modifier.fillMaxHeight()) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(palette.line))
                    when (panel) {
                        SidePanel.Queue -> QueuePanel(vm, onClose = { panel = SidePanel.None })
                        SidePanel.Lyrics -> LyricsPanel(vm, onClose = { panel = SidePanel.None })
                        SidePanel.None -> Unit
                    }
                }
            }
        }

        NoticeBar(vm)
        TransportBar(
            vm = vm,
            onToggleQueue = { panel = if (panel == SidePanel.Queue) SidePanel.None else SidePanel.Queue },
            onToggleLyrics = { panel = if (panel == SidePanel.Lyrics) SidePanel.None else SidePanel.Lyrics },
            activePanel = panel,
        )
    }
}

/**
 * Space to play or pause, ctrl with the arrows to skip, escape to close a panel.
 * Text fields keep their own keys because this handler runs after them.
 */
private fun shortcut(event: KeyEvent, vm: ScorpViewModel, closePanel: () -> Unit): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when {
        event.key == Key.Spacebar -> { vm.togglePlay(); true }
        event.isCtrlPressed && event.key == Key.DirectionRight -> { vm.next(); true }
        event.isCtrlPressed && event.key == Key.DirectionLeft -> { vm.previous(); true }
        event.key == Key.Escape -> { closePanel(); true }
        else -> false
    }
}

@Composable
private fun NavRail(selected: Screen, onSelect: (Screen) -> Unit) {
    val palette = LocalScorp.current

    Row(Modifier.fillMaxHeight()) {
        Column(
            Modifier
                .width(126.dp)
                .fillMaxHeight()
                .background(palette.raised),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            Text(
                text = "Scorp",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = ScorpFonts.display),
                color = palette.text,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "LOCAL PLAYER",
                style = MaterialTheme.typography.labelSmall,
                color = palette.faint,
            )
            Spacer(Modifier.height(30.dp))

            Screen.entries.forEach { item ->
                NavItem(item = item, selected = item == selected, onClick = { onSelect(item) })
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(palette.line))
    }
}

@Composable
private fun NavItem(item: Screen, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (selected || hovered) 1f else 0.62f,
        animationSpec = Motion.quick(false),
        label = "nav-alpha",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .then(
                if (focused) {
                    Modifier.border(1.dp, palette.accent, RoundedCornerShape(4.dp))
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(if (selected) palette.accent else Color.Transparent),
        )
        Row(
            Modifier.padding(start = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            ScorpIcon(
                item.icon,
                size = 18.dp,
                tint = if (selected) palette.accent else palette.muted.copy(alpha = alpha),
            )
            Text(
                item.label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                ),
                color = if (selected) palette.text else palette.muted.copy(alpha = alpha),
            )
        }
    }
}

@Composable
private fun NoticeBar(vm: ScorpViewModel) {
    val notice by vm.notice.collectAsState()
    val palette = LocalScorp.current
    val message = notice ?: return

    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.overlay)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        GhostButton(label = "Dismiss", onClick = { vm.dismissNotice() }, icon = Icon.Close)
    }
}
