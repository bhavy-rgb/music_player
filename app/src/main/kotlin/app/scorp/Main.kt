package app.scorp

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.scorp.settings.ThemeMode
import app.scorp.state.SessionStage
import app.scorp.state.ScorpViewModel
import app.scorp.theme.ScorpTheme
import app.scorp.ui.Shell
import app.scorp.ui.screens.LockScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.awt.Dimension

fun main() = application {
    val windowState = rememberWindowState(width = 1240.dp, height = 820.dp)

    Window(
        onCloseRequest = ::exitApplication,
        title = "Scorp",
        state = windowState,
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(1000, 660)
        }

        val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
        val vm = remember { ScorpViewModel(scope) }

        LaunchedEffect(Unit) { vm.start() }
        DisposableEffect(Unit) { onDispose { vm.close() } }

        val settings by vm.settings.collectAsState()
        val session by vm.session.collectAsState()
        val dark = settings.theme != ThemeMode.LIGHT

        ScorpTheme(dark = dark) {
            if (session.stage == SessionStage.UNLOCKED) {
                Shell(vm)
            } else {
                LockScreen(vm)
            }
        }
    }
}
