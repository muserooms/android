package io.github.muserooms.command

import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.phone.AskedPhone
import io.github.muserooms.phone.PhoneNearby
import io.github.muserooms.room.RoomControls
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.wake.WakeWordSetup
import io.github.muserooms.widget.WidgetControls
import org.json.JSONObject

/** What the features need of the running app. Each gets only its own part, in [Features.of]. */
internal interface FeatureHome {
    /** How loud the music and Muse are. */
    val volume: CallVolume
    /** The widgets Muse made. */
    val widgets: WidgetControls
    /** The owner's phone, for what Muse asks of it. */
    val phone: AskedPhone
    /** What Muse wants to be reminded of at a time of day. */
    val scheduled: NoticeControls
    /** Asks the owner before Muse reads something of theirs. */
    val readGate: MuseReadGate
    /** What the owner's phone notifies of. */
    val notices: PhoneNotices
    /** The room Muse made, behind everything else. */
    val scene: RoomControls
    /** The web page on the screen. */
    val pages: SpaceControls
    /** The phrases that run something without a conversation. */
    val quickActions: QuickActions
    /** Whether the owner is near, going by their phone. */
    val nearby: PhoneNearby
    /** The light around the device and its log. */
    val sensors: Sensors
    /** The setup of a wake word of the owner's own. */
    val wakeWord: WakeWordSetup
    /** Sends the recording of the phone call [number] (1: the latest) to Muse. */
    suspend fun sendRecording(session: LinkSession, number: Int): JSONObject
    /** The device wakes to "Hey Muse" again, and the owner's own word is gone. */
    fun deleteOwnWakeWord()
    /** Muse ran the command [name]. */
    fun ran(name: String)
}
