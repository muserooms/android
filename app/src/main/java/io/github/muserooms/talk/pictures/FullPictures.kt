package io.github.muserooms.talk.pictures

import android.os.SystemClock
import io.github.muserooms.state.ChatMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The pictures and videos of the conversation, and which of them has the whole screen. By a tap and by [PictureWords] alike. */
internal class FullPictures(private val elapsedMs: () -> Long = SystemClock::elapsedRealtime) {
    /** [at]: the one on the whole screen; null for none. [first]: where those begin that came last, one after the other. */
    data class Look(val all: List<ChatMedia> = emptyList(), val at: Int? = null, val first: Int = 0) {
        val shown: ChatMedia? get() = at?.let(all::getOrNull)
    }

    private val _look = MutableStateFlow(Look())
    val look: StateFlow<Look> = _look.asStateFlow()

    /** More came, or a new conversation began with none; the one on the screen stays there while it is among them. */
    fun have(all: List<ChatMedia>) {
        val now = elapsedMs()
        val goesOn = !saidSince && now - cameAt < ONE_AFTER_THE_OTHER_MS
        cameAt = now
        saidSince = false
        _look.update { l ->
            val known = l.all.mapTo(HashSet()) { it.id }
            val first = if (goesOn) l.first else all.indexOfFirst { it.id !in known }.takeIf { it >= 0 } ?: l.first
            Look(all, l.shown?.let { shown -> all.indexOfFirst { it.id == shown.id }.takeIf { it >= 0 } }, if (all.isEmpty()) 0 else first)
        }
    }

    /** When the last ones came, and whether the owner has talked of something else since: then the next ones are others. */
    @Volatile private var cameAt = 0L
    @Volatile private var saidSince = false

    fun open(id: String) = _look.update { l -> l.all.indexOfFirst { it.id == id }.let { if (it < 0) l else l.copy(at = it) } }

    fun step(by: Int) = _look.update { l -> l.at?.plus(by)?.takeIf { it in l.all.indices }?.let { l.copy(at = it) } ?: l }

    fun close() = _look.update { it.copy(at = null) }

    /** Does what [said] asks for; false when it is about something else. Without a picture there is nothing to ask for. */
    fun take(said: String): Boolean {
        val l = look.value
        if (l.all.isEmpty()) return false
        val what = PictureWords.asked(said, open = l.at != null)
        if (what == null) {
            if (said.isNotBlank()) saidSince = true
            return false
        }
        act(what)
        saidAt = elapsedMs()
        return true
    }

    /** When [take] last did something. */
    @Volatile var saidAt: Long? = null
        private set

    fun act(what: PictureWords.Act) = when (what) {
        // Those that came last are being talked about: from their first one on.
        PictureWords.Act.OPEN -> look.value.run { if (at == null) all.getOrNull(first)?.let { open(it.id) } }
        PictureWords.Act.NEXT -> step(1)
        PictureWords.Act.PREVIOUS -> step(-1)
        PictureWords.Act.CLOSE -> close()
    }

    private companion object {
        /** Muse makes several pictures one by one, and each takes its time. */
        const val ONE_AFTER_THE_OTHER_MS = 60_000L
    }
}
