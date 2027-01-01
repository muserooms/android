package io.github.muserooms.phone.calls

import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.CallLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Ends the owner's call for Muse, also one that still rings, here or at the other end. */
internal object CallEnd {
    private const val WAIT_MS = 4_000L
    private const val LOOK_MS = 200L

    /** Only one ends; another may be on hold or waiting. */
    suspend fun end(line: CallLine?): JSONObject {
        if (line == null) throw CallLine.none()
        val before = line.calls
        if (before == 0) throw CommandFailure("not_found", "There is no phone call to end.")
        val declines = line.ringing
        if (declines) line.decline() else line.hangUp()
        withTimeoutOrNull(WAIT_MS) { while (line.calls >= before) delay(LOOK_MS) }
            ?: throw CommandFailure("failed", "The call did not end. Tell the owner to end it on the Echo Show or the iPhone.")
        return JSONObject().put("result", if (declines) "declined" else "ended").apply {
            if (line.calls > 0) put("note", "Another call is still there, on hold or waiting.")
        }
    }
}
