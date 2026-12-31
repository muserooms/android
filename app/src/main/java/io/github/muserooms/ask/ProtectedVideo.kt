package io.github.muserooms.ask

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Which sites in the browser may play videos protected against copying. The site can recognize the device by it, so the owner
 * is asked for each site: no, yes until the browser closes, or yes from now on, which can be taken back in the settings.
 */
object ProtectedVideo {
    class Question internal constructor(val site: String) : OwnerQuestion<OwnerAsk.Answer>()

    /** Room to walk up to the device. */
    private const val WAIT_MS = 120_000L
    private const val KEY = "protected_video"

    @Volatile private var prefs: SharedPreferences? = null
    private val _always = MutableStateFlow(emptySet<String>())
    /** The sites allowed from now on. */
    val always: StateFlow<Set<String>> = _always
    /** What was answered since the browser opened: a page asks for each video, and a no holds for them all. */
    private val answered = HashMap<String, Boolean>()
    private val asking = OneQuestion<OwnerAsk.Answer, Question>()
    val question: StateFlow<Question?> = asking.now
    private val oneByOne = Mutex()

    fun load(p: SharedPreferences) {
        prefs = p
        _always.value = p.getStringSet(KEY, null).orEmpty().toSet()
    }

    /** Whether [site] may play one; asks the owner when they have not said. */
    suspend fun mayPlay(site: String): Boolean = oneByOne.withLock {
        if (site in _always.value) return true
        synchronized(answered) { answered[site] }?.let { return it }
        val answer = asking.ask(Question(site), WAIT_MS) ?: return false
        if (answer == OwnerAsk.Answer.ALWAYS) keep(_always.value + site)
        else synchronized(answered) { answered[site] = answer == OwnerAsk.Answer.ONCE }
        return answer != OwnerAsk.Answer.DENY
    }

    /** The site is asked about again. */
    fun takeBack(site: String) = keep(_always.value - site)

    fun browserClosed() = synchronized(answered) { answered.clear() }

    fun forgetOwner() { keep(emptySet()); browserClosed() }

    private fun keep(sites: Set<String>) {
        _always.value = sites
        prefs?.edit()?.putStringSet(KEY, sites)?.apply()
    }
}
