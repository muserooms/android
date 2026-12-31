package io.github.muserooms.wake

import android.util.Log
import java.io.File

/** The Echo's mic mute switch (amazon-gating), read straight from sysfs where the device has it. */
internal object MicGate : Hearing.Switch {
    private val file = File("/sys/devices/platform/amazon-gating/state")
    /** Whether the microphone has a switch at all: only an Echo's has, readable here or not. */
    override val present: Boolean by lazy { isEcho(android.os.Build.MANUFACTURER) || runCatching { file.exists() }.getOrDefault(false) }

    /** LineageOS names the maker "Amzn". */
    internal fun isEcho(maker: String?) = maker.equals("Amzn", ignoreCase = true) || maker.equals("Amazon", ignoreCase = true)

    private var checkedAt = 0L
    private var last: Boolean? = null

    /** True when muted, false when not, null when this device has no readable switch. */
    override fun muted(now: Long): Boolean? {
        if (now - checkedAt < 300L) return last
        checkedAt = now
        val next = runCatching { file.readText().trim() == "1" }.getOrNull()
        if (next != last && last != null) android.util.Log.i("MuseRooms", "Mic switch state now ${if (next == true) "muted" else "on"}")
        last = next
        return last
    }
}
