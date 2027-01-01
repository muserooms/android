package io.github.muserooms.link

import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Nobody sees what belongs to the owner before them. */
class OwnersOwnTest {
    @get:Rule val disk = TemporaryFolder()
    private val chats = ChatTargets(vmId = "their VM")

    private fun looks(owner: String, file: Boolean = true) =
        AvatarAssets(revision = "of $owner", ownerKey = owner, stillFile = if (file) disk.newFile() else null)

    private fun own(key: String, avatar: AvatarAssets = looks(key)) = OwnersOwn(key, avatar, { chats }, { "note of $key" })

    private val shown = MuseRoomsUiState(
        pairedOwnerKey = "first", museName = "Jolly", transcriptText = "a secret", pinnedNotice = "first's note",
        chats = ChatTargets(vmId = "first's VM"), isPaired = true, initialized = true,
    )

    @Test fun theSameOwnerKeepsWhatTheScreenShows() {
        val state = shown.copy(avatarAssets = looks("first"))
        assertSame(state, state.shownTo(own("first")))
    }

    @Test fun anotherOwnerGetsOnlyTheirOwn() {
        val theirs = own("second")
        val state = shown.copy(avatarAssets = looks("first")).shownTo(theirs)
        assertEquals(shown.copy(
            pairedOwnerKey = "second", museName = "Muse", transcriptText = "", pinnedNotice = "note of second", chats = chats, avatarAssets = theirs.avatar,
        ), state)
    }

    @Test fun nobodyIsNeverTheSameOwner() {
        val state = shown.copy(pairedOwnerKey = "")
        assertFalse(state.isOf(""))
        assertEquals("", state.shownTo(own("")).transcriptText)
        assertTrue(shown.isOf("first"))
        assertFalse(shown.isOf("second"))
    }

    @Test fun missingOrOtherLooksAreReplacedByTheSavedOnes() {
        val saved = own("first")
        for (before in listOf(AvatarAssets(), looks("first", file = false), looks("second"))) {
            val state = shown.copy(avatarAssets = before).shownTo(saved)
            assertEquals(shown.copy(avatarAssets = saved.avatar), state)
        }
    }
}
