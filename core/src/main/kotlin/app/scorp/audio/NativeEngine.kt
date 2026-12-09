package app.scorp.audio

/**
 * Raw JNI surface. Signatures must match engine/src/jni_bridge.cpp exactly;
 * the symbol names are derived from this package and object name.
 *
 * Nothing in the UI calls this directly. Use [AudioPlayer], which owns the
 * lifecycle, validates ids and reports failures as state.
 */
internal object NativeEngine {

    external fun version(): String

    external fun lastError(): String

    external fun create(): Long

    external fun destroy(handle: Long)

    external fun deviceName(handle: Long): String

    external fun setMasterVolume(handle: Long, volume: Float)

    external fun load(handle: Long, path: String): Long

    external fun unload(handle: Long, track: Long)

    external fun play(handle: Long, track: Long)

    external fun pause(handle: Long, track: Long)

    external fun stop(handle: Long, track: Long)

    external fun seek(handle: Long, track: Long, positionMs: Long)

    external fun setTrackVolume(handle: Long, track: Long, volume: Float)

    external fun setLooping(handle: Long, track: Long, looping: Boolean)

    external fun fadeIn(handle: Long, track: Long, milliseconds: Int)

    external fun fadeOut(handle: Long, track: Long, milliseconds: Int)

    external fun positionMs(handle: Long, track: Long): Long

    external fun durationMs(handle: Long, track: Long): Long

    external fun isPlaying(handle: Long, track: Long): Boolean

    external fun atEnd(handle: Long, track: Long): Boolean

    external fun trackCount(handle: Long): Int
}

class AudioEngineException(message: String, cause: Throwable? = null) : Exception(message, cause)
