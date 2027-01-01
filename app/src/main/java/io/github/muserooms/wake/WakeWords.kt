package io.github.muserooms.wake

import android.content.Context
import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.base.becomes
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.muse.protocol.SecretSealer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.muse.wakeword.WakeWordDetector
import io.github.muserooms.voice.DeafEar
import io.github.muserooms.voice.HeyMuse
import io.github.muserooms.voice.HeyMuseEar
import io.github.muserooms.voice.OwnVoiceDetector
import io.github.muserooms.voice.SpeechEmbedding
import io.github.muserooms.voice.SpeechModelFile
import io.github.muserooms.voice.WakeEar
import io.github.muserooms.voice.WakeModel
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Which word wakes Muse: "Hey Muse" from anyone, always there, or one learned from the owner's voice. The learned one
 * is kept encrypted, as it is made from a person's voice. While it is in use nothing else wakes Muse: should it not
 * run, the device tries again, says so on the screen, and does not listen to everyone again by itself.
 */
internal object WakeWords {
    const val HEY_MUSE = "Hey Muse"
    /** Under the app's files; goes with the pairing. */
    const val FILE = "wake-word.sealed"
    const val MOST_BYTES = 1_000_000

    /** [own]: the learned word, if there is one. [unreadable]: it is in use, but cannot run now. */
    data class State(val own: String? = null, val useOwn: Boolean = false, val unreadable: Boolean = false) {
        val phrase get() = if (useOwn) own ?: HEY_MUSE else HEY_MUSE
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    @Volatile private var model: WakeModel? = null
    private var app: Context? = null
    private var heyMuse: HeyMuse? = null
    private val keystore: SecretSealer by lazy { AndroidKeystoreSealer("muserooms-voice") }
    private var testSealer: SecretSealer? = null
    private var testSpeech: SpeechModelFile? = null
    private val sealer get() = testSealer ?: keystore

    /** Tests start anew with a made-up app, keystore and speech model; null: as before the start. */
    @Synchronized
    internal fun attachForTest(context: Context?, sealer: SecretSealer? = null, speech: SpeechModelFile? = null) {
        app = null; heyMuse = null; model = null; testSealer = sealer; testSpeech = speech
        _state.value = State()
        context?.let(::initialize)
    }

    @Synchronized
    fun initialize(context: Context) {
        if (app != null) return
        app = context.applicationContext
        heyMuse = app?.let(::heyMuseFor)
        val file = file() ?: return
        if (!file.exists()) return
        val use = prefs()?.getBoolean("own", false) == true
        model = readModel(file)
        _state.value = State(model?.phrase ?: "?", use)
    }

    private fun readModel(file: File): WakeModel? = runCatching { WakeModel.parse(sealer.open(file.readBytes())) }
        .onFailure { Log.w("MuseRoomsVoice", "the owner's wake word cannot be read: ${it.javaClass.simpleName}") }.getOrNull()

    /** Reads the learned word again when that failed before: the keystore may only have been busy. */
    @Synchronized
    private fun ensureModel(): Boolean {
        if (model != null) return true
        val next = file()?.takeIf { it.exists() }?.let(::readModel) ?: return false
        model = next
        _state.value = _state.value.copy(own = next.phrase)
        return true
    }

    /** Tries to get what [open] lacked: the word, and the speech model, which is fetched again. Not for the main thread. */
    fun repair() {
        if (!ensureModel()) return
        runCatching { (speech() ?: return).ensure() }
            .onFailure { Log.w("MuseRoomsVoice", "the speech model is not back: ${it.javaClass.simpleName}"); return }
        _state.update { it.copy(unreadable = false) }
    }

    /**
     * Keeps a learned word in place of the last one, not in use yet, and fetches the speech model it runs on the first
     * time. Not for the main thread. Throws [IllegalArgumentException] when it is unusable, [IOException] when it could
     * not be fetched or saved.
     */
    fun install(bytes: ByteArray): String {
        check(bytes)
        return keep(WakeModel.parse(bytes), bytes)
    }

    /** Whether [install] would take it: the same exceptions, and nothing changes. The word's phrase. */
    fun check(bytes: ByteArray): String {
        val phrase = WakeModel.parse(bytes).phrase
        (speech() ?: throw IOException("not ready")).ensure()
        return phrase
    }

    @Synchronized
    private fun keep(next: WakeModel, bytes: ByteArray): String {
        val file = file() ?: throw IOException("not ready")
        val part = File(file.path + ".new")
        part.writeBytes(sealer.seal(bytes))
        if (!part.becomes(file)) throw IOException("not replaced")
        model = next
        prefs()?.edit()?.putBoolean("own", false)?.apply()
        _state.value = State(next.phrase, false)
        return next.phrase
    }

    /** For the owner's press only: never at the request of Muse. False when there is no usable learned word. */
    @Synchronized
    fun use(own: Boolean): Boolean {
        if (own && !ensureModel()) return false
        prefs()?.edit()?.putBoolean("own", own)?.apply()
        _state.value = _state.value.copy(useOwn = own, unreadable = false)
        return true
    }

    @Synchronized
    fun delete() {
        file()?.delete()
        speech()?.delete()
        model = null
        prefs()?.edit()?.remove("own")?.apply()
        _state.value = State()
    }

    /** [open], or [DeafEar] while the owner's own word cannot run. */
    fun openOrDeaf(sensitivity: WakeSensitivity): WakeEar {
        if (!_state.value.useOwn) return open(sensitivity)
        val ear = runCatching { open(sensitivity) }
            .onFailure { Log.w("MuseRoomsVoice", "the owner's wake word does not run: ${it.message}") }.getOrNull()
        _state.update { it.copy(unreadable = it.useOwn && ear == null) }
        return ear ?: DeafEar
    }

    /** Opens what listens now. Throws when it cannot run. */
    fun open(sensitivity: WakeSensitivity): WakeEar {
        if (!_state.value.useOwn) return openHeyMuse(sensitivity)
        val own = model ?: throw IllegalStateException("the owner's wake word cannot be read")
        val speech = speech()?.read() ?: throw IllegalStateException("the speech model is missing")
        return OwnVoiceDetector(own, WakeModel.Level.valueOf(sensitivity.name), SpeechEmbedding(speech))
    }

    /** "Hey Muse", whichever word is in use. */
    fun openHeyMuse(sensitivity: WakeSensitivity): WakeEar = heyMuse?.open(sensitivity) ?: HeyMuseEar(WakeWordDetector(sensitivity))

    /** Whether what [open] gave is for another language than the device has now. */
    val outdated get() = !_state.value.useOwn && heyMuse?.outdated == true

    private fun heyMuseFor(app: Context) = HeyMuse(app.filesDir, { app.resources.configuration.locales[0]?.language },
        { app.resources.openRawResource(R.raw.hey_muse_ja_en).use { it.readBytes() } }) { sensitivity, model ->
        HeyMuseEar(WakeWordDetector(sensitivity, model = model))
    }

    private fun file() = app?.let { File(it.filesDir, FILE) }
    private fun speech() = testSpeech ?: app?.let { SpeechModelFile(File(it.filesDir, SpeechModelFile.NAME), fetch = HttpsFiles::get) }
    private fun prefs() = app?.getSharedPreferences("wake_word", Context.MODE_PRIVATE)
}
