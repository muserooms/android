package io.github.muserooms.command

import io.github.muserooms.BuildConfig
import io.github.muserooms.FakeContext
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.assertRefused
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.base.matchesPairing
import io.github.muserooms.link.closedSession
import io.github.muserooms.link.testPairing
import io.github.muserooms.muse.audio.SoundPlayer
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.run
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.chat.ChatCommands
import io.github.muserooms.talk.chat.ChatController
import io.github.muserooms.talk.chat.ChatMove
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.update.forgetLastCheck
import io.github.muserooms.update.noUpdates
import java.net.HttpURLConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Whose commands the device follows, and what Muse is told when it does not. */
class MuseCommandsTest {
    @get:Rule val temp = TemporaryFolder()
    private val store by lazy { GadgetStateStore(temp.root) }
    private val app by lazy { FakeContext(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, pairedOwnerKey = "hanako", linkConnected = true))
    /** No conversation is on. */
    private val noMove = ChatMove(CoroutineScope(Dispatchers.Unconfined), state, object : ChatMove.Room {
        override val current = 0L
        override val free = true
        override fun prepare() = Unit
        override fun leave(call: Long, chat: String) = Unit
        override fun start() = false
        override fun giveUp() = Unit
    })
    private val texts = AppTexts { null }
    private val permissions = CommandPermissions()
    private val steps = mutableListOf<String>()
    private val saved = mutableMapOf<String, String>()
    private var beforeMain = {}

    private val room = object : MuseCommands.Room {
        override suspend fun speak(session: LinkSession, path: String, onlyIf: (() -> Boolean)?): JSONObject { steps += "speak $path"; return JSONObject() }
        override suspend fun ring(topic: String, speak: suspend (onlyIf: () -> Boolean) -> Unit): JSONObject {
            steps += "ring: $topic"
            speak { true }
            return JSONObject().put("answer", "accepted")
        }
        override val updater = noUpdates()
        override fun updateApp() { steps += "update" }
    }
    private val chat = ChatController(state, { store.matchesPairing(it) }, { null }, { temp.root }, { emptySet() }, texts::get)
    private val home = FakeHome { steps += "ran $it" }
    private val made by lazy {
        MuseCommands({ store }, { app }, permissions, ChatCommands(state, chat, texts, noMove),
            DeviceCommandHandler(state, { store }, { app }, {}, MusicOnce(), FakePlayer(phone = false), CallVolume({ app }), { owner, text -> saved[owner] = text }), room, home, Features.of(home), { 0L }) { beforeMain(); Dispatchers.Unconfined }
    }

    private fun commandsOf(owner: String): List<Command> = made.build(closedSession(), owner, object : SoundPlayer {
        override val state = SoundPlayer.State.IDLE
        override val interruptions = 0L
        override suspend fun play(mp3: ByteArray, limitMs: Int, beforeStart: () -> Unit) = 0
    })

    private val hanakos by lazy { commandsOf("hanako") }

    @Before fun paired() { store.saveNewPairing(testPairing("hanako")) }

    /** Something of the right kind for everything [this] must be given. */
    private fun Command.needs(): Array<Pair<String, Any?>> {
        @Suppress("UNCHECKED_CAST") val needed = Command::class.java.getDeclaredField("required").apply { isAccessible = true }.get(this) as Map<String, Parameter>
        return needed.map { (name, kind) ->
            name to when (kind.type) {
                JsonType.STRING -> "a"
                JsonType.INTEGER, JsonType.NUMBER -> 1
                JsonType.BOOLEAN -> true
                JsonType.OBJECT -> JSONObject()
                JsonType.ARRAY -> JSONArray()
            }
        }.toTypedArray()
    }

    /** All there are: one that is added later and does not ask whose Muse it is fails here. */
    private fun assertAllRefused() {
        // The SDK's own: it asks the session.
        val ours = hanakos.filter { it.name != "sound.play" }
        val obeyed = ours.associate { c ->
            c.name to (runCatching { hanakos.run(c.name, *c.needs()) }.fold({ "done" }, { (it as? CommandFailure)?.code ?: it.toString() }))
        }.filterValues { it != "unpaired" }
        assertEquals(emptyMap<String, String>(), obeyed)
        assertTrue("${ours.size}", ours.size > 60)
        assertEquals(emptyList<String>(), steps)
        assertEquals("", state.value.pinnedNotice)
    }

    /** Asks [latest] of GitHub, as if it had not been asked for a minute. */
    private fun <T> withLatest(latest: String, use: () -> T): T {
        val network = HttpsFiles.connect
        room.updater.forgetLastCheck()
        HttpsFiles.connect = { url ->
            val home = url.toString().substringBefore("/releases") + "/releases"
            object : HttpURLConnection(url) {
                private val first = url.path.endsWith("/latest")
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
                override fun getResponseCode() = if (first) 302 else 200
                override fun getHeaderField(name: String?) = "$home/tag/v$latest".takeIf { first && name == "Location" }
                override fun getInputStream() = ("0".repeat(64) + "  app.apk\n").byteInputStream()
            }
        }
        return try { use() } finally { HttpsFiles.connect = network; room.updater.forgetLastCheck() }
    }

    @Test fun museLearnsWhetherThereIsANewerVersion() {
        withLatest("99.0.0") {
            assertEquals("99.0.0", hanakos.run("muserooms.update").getString("available"))
            // This build cannot install by itself.
            assertRefused("unavailable") { hanakos.run("muserooms.update", "install" to true) }
        }
        withLatest(BuildConfig.VERSION_NAME) {
            val told = hanakos.run("muserooms.update", "install" to true)
            assertTrue(told.toString(), told.isNull("available") && !told.getBoolean("installing"))
        }
        assertEquals(emptyList<String>(), steps)
    }

    @Test fun afterUnpairingEveryCommandIsRefused() {
        hanakos.run("muserooms.health")
        steps.clear()
        store.unpair()
        assertAllRefused()
    }

    @Test fun theLastOwnersMuseCannotReachTheNextOwner() {
        store.saveNewPairing(testPairing("taro"))
        state.value = state.value.copy(pairedOwnerKey = "taro")
        assertAllRefused()
        commandsOf("taro").run("display.card", "text" to "For Taro")
        assertEquals(mapOf("taro" to "For Taro"), saved)
    }

    @Test fun museCallsWithAShortTopicAndHerMessage() {
        val told = hanakos.run("muserooms.call", "path" to "hello.mp3", "topic" to "  " + "a".repeat(60))
        assertEquals("accepted", told.getString("answer"))
        assertEquals(listOf("ring: " + "a".repeat(40), "speak hello.mp3"), steps)
    }

    @Test fun aCommandThatRanIsNotedAndOneThatFailedIsNot() {
        hanakos.run("display.card", "text" to "Hello")
        assertEquals(listOf("ran display.card"), steps)
        assertRefused("invalid_params") { hanakos.run("audio.set_volume", "percent" to 500) }
        assertEquals(1, steps.size)
    }

    @Test fun aMissingPermissionIsAskedForOnce() {
        val asked = mutableListOf<Int?>()
        permissions.openSettings = { asked += it.percent; true }
        assertRefused(CommandPermissions.REQUIRED) { hanakos.run("display.set_brightness", "percent" to 30) }
        assertRefused(CommandPermissions.PENDING) { hanakos.run("display.set_brightness", "percent" to 60) }
        assertEquals("the owner sees the settings once, for the first request", listOf<Int?>(30), asked)
        // The next owner does not wait for the last one's request.
        store.saveNewPairing(testPairing("taro"))
        assertRefused(CommandPermissions.REQUIRED) { commandsOf("taro").run("display.set_brightness", "percent" to 60) }
        assertEquals(listOf<Int?>(30, 60), asked)
    }

    @Test fun anUnpairingBeforeTheSettingsOpenKeepsThemClosed() {
        permissions.openSettings = { error("must not open") }
        beforeMain = { store.unpair() }
        assertRefused("unpaired") { hanakos.run("display.set_brightness", "percent" to 30) }
    }

    @Test fun aGuideIsReadByItsTopicAndAnUnknownOneNamesThemAll() {
        val told = hanakos.run("muserooms.guide", "topic" to " Scene ")
        assertEquals("scene", told.getString("topic"))
        assertTrue(told.getString("guide").isNotBlank())
        assertRefused("invalid_params") { hanakos.run("muserooms.guide", "topic" to "cooking") }
    }

    @Test fun museSpeaksInTheRoomWithTheFileItNamed() {
        hanakos.run("sound.speak", "path" to "hello.mp3")
        assertEquals(listOf("speak hello.mp3"), steps)
    }

    @Test fun aNewChatNeedsTheOwnersYes() {
        val chats = ChatCommands(state, ChatController(state, { true }, { null }, { temp.root }, { emptySet() }, texts::get), texts, noMove)
            .commands(closedSession(), "hanako")
        assertRefused("confirmation_required") { chats.run("chat.create", "name" to "Cooking", "select" to true, "confirmed" to false) }
        assertTrue(temp.root.list().orEmpty().none { it.startsWith("call-chats") })
    }
}
