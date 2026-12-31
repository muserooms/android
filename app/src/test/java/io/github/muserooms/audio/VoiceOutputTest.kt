package io.github.muserooms.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceOutputTest {
    @Test
    fun aPhoneUsesItsSpeakerNotItsEarpiece() {
        assertEquals(AudioAttributes.USAGE_MEDIA,
            VoiceOutput.usageFor(listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER), phone = false))
    }

    @Test
    fun aPhoneThatListsNoEarpieceUsesItsSpeakerToo() {
        assertEquals(AudioAttributes.USAGE_MEDIA, VoiceOutput.usageFor(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER), phone = true))
    }

    @Test
    fun anEchoShowKeepsMuseApartFromTheMusic() {
        assertEquals(AudioAttributes.USAGE_VOICE_COMMUNICATION, VoiceOutput.usageFor(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER), phone = false))
    }
}
