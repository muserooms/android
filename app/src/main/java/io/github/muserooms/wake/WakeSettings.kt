package io.github.muserooms.wake

import android.content.SharedPreferences
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What wakes Muse and how easily, as the owner set it. Each change has the microphone listen anew. */
internal class WakeSettings(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val prefs: () -> SharedPreferences?,
    private val words: WakeWords,
    private val listenAnew: () -> Unit,
) {
    fun restore() {
        val sensitivity = savedSensitivity(prefs()?.getString("wake_sensitivity", null))
        _state.update { it.copy(wakeSensitivity = sensitivity) }
    }

    fun setSensitivity(next: WakeSensitivity) {
        if (_state.value.wakeSensitivity == next) return
        prefs()?.edit()?.putString("wake_sensitivity", next.name)?.apply()
        _state.update { it.copy(wakeSensitivity = next) }
        listenAnew()
    }

    /** The owner chose what wakes Muse; false when their own word is not there. */
    fun useOwn(own: Boolean): Boolean {
        if (words.state.value.useOwn == own) return true
        if (!words.use(own)) return false
        listenAnew()
        return true
    }

    /** The owner pressed for it: [bytes] is the wake word from now on. */
    fun replaceOwn(bytes: ByteArray) {
        words.install(bytes)
        words.use(true)
        listenAnew()
    }

    /** Deletes the learned word; "Hey Muse" listens again. */
    fun deleteOwn() {
        words.delete()
        listenAnew()
    }

    companion object {
        /** The saved wake word sensitivity; an unknown or missing value is the default. */
        fun savedSensitivity(name: String?): WakeSensitivity =
            WakeSensitivity.entries.firstOrNull { it.name == name } ?: WakeSensitivity.DEFAULT
    }
}
