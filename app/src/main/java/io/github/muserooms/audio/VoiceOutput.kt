package io.github.muserooms.audio

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * What Muse's voice and the chimes play as. On an Echo Show they have the voice call volume to
 * themselves, so that the music can go down while Muse talks ([CallVolume]). On a phone that sound
 * would come from the earpiece, so there Muse plays as media, like a video: from the speaker, at the media volume.
 * Not as an assistant: some phones give that a volume or a way out of its own.
 */
internal object VoiceOutput {
    @Volatile var usage = AudioAttributes.USAGE_VOICE_COMMUNICATION
        private set

    /** Muse's volume is apart from the music's. */
    val apart: Boolean get() = usage == AudioAttributes.USAGE_VOICE_COMMUNICATION

    fun choose(context: Context) {
        val outputs = context.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        usage = usageFor(outputs.map { it.type }, context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY))
    }

    /** [phone]: it can make calls, so it has an earpiece even if it does not list one. */
    fun usageFor(outputs: List<Int>, phone: Boolean): Int =
        if (phone || AudioDeviceInfo.TYPE_BUILTIN_EARPIECE in outputs) AudioAttributes.USAGE_MEDIA
        else AudioAttributes.USAGE_VOICE_COMMUNICATION
}
