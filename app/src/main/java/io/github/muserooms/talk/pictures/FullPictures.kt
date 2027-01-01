package io.github.muserooms.talk.pictures

import android.os.SystemClock
import io.github.muserooms.state.ChatMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The pictures and videos of the conversation, and which of them has the whole screen. By a tap and by [PictureWords] alike. */
internal class FullPictures(private val elapsedMs: () -> Long = SystemClock::elapsedRealtime) {
    /** [at]: the one on the whole screen; null for none. */
    data class Look(val all: List<ChatMedia> = emptyList(), val at: Int? = null) {
        val shown: ChatMedia? get() = at?.let(all::getOrNull)
    }

    private val _look = MutableStateFlow(Look())
    val look: StateFlow<Look> = _look.asStateFlow()

    /** More came, or a new conversation began with none; the one on the screen stays there while it is among them. */
    fun have(all: List<ChatMedia>) = _look.update { l -> Look(all, l.shown?.let { now -> all.indexOfFirst { it.id == now.id }.takeIf { it >= 0 } }) }

    fun open(id: String) = _look.update { l -> l.all.indexOfFirst { it.id == id }.let { if (it < 0) l else l.copy(at = it) } }

    fun step(by: Int) = _look.update { l -> l.at?.plus(by)?.takeIf { it in l.all.indices }?.let { l.copy(at = it) } ?: l }

    fun close() = _look.update { it.copy(at = null) }

    /** Does what [said] asks for; false when it is about something else. Without a picture there is nothing to ask for. */
    fun take(said: String): Boolean {
        val l = look.value
        if (l.all.isEmpty()) return false
        act(PictureWords.asked(said, open = l.at != null) ?: return false)
        saidAt = elapsedMs()
        return true
    }

    /** When [take] last did something. */
    @Volatile var saidAt: Long? = null
        private set

    fun act(what: PictureWords.Act) = when (what) {
        // The newest: it is the one being talked about.
        PictureWords.Act.OPEN -> look.value.run { if (at == null && all.isNotEmpty()) open(all.last().id) }
        PictureWords.Act.NEXT -> step(1)
        PictureWords.Act.PREVIOUS -> step(-1)
        PictureWords.Act.CLOSE -> close()
    }
}
