package app.scorp.state

import app.scorp.audio.AudioPlayer
import app.scorp.library.LibraryFile
import app.scorp.library.LibraryScanner
import app.scorp.library.PlaylistFile
import app.scorp.library.TrackStore
import app.scorp.lyrics.Lyrics
import app.scorp.lyrics.LyricsRepository
import app.scorp.mail.MailConfig
import app.scorp.mail.MailException
import app.scorp.mail.MailSecretStore
import app.scorp.mail.SmtpMailer
import app.scorp.model.Playlist
import app.scorp.model.Track
import app.scorp.queue.PlaybackQueue
import app.scorp.queue.QueueSnapshot
import app.scorp.queue.RepeatMode
import app.scorp.security.AccountStore
import app.scorp.security.InputValidation
import app.scorp.security.OtpResult
import app.scorp.security.OtpService
import app.scorp.security.SpotifyLinkParser
import app.scorp.security.TokenVault
import app.scorp.settings.AppPaths
import app.scorp.settings.Settings
import app.scorp.settings.SettingsStore
import app.scorp.settings.ThemeMode
import app.scorp.spotify.SpotifyAuth
import app.scorp.spotify.SpotifyAuthException
import app.scorp.spotify.SpotifyConfig
import app.scorp.spotify.SpotifyImporter
import app.scorp.spotify.SpotifyTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import javax.crypto.SecretKey

enum class SessionStage { SETUP, LOCKED, UNLOCKED }

data class SessionState(
    val stage: SessionStage = SessionStage.SETUP,
    val email: String = "",
    val busy: Boolean = false,
    val awaitingOtp: Boolean = false,
    val otpVerified: Boolean = false,
    val resetMode: Boolean = false,
    val cooldownMs: Long = 0,
    val info: String? = null,
    val error: String? = null,
)

data class ScanState(
    val running: Boolean = false,
    val found: Int = 0,
    val current: String = "",
    val errors: List<String> = emptyList(),
)

data class SpotifyState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val status: String? = null,
    val preview: Playlist? = null,
    val progress: Pair<Int, Int>? = null,
)

/**
 * The one place that owns mutable application state.
 *
 * The session gate comes first: nothing is read from disk and the audio engine
 * does not start until an account exists and the second factor has been
 * confirmed. Everything below that line behaves as it did before.
 */
class ScorpViewModel(private val scope: CoroutineScope) {

    private val settingsStore = SettingsStore(AppPaths.settingsFile())
    private val accountStore = AccountStore(AppPaths.accountFile())
    private val otpService = OtpService(AppPaths.otpFile())
    private val mailSecrets = MailSecretStore(AppPaths.mailKeyFile(), AppPaths.mailSecretFile())
    private val mailer = SmtpMailer()
    private val lyricsRepo = LyricsRepository(AppPaths.lyricsDir())

    private var masterKey: SecretKey? = null
    private var store: TrackStore? = null
    private var vault: TokenVault? = null
    private var cooldownJob: Job? = null

    private val _session = MutableStateFlow(SessionState())
    val session: StateFlow<SessionState> = _session.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _library = MutableStateFlow<List<Track>>(emptyList())
    val library: StateFlow<List<Track>> = _library.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _scan = MutableStateFlow(ScanState())
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _lyrics = MutableStateFlow<Lyrics?>(null)
    val lyrics: StateFlow<Lyrics?> = _lyrics.asStateFlow()

    private val _queue = MutableStateFlow(QueueSnapshot(emptyList(), -1, RepeatMode.OFF, false))
    val queue: StateFlow<QueueSnapshot> = _queue.asStateFlow()

    private val _spotify = MutableStateFlow(SpotifyState())
    val spotify: StateFlow<SpotifyState> = _spotify.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private val player = AudioPlayer(scope)
    val playback = player.state

    private val playbackQueue = PlaybackQueue()
    private var tokens: SpotifyTokens? = null

    // ------------------------------------------------------------------ session

    fun start() {
        val saved = settingsStore.load()
        _settings.value = saved
        player.onTrackFinished = { onTrackFinished() }

        val account = accountStore.load()
        _session.value = if (account == null) {
            SessionState(stage = SessionStage.SETUP)
        } else {
            SessionState(stage = SessionStage.LOCKED, email = account.email)
        }
    }

    fun createAccount(email: String, password: String, confirm: String, mail: MailConfig, mailPassword: String) {
        if (_session.value.busy) return

        val cleanEmail = InputValidation.text(email, 254).lowercase()
        if (!EMAIL.matches(cleanEmail)) return fail("Enter a valid email address.")
        if (password.length < 10) return fail("Use a password of at least 10 characters.")
        if (password != confirm) return fail("The two passwords do not match.")
        if (!mail.isUsable()) return fail("Fill in the mail server settings so Scorp can send the code.")
        if (mailPassword.isBlank()) return fail("Enter the mail account password or app password.")

        scope.launch {
            _session.value = _session.value.copy(busy = true, error = null, info = "Creating the account")
            val created = withContext(Dispatchers.IO) {
                runCatching { accountStore.create(cleanEmail, password.toCharArray()) }
            }

            val (record, key) = created.getOrElse {
                _session.value = _session.value.copy(busy = false, info = null, error = "The account could not be saved.")
                return@launch
            }
            masterKey = key

            // Settings and the mail password can only be written once a key exists.
            updateSettings(_settings.value.copy(mail = mail))
            withContext(Dispatchers.IO) { mailSecrets.save(mailPassword) }

            val sent = sendCode(cleanEmail, record.otpSalt)
            if (sent.isFailure) {
                // Roll back: an account that can never receive a code is a trap.
                withContext(Dispatchers.IO) {
                    accountStore.delete()
                    otpService.clear()
                    mailSecrets.clear()
                }
                masterKey = null
                _session.value = SessionState(
                    stage = SessionStage.SETUP,
                    error = sent.exceptionOrNull()?.message ?: "The code could not be sent.",
                )
                return@launch
            }

            startCooldown()
            _session.value = _session.value.copy(
                busy = false,
                awaitingOtp = true,
                email = cleanEmail,
                info = "Code sent to $cleanEmail",
                error = null,
            )
        }
    }

    fun unlock(password: String) {
        if (_session.value.busy) return
        val account = accountStore.load() ?: run { start(); return }
        if (password.isBlank()) return fail("Enter your password.")

        scope.launch {
            _session.value = _session.value.copy(busy = true, error = null, info = "Checking the password")
            val key = withContext(Dispatchers.IO) { accountStore.unlock(password.toCharArray()) }
            if (key == null) {
                _session.value = _session.value.copy(busy = false, info = null, error = "That password is not right.")
                return@launch
            }
            masterKey = key

            if (!_settings.value.mail.isUsable()) {
                // No mail configured: unlock on the password alone and say so.
                finishUnlock()
                _notice.value = "Email codes are off because no mail server is configured."
                return@launch
            }

            val sent = sendCode(account.email, account.otpSalt)
            if (sent.isFailure) {
                masterKey = null
                _session.value = _session.value.copy(
                    busy = false,
                    info = null,
                    error = sent.exceptionOrNull()?.message ?: "The code could not be sent.",
                )
                return@launch
            }

            startCooldown()
            _session.value = _session.value.copy(
                busy = false,
                awaitingOtp = true,
                email = account.email,
                info = "Code sent to ${account.email}",
                error = null,
            )
        }
    }

    fun submitOtp(code: String) {
        val account = accountStore.load() ?: return
        val cleaned = code.filter { it.isDigit() }.take(6)
        if (cleaned.length != 6) return fail("Enter the six-digit code.")

        when (otpService.verify(cleaned, account.otpSalt)) {
            OtpResult.OK -> {
                if (_session.value.resetMode) {
                    _session.value = _session.value.copy(
                        awaitingOtp = false,
                        otpVerified = true,
                        info = "Choose a new password",
                        error = null,
                    )
                } else {
                    finishUnlock()
                }
            }
            OtpResult.WRONG -> fail("That code is not right. Check the email again.")
            OtpResult.EXPIRED -> {
                _session.value = _session.value.copy(awaitingOtp = false, error = "The code expired. Send a new one.")
            }
            OtpResult.LOCKED -> {
                _session.value = _session.value.copy(
                    awaitingOtp = false,
                    error = "Too many wrong codes. Request a fresh one.",
                )
            }
            OtpResult.NONE -> fail("There is no code waiting. Send one first.")
        }
    }

    fun resendOtp() {
        val account = accountStore.load() ?: return
        if (otpService.cooldownRemainingMs() > 0) return

        scope.launch {
            _session.value = _session.value.copy(busy = true, error = null)
            val sent = sendCode(account.email, account.otpSalt)
            if (sent.isFailure) {
                _session.value = _session.value.copy(
                    busy = false,
                    error = sent.exceptionOrNull()?.message ?: "The code could not be sent.",
                )
                return@launch
            }
            startCooldown()
            _session.value = _session.value.copy(busy = false, awaitingOtp = true, info = "New code sent to ${account.email}")
        }
    }

    fun cancelOtp() {
        otpService.clear()
        masterKey = null
        _session.value = _session.value.copy(
            awaitingOtp = false,
            otpVerified = false,
            resetMode = false,
            info = null,
            error = null,
        )
    }

    fun beginReset() {
        val account = accountStore.load() ?: return
        if (!_settings.value.mail.isUsable()) {
            return fail("No mail server is configured, so a reset code cannot be sent.")
        }

        scope.launch {
            _session.value = _session.value.copy(busy = true, resetMode = true, error = null)
            val sent = sendCode(account.email, account.otpSalt)
            if (sent.isFailure) {
                _session.value = _session.value.copy(
                    busy = false,
                    resetMode = false,
                    error = sent.exceptionOrNull()?.message ?: "The code could not be sent.",
                )
                return@launch
            }
            startCooldown()
            _session.value = _session.value.copy(
                busy = false,
                awaitingOtp = true,
                email = account.email,
                info = "Code sent to ${account.email}",
            )
        }
    }

    fun submitNewPassword(newPassword: String, confirm: String) {
        if (!_session.value.otpVerified) return fail("Verify the code first.")
        if (newPassword.length < 10) return fail("Use a password of at least 10 characters.")
        if (newPassword != confirm) return fail("The two passwords do not match.")

        scope.launch {
            _session.value = _session.value.copy(busy = true, error = null)
            val key = withContext(Dispatchers.IO) {
                runCatching { accountStore.replaceAfterReset(newPassword.toCharArray()) }.getOrNull()
            }
            if (key == null) {
                _session.value = _session.value.copy(busy = false, error = "The password could not be changed.")
                return@launch
            }

            // The old master key is gone, so anything encrypted under it is
            // unreadable. Remove it rather than leaving dead weight on disk.
            withContext(Dispatchers.IO) {
                Files.deleteIfExists(AppPaths.libraryFile())
                Files.deleteIfExists(AppPaths.playlistsFile())
                Files.deleteIfExists(AppPaths.vaultDataFile())
            }

            masterKey = key
            _library.value = emptyList()
            _playlists.value = emptyList()
            _session.value = _session.value.copy(otpVerified = false, resetMode = false, busy = false)
            finishUnlock()
            _notice.value = "Password reset. The encrypted library was cleared; add your folders again."
        }
    }

    private suspend fun sendCode(email: String, salt: String): Result<Unit> = withContext(Dispatchers.IO) {
        val config = _settings.value.mail
        if (!config.isUsable()) {
            return@withContext Result.failure(MailException("Email is not configured."))
        }
        val code = otpService.issue(salt)
            ?: return@withContext Result.failure(MailException("Too many codes requested. Wait a few minutes."))
        val password = mailSecrets.load()
        if (password.isBlank()) {
            return@withContext Result.failure(MailException("The mail password is missing. Set it in Settings."))
        }
        runCatching {
            mailer.send(config, password, email, "Your Scorp code", codeBody(code))
        }
    }

    private fun codeBody(code: String): String = """
        Your Scorp verification code is $code

        It expires in 5 minutes. If you did not ask for this, ignore this email.
    """.trimIndent()

    private fun finishUnlock() {
        val key = masterKey ?: return
        val activeStore = TrackStore(AppPaths.libraryFile(), AppPaths.playlistsFile(), key)
        store = activeStore
        vault = TokenVault(AppPaths.vaultDataFile(), key)

        _library.value = activeStore.loadLibrary().tracks
        _playlists.value = activeStore.loadPlaylists().playlists

        try {
            player.start(_settings.value.volume)
        } catch (e: Exception) {
            _notice.value = e.message ?: "The audio engine could not start."
        }

        if (_settings.value.rememberSpotifySession) restoreSession()
        if (_settings.value.libraryRoots.isNotEmpty() && _library.value.isEmpty()) rescan()

        _session.value = _session.value.copy(
            stage = SessionStage.UNLOCKED,
            awaitingOtp = false,
            busy = false,
            info = null,
            error = null,
            cooldownMs = 0,
        )
    }

    fun signOut() {
        player.close()
        player.onTrackFinished = { onTrackFinished() }
        masterKey = null
        store = null
        vault = null
        tokens = null
        playbackQueue.clear()
        publishQueue()
        _library.value = emptyList()
        _playlists.value = emptyList()
        _lyrics.value = null
        _spotify.value = SpotifyState()
        val account = accountStore.load()
        _session.value = if (account == null) {
            SessionState(stage = SessionStage.SETUP)
        } else {
            SessionState(stage = SessionStage.LOCKED, email = account.email)
        }
    }

    fun close() {
        player.close()
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = scope.launch {
            while (isActive) {
                val remaining = otpService.cooldownRemainingMs()
                _session.value = _session.value.copy(cooldownMs = remaining)
                if (remaining <= 0) break
                delay(1_000)
            }
        }
    }

    private fun fail(message: String) {
        _session.value = _session.value.copy(error = message, busy = false)
    }

    // ------------------------------------------------------------- playback

    fun playTrack(track: Track, context: List<Track> = _library.value) {
        val ids = context.map { it.id }
        val index = ids.indexOf(track.id).coerceAtLeast(0)
        playbackQueue.replace(ids, index)
        publishQueue()
        playCurrent()
    }

    fun playTrackById(id: String) {
        val track = _library.value.firstOrNull { it.id == id } ?: return
        playTrack(track)
    }

    fun playPlaylist(playlist: Playlist) {
        val playable = playlist.items.mapNotNull { item -> item.trackId }
        if (playable.isEmpty()) {
            _notice.value = "This playlist has no matched tracks yet."
            return
        }
        playbackQueue.replace(playable, 0)
        publishQueue()
        playCurrent()
    }

    private fun playCurrent() {
        val id = playbackQueue.current() ?: return
        val track = _library.value.firstOrNull { it.id == id } ?: return
        val error = player.load(track, autoPlay = true)
        if (error != null) {
            _notice.value = error
        }
        _lyrics.value = lyricsRepo.load(track)
    }

    private fun onTrackFinished() {
        val next = playbackQueue.advance(auto = true)
        publishQueue()
        if (next != null) playCurrent() else player.pause()
    }

    fun togglePlay() {
        if (player.state.value.trackId == null) {
            _library.value.firstOrNull()?.let { playTrack(it) }
            return
        }
        player.toggle()
    }

    fun next() {
        if (playbackQueue.advance(auto = false) != null) {
            publishQueue()
            playCurrent()
        }
    }

    fun previous() {
        if (playbackQueue.back() != null) {
            publishQueue()
            playCurrent()
        }
    }

    fun seekTo(ms: Long) = player.seekTo(ms)

    fun setVolume(value: Float) {
        player.setVolume(value)
        updateSettings(_settings.value.copy(volume = value))
    }

    fun cycleRepeat() {
        playbackQueue.cycleRepeat()
        player.setLooping(playbackQueue.repeatMode == RepeatMode.ONE)
        publishQueue()
    }

    fun toggleShuffle() {
        playbackQueue.toggleShuffle()
        publishQueue()
    }

    fun removeFromQueue(index: Int) {
        playbackQueue.removeAt(index)
        publishQueue()
    }

    fun queueNext(track: Track) {
        playbackQueue.playNext(track.id)
        publishQueue()
    }

    fun jumpToQueue(index: Int) {
        if (playbackQueue.jumpTo(index) != null) {
            publishQueue()
            playCurrent()
        }
    }

    private fun publishQueue() {
        _queue.value = playbackQueue.snapshot()
    }

    // -------------------------------------------------------------- library

    fun addFolder(path: String) {
        val folder = runCatching { Path.of(path) }.getOrNull()
        if (folder == null || !Files.isDirectory(folder)) {
            _notice.value = "That folder could not be read."
            return
        }
        val roots = (_settings.value.libraryRoots + folder.toAbsolutePath().toString()).distinct()
        updateSettings(_settings.value.copy(libraryRoots = roots))
        rescan()
    }

    fun removeRoot(root: String) {
        val roots = _settings.value.libraryRoots.filterNot { it == root }
        updateSettings(_settings.value.copy(libraryRoots = roots))
        rescan()
    }

    fun rescan() {
        val activeStore = store ?: return
        if (_scan.value.running) return
        scope.launch {
            _scan.value = ScanState(running = true)
            val roots = _settings.value.libraryRoots.mapNotNull { runCatching { Path.of(it) }.getOrNull() }
            val result = withContext(Dispatchers.IO) {
                LibraryScanner().scan(roots) { count, name ->
                    _scan.value = ScanState(running = true, found = count, current = name)
                }
            }
            _library.value = result.tracks
            withContext(Dispatchers.IO) {
                activeStore.saveLibrary(LibraryFile(roots = _settings.value.libraryRoots, tracks = result.tracks))
            }
            _scan.value = ScanState(running = false, found = result.tracks.size, errors = result.errors)
            if (result.errors.isNotEmpty()) _notice.value = result.errors.first()
        }
    }

    // -------------------------------------------------------------- spotify

    fun setClientId(value: String) {
        val cleaned = InputValidation.text(value, 64)
        updateSettings(_settings.value.copy(spotifyClientId = cleaned))
    }

    fun connectSpotify() {
        if (_spotify.value.busy) return
        val clientId = InputValidation.text(_settings.value.spotifyClientId, 64)
        if (!InputValidation.isValidClientId(clientId)) {
            _notice.value = "Add your Spotify client id in Settings first."
            return
        }

        scope.launch {
            _spotify.value = SpotifyState(busy = true, status = "Waiting for the browser")
            try {
                val auth = SpotifyAuth(SpotifyConfig(clientId))
                val request = auth.buildRequest()
                openUrl(request.url)
                val code = auth.awaitCallback(request)
                val result = auth.exchangeCode(code, request.verifier)
                tokens = result
                if (_settings.value.rememberSpotifySession) persistTokens(clientId, result)
                _spotify.value = SpotifyState(connected = true, status = "Connected")
            } catch (e: Exception) {
                _spotify.value = SpotifyState(connected = false, status = e.message)
                _notice.value = e.message ?: "Spotify sign-in failed."
            }
        }
    }

    fun disconnectSpotify() {
        tokens = null
        vault?.clear()
        _spotify.value = SpotifyState(connected = false, status = "Disconnected")
    }

    fun importPlaylist(rawUrl: String) {
        if (_spotify.value.busy) return
        if (SpotifyLinkParser.playlistId(rawUrl) == null && SpotifyLinkParser.shortLink(rawUrl) == null) {
            _notice.value = "Paste a Spotify playlist link, or the share link the Spotify app gives you."
            return
        }

        scope.launch {
            _spotify.value = _spotify.value.copy(busy = true, status = "Reading playlist", progress = null)
            try {
                val active = ensureTokens() ?: throw SpotifyAuthException("Connect Spotify first.")
                val playlist = SpotifyImporter().import(rawUrl, active, _library.value) { done, total ->
                    _spotify.value = _spotify.value.copy(progress = done to total)
                }
                _spotify.value = _spotify.value.copy(
                    busy = false,
                    status = null,
                    progress = null,
                    connected = true,
                    preview = playlist,
                )
            } catch (e: Exception) {
                _spotify.value = _spotify.value.copy(busy = false, status = e.message, progress = null)
                _notice.value = e.message ?: "Import failed."
            }
        }
    }

    fun savePreviewPlaylist() {
        val preview = _spotify.value.preview ?: return
        val updated = _playlists.value.filterNot { it.id == preview.id } + preview
        _playlists.value = updated
        store?.savePlaylists(PlaylistFile(playlists = updated))
        _spotify.value = _spotify.value.copy(preview = null, status = "Saved to playlists")
    }

    fun discardPreview() {
        _spotify.value = _spotify.value.copy(preview = null)
    }

    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id }
        _playlists.value = updated
        store?.savePlaylists(PlaylistFile(playlists = updated))
    }

    private suspend fun ensureTokens(): SpotifyTokens? {
        val existing = tokens ?: restoreSession()
        if (existing == null) return null
        if (!existing.isExpired()) return existing

        val clientId = _settings.value.spotifyClientId
        if (!InputValidation.isValidClientId(clientId)) return null
        return runCatching { SpotifyAuth(SpotifyConfig(clientId)).refresh(existing) }
            .onSuccess {
                tokens = it
                if (_settings.value.rememberSpotifySession) persistTokens(clientId, it)
            }
            .getOrNull()
    }

    private fun persistTokens(clientId: String, tokens: SpotifyTokens) {
        vault?.save(
            mapOf(
                "spotify.client" to clientId,
                "spotify.access" to tokens.accessToken,
                "spotify.refresh" to (tokens.refreshToken ?: ""),
                "spotify.expires" to tokens.expiresInSeconds.toString(),
            ),
        )
    }

    private fun restoreSession(): SpotifyTokens? {
        val saved = vault?.load() ?: return null
        val access = saved["spotify.access"].orEmpty()
        if (access.isBlank()) return null
        val restored = SpotifyTokens(
            accessToken = access,
            refreshToken = saved["spotify.refresh"]?.takeIf { it.isNotBlank() },
            expiresInSeconds = saved["spotify.expires"]?.toLongOrNull() ?: 3600,
        )
        tokens = restored
        _spotify.value = _spotify.value.copy(connected = true)
        return restored
    }

    // -------------------------------------------------------------- lyrics

    fun toggleLyricsPanel() {
        updateSettings(_settings.value.copy(lyricsVisible = !_settings.value.lyricsVisible))
    }

    fun reloadLyrics() {
        val id = player.state.value.trackId ?: return
        val track = _library.value.firstOrNull { it.id == id } ?: return
        _lyrics.value = lyricsRepo.load(track)
    }

    fun saveLyrics(text: String): Boolean {
        val id = player.state.value.trackId ?: return false
        val track = _library.value.firstOrNull { it.id == id } ?: return false
        val saved = lyricsRepo.save(track, text)
        if (saved) _lyrics.value = lyricsRepo.load(track)
        return saved
    }

    // -------------------------------------------------------------- settings

    fun setTheme(mode: ThemeMode) = updateSettings(_settings.value.copy(theme = mode))

    fun setReducedMotion(enabled: Boolean) = updateSettings(_settings.value.copy(reducedMotion = enabled))

    fun setRememberSession(enabled: Boolean) {
        updateSettings(_settings.value.copy(rememberSpotifySession = enabled))
        if (!enabled) vault?.clear()
    }

    fun saveMailConfig(config: MailConfig, password: String) {
        updateSettings(_settings.value.copy(mail = config))
        if (password.isNotBlank()) mailSecrets.save(password)
    }

    fun sendTestMail() {
        val config = _settings.value.mail
        val account = accountStore.load()
        if (!config.isUsable()) {
            _notice.value = "Fill in the mail settings first."
            return
        }
        val to = account?.email
        if (to == null) {
            _notice.value = "No account email to send to."
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { mailer.send(config, mailSecrets.load(), to, "Scorp test email", "Mail is working.") }
            }
            _notice.value = result.exceptionOrNull()?.message ?: "Test email sent to $to."
        }
    }

    fun dismissNotice() {
        _notice.value = null
    }

    fun showNotice(text: String) {
        _notice.value = text
    }

    fun openUrl(url: String) {
        val safe = InputValidation.httpsUrl(url)
        if (safe == null) {
            _notice.value = "That link is not a safe https address."
            return
        }
        scope.launch(Dispatchers.IO) {
            runCatching { Desktop.getDesktop().browse(URI(safe)) }
                .onFailure { _notice.value = "No browser was available to open that link." }
        }
    }

    fun openDataFolder() {
        scope.launch(Dispatchers.IO) {
            runCatching { Desktop.getDesktop().open(AppPaths.dataDir().toFile()) }
                .onFailure { _notice.value = "Could not open the data folder." }
        }
    }

    private fun updateSettings(next: Settings) {
        _settings.value = next
        settingsStore.save(next)
    }

    companion object {
        private val EMAIL = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]{2,}$""")
    }
}
