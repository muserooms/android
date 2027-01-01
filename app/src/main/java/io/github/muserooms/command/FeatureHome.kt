package io.github.muserooms.command

import io.github.muserooms.audio.CallVolume
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.AskedPhone
import io.github.muserooms.wake.WakeWordSetup
import org.json.JSONObject

/** What the features need of the running app. Each gets only its own part, in [Features.of]. */
internal interface FeatureHome {
    /** How loud the music and Muse are. */
    val volume: CallVolume
    /** The music the device plays. */
    val music: MusicPlayer
    /** The owner's phone, for what Muse asks of it. */
    val phone: AskedPhone
    /** What the owner's phone notifies of. */
    val notices: PhoneNotices
    /** The setup of a wake word of the owner's own. */
    val wakeWord: WakeWordSetup
    /** Sends the recording of the phone call [number] (1: the latest) to Muse. */
    suspend fun sendRecording(session: LinkSession, number: Int): JSONObject
    /** The device wakes to "Hey Muse" again, and the owner's own word is gone. */
    fun deleteOwnWakeWord()
    /** Muse ran the command [name]. */
    fun ran(name: String)
}
