package io.github.muserooms.talk.quick

import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.widget.WidgetControls
import org.json.JSONObject

/** Muse's commands for quick actions. [guard] throws once the pairing a command came with is gone. */
internal class QuickCommands(private val actions: QuickActions, private val guard: () -> Unit) {
    fun all(): List<Command> = listOf(
        Command(
            name = "quick.add",
            description = "Register a quick action: when the owner says \"Hey Muse\" and then only this phrase, the device runs the steps and closes the call at once, without the conversation. " +
                "Steps run in order; commands allowed: ${actions.inPhrases}. The same phrase replaces the old one. " +
                "Music controls (次の曲, 止めて) and showing a widget by its words (天気予報を表示して) work without registering. " +
                "Register on your own when the owner asks for the same simple thing a second time, then tell them in one line: 次からは「Hey Muse、おやすみ」でできるよ.",
            required = mapOf(
                "phrase" to Parameter(JsonType.STRING, "What the owner says after Hey Muse, e.g. おやすみ (up to $MAX_PHRASE characters)."),
                "steps" to Parameter(JsonType.ARRAY, "Up to $MAX_STEPS objects {\"command\": name, \"params\": {...}}, e.g. [{\"command\":\"media.pause\"},{\"command\":\"display.set_brightness\",\"params\":{\"percent\":10}}]. widget.show takes name (${WidgetControls.PLAYER}: the music player) and seconds (default ${WidgetControls.QUICK_SECONDS}); audio.volume_up/down and display.brightness_up/down step from where it is (small: true for a little)."),
            ),
        ) { params ->
            guard()
            val phrase = params.optString("phrase").trim()
            if (QuickAction.key(phrase).isEmpty() || phrase.length > MAX_PHRASE) throw CommandFailure("invalid_params", "phrase must be 1 to $MAX_PHRASE characters")
            val raw = params.optJSONArray("steps") ?: throw CommandFailure("invalid_params", "steps must be an array")
            if (raw.length() !in 1..MAX_STEPS) throw CommandFailure("invalid_params", "give 1 to $MAX_STEPS steps")
            val steps = (0 until raw.length()).map { i ->
                val s = raw.optJSONObject(i) ?: throw CommandFailure("invalid_params", "each step is an object")
                val command = s.optString("command").trim()
                val offered = actions.inPhrase(command) ?: throw CommandFailure("invalid_params", "$command is not allowed; use one of ${actions.inPhrases}")
                val p = s.optJSONObject("params") ?: JSONObject()
                offered.check(p)
                QuickAction.Step(command, p)
            }
            actions.add(QuickAction(phrase, steps))
            JSONObject().put("saved", phrase).put("steps", steps.size).put("enabled", actions.enabled.value)
        },
        Command(
            name = "quick.list",
            description = "List the registered quick actions and whether quick actions are on (the owner switches them in the settings).",
        ) {
            guard()
            JSONObject().put("enabled", actions.enabled.value).put("actions", QuickStore.toJson(actions.actions.value))
        },
        Command(
            name = "quick.remove",
            description = "Remove a registered quick action by its phrase.",
            required = mapOf("phrase" to Parameter(JsonType.STRING, "The phrase as registered.")),
        ) { params ->
            guard()
            val phrase = params.optString("phrase").trim()
            if (actions.actions.value.none { it.isFor(phrase) }) throw CommandFailure("not_found", "No quick action for $phrase")
            if (!actions.remove(phrase)) throw CommandFailure("failed", "Could not remove the quick action")
            JSONObject().put("removed", phrase)
        },
    )

    private companion object {
        const val MAX_STEPS = 5
        const val MAX_PHRASE = 24
    }
}
