package io.github.muserooms.admin

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** The actions ADB can send: scripts and the documents name them, so none may go or change its name unnoticed. */
class AdminCommandsTest {
    private val prefix = "io.github.muserooms."

    /** In docs/development.md. */
    private val documented = setOf(
        "ACTION_SET_TOKEN", "ACTION_START_PAIRING", "ACTION_STOP_PAIRING", "ACTION_START_CALL", "ACTION_HANGUP",
        "ACTION_KIOSK_ON", "ACTION_KIOSK_OFF", "ACTION_KIOSK_REMOVE_OWNER", "ACTION_RESET_PIN", "ACTION_CHECK_UPDATE",
        "ACTION_PREVIEW_UI", "ACTION_PREVIEW_LOCALE", "ACTION_MIC_TAP", "ACTION_WAKE_TEST", "ACTION_BROWSER", "ACTION_OPEN_MUSE",
    )

    /** For trying things out during development only. */
    private val undocumented = setOf(
        "ACTION_SCENE_ACTION", "ACTION_SHOW_WIDGET", "ACTION_SEND_NOTICE", "ACTION_WAKE_WORD", "ACTION_VOICE",
        "ACTION_PHONE", "ACTION_TEST_INCOMING_CALL", "ACTION_TEST_NOTICE", "ACTION_TEST_MUSE_READS",
    )

    @Test fun `every action is there under its name`() =
        assertEquals((documented + undocumented).map { prefix + it }.toSet(), ADMIN_COMMANDS.keys)

    @Test fun `no two groups take the same action`() {
        val groups = listOf(CONVERSATION_ADMIN, KIOSK_ADMIN, UPDATE_ADMIN, WAKE_WORD_ADMIN, MUSE_ADMIN, PHONE_ADMIN, PREVIEW_ADMIN)
        assertEquals(groups.sumOf { it.size }, ADMIN_COMMANDS.size)
    }

    @Test fun `only these need a debug build`() = assertEquals(
        setOf("ACTION_WAKE_TEST", "ACTION_MIC_TAP", "ACTION_BROWSER", "ACTION_PREVIEW_LOCALE").map { prefix + it }.toSet(),
        ADMIN_COMMANDS.filterValues { it.debugOnly }.keys,
    )

    @Test fun `the documents name the same actions`() {
        for (page in listOf("../docs/development.md", "../docs/ja/development.md")) {
            assertEquals(page, documented, Regex("ACTION_[A-Z_]+").findAll(File(page).readText()).map { it.value }.toSet())
        }
    }
}
