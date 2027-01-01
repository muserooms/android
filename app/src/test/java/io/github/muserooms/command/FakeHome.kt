package io.github.muserooms.command

import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.phone.FakeAskedPhone
import io.github.muserooms.phone.PhoneNearby
import io.github.muserooms.room.RoomControls
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeWordSetup
import io.github.muserooms.wake.WakeWords
import io.github.muserooms.widget.WidgetControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject

/** The features of the app, over a [FakeHome]. */
internal fun testFeatures(widgets: WidgetControls = noWidgets()) = Features.of(FakeHome(widgets = widgets))

/** No widget is saved, and no phone plays music. */
internal fun noWidgets() = WidgetControls({ false }, FakePlayer(phone = false))

/** Sensors of a device that is not ready yet. */
internal fun noSensors() = Sensors({ null }, CoroutineScope(Dispatchers.Unconfined), { null }) { false }

/** An app with a phone and nothing going on; it remembers what the features did. */
internal class FakeHome(private val wakeWords: WakeWords = WakeWords({ null }), override val widgets: WidgetControls = noWidgets(), private val onRan: (String) -> Unit = {}) : FeatureHome {
    override val volume = CallVolume({ null })
    override val phone = FakeAskedPhone()
    override val scheduled = NoticeControls()
    override val quickActions = QuickActions()
    override val pages = SpaceControls()
    override val scene = RoomControls()
    override val readGate = MuseReadGate()
    override val nearby = PhoneNearby { phone }
    override val sensors = noSensors()
    override val notices = PhoneNotices({ null }) { null }
    override val wakeWord = WakeWordSetup(VoiceRecorder({ null }, EarconPlayer { 1f }), wakeWords, object : WakeWordSetup.Room {
        override val readyToRecord = false
        override fun record(lines: List<VoiceEnrollment.Line>) = false
        override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) = Unit
        override fun use(word: ByteArray) = Unit
    })
    override suspend fun sendRecording(session: LinkSession, number: Int) = JSONObject().put("sent", number)
    override fun deleteOwnWakeWord() = wakeWords.delete()
    override fun ran(name: String) = onRan(name)
}
