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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import app.scorp.settings.AppPaths
import app.scorp.settings.ThemeMode
import app.scorp.state.ScorpViewModel
import app.scorp.ui.GhostButton
import app.scorp.ui.Hairline
import app.scorp.ui.Icon
import app.scorp.ui.FolderPickerDialog
import app.scorp.ui.KeyValueRow
import app.scorp.ui.LocalScorp
import app.scorp.ui.ScorpButton
import app.scorp.ui.ScorpTextField
import app.scorp.ui.SectionLabel

@Composable
fun SettingsScreen(vm: ScorpViewModel) {
    val palette = LocalScorp.current
    val settings by vm.settings.collectAsState()
    val playback by vm.playback.collectAsState()
    var clientId by remember(settings.spotifyClientId) { mutableStateOf(settings.spotifyClientId) }
    var pickerOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 36.dp, vertical = 28.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.displaySmall, color = palette.text)
        Spacer(Modifier.height(24.dp))

        SettingsSection(title = "Appearance") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    ScorpButton(
                        label = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                        onClick = { vm.setTheme(mode) },
                        primary = settings.theme == mode,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ToggleRow(
                label = "Reduce motion",
                detail = "Panel and row transitions run instantly.",
                checked = settings.reducedMotion,
                onChange = { vm.setReducedMotion(it) },
            )
        }

        SettingsSection(title = "Audio") {
            KeyValueRow("Output device", playback.deviceName.ifBlank { "not opened" })
            KeyValueRow("Engine", if (playback.engineReady) "native C++ engine loaded" else "not loaded")
            KeyValueRow("Volume", "${(playback.volume * 100).toInt()}%")
            if (!playback.engineReady) {
                Text(
                    "The audio engine is a native library built from engine/. Run ./gradlew buildNative and restart Scorp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.alert,
                )
            }
        }

        SettingsSection(title = "Library") {
            if (settings.libraryRoots.isEmpty()) {
                Text("No folders yet.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
            }
            settings.libraryRoots.forEach { root ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        root,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.text,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton("Remove", onClick = { vm.removeRoot(root) }, icon = Icon.Close)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScorpButton("Add folder", onClick = { pickerOpen = true }, icon = Icon.Folder)
                ScorpButton("Rescan", onClick = { vm.rescan() }, icon = Icon.Repeat)
                GhostButton("Open data folder", onClick = { vm.openDataFolder() }, icon = Icon.Folder)
            }
        }

        SettingsSection(title = "Spotify") {
            Text(
                "Scorp uses PKCE, so there is no client secret anywhere in this app. The client id identifies the app, not you.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ScorpTextField(
                    value = clientId,
                    onValueChange = {
                        clientId = it
                        vm.setClientId(it)
                    },
                    placeholder = "Spotify client id",
                    modifier = Modifier.width(360.dp),
                    monospace = true,
                )
                ScorpButton("Connect", onClick = { vm.connectSpotify() }, primary = true, icon = Icon.Link)
            }
            Spacer(Modifier.height(10.dp))
            ToggleRow(
                label = "Remember this session",
                detail = "Tokens are encrypted at rest with AES-256-GCM and a key only your user account can read.",
                checked = settings.rememberSpotifySession,
                onChange = { vm.setRememberSession(it) },
            )
            Spacer(Modifier.height(6.dp))
            GhostButton("Forget saved tokens", onClick = { vm.disconnectSpotify() }, icon = Icon.Trash)
        }

        SettingsSection(title = "Email codes") {
            MailSettings(vm)
        }

        SettingsSection(title = "Account") {
            KeyValueRow("Signed in as", settings.let { _ -> accountEmail(vm) })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScorpButton("Sign out", onClick = { vm.signOut() }, icon = Icon.Close)
            }
            Text(
                "Signing out locks Scorp and clears the decrypted library from memory. The files on disk stay encrypted.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.faint,
            )
        }

        SettingsSection(title = "Storage") {
            Text(
                "Settings, the library index and your encrypted Spotify tokens live in one folder inside your user profile. Scorp writes nowhere else.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
            Spacer(Modifier.height(10.dp))
            ScorpButton("Open data folder", onClick = { vm.openDataFolder() }, icon = Icon.Folder)
        }

        SettingsSection(title = "About") {
            KeyValueRow("Version", "1.0.0")
            KeyValueRow("Platform", "${AppPaths.osTag()}-${AppPaths.archTag()}")
            Spacer(Modifier.height(8.dp))
            Text(
                "Scorp plays local files. Imported playlists are metadata and links only.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.faint,
            )
        }

        Spacer(Modifier.height(40.dp))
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
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    val palette = LocalScorp.current
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        SectionLabel(title)
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.raised, RoundedCornerShape(8.dp))
                .border(1.dp, palette.line, RoundedCornerShape(8.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun accountEmail(vm: ScorpViewModel): String {
    val session by vm.session.collectAsState()
    return session.email.ifBlank { "not signed in" }
}

@Composable
private fun MailSettings(vm: ScorpViewModel) {
    val palette = LocalScorp.current
    val settings by vm.settings.collectAsState()
    val mail = settings.mail

    var host by remember(mail.host) { mutableStateOf(mail.host) }
    var port by remember(mail.port) { mutableStateOf(mail.port.toString()) }
    var user by remember(mail.username) { mutableStateOf(mail.username) }
    var password by remember { mutableStateOf("") }
    var from by remember(mail.fromAddress) { mutableStateOf(mail.fromAddress) }
    var security by remember(mail.security) { mutableStateOf(mail.security) }

    Text(
        "Codes for signing in are sent from your own mailbox. Nothing passes through a Scorp server, which is why the password sits in a local key file rather than under your account password.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.muted,
    )
    Spacer(Modifier.height(10.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ScorpTextField(host, { host = it }, "SMTP host", Modifier.weight(1f))
        ScorpTextField(port, { port = it }, "Port", Modifier.width(110.dp), monospace = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ScorpTextField(user, { user = it }, "Mail username", Modifier.weight(1f))
        ScorpTextField(password, { password = it }, "App password (leave blank to keep)", Modifier.weight(1f))
    }
    if (user.isNotBlank() && !user.contains("@")) {
        Text(
            "Use the full address, like name@gmail.com. A display name is rejected by the server.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.alert,
        )
    }
    ScorpTextField(from, { from = it }, "From address (optional)", Modifier.width(320.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        app.scorp.mail.MailSecurity.entries.forEach { mode ->
            ScorpButton(
                label = when (mode) {
                    app.scorp.mail.MailSecurity.STARTTLS -> "STARTTLS"
                    app.scorp.mail.MailSecurity.SSL -> "SSL"
                    app.scorp.mail.MailSecurity.NONE -> "None"
                },
                onClick = { security = mode },
                primary = security == mode,
            )
        }
    }

    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ScorpButton(
            label = "Save",
            onClick = {
                vm.saveMailConfig(
                    app.scorp.mail.MailConfig(
                        host = host.trim(),
                        port = port.toIntOrNull() ?: 587,
                        username = user.trim(),
                        fromAddress = from.trim().ifBlank { user.trim() },
                        security = security,
                        enabled = true,
                    ),
                    password,
                )
            },
            primary = true,
            icon = Icon.Check,
        )
        GhostButton("Send test email", onClick = { vm.sendTestMail() }, icon = Icon.Link)
    }
}

@Composable
private fun ToggleRow(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalScorp.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = palette.text)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = palette.faint)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.base,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.muted,
                uncheckedTrackColor = palette.overlay,
            ),
        )
    }
}
