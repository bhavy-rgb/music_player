package app.scorp.state

import app.scorp.audio.AudioPlayer
import app.scorp.library.LibraryFile
import app.scorp.library.LibraryScanner
import app.scorp.library.PlaylistFile
import app.scorp.library.TrackStore
import app.scorp.lyrics.Lyrics
import app.scorp.lyrics.LyricsRepository
import app.scorp.model.Playlist
import app.scorp.model.Track
import app.scorp.queue.PlaybackQueue
import app.scorp.queue.QueueSnapshot
import app.scorp.queue.RepeatMode
import app.scorp.security.InputValidation
import app.scorp.security.SpotifyLinkParser
import app.scorp.security.TokenVault
import app.scorp.settings.AppPaths
import app.scorp.settings.Settings
import app.scorp.settings.SettingsStore
import app.scorp.settings.ThemeMode
import app.scorp.ui.backdrop.BackdropCache
import app.scorp.spotify.SpotifyAuth
import app.scorp.spotify.SpotifyAuthException
import app.scorp.spotify.SpotifyConfig
import app.scorp.spotify.SpotifyImporter
import app.scorp.spotify.SpotifyTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

data class MemoryStats(
    val usedMb: Int,
    val maxMb: Int,
    val cachedFrames: Int,
    val frameBudget: Int = 12,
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
 * It opens the library, starts the engine and holds the queue. Nothing else
 * in the app mutates state directly.
 */
class ScorpViewModel(private val scope: CoroutineScope) {

    private val settingsStore = SettingsStore(AppPaths.settingsFile())
    private val lyricsRepo = LyricsRepository(AppPaths.lyricsDir())

    private var store: TrackStore? = null
    private var vault: TokenVault? = null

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

    // ------------------------------------------------------------------ start

    /**
     * Opens the library and the engine.
     *
     * There is no account and no lock screen: Scorp is a player for the machine
     * it runs on, and the files it indexes are already readable by whoever is
     * sitting at it. Provider tokens are still encrypted, because those are
     * someone else's credentials rather than local files.
     */
    fun start() {
        val saved = settingsStore.load()
        _settings.value = saved

        val activeStore = TrackStore(AppPaths.libraryFile(), AppPaths.playlistsFile())
        store = activeStore
        vault = TokenVault(AppPaths.vaultKeyFile(), AppPaths.vaultDataFile())

        _library.value = activeStore.loadLibrary().tracks
        _playlists.value = activeStore.loadPlaylists().playlists

        player.onTrackFinished = { onTrackFinished() }
        try {
            player.start(saved.volume)
        } catch (e: Exception) {
            _notice.value = e.message ?: "The audio engine could not start."
        }

        if (saved.rememberSpotifySession) restoreSession()
        if (saved.libraryRoots.isNotEmpty() && _library.value.isEmpty()) rescan()
    }

    fun close() {
        player.close()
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

    /** What the process is holding, so the numbers are visible instead of guessed. */
    fun memoryStats(): MemoryStats {
        val runtime = Runtime.getRuntime()
        val used = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val max = runtime.maxMemory() / (1024 * 1024)
        return MemoryStats(used.toInt(), max.toInt(), BackdropCache.cachedCount())
    }

    fun releaseMemory() {
        BackdropCache.clear()
        System.gc()
        _notice.value = "Image cache released."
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

}
