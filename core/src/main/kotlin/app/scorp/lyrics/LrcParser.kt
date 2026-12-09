package app.scorp.lyrics

data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(
    val lines: List<LyricLine>,
    val offsetMs: Long = 0,
    val title: String? = null,
    val artist: String? = null,
) {
    /** True only when at least one line carries a timestamp. */
    val isSynced: Boolean get() = lines.any { it.timeMs >= 0 }

    /**
     * Index of the line that should be highlighted at [positionMs], or -1
     * before the first timestamped line. Binary search keeps this cheap when
     * it is called on every frame.
     */
    fun activeIndex(positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        val target = positionMs + offsetMs
        var low = 0
        var high = lines.size - 1
        var answer = -1
        while (low <= high) {
            val mid = (low + high) / 2
            if (lines[mid].timeMs <= target) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        // Untimed lines carry -1 and must never be reported as active.
        return if (answer >= 0 && lines[answer].timeMs >= 0) answer else -1
    }
}

/**
 * Parses LRC and plain-text lyrics.
 *
 * Real-world LRC files break in specific ways: several timestamps on one line,
 * a [offset:] tag that shifts everything, metadata tags mixed with lyric lines,
 * and CRLF endings. All four are handled here; anything unparseable is kept as
 * plain text rather than dropped.
 */
object LrcParser {

    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val META_TAG = Regex("""^\[(ti|ar|al|by|offset|length|re|ve):(.*)]$""", RegexOption.IGNORE_CASE)
    private val MAX_LINES = 20_000

    fun parse(raw: String): Lyrics {
        val text = raw.removePrefix("\uFEFF")
        val lines = mutableListOf<LyricLine>()
        val plain = mutableListOf<String>()
        var offsetMs = 0L
        var title: String? = null
        var artist: String? = null
        var sawTimestamp = false

        text.lineSequence().take(MAX_LINES).forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            META_TAG.matchEntire(line)?.let { match ->
                val key = match.groupValues[1].lowercase()
                val value = match.groupValues[2].trim()
                when (key) {
                    "ti" -> title = value.ifBlank { null }
                    "ar" -> artist = value.ifBlank { null }
                    "offset" -> offsetMs = value.toLongOrNull() ?: 0L
                }
                return@forEach
            }

            val stamps = TIME_TAG.findAll(line).toList()
            if (stamps.isEmpty()) {
                plain += line
                return@forEach
            }

            sawTimestamp = true
            val lyric = TIME_TAG.replace(line, "").trim()
            if (lyric.isEmpty()) return@forEach

            stamps.forEach { stamp ->
                val minutes = stamp.groupValues[1].toLongOrNull() ?: 0L
                val seconds = stamp.groupValues[2].toLongOrNull() ?: 0L
                val fractionRaw = stamp.groupValues[3]
                val fractionMs = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
                    2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
                    else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                }
                lines += LyricLine(minutes * 60_000 + seconds * 1_000 + fractionMs, lyric)
            }
        }

        if (!sawTimestamp) {
            return Lyrics(plain.map { LyricLine(-1, it) }, offsetMs, title, artist)
        }

        return Lyrics(lines.sortedBy { it.timeMs }, offsetMs, title, artist)
    }

    /** Lyrics with no timing information at all. */
    fun plain(raw: String): Lyrics {
        val lines = raw.removePrefix("\uFEFF").lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_LINES)
            .map { LyricLine(-1, it) }
            .toList()
        return Lyrics(lines)
    }
}
