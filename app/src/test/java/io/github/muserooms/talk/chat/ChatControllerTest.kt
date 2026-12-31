package io.github.muserooms.talk.chat

import io.github.muserooms.link.OpenSession
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which chat a call goes to: only the owner's own, and only what is also kept. */
class ChatControllerTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var dir: File
    private val chats = ChatTargets(threads = mapOf("Cooking" to UUID.randomUUID().toString()), vmId = "vm")
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, pairedOwnerKey = "owner", chats = chats))
    /** What the saved pairing answers, one after another; the last one stays. */
    private val pairedTo = ArrayDeque(listOf("owner"))
    private var session = LinkSession("localhost", "vm", "token", MuseRoomsRuntime.buildDeviceDescription("test"))
    private val control by lazy {
        ChatController(state, { owner -> owner == (if (pairedTo.size > 1) pairedTo.removeFirst() else pairedTo.first()) },
            { session }, { dir }, { setOf("Primary") }) { _, text -> "[$text]" }
    }

    @Before fun folder() { dir = temp.newFolder() }

    private fun change(name: String, action: ChatAction = ChatAction.SELECT, owner: String = "owner", over: LinkSession? = null) =
        runBlocking { control.changeChat(owner, name, action, over) }

    private fun refused(code: String, block: () -> Unit) {
        val e = runCatching(block).exceptionOrNull() as CommandFailure
        assertEquals(code, e.code)
        assertTrue(e.message, e.message.startsWith("["))
        assertEquals(chats, state.value.chats)
        assertEquals(0, dir.list().orEmpty().size)
    }

    @Test fun aChosenChatIsKeptAndShown() {
        change("Cooking")
        assertEquals("Cooking", state.value.chats?.selected)
        assertEquals("Cooking", ChatTargets.load(dir, "owner")?.selected)
        change("Primary")
        assertEquals(ChatTargets.MAIN, ChatTargets.load(dir, "owner")?.selected)
    }

    @Test fun onlyTheOwnerOfNowMayChangeIt() {
        refused("unpaired") { change("Cooking", owner = "last-owner") }
        refused("unpaired") { change("Cooking", owner = "") }
        pairedTo[0] = "next-owner"
        refused("unpaired") { change("Cooking") }
    }

    @Test fun aPairingThatChangesMeanwhileKeepsNothing() {
        pairedTo += "next-owner"
        refused("unpaired") { change("Cooking") }
    }

    @Test fun anUnknownChatOrAReservedNameChangesNothing() {
        refused("unknown_chat") { change("Gardening") }
    }

    @Test fun aNewChatNeedsMuseOnTheLine() {
        refused("disconnected") { change("Gardening", ChatAction.CREATE_AND_SELECT) }
        // A session that is not open any more is none.
        refused("disconnected") { change("Gardening", ChatAction.CREATE, over = session) }
    }

    /** A conversation in the main chat, whose words are looked at. */
    private inner class Talk : ChatMove.Room {
        override var current = 1L
        override val free get() = current == 0L
        val steps = mutableListOf<String>()
        override fun prepare() { steps += "prepare" }
        override fun leave(call: Long, chat: String) { steps += "to $chat"; current = 0L; state.value = state.value.copy(callPhase = CallPhase.CONNECTING) }
        override fun start(): Boolean { steps += "start"; return true }
        override fun giveUp() { steps += "give up" }
    }

    /** Returns once everything the words set off is done. */
    private fun saying(words: String, talk: Talk): Boolean = runBlocking {
        state.value = state.value.copy(callPhase = CallPhase.LISTENING)
        ChatByWords(this, state, control, ChatMove(this, state, talk) { }) { setOf("Primary") }.take(words)
    }

    @Test fun wordsForAChatMoveTheConversationThere() {
        val talk = Talk()
        assertFalse(saying("What shall we eat?", talk))
        assertTrue(saying("Switch to the Cooking chat", talk))
        assertEquals("Cooking", state.value.chats?.selected)
        assertEquals(listOf("prepare", "to Cooking", "start"), talk.steps)
    }

    @Test fun wordsForAChatThatCannotBeKeptChangeNothing() {
        dir = File(dir, "missing")
        val talk = Talk()
        assertTrue("they are not for Muse", saying("Switch to the Cooking chat", talk))
        assertEquals(emptyList<String>(), talk.steps)
        assertEquals(chats, state.value.chats)
    }

    @Test fun aChatThatCannotBeKeptIsNotShownAsChosen() {
        dir = File(dir, "missing")
        refused("storage_error") { change("Cooking") }
    }

    @Test fun damagedSettingsAreNotTakenForTheMainChat() {
        state.value = state.value.copy(chats = null)
        assertEquals("invalid_chats", (runCatching { change("Cooking") }.exceptionOrNull() as CommandFailure).code)
    }

    @Test fun aChatMuseDidNotConfirmIsNotOnTheList() {
        session = OpenSession().session
        refused("create_unconfirmed") { change("Gardening", ChatAction.CREATE_AND_SELECT, over = session) }
        // Not taken for "busy" the next time.
        refused("create_unconfirmed") { change("Gardening", ChatAction.CREATE, over = session) }
    }

    @Test fun aNameThatIsTakenOrMeansTheMainChatIsRefused() {
        session = OpenSession().session
        refused("duplicate_chat") { change(" Cooking ", ChatAction.CREATE, over = session) }
        for (name in listOf("", "Main", "Primary", "x".repeat(33))) refused("invalid_name") { change(name, ChatAction.CREATE, over = session) }
    }

    @Test fun aChatIsNotMadeOnAnotherMuseOrOverAnOldConnection() {
        session = OpenSession("another-vm").session
        refused("vm_changed") { change("Gardening", ChatAction.CREATE, over = session) }
        refused("disconnected") { change("Gardening", ChatAction.CREATE, over = OpenSession().session) }
    }

    @Test fun noAnswerAboutAChatDoesNotTakeItOffTheList() = runBlocking {
        control.dropGone()
        session = OpenSession().session
        control.dropGone()
        assertEquals(chats, state.value.chats)
        assertEquals(0, dir.list().orEmpty().size)
    }
}
