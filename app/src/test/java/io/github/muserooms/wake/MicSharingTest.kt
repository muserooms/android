package io.github.muserooms.wake

import android.app.Application
import android.content.Intent
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Looper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What Android tells of the microphone reaches the app, so that it is opened anew once it is free. */
@RunWith(RobolectricTestRunner::class)
class MicSharingTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val audio = app.getSystemService(AudioManager::class.java)

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun recordings(count: Int) = shadowOf(audio).run {
        setActiveRecordingConfigurations(List(count) { createActiveRecordingConfiguration(it, MediaRecorder.AudioSource.MIC, "org.example.app$it") }, true)
        settle()
    }

    private fun mute(on: Boolean) {
        audio.isMicrophoneMute = on
        app.sendBroadcast(Intent(AudioManager.ACTION_MICROPHONE_MUTE_CHANGED))
        settle()
    }

    @Test
    fun `another app's recording that ends brings the microphone back, once`() {
        val sharing = MicSharing(app)
        recordings(1)
        recordings(2)
        assertFalse(sharing.cameBack())
        recordings(1)
        assertTrue(sharing.cameBack())
        assertFalse(sharing.cameBack())
    }

    @Test
    fun `so does the end of the device's mute, also of one from before the app started`() {
        audio.isMicrophoneMute = true
        val sharing = MicSharing(app)
        assertFalse(sharing.cameBack())
        mute(false)
        assertTrue(sharing.cameBack())
        mute(true)
        assertFalse(sharing.cameBack())
        mute(false)
        assertTrue(sharing.cameBack())
    }

    @Test
    fun `beside others that may record too, it is not taken`() {
        val sharing = MicSharing(app)
        recordings(2)
        assertFalse(sharing.taken())
    }
}
