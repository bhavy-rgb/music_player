package app.scorp.library

import app.scorp.model.ProviderTrack
import app.scorp.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TrackMatcherTest {

    private fun local(title: String, artist: String, durationMs: Long = 200_000) = Track(
        id = "id",
        path = "/music/$title.flac",
        title = title,
        artist = artist,
        album = "Album",
        durationMs = durationMs,
    )

    @Test
    fun `identical metadata matches`() {
        val provider = ProviderTrack("Karma Police", "Radiohead", durationMs = 200_000)
        assertNotNull(TrackMatcher.best(provider, listOf(local("Karma Police", "Radiohead"))))
    }

    @Test
    fun `bracketed suffixes are ignored`() {
        val provider = ProviderTrack("Karma Police - Remastered 2011", "Radiohead")
        assertNotNull(TrackMatcher.best(provider, listOf(local("Karma Police", "Radiohead"))))
    }

    @Test
    fun `different artist is not a match`() {
        val provider = ProviderTrack("Karma Police", "Someone Else")
        assertNull(TrackMatcher.best(provider, listOf(local("Karma Police", "Radiohead"))))
    }

    @Test
    fun `duration disagreement lowers the score`() {
        val provider = ProviderTrack("Karma Police", "Radiohead", durationMs = 200_000)
        val close = TrackMatcher.score(provider, local("Karma Police", "Radiohead", 201_000))
        val far = TrackMatcher.score(provider, local("Karma Police", "Radiohead", 260_000))
        assertEquals(true, close > far)
    }

    @Test
    fun `normalisation strips accents and punctuation`() {
        assertEquals("cafe del mar", TrackMatcher.normalize("Café del Mar!"))
        assertEquals("song", TrackMatcher.normalize("Song (Live)"))
    }
}
