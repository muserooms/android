package io.github.muserooms.phone.calls

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Ends the owner's call for Muse, also one that still rings, here or at the other end. */
internal object CallEnd {
    private const val WAIT_MS = 4_000L
    private const val LOOK_MS = 200L

    suspend fun end(line: HandsFree?): JSONObject {
        if (line == null) throw CommandFailure("unavailable", "This Echo Show is not set up for phone calls.")
        return end(line::count, line::ringing, line::decline, line::hangUp)
    }

    /** [calls]: how many there are. Only one ends; another may be on hold or waiting. */
    internal suspend fun end(calls: () -> Int, ringing: () -> Boolean, decline: () -> Unit, hangUp: () -> Unit): JSONObject {
        val before = calls()
        if (before == 0) throw CommandFailure("not_found", "There is no phone call to end.")
        val declines = ringing()
        if (declines) decline() else hangUp()
        withTimeoutOrNull(WAIT_MS) { while (calls() >= before) delay(LOOK_MS) }
            ?: throw CommandFailure("failed", "The call did not end. Tell the owner to end it on the Echo Show or the iPhone.")
        return JSONObject().put("result", if (declines) "declined" else "ended").apply {
            if (calls() > 0) put("note", "Another call is still there, on hold or waiting.")
        }
    }
}
