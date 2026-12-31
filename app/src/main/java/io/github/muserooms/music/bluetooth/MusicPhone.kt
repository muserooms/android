package io.github.muserooms.music.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import io.github.muserooms.base.MainSteps

/** Whether a phone is connected as an audio source, and its name when known. */
internal data class AudioPhone(val connected: Boolean, val name: String? = null)

/** The phone's audio connection (A2DP) to the Echo Show, and its coming and going. */
internal class MusicPhone(private val later: MainSteps, private val room: Room) {
    interface Room {
        /** Android's side of the audio connection is there: [sink] can be asked. */
        fun ready()
        /** What is connected may be another. */
        fun changed()
        /** A phone's audio or remote control connected, or did not stay so. */
        fun phone(connected: Boolean)
        fun bluetoothOn()
    }

    @Volatile var sink: BluetoothProfile? = null
        private set

    /** Without the A2DP sink profile (not ready yet, or it cannot tell), a session that is playing or paused counts as connected. */
    @SuppressLint("MissingPermission")
    fun connected(playback: String): AudioPhone {
        val byMusic = AudioPhone(playback == "playing" || playback == "paused" || playback == "buffering")
        val proxy = sink ?: return byMusic
        return try {
            val device = proxy.connectedDevices.firstOrNull() ?: return AudioPhone(false)
            AudioPhone(true, device.name?.takeIf { it.isNotBlank() } ?: device.address)
        } catch (e: RuntimeException) {
            Log.w(TAG, "cannot read the A2DP sink connections: ${e.javaClass.simpleName}")
            byMusic
        }
    }

    fun ensureSink(ctx: Context) {
        if (sink != null) return
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        runCatching { adapter.getProfileProxy(ctx, listener, A2DP_SINK) }
            .onFailure { Log.w(TAG, "no A2DP sink profile: ${it.javaClass.simpleName}") }
    }

    internal val listener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) =
            later.post { sink = proxy; room.ready(); room.changed() }
        override fun onServiceDisconnected(profile: Int) = later.post { sink = null; room.changed() }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_SINK_STATE, ACTION_AVRCP_STATE -> {
                    room.phone(intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED)
                    room.changed()
                }
                BluetoothAdapter.ACTION_STATE_CHANGED ->
                    if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) {
                        ensureSink(ctx.applicationContext)
                        room.bluetoothOn()
                    }
            }
        }
    }

    fun registerReceiver(ctx: Context) {
        val filter = IntentFilter().apply {
            addAction(ACTION_SINK_STATE)
            addAction(ACTION_AVRCP_STATE)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        // Sent by the Bluetooth app, so the receiver has to be exported.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            ctx.registerReceiver(receiver, filter)
        }
    }

    private companion object {
        const val TAG = "MuseRoomsBtMusic"
        /** BluetoothProfile.A2DP_SINK, hidden in the public SDK. */
        const val A2DP_SINK = 11
        /** BluetoothA2dpSink and BluetoothAvrcpController connection changes; both classes are hidden. */
        const val ACTION_SINK_STATE = "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED"
        const val ACTION_AVRCP_STATE = "android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED"
    }
}
