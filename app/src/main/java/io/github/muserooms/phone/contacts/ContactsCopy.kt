package io.github.muserooms.phone.contacts

import android.util.Log
import io.github.muserooms.base.MainSteps
import java.lang.reflect.InvocationTargetException

/** Has Android copy the contacts of a phone. The phone refuses until its owner allows it, so it is asked a few times after it connects. */
internal class ContactsCopy(private val later: MainSteps) {
    /** Android's copy of one phone's contacts. */
    interface Book {
        /** Neither copying nor connected for it. */
        val idle: Boolean
        /** Never decided for this phone whether Android may. */
        val undecided: Boolean
        /** Allows it, which also connects. False when Android refuses. */
        fun allow(): Boolean
        /** False when Android refuses: it is turned off for this phone in Android's settings. */
        fun connect(): Boolean
    }

    /** Raised by each change of the phone, so a step scheduled before it does nothing. */
    private var change = 0

    /** Another phone, or none (null). */
    fun from(book: Book?) {
        val mine = ++change
        if (book == null) return
        ASK_AFTER_MS.forEach { ms -> later.after(ms) { if (mine == change) ask(book) } }
    }

    private fun ask(book: Book) {
        if (!book.idle) return
        runCatching { if (book.undecided) book.allow() else book.connect() }
            .onSuccess { Log.i(TAG, "contacts: ${if (it) "asked" else "refused"}") }
            .onFailure { Log.w(TAG, "contacts: ${((it as? InvocationTargetException)?.targetException ?: it).javaClass.simpleName}") }
    }

    private companion object {
        const val TAG = "MuseRoomsCall"
        /** The first once the sound and call connections have settled. */
        val ASK_AFTER_MS = longArrayOf(5_000, 60_000, 300_000)
    }
}
