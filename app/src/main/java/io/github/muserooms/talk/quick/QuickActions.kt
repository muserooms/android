package io.github.muserooms.talk.quick

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import io.github.muserooms.base.QuickStep
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.talk.QuickRequests
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Quick actions: "Hey Muse" and then only a set phrase runs something on the device and
 * closes the call, so no conversation card opens. Three kinds, tried in this order:
 * phrases the owner registered through Muse (quick.add), the music controls, the volume and the brightness,
 * and showing or closing a widget by what Muse says the owner calls it ("天気予報を表示して", "ウィジェット閉じて"),
 * all [BuiltInPhrases].
 * Anything else goes to Muse, which may do it: then the call closes too ([QuickRequests.museRan]).
 */
internal class QuickActions {
    companion object {
        const val FILE = "quick-actions.json"
        private const val MAX_ACTIONS = 100
    }

    private val _actions = MutableStateFlow<List<QuickAction>>(emptyList())
    val actions: StateFlow<List<QuickAction>> = _actions
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled
    private val _off = MutableStateFlow<Set<String>>(emptySet())
    /** The built-in phrases the owner switched off. */
    val off: StateFlow<Set<String>> = _off
    private var store: QuickStore? = null
    private var prefs: SharedPreferences? = null

    /** What the features offer for it. */
    @Volatile private var steps: List<QuickStep> = emptyList()
    fun stepOf(command: String): QuickStep? = steps.find { it.command == command }
    fun inPhrase(command: String): QuickStep? = stepOf(command)?.takeIf { it.inPhrases }
    val inPhrases get() = steps.filter { it.inPhrases }.joinToString { it.command }
    /** [step] in a few words, for the list in the settings. */
    fun label(res: Resources, step: QuickAction.Step): String = stepOf(step.command)?.label?.invoke(res, step.params) ?: step.command

    fun load(ctx: Context, offered: List<QuickStep>) {
        steps = offered
        prefs = ctx.getSharedPreferences("quick_actions", Context.MODE_PRIVATE).also {
            _enabled.value = it.getBoolean("enabled", true)
            _off.value = it.getStringSet("off", emptySet()).orEmpty().toSet()
        }
        _actions.value = QuickStore(File(ctx.filesDir, FILE)).also { store = it }.read { inPhrase(it) != null }
    }

    /** The owner's registered phrases go with the owner (a new pairing starts empty). */
    @Synchronized
    fun forget() {
        store?.delete()
        _actions.value = emptyList()
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs?.edit()?.putBoolean("enabled", on)?.apply()
    }

    fun setBuiltIn(key: String, on: Boolean) {
        _off.value = if (on) _off.value - key else _off.value + key
        prefs?.edit()?.putStringSet("off", _off.value)?.apply()
    }

    /** Registers [action], in place of the one with its phrase. One at a time: Muse can ask for several at once. */
    @Synchronized
    fun add(action: QuickAction) {
        val rest = _actions.value.filterNot { it.isFor(action.phrase) }
        if (rest.size >= MAX_ACTIONS) throw CommandFailure("invalid_params", "up to $MAX_ACTIONS quick actions; remove one first")
        if (!save(rest + action)) throw CommandFailure("failed", "Could not save the quick action")
    }

    /** False when there is none for [phrase], or the list could not be saved. */
    @Synchronized
    fun remove(phrase: String): Boolean {
        val before = _actions.value
        val after = before.filterNot { it.isFor(phrase) }
        return after.size != before.size && save(after)
    }

    /** False when [list] could not be saved: then the old one stays, as it would come back at the next start anyway. */
    private fun save(list: List<QuickAction>): Boolean {
        if (store?.write(list) == false) return false
        _actions.value = list
        return true
    }

    /**
     * What [said] runs, when it is only a quick action. [musicActive]: the phone's music
     * can be controlled. [widgets]: the saved widget names, newest last.
     */
    fun match(said: String, musicActive: Boolean, widgets: List<WidgetRef>): List<QuickAction.Step>? {
        if (!_enabled.value || QuickAction.key(said).isEmpty()) return null
        return _actions.value.firstOrNull { it.isFor(said) }?.steps
            ?: BuiltInPhrases.find(said, musicActive, widgets) { it !in _off.value }?.let(::listOf)
    }
}
