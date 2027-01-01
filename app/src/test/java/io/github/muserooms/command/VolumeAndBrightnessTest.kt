package io.github.muserooms.command

import android.app.AppOpsManager
import android.app.Application
import android.media.AudioManager
import android.os.Process
import android.provider.Settings
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.assertRefused
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.link.testPairing
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.MusicOnce
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Muse sets the volume and the brightness: what she asked for is set, and she is told what it came to. */
@RunWith(RobolectricTestRunner::class)
class VolumeAndBrightnessTest {
    @get:Rule val temp = TemporaryFolder()
    private val app: Application = RuntimeEnvironment.getApplication()
    private val audio = app.getSystemService(AudioManager::class.java)
    private val store by lazy { GadgetStateStore(temp.root) }
    private var silenced = 0
    private val device by lazy { DeviceCommandHandler(MutableStateFlow(MuseRoomsUiState()), { store }, { app }, { silenced++ }, MusicOnce()) }

    @Before
    fun paired() {
        // One for the whole app: another test may have left its music fading out or muted.
        CallVolume.finishFade()
        CallVolume.mutedForPhone = false
        store.saveNewPairing(testPairing("owner"))
    }

    private fun set(name: String, percent: Number): JSONObject = device.executeDeviceCommand(name, JSONObject().put("percent", percent), "owner")

    private fun maySet(mode: Int) =
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_WRITE_SETTINGS, Process.myUid(), app.packageName, mode)

    @Test
    fun `the volume goes to the nearest step`() {
        val all = set("audio.set_volume", 100)
        assertEquals(100, all.getInt("percent"))
        assertEquals(CallVolume.top(audio), all.getInt("level"))
        assertEquals(all.getInt("level"), audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        val half = set("audio.set_volume", 50)
        assertEquals(half.getInt("level"), audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(50.0, half.getInt("percent").toDouble(), 100.0 / half.getInt("max_level"))
        assertEquals(0, silenced)
    }

    @Test
    fun `at zero a sound of Muse's that plays ends too`() {
        assertEquals(0, set("audio.set_volume", 0).getInt("level"))
        assertEquals(1, silenced)
    }

    @Test
    fun `the brightness needs the owner's permission`() {
        maySet(AppOpsManager.MODE_ERRORED)
        assertRefused(CommandPermissions.REQUIRED) { set("display.set_brightness", 50) }
    }

    @Test
    fun `it is set by hand, and never to a dark screen`() {
        maySet(AppOpsManager.MODE_ALLOWED)
        fun level() = Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        set("display.set_brightness", 100)
        assertEquals(255, level())
        set("display.set_brightness", 0)
        assertEquals(1, level())
        assertEquals(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL, Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE))
    }
}
