package io.github.muserooms.room

import android.content.Context
import android.provider.Settings
import android.util.Log
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.base.SealedFile
import io.github.muserooms.device.DeviceProfile
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The light, the screen's brightness and whether the owner is near: now, and over the last day ([SensorDiary]).
 * The log stays on this device, encrypted. Muse gets the light and the nearness each with a yes of its own ([LightCommands] and the commands of the phone).
 */
object Sensors {
    /** With the question on the screen: Muse wants the log, not the values of the moment. */
    const val LOG = "log"
    const val LOG_FILE = "sensors.sealed"
    /** From before it was encrypted. */
    const val PLAIN_LOG_FILE = "sensors.txt"
    private const val TAG = "MuseRoomsSensors"
    private const val PREFS = "sensors"

    @Volatile private var context: Context? = null
    @Volatile private var diary: SensorDiary? = null
    private lateinit var scope: CoroutineScope
    private lateinit var owner: suspend () -> OwnerSeen?
    /** The screen rests now. */
    private lateinit var resting: () -> Boolean

    private val _logging = MutableStateFlow(true)
    /** The owner's switch for the log. */
    val logging: StateFlow<Boolean> = _logging

    @Synchronized
    internal fun start(ctx: Context, scope: CoroutineScope, owner: suspend () -> OwnerSeen?, resting: () -> Boolean) {
        if (context != null) return
        this.scope = scope
        this.owner = owner
        this.resting = resting
        // Last: with it, the others may be used.
        context = ctx.applicationContext
        _logging.value = prefs()?.getBoolean("log", true) ?: true
        val file = SealedFile(File(ctx.filesDir, LOG_FILE), File(ctx.filesDir, PLAIN_LOG_FILE), AndroidKeystoreSealer("muserooms-sensors"))
        diary = SensorDiary(file, scope + Dispatchers.IO, source).also { it.start() }
    }

    private val source = object : SensorDiary.Source {
        override val logging get() = _logging.value
        override fun clock() = System.currentTimeMillis()
        override fun installedAt() = context?.let { runCatching { it.packageManager.getPackageInfo(it.packageName, 0).lastUpdateTime }.getOrNull() } ?: 0L
        override suspend fun measure() = now()
    }

    private fun prefs() = context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Off also deletes what was kept. */
    fun setLogging(on: Boolean) {
        prefs()?.edit()?.putBoolean("log", on)?.apply()
        _logging.value = on
        diary?.follow()
        if (!on) scope.launch(Dispatchers.IO) { runCatching { forget() }.onFailure { Log.w(TAG, "log not deleted") } }
    }

    /** Drops the log: the owner's switch, or a new owner. Throws when it is still on the disk. */
    suspend fun forget() { withContext(Dispatchers.IO) { diary?.forget() } }

    /** Measures now; null before the app is ready. */
    internal suspend fun now(): SensorReading? {
        val ctx = context ?: return null
        val seen = owner()
        return SensorReading(System.currentTimeMillis(), LightSensor.read(ctx), screen(ctx), seen?.place.orEmpty(), seen?.dbm)
    }

    internal data class Light(val lux: Int?, val screen: Int?)

    /** The light alone; null before the app is ready. */
    internal suspend fun light(): Light? = context?.let { Light(LightSensor.read(it), screen(it)) }

    /** [part] of the log for Muse, once the owner allows [what]. */
    internal suspend fun tell(what: MuseReads, part: SensorLog.Part): JSONObject {
        if (!_logging.value) return JSONObject().put("logging", false)
        MuseReadGate.pass(what, LOG)
        val lines = diary?.lines(part).orEmpty()
        return JSONObject().put("logging", true).put("count", lines.size).put("csv", (listOf(part.columns) + lines).joinToString("\n"))
    }

    /** Android keeps the setting at the level it chose by itself, too. */
    private fun screen(ctx: Context): Int? =
        if (resting()) DeviceProfile.current.screen.restPercent
        else runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255 }.getOrNull()
}
