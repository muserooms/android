package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Who works the browser on the screen ([SpaceControls]), and whether Muse may. */
internal class BrowserControls {
    companion object {
        /** Muse doing nothing this long gives the browser back to the person. */
        const val MUSE_IDLE_MS = 45_000L
    }

    /** The browser on the screen, set by the activity while it is there. */
    interface Bridge {
        /** Runs [script] in the page shown and returns its JSON result; null when the browser is closed. */
        suspend fun eval(script: String): String?
        /** Steps back a page (or closes a popup); false at the first page or when closed. */
        suspend fun back(): Boolean
        /** Waits until the page shown has loaded, at most [maxMs]. */
        suspend fun settle(maxMs: Long)
        /** Whether sites are asked for their pages for computers; setting it loads the page shown anew. */
        suspend fun desktop(): Boolean
        /** False when the browser is closed; nothing changes then. */
        suspend fun setDesktop(on: Boolean): Boolean
    }

    @Volatile var bridge: Bridge? = null

    /** Who works the browser: the person at the screen, or Muse (the page then takes no touches). */
    enum class Control { PERSON, MUSE }

    private val _control = MutableStateFlow(Control.PERSON)
    val control: StateFlow<Control> = _control
    private val _allowed = MutableStateFlow(true)
    /** The switch on the browser's bar: whether Muse may work the page. On when the browser opens, unless [closing] kept it. */
    val allowed: StateFlow<Boolean> = _allowed
    @Volatile private var switchStays = false
    @Volatile private var museActedAt = 0L

    /** The switch goes off: Muse neither sees nor works the page until it is on again. */
    fun takeOver() { _allowed.value = false; _control.value = Control.PERSON }

    /** The switch goes on: Muse may work the page, which stays the person's until it does. */
    fun handToMuse() { _allowed.value = true }

    /** The browser is about to close. With [switchStays], a switch that is off is still off when it opens again. */
    fun closing(switchStays: Boolean) { this.switchStays = switchStays }

    /** The browser opened or closed. Another page in an open browser is no reason: Muse could open one to get past the switch. */
    fun reset() { if (!switchStays) _allowed.value = true; _control.value = Control.PERSON }

    /** Muse has done nothing for a while: the person may use the page again. */
    fun checkIdle(now: Long = android.os.SystemClock.elapsedRealtime()) {
        if (_control.value == Control.MUSE && now - museActedAt >= MUSE_IDLE_MS) _control.value = Control.PERSON
    }

    /** Refused while the switch is off. */
    fun checkAllowed() {
        if (!_allowed.value) throw CommandFailure("person_in_control",
            "The person switched off Museに任せる (Let Muse do it) on the browser's bar, so you can neither see nor use the page. Leave it, or ask them to switch it on.")
    }

    /** Muse is about to act: the browser is Muse's now, if it may. */
    fun museActs(now: Long = android.os.SystemClock.elapsedRealtime()) {
        checkAllowed()
        museActedAt = now
        _control.value = Control.MUSE
    }
}
