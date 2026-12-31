package io.github.muserooms.base

import android.content.Context
import android.content.res.Resources
import org.json.JSONObject

/**
 * A command that a quick action can use: "Hey Muse" and a short phrase, without a conversation. The feature that has the
 * command declares it, so a new feature is part of the quick actions without a change there.
 */
internal class QuickStep(
    val command: String,
    /** Muse may put it in a phrase the owner registers. Without it, it only closes the conversation when Muse runs it for a short request. */
    val inPhrases: Boolean = true,
    /** Throws what is wrong with the parameters Muse registers. */
    val check: (JSONObject) -> Unit = {},
    /** In a few words, for the list in the settings. */
    val label: (Resources, JSONObject) -> String = { _, _ -> command },
    /** Runs it; as Muse's command unless the device has a way of its own. */
    val run: Device.(JSONObject) -> Unit = { command(command, it) },
) {
    /** What a step can use. */
    interface Device {
        val context: Context?
        /** Runs the device command [name], as if Muse had sent it. */
        fun command(name: String, params: JSONObject)
    }
}
