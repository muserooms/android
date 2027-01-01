package io.github.muserooms.command

import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.assertRefused
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.FakeAskedPhone
import io.github.muserooms.phone.RecordingCommands
import io.github.muserooms.run
import io.github.muserooms.sensor.LightCommands
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeWordCommands
import io.github.muserooms.wake.WakeWordSetup
import io.github.muserooms.wake.WakeWords
import org.junit.Assert.assertEquals
import org.junit.Test

/** The commands about the owner's voice, calls and home: a Muse that is not the owner's any more gets nothing from them. */
class OwnersOnlyTest {
    private var asked = 0
    private var theirs = false
    private val guard = { asked++; if (!theirs) throw CommandFailure("unpaired", "not yours") }
    private val nothing = object : WakeWordSetup.Room {
        override val readyToRecord get() = error("must not be asked")
        override fun record(lines: List<VoiceEnrollment.Line>) = error("must not record")
        override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) = error("must not be sent")
        override fun use(word: ByteArray) = error("must not change")
    }
    private val recordings = RecordingCommands.commands(guard, FakeAskedPhone())
    private val wakeWord = WakeWordCommands.commands(guard, { null }, WakeWordSetup(VoiceRecorder({ null }, EarconPlayer { 1f }), WakeWords({ null }), nothing)) { error("must not be fetched") }
    private val params = arrayOf<Pair<String, Any?>>("on" to true, "all" to true, "phrase" to "ねえミューズ", "reading" to "ねえ ミューズ", "path" to "a.mrwake")

    @Test
    fun `each of them asks first whose Muse it is`() {
        val all = recordings + wakeWord + LightCommands(noSensors(), MuseReadGate()).commands(guard)
        for (command in all) assertRefused("unpaired") { all.run(command.name, *params) }
        assertEquals(all.size, asked)
    }

    /** Muse can then try again, or tell the owner why not. */
    @Test
    fun `before the device is ready they say so`() {
        theirs = true
        val all = recordings + wakeWord
        for (command in all) assertRefused("unavailable") { all.run(command.name, *params) }
    }
}
