package io.github.muserooms.talk.chat

import io.github.muserooms.assertRefused
import io.github.muserooms.base.AppTexts
import io.github.muserooms.link.OpenSession
import io.github.muserooms.run
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Muse looks at the chats and chooses one, in a conversation or outside of it. */
class ChatCommandsTest {
    @get:Rule val disk = TemporaryFolder()
    private val chats = ChatTargets(threads = mapOf("Cooking" to UUID.randomUUID().toString()), vmId = "vm")
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, pairedOwnerKey = "owner", chats = chats))
    private val session = OpenSession().session
    private val steps = mutableListOf<String>()
    private val room = object : ChatMove.Room {
        override var current = 0L
        override val free get() = current == 0L
        override fun prepare() { steps += "prepare" }
        override fun leave(call: Long, chat: String) { steps += "to $chat"; current = 0L; state.value = state.value.copy(callPhase = CallPhase.CONNECTING) }
        override fun start(): Boolean { steps += "start"; return true }
        override fun giveUp() { steps += "give up" }
    }
    private val control = ChatController(state, { it == "owner" }, { session }, { disk.root }, { setOf("Primary") }) { _, text -> text }
    private val move = ChatMove(CoroutineScope(Dispatchers.Unconfined), state, room) { }
    private val commands = ChatCommands(state, control, AppTexts { null }, move).commands(session, "owner")

    private fun talkingIn(chat: String) {
        room.current = 1L
        state.value = state.value.copy(callPhase = CallPhase.LISTENING, activeChatName = chat)
    }

    @Test
    fun `the list has the main chat first, and tells where the conversation is`() {
        val quiet = commands.run("chat.list")
        assertEquals("""["Main","Cooking"]""", quiet.getJSONArray("names").toString())
        assertEquals("Main", quiet.getString("next"))
        assertTrue(quiet.isNull("active"))
        talkingIn("Cooking")
        assertEquals("Cooking", commands.run("chat.current").getString("active"))
    }

    /** What else is told here Muse would say aloud while the call is about to close. */
    @Test
    fun `in a conversation a switch moves it, and tells only that`() {
        talkingIn("Main")
        assertEquals("""{"reopens":true}""", commands.run("chat.switch", "name" to "Cooking").toString())
        assertEquals(listOf("prepare", "to Cooking", "start"), steps)
        assertEquals("Cooking", state.value.chats?.selected)
    }

    @Test
    fun `outside of one, or to the same chat, nothing opens`() {
        val quiet = commands.run("chat.switch", "name" to "Cooking")
        assertFalse(quiet.getBoolean("reopens"))
        assertEquals("Cooking", quiet.getString("next"))
        talkingIn("Cooking")
        assertFalse(commands.run("chat.switch", "name" to "Cooking").getBoolean("reopens"))
        assertEquals(emptyList<String>(), steps)
    }

    /** A new chat begins with a message in the owner's name. */
    @Test
    fun `a chat is made only once the owner said yes`() {
        assertRefused("confirmation_required") { commands.run("chat.create", "name" to "Gardening", "select" to true, "confirmed" to false) }
        // Muse is not really there to make one.
        for (select in listOf(true, false)) {
            assertRefused("create_unconfirmed") { commands.run("chat.create", "name" to "Gardening", "select" to select, "confirmed" to true) }
        }
        assertEquals(chats, state.value.chats)
        assertEquals(emptyList<String>(), steps)
    }
}
