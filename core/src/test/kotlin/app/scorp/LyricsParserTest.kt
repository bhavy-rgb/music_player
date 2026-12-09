package app.scorp.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LyricsParserTest {

    @Test
    fun `parses timestamps and text`() {
        val lyrics = LrcParser.parse(
            """
            [ar:Someone]
            [ti:A song]
            [00:12.34]First line
            [00:15.50]Second line
            """.trimIndent(),
        )

        assertEquals("Someone", lyrics.artist)
        assertEquals("A song", lyrics.title)
        assertEquals(2, lyrics.lines.size)
        assertEquals(12_340L, lyrics.lines[0].timeMs)
        assertEquals("Second line", lyrics.lines[1].text)
        assertTrue(lyrics.isSynced)
    }

    @Test
    fun `one line can carry several timestamps`() {
        val lyrics = LrcParser.parse("[00:01.00][00:31.00]Chorus")
        assertEquals(2, lyrics.lines.size)
        assertEquals("Chorus", lyrics.lines[1].text)
        assertEquals(31_000L, lyrics.lines[1].timeMs)
    }

    @Test
    fun `offset shifts the active line`() {
        val lyrics = LrcParser.parse("[offset:-500]\n[00:10.00]One\n[00:20.00]Two")
        assertEquals(-500L, lyrics.offsetMs)
        // A negative offset shows each line 500ms later than its tag.
        assertEquals(-1, lyrics.activeIndex(9_000))
        assertEquals(0, lyrics.activeIndex(10_500))
        assertEquals(1, lyrics.activeIndex(20_500))
    }

    @Test
    fun `plain text falls back when no timestamps exist`() {
        val lyrics = LrcParser.parse("just\nsome\nwords")
        assertFalse(lyrics.isSynced)
        assertEquals(3, lyrics.lines.size)
        assertEquals(-1, lyrics.activeIndex(5_000))
    }

    @Test
    fun `handles BOM, CRLF and blank lines`() {
        val lyrics = LrcParser.parse("\uFEFF[00:01.00]One\r\n\r\n[00:02.00]Two\r\n")
        assertEquals(2, lyrics.lines.size)
        assertEquals("Two", lyrics.lines[1].text)
    }

    @Test
    fun `active index is -1 before the first line`() {
        val lyrics = LrcParser.parse("[00:05.00]Later")
        assertEquals(-1, lyrics.activeIndex(0))
        assertEquals(0, lyrics.activeIndex(5_000))
    }
}
