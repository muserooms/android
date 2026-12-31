package io.github.muserooms.room

import android.content.Context
import android.provider.Settings
import android.util.Log
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.base.SealedFile
import io.github.muserooms.base.oneRound
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The light, the screen's brightness and whether the owner is near: now, and every [EVERY_MS] into a log of the last day.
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
    private const val EVERY_MS = 10 * 60_000L
    /** After a start the links and the screen come up first. */
    private const val FIRST_MS = 60_000L
    /** The screen while Muse rests. */
    const val RESTING_PERCENT = 10

    @Volatile private var context: Context? = null
    private val gate = Mutex()
    private val log = SensorLog()
    private var file: SealedFile? = null
    private var job: Job? = null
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
        file = SealedFile(File(ctx.filesDir, LOG_FILE), File(ctx.filesDir, PLAIN_LOG_FILE), AndroidKeystoreSealer("muserooms-sensors"))
        scope.launch(Dispatchers.IO) {
            gate.withLock {
                runCatching { file?.read() }.recoverCatching { file?.read() }
                    .onSuccess { if (it != null) log.load(it, rightNow()) }
                    .onFailure { Log.w(TAG, "log not read: ${it.javaClass.simpleName}") }
            }
            follow()
        }
    }

    private fun prefs() = context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Off also deletes what was kept. */
    fun setLogging(on: Boolean) {
        prefs()?.edit()?.putBoolean("log", on)?.apply()
        _logging.value = on
        follow()
        if (!on) scope.launch(Dispatchers.IO) { runCatching { forget() }.onFailure { Log.w(TAG, "log not deleted") } }
    }

    /** Drops the log: the owner's switch, or a new owner. Throws when it is still on the disk. */
    suspend fun forget() = withContext(Dispatchers.IO) {
        gate.withLock { log.clear(); if (file?.delete() == false) throw IOException("the log is still there") }
    }

    @Synchronized
    private fun follow() {
        if (context == null) return
        job?.cancel()
        job = if (!_logging.value) null else scope.launch(Dispatchers.IO) {
            val last = gate.withLock { log.readings.lastOrNull()?.at }
            // A restart does not add a reading of its own.
            val sinceLast = last?.let { System.currentTimeMillis() - it } ?: EVERY_MS
            delay((EVERY_MS - sinceLast).coerceIn(FIRST_MS, EVERY_MS))
            while (isActive) {
                oneRound(TAG, "reading the sensors") {
                    // The owner and the light are read first: it takes seconds, and the switch may go off meanwhile.
                    val reading = now()
                    gate.withLock { if (_logging.value && reading != null) keep(reading) }
                }
                delay(EVERY_MS)
            }
        }
    }

    /**
     * The time, or null while the clock is not right: an Echo Show has no battery, so after a power cut it starts at a
     * date long past, until the network tells the time. This app was not there yet at that date.
     */
    private fun rightNow(): Long? {
        val installed = context?.let { runCatching { it.packageManager.getPackageInfo(it.packageName, 0).lastUpdateTime }.getOrNull() } ?: 0L
        return System.currentTimeMillis().takeIf { it >= installed }
    }

    private fun keep(reading: SensorReading) {
        // A reading of a wrong time tells nothing, and would push the right ones out.
        if (rightNow() == null) return
        log.add(reading)
        file?.takeIf { it.waiting }?.let { f ->
            runCatching { f.read() }.onSuccess { if (it != null) log.addEarlier(it, reading.at) }
        }
        runCatching { file?.write(log.toText()) }.onFailure { Log.w(TAG, "log not saved: ${it.javaClass.simpleName}") }
    }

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
        val lines = gate.withLock {
            rightNow()?.let(log::prune)
            log.lines(part, java.time.ZoneId.systemDefault())
        }
        return JSONObject().put("logging", true).put("count", lines.size).put("csv", (listOf(part.columns) + lines).joinToString("\n"))
    }

    /** Android keeps the setting at the level it chose by itself, too. */
    private fun screen(ctx: Context): Int? =
        if (resting()) RESTING_PERCENT
        else runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255 }.getOrNull()
}
