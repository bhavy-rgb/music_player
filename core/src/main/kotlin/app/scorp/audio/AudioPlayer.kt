package app.scorp.audio

import app.scorp.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackState(
    val trackId: String? = null,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val volume: Float = 0.8f,
    val error: String? = null,
    val engineReady: Boolean = false,
    val deviceName: String = "",
)

/**
 * Owns the engine handle and translates it into observable state.
 *
 * Polling at 4 Hz is enough for a seek bar and costs one JNI call per tick.
 * End-of-track is detected here rather than in the audio callback so the
 * queue logic stays on the Kotlin side, where it is testable.
 */
class AudioPlayer(
    private val scope: CoroutineScope,
    private val pollIntervalMs: Long = 250,
) : AutoCloseable {

    private var handle: Long = -1
    private var current: Long = 0
    private var loadedTrackId: String? = null
    private var polling: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Invoked once when a track reaches its end. Set by the queue owner. */
    var onTrackFinished: (() -> Unit)? = null

    private var finishedReported = false

    fun start(volume: Float = 0.8f) {
        EngineLoader.ensureLoaded()
        handle = NativeEngine.create()
        if (handle <= 0) {
            _state.value = _state.value.copy(
                error = NativeEngine.lastError().ifBlank { "the audio device could not be opened" },
                engineReady = false,
            )
            return
        }
        NativeEngine.setMasterVolume(handle, volume.coerceIn(0f, 1f))
        _state.value = _state.value.copy(
            engineReady = true,
            volume = volume.coerceIn(0f, 1f),
            deviceName = NativeEngine.deviceName(handle),
        )
        startPolling()
    }

    private fun startPolling() {
        polling?.cancel()
        polling = scope.launch {
            while (isActive) {
                tick()
                delay(pollIntervalMs)
            }
        }
    }

    private fun tick() {
        val sound = current
        if (sound == 0L || handle <= 0) return

        val playing = NativeEngine.isPlaying(handle, sound)
        val position = NativeEngine.positionMs(handle, sound)
        val duration = _state.value.durationMs

        if (playing) {
            _state.value = _state.value.copy(isPlaying = true, positionMs = position)
        } else if (_state.value.isPlaying) {
            _state.value = _state.value.copy(isPlaying = false, positionMs = position)
        }

        val atEnd = NativeEngine.atEnd(handle, sound)
        if (atEnd && !finishedReported && duration > 0) {
            finishedReported = true
            _state.value = _state.value.copy(isPlaying = false, positionMs = duration)
            onTrackFinished?.invoke()
        }
    }

    fun load(track: Track, autoPlay: Boolean = true, fadeInMs: Int = 180): String? {
        if (handle <= 0) return "the audio engine is not running"

        releaseCurrent()

        val id = NativeEngine.load(handle, track.path)
        if (id <= 0) {
            val message = NativeEngine.lastError().ifBlank { "this file could not be decoded" }
            _state.value = _state.value.copy(error = "$message (${track.title})", isPlaying = false)
            return message
        }

        current = id
        loadedTrackId = track.id
        finishedReported = false

        val duration = NativeEngine.durationMs(handle, id).takeIf { it > 0 } ?: track.durationMs
        _state.value = _state.value.copy(
            trackId = track.id,
            title = track.title,
            artist = track.displayArtist,
            positionMs = 0,
            durationMs = duration,
            error = null,
        )

        if (autoPlay) {
            NativeEngine.setTrackVolume(handle, id, 1f)
            NativeEngine.fadeIn(handle, id, fadeInMs)
            NativeEngine.play(handle, id)
            _state.value = _state.value.copy(isPlaying = true)
        }
        return null
    }

    fun play() {
        val sound = current
        if (sound == 0L) return
        NativeEngine.play(handle, sound)
        _state.value = _state.value.copy(isPlaying = true, error = null)
    }

    fun pause() {
        val sound = current
        if (sound == 0L) return
        NativeEngine.pause(handle, sound)
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun toggle() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val sound = current
        if (sound == 0L) return
        val clamped = positionMs.coerceIn(0, _state.value.durationMs.coerceAtLeast(0))
        NativeEngine.seek(handle, sound, clamped)
        finishedReported = false
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        if (handle > 0) NativeEngine.setMasterVolume(handle, v)
        _state.value = _state.value.copy(volume = v)
    }

    fun setLooping(looping: Boolean) {
        val sound = current
        if (sound == 0L) return
        NativeEngine.setLooping(handle, sound, looping)
    }

    /** Stops the current sound and frees its decoder. */
    fun releaseCurrent() {
        val sound = current
        if (sound == 0L || handle <= 0) {
            current = 0
            return
        }
        NativeEngine.stop(handle, sound)
        NativeEngine.unload(handle, sound)
        current = 0
        loadedTrackId = null
    }

    fun currentTrackId(): String? = loadedTrackId

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    override fun close() {
        polling?.cancel()
        releaseCurrent()
        if (handle > 0) {
            NativeEngine.destroy(handle)
            handle = -1
        }
        _state.value = _state.value.copy(engineReady = false, isPlaying = false)
    }
}
