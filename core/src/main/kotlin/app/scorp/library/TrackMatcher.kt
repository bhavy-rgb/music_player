package app.scorp.library

import app.scorp.model.ProviderTrack
import app.scorp.model.Track
import java.text.Normalizer

/**
 * Decides whether a provider track is already in the local library.
 *
 * Import never downloads audio. A provider row either resolves to a file the
 * user already owns, or stays a reference they can open elsewhere. Because of
 * that, a wrong match is the expensive failure, so the threshold is strict and
 * duration is used as a tie-breaker rather than a primary signal.
 */
object TrackMatcher {

    private val NOISE = Regex("""[\(\[\{].*?[\)\]\}]""")
    private val NOISE_SUFFIX = Regex(
        """\s+-\s+.*\b(remaster|remastered|live|deluxe|edition|version|mono|stereo|explicit|acoustic|demo|radio edit)\b.*$""",
    )
    private val MULTI_SPACE = Regex("""\s+""")
    private val NON_WORD = Regex("""[^a-z0-9 ]""")

    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        val stripped = decomposed.replace(Regex("""\p{Mn}+"""), "")
        val withoutSuffix = NOISE_SUFFIX.replace(stripped.lowercase(), " ")
        val withoutBrackets = NOISE.replace(withoutSuffix, " ")
        val cleaned = NON_WORD.replace(withoutBrackets, " ")
        return MULTI_SPACE.replace(cleaned, " ").trim()
    }

    fun score(provider: ProviderTrack, local: Track): Double {
        val titleScore = similarity(normalize(provider.title), normalize(local.title))
        val artistScore = similarity(normalize(provider.artist), normalize(local.displayArtist))

        val durationScore = when {
            provider.durationMs <= 0 || local.durationMs <= 0 -> 0.5
            else -> {
                val delta = kotlin.math.abs(provider.durationMs - local.durationMs)
                when {
                    delta <= 3_000 -> 1.0
                    delta <= 8_000 -> 0.75
                    delta <= 15_000 -> 0.4
                    else -> 0.0
                }
            }
        }

        return (titleScore * 0.62) + (artistScore * 0.28) + (durationScore * 0.10)
    }

    fun best(provider: ProviderTrack, candidates: List<Track>, threshold: Double = 0.72): Track? {
        var bestTrack: Track? = null
        var bestScore = threshold
        for (candidate in candidates) {
            val s = score(provider, candidate)
            if (s > bestScore) {
                bestScore = s
                bestTrack = candidate
            }
        }
        return bestTrack
    }

    /** 1 - normalised edit distance, computed over characters. */
    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val previous = IntArray(b.length + 1) { it }
        val current = IntArray(b.length + 1)

        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            previous.indices.forEach { previous[it] = current[it] }
        }

        val distance = previous[b.length]
        val longest = maxOf(a.length, b.length)
        return 1.0 - distance.toDouble() / longest
    }
}
