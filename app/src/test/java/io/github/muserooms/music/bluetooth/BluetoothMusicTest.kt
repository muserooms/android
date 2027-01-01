package io.github.muserooms.music.bluetooth

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import io.github.muserooms.audio.CallVolume
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** When the phone's music is followed. */
@RunWith(RobolectricTestRunner::class)
class BluetoothMusicTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private var context: Context? = null
    private val music = BluetoothMusic({ context }, CallVolume({ context }))

    /** As on a device without the Bluetooth app's player. */
    @Before fun noPlayer() = shadowOf(app).declareComponentUnbindable(ComponentName(
        "com.android.bluetooth", "com.android.bluetooth.avrcpcontroller.BluetoothMediaBrowserService"))

    private fun start(): Int {
        music.start()
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(app).registeredReceivers.count { it.intentFilter.hasAction("android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED") }
    }

    @Test fun onceTheAppIsThereAndOnlyOnce() {
        assertEquals(0, start())
        context = app
        assertEquals(1, start())
        assertEquals(1, start())
    }
}
