package io.github.muserooms.ui.standby

import android.view.View
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.music.MusicState
import io.github.muserooms.music.QueueEntry
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What comes next on the now-playing card, and how it moves on with the music. */
@RunWith(RobolectricTestRunner::class)
class QueueListTest {
    private val screen = OnScreen()
    private var picked = 0
    private val queue = QueueList(screen.activity, 3) { picked = it }.also { screen.show(it.list, 400, 3 * QueueList.ROW_H) }
    private val songs = (1..6).map { QueueEntry("Song $it", queueId = it.toLong()) }

    private fun plays(number: Int) = queue.show(MusicState(title = "Song $number", queue = songs))
    private fun rows() = (0 until queue.list.childCount).map { (queue.list.getChildAt(it) as? TextView)?.text?.toString().orEmpty() }

    @Test
    fun `a tapped row plays that song`() {
        plays(1)
        assertEquals(listOf("Song 2", "Song 3", "Song 4"), rows())
        queue.list.looksLike("queue")
        queue.list.getChildAt(1).performClick()
        assertEquals("the third of the playlist, counted from one", 3, picked)
    }

    @Test
    fun `the next song slides the playing one out above, the one before slides the last out below`() {
        plays(2)
        plays(3)
        assertEquals(listOf("Song 3", "Song 4", "Song 5", "Song 6"), rows())
        screen.pass(1_000)
        assertEquals(listOf("Song 4", "Song 5", "Song 6"), rows())
        plays(2)
        assertEquals(listOf("Song 3", "Song 4", "Song 5", "Song 6"), rows())
        screen.pass(1_000)
        assertEquals(listOf("Song 3", "Song 4", "Song 5"), rows())
        assertEquals(listOf(0f, 0f, 0f), (0..2).map { queue.list.getChildAt(it).translationY })
    }

    @Test
    fun `a jump, or the list opened again, shows the songs at once`() {
        plays(1)
        plays(3)
        assertEquals(listOf("Song 4", "Song 5", "Song 6"), rows())
        queue.hide()
        assertEquals(View.GONE, queue.list.visibility)
        plays(4)
        assertEquals(listOf("Song 5", "Song 6", ""), rows())
    }

    @Test
    fun `the rows stay as they are while nothing changes`() {
        plays(1)
        val first = queue.list.getChildAt(0)
        plays(1)
        assertSame(first, queue.list.getChildAt(0))
        plays(5)
        assertNotSame(first, queue.list.getChildAt(0))
    }

    @Test
    fun `with nothing to follow it says why`() {
        plays(6)
        assertEquals(screen.activity.getString(R.string.np_queue_end), queue.empty.text)
        assertEquals(View.VISIBLE to View.GONE, queue.empty.visibility to queue.list.visibility)
        queue.show(MusicState(title = "Song 1"))
        assertEquals(screen.activity.getString(R.string.np_queue_empty), queue.empty.text)
    }
}
