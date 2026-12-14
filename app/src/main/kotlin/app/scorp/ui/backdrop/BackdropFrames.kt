package app.scorp.ui.backdrop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The landing backdrop: a frame sequence packed into one resource.
 *
 * The frames stay compressed in memory (about 2 MB) and are decoded on demand
 * into a 12-frame LRU: roughly 6 MB of bitmaps at 480x270. Decoding all 184 up
 * front would cost about 95 MB, which is a quarter of the whole heap budget for
 * an image that sits behind a scrim. The animation prefetches four frames
 * ahead, which is enough to keep the sweep smooth.
 */
object BackdropFrames {

    private const val RESOURCE = "/backdrop/backdrop.bin"
    private const val MAGIC = "SCORPBK1"

    data class Pack(val width: Int, val height: Int, val frames: List<ByteArray>)

    @Volatile
    private var pack: Pack? = null

    @Volatile
    private var attempted = false

    val count: Int get() = pack?.frames?.size ?: 0

    val available: Boolean get() = load() != null

    val aspect: Float
        get() = pack?.let { it.width.toFloat() / it.height.toFloat() } ?: (16f / 9f)

    fun load(): Pack? {
        if (pack != null || attempted) return pack
        synchronized(this) {
            if (pack != null || attempted) return pack
            attempted = true
            pack = runCatching { readPack() }.getOrNull()
            return pack
        }
    }

    private fun readPack(): Pack {
        val stream = BackdropFrames::class.java.getResourceAsStream(RESOURCE)
            ?: error("backdrop resource is missing")

        val bytes = stream.use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val magic = ByteArray(8).also { buffer.get(it) }
        require(String(magic, Charsets.US_ASCII) == MAGIC) { "backdrop header is not recognised" }

        val width = buffer.short.toInt() and 0xFFFF
        val height = buffer.short.toInt() and 0xFFFF
        val count = buffer.int
        require(count in 1..5_000) { "backdrop frame count looks wrong" }

        val frames = ArrayList<ByteArray>(count)
        repeat(count) {
            val length = buffer.int
            require(length in 1..4_000_000) { "backdrop frame length looks wrong" }
            val frame = ByteArray(length)
            buffer.get(frame)
            frames += frame
        }
        return Pack(width, height, frames)
    }
}

/** Decoded frames, kept small on purpose. */
object BackdropCache {

    private const val CAPACITY = 12

    private val cache = object : LinkedHashMap<Int, ImageBitmap>(CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?): Boolean =
            size > CAPACITY
    }

    @Synchronized
    fun get(index: Int): ImageBitmap? {
        val pack = BackdropFrames.load() ?: return null
        if (index !in pack.frames.indices) return null
        cache[index]?.let { return it }

        val decoded = runCatching {
            Image.makeFromEncoded(pack.frames[index]).toComposeImageBitmap()
        }.getOrNull() ?: return null

        cache[index] = decoded
        return decoded
    }

    /** Nearest decoded neighbour, so a frame that is not ready yet never flashes. */
    @Synchronized
    fun nearest(index: Int): ImageBitmap? {
        if (cache.isEmpty()) return null
        cache[index]?.let { return it }
        var best: ImageBitmap? = null
        var bestDistance = Int.MAX_VALUE
        for ((key, value) in cache) {
            val distance = kotlin.math.abs(key - index)
            if (distance < bestDistance) {
                bestDistance = distance
                best = value
            }
        }
        return best
    }

    @Synchronized
    fun cachedCount(): Int = cache.size

    @Synchronized
    fun cachedIndices(): Set<Int> = cache.keys.toSet()

    /** Decodes a window around [index] off the UI thread. */
    suspend fun prefetch(index: Int, radius: Int = 4) = withContext(Dispatchers.Default) {
        val pack = BackdropFrames.load() ?: return@withContext
        val from = (index - 2).coerceAtLeast(0)
        val to = (index + radius).coerceAtMost(pack.frames.size - 1)
        for (i in from..to) {
            if (BackdropCache.get(i) == null) break
        }
    }

    @Synchronized
    fun clear() = cache.clear()
}

/**
 * Maps a 0..1 progress onto a frame index.
 *
 * Four phases rather than one linear sweep: the camera holds in the fog, lifts,
 * plans across, then dives. Linear mapping makes the motion look like a
 * slideshow; holding still at the start and accelerating at the end reads as a
 * camera move.
 */
object Landing {

    private const val FOG_END = 0.14f
    private const val LIFT_END = 0.46f
    private const val PLAN_END = 0.72f

    fun frameFor(progress: Float, lastIndex: Int): Int {
        if (lastIndex <= 0) return 0
        val p = progress.coerceIn(0f, 1f)

        return when {
            p <= FOG_END -> 0
            p <= LIFT_END -> (smooth(span(p, FOG_END, LIFT_END)) * (lastIndex * 0.34f)).toInt()
            p <= PLAN_END -> (lastIndex * 0.34f + span(p, LIFT_END, PLAN_END) * (lastIndex * 0.32f)).toInt()
            else -> (lastIndex * 0.66f + span(p, PLAN_END, 1f) * (lastIndex * 0.34f)).toInt()
        }.coerceIn(0, lastIndex)
    }

    private fun span(value: Float, from: Float, to: Float): Float =
        if (to <= from) 1f else ((value - from) / (to - from)).coerceIn(0f, 1f)

    /** Smoothstep: no jerk at either end of a phase. */
    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)
}
