package app.scorp.queue

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackQueueTest {

    private fun queue(vararg ids: String) = PlaybackQueue().apply { replace(ids.toList(), 0) }

    @Test
    fun `advances through the queue`() {
        val q = queue("a", "b", "c")
        assertEquals("a", q.current())
        assertEquals("b", q.advance())
        assertEquals("c", q.advance())
        assertNull(q.advance())
    }

    @Test
    fun `repeat all wraps around`() {
        val q = queue("a", "b")
        q.setRepeat(RepeatMode.ALL)
        assertEquals("b", q.advance())
        assertEquals("a", q.advance())
    }

    @Test
    fun `repeat one only repeats on automatic advance`() {
        val q = queue("a", "b")
        q.setRepeat(RepeatMode.ONE)
        assertEquals("a", q.advance(auto = true))
        assertEquals("b", q.advance(auto = false))
    }

    @Test
    fun `back stops at the first track unless repeating`() {
        val q = queue("a", "b")
        assertEquals("a", q.back())
        q.setRepeat(RepeatMode.ALL)
        assertEquals("b", q.back())
    }

    @Test
    fun `removing the current track keeps a valid cursor`() {
        val q = queue("a", "b", "c")
        q.advance()
        q.removeAt(1)
        assertEquals(listOf("a", "c"), q.ids())
        assertEquals("c", q.current())
    }

    @Test
    fun `moving a track before the cursor shifts the index`() {
        val q = queue("a", "b", "c")
        q.advance()
        q.advance()
        q.move(2, 0)
        assertEquals(listOf("c", "a", "b"), q.ids())
        assertEquals("c", q.current())
    }

    @Test
    fun `shuffle keeps the current track and restore returns the original order`() {
        val q = queue("a", "b", "c", "d", "e", "f")
        q.advance()
        val current = q.current()
        q.setShuffle(true)
        assertEquals(current, q.current())
        assertEquals(6, q.size)

        q.setShuffle(false)
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), q.ids())
        assertEquals(current, q.current())
    }

    @Test
    fun `play next inserts after the cursor`() {
        val q = queue("a", "b")
        q.playNext("x")
        assertEquals(listOf("a", "x", "b"), q.ids())
        assertEquals("x", q.advance())
    }

    @Test
    fun `empty queue is inert`() {
        val q = PlaybackQueue()
        assertNull(q.current())
        assertNull(q.advance())
        assertNull(q.back())
        assertEquals(0, q.size)
    }

    @Test
    fun `repeat cycles off all one`() {
        val q = PlaybackQueue()
        assertEquals(RepeatMode.ALL, q.cycleRepeat())
        assertEquals(RepeatMode.ONE, q.cycleRepeat())
        assertEquals(RepeatMode.OFF, q.cycleRepeat())
        assertTrue(q.repeatMode == RepeatMode.OFF)
    }
}
