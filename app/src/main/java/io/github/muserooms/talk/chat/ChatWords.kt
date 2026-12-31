package io.github.muserooms.talk.chat

import android.util.Log
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.words.EndWords
import io.github.muserooms.words.SpokenWords
import io.github.muserooms.words.language.SpokenLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Words that, said on their own, change the chat of the conversation: メインに戻して, 料理のチャットに切り替えて,
 * go back to the main chat. A side chat counts only with the word for a chat: リビングに切り替えて may mean a room.
 */
internal object ChatWords {
    /** The chat [said] asks for, by its name here; null when it asks for none of [chats]. */
    fun chosen(said: String, chats: ChatTargets, mainNames: Set<String> = emptySet()): String? {
        val t = SpokenWords.asked(said)
        chats.threads.keys.firstOrNull { name -> asks(t, listOf(name), chatWord = "") }?.let { return it }
        return ChatTargets.MAIN.takeIf { asks(t, MAIN + mainNames, chatWord = "?") }
    }

    /** [chatWord]: "?" when the word for a chat may be left out. */
    private fun asks(t: String, names: Collection<String>, chatWord: String): Boolean {
        val name = names.map(EndWords::normalise).filter { it.isNotEmpty() }.joinToString("|", "(", ")") { Regex.escape(it) }
        return SpokenLanguage.all.flatMap { it.chatRequests(name, chatWord) }.any { Regex(it).matches(t) }
    }

    private val MAIN = SpokenLanguage.all.flatMap { it.mainChat }
}

/** Follows [ChatWords] in a conversation: the device changes the chat itself, whether or not Muse runs the command. */
internal class ChatByWords(
    private val scope: CoroutineScope,
    private val state: StateFlow<MuseRoomsUiState>,
    private val chat: ChatController,
    private val move: ChatMove,
    private val mainNames: () -> Set<String>,
) {
    /** True when [said] is taken: the conversation is on its way to that chat. */
    fun take(said: String): Boolean {
        val chats = state.value.chats ?: return false
        val name = ChatWords.chosen(said, chats, mainNames()) ?: return false
        if (!move.moves(name)) return false
        val owner = state.value.pairedOwnerKey
        scope.launch {
            try {
                move.follow(chat.changeChat(owner, name, ChatAction.SELECT, session = null).selected)
            } catch (e: CommandFailure) {
                Log.w("MuseRoomsChat", "The chat asked for was not chosen: ${e.code}")
            }
        }
        return true
    }
}
