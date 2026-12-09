package app.scorp.queue

import java.util.Random

enum class RepeatMode { OFF, ALL, ONE }

data class QueueSnapshot(
    val trackIds: List<String>,
    val index: Int,
    val repeatMode: RepeatMode,
    val shuffle: Boolean,
)

/**
 * The playback order, independent of audio and UI.
 *
 * Shuffle reshuffles only what comes after the current track, so pressing
 * shuffle never interrupts what is already playing. Turning shuffle off
 * restores the order the queue was built in.
 */
class PlaybackQueue(private val random: Random = Random()) {

    private val items = mutableListOf<String>()
    private val originalOrder = mutableListOf<String>()
    private var position = -1

    var repeatMode: RepeatMode = RepeatMode.OFF
        private set

    var shuffle: Boolean = false
        private set

    val size: Int get() = items.size
    val currentIndex: Int get() = position

    fun ids(): List<String> = items.toList()

    fun current(): String? = items.getOrNull(position)

    fun replace(trackIds: List<String>, startIndex: Int = 0) {
        items.clear()
        items.addAll(trackIds.filter { it.isNotBlank() })
        originalOrder.clear()
        originalOrder.addAll(items)
        position = if (items.isEmpty()) -1 else startIndex.coerceIn(0, items.size - 1)
        if (shuffle) shuffleTail()
    }

    fun append(trackIds: List<String>) {
        val added = trackIds.filter { it.isNotBlank() }
        if (added.isEmpty()) return
        items.addAll(added)
        originalOrder.addAll(added)
        if (position == -1) position = 0
        if (shuffle) shuffleTail()
    }

    /** Inserts right after the current track. */
    fun playNext(trackId: String) {
        if (trackId.isBlank()) return
        if (position == -1 || items.isEmpty()) {
            replace(listOf(trackId), 0)
            return
        }
        items.add(position + 1, trackId)
        originalOrder.add(originalOrder.indexOfFirst { it == current() }.coerceAtLeast(0), trackId)
    }

    /**
     * Moves the cursor forward. [auto] is true when the track ended on its own,
     * which is the only case where repeat-one replays the same track.
     */
    fun advance(auto: Boolean = true): String? {
        if (items.isEmpty()) return null
        if (auto && repeatMode == RepeatMode.ONE) return current()

        if (position + 1 < items.size) {
            position += 1
            return items[position]
        }
        return when (repeatMode) {
            RepeatMode.ALL -> {
                position = 0
                items[position]
            }
            else -> null
        }
    }

    fun back(): String? {
        if (items.isEmpty()) return null
        position = when {
            position > 0 -> position - 1
            repeatMode == RepeatMode.ALL -> items.size - 1
            else -> 0
        }
        return items[position]
    }

    fun jumpTo(index: Int): String? {
        if (items.isEmpty()) return null
        position = index.coerceIn(0, items.size - 1)
        return items[position]
    }

    fun removeAt(index: Int) {
        if (index !in items.indices) return
        val removed = items.removeAt(index)
        originalOrder.remove(removed)
        position = when {
            items.isEmpty() -> -1
            index < position -> position - 1
            index == position -> position.coerceAtMost(items.size - 1)
            else -> position
        }
    }

    fun move(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices || from == to) return
        val item = items.removeAt(from)
        items.add(to, item)
        position = when {
            position == from -> to
            from < position && to >= position -> position - 1
            from > position && to <= position -> position + 1
            else -> position
        }
    }

    fun setRepeat(mode: RepeatMode) {
        repeatMode = mode
    }

    fun cycleRepeat(): RepeatMode {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        return repeatMode
    }

    fun setShuffle(enabled: Boolean) {
        if (shuffle == enabled) return
        shuffle = enabled
        if (enabled) {
            shuffleTail()
        } else {
            val currentId = current()
            items.clear()
            items.addAll(originalOrder)
            position = if (currentId == null) -1 else items.indexOf(currentId).coerceAtLeast(0)
        }
    }

    fun toggleShuffle(): Boolean {
        setShuffle(!shuffle)
        return shuffle
    }

    fun clear() {
        items.clear()
        originalOrder.clear()
        position = -1
    }

    fun snapshot(): QueueSnapshot = QueueSnapshot(items.toList(), position, repeatMode, shuffle)

    private fun shuffleTail() {
        if (position < 0) return
        val tail = items.subList(position + 1, items.size).toMutableList()
        tail.shuffle(random)
        for (i in tail.indices) {
            items[position + 1 + i] = tail[i]
        }
    }
}
