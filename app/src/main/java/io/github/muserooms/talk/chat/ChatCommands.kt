package io.github.muserooms.talk.chat

import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** The commands Muse chooses and makes chats with (`chat.*`). */
internal class ChatCommands(
    private val state: StateFlow<MuseRoomsUiState>,
    private val chat: ChatController,
    private val texts: AppTexts,
    private val move: ChatMove,
) {
    fun commands(session: LinkSession, owner: String): List<Command> {
        val firstMsg = texts.get(R.string.chat_first_message, ChatTargets.FIRST_MESSAGE)
        val name = Parameter(JsonType.STRING, "Exact local chat name, up to 32 characters.")
        fun status(chats: ChatTargets): JSONObject {
            val state = state.value
            return JSONObject().put("next", chats.selected)
                .put("active", if (state.callPhase == CallPhase.IDLE) JSONObject.NULL else state.activeChatName)
        }
        /** Chooses a chat, and moves the conversation that is on there. */
        suspend fun choose(name: String, action: ChatAction): JSONObject {
            val chats = chat.changeChat(owner, name, action, session)
            val moves = action != ChatAction.CREATE && move.moves(chats.selected)
            if (moves) move.follow(chats.selected)
            // Only that: what else is told here, Muse explains aloud while the call is about to close.
            return if (moves) JSONObject().put("reopens", true) else status(chats).put("reopens", false)
        }
        return listOf(
            Command(
                "chat.current",
                "Get the active and next voice and video call destinations on MuseRooms, including side chats.",
            ) {
                status(chat.chatsFor(owner, session))
            },
            Command(
                "chat.list",
                "List main and side chats available for voice and video calls on this MuseRooms. Check before creating or switching. Side chats made any other way are not listed, and calls cannot use them.",
            ) {
                chat.dropGone()
                val chats = chat.chatsFor(owner, session)
                status(chats).put("names", JSONArray(listOf(ChatTargets.MAIN) + chats.threads.keys))
            },
            Command(
                "chat.switch",
                "Select a listed side chat or Main for voice and video calls on MuseRooms. Only this moves the calls. With reopens=true in the result, " +
                    "the call reopens there at once: say nothing, the screen shows it.",
                required = mapOf("name" to Parameter(JsonType.STRING, "Exact local chat name, or Main to go back to the main chat.")),
            ) {
                choose(it.getString("name"), ChatAction.SELECT)
            },
            Command(
                "chat.create",
                "Create a side chat for voice and video calls on MuseRooms. " +
                    "Set select=true to use it at once, as with chat.switch. " +
                    "Ask permission before sending \"$firstMsg\" to a new chat. Never retry automatically.",
                required = mapOf(
                    "name" to name,
                    "select" to Parameter(JsonType.BOOLEAN, "Use for calls if true."),
                    "confirmed" to Parameter(JsonType.BOOLEAN, "User confirmed sending the initial message."),
                ),
            ) {
                if (!it.getBoolean("confirmed")) throw CommandFailure("confirmation_required", texts.get(R.string.chat_error_confirmation_required, "Confirmation is required before creating a chat."))
                val action = if (it.getBoolean("select")) ChatAction.CREATE_AND_SELECT else ChatAction.CREATE
                choose(it.getString("name"), action)
            },
        )
    }
}
