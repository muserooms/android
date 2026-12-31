package io.github.muserooms.talk

import android.view.Surface
import io.github.muserooms.state.ChatAction

/** What the screens ask of a conversation with Muse. */
internal interface TalkControls {
    /** Starts a conversation; false when none can start now. */
    fun start(): Boolean
    fun hangUp()
    /** The answer button on Muse's call. */
    fun answerMuse()
    /** The decline button on Muse's call. */
    fun declineMuse()
    /** The owner has read why the conversation failed. */
    fun closeFailure()
    /** Where Muse's live picture goes in a video call; null when there is no place for it any more. */
    fun showVideoOn(surface: Surface?)
    /** Voice calls become video calls, or back. */
    fun toggleVideo()
    /** How long a silence ends the conversation: 0 short, 1 normal, 2 long. */
    fun setSilenceLength(length: Int)
    /** The chat to talk in, for the pairing [owner]. */
    suspend fun changeChat(owner: String, name: String, action: ChatAction)
    /** Takes the chats that were deleted in Muse off the list. */
    suspend fun dropGoneChats()
}
