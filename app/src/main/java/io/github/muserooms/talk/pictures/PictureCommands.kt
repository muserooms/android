package io.github.muserooms.talk.pictures

import android.os.SystemClock
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import org.json.JSONObject

/** Muse's way to the pictures of the conversation, for what the owner asks in words that [PictureWords] does not know. */
internal class PictureCommands(
    private val pictures: FullPictures,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
    private val guard: () -> Unit,
) {
    fun all(): List<Command> = listOf(
        Command(
            name = "picture.full",
            description = "Show a picture or video of this conversation as large as the screen. " +
                "Call it when the owner asks to enlarge one or see it full screen (画像を拡大して, 全画面で見せて, 大きくして), to go to the next or previous one, or to close it. " +
                "It takes the picture you put in the chat, which already shows among the captions: do not send it again, and do not use display.set_scene, " +
                "which replaces the background of your room. The Echo Show does plain requests itself; the result then just says what shows. " +
                "Either way keep it short, like はい: the owner sees it. Say more about the picture, or about what you did, only when asked.",
            optional = mapOf("action" to Parameter(JsonType.STRING, "open (default): the first of the pictures you sent last; next, previous or close.")),
        ) { params ->
            guard()
            run(params.optString("action", "open").trim().lowercase().ifEmpty { "open" })
        },
    )

    fun run(action: String): JSONObject {
        val act = when (action) {
            "open" -> PictureWords.Act.OPEN
            "next" -> PictureWords.Act.NEXT
            "previous" -> PictureWords.Act.PREVIOUS
            "close" -> PictureWords.Act.CLOSE
            else -> throw CommandFailure("invalid_params", "action is open, next, previous or close")
        }
        if (pictures.look.value.all.isEmpty()) throw CommandFailure("not_found", "No picture has come in this conversation. Put one in the chat first.")
        // Both heard the same words: done once is enough.
        if (pictures.saidAt?.let { elapsedMs() - it < SAME_WORDS_MS } != true) pictures.act(act)
        val now = pictures.look.value
        return JSONObject().put("full_screen", now.at != null).put("pictures", now.all.size).apply {
            now.at?.let { put("shown", it + 1) }
            now.shown?.title?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
        }
    }

    private companion object { const val SAME_WORDS_MS = 15_000L }
}
