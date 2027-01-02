package io.github.muserooms.command

import android.content.Context
import io.github.muserooms.FakeContext
import io.github.muserooms.FakeSealer
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.forgetEach
import io.github.muserooms.link.testPairing
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.notice.scheduled.ScheduledNotice
import io.github.muserooms.phone.recording.CallRecordings
import io.github.muserooms.room.PinnedNotes
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.QuickAction
import io.github.muserooms.talk.quick.QuickActionFeature
import io.github.muserooms.voice.wakeFile
import io.github.muserooms.wake.WakeWords
import java.io.File
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The device goes to someone else: nothing the last owner made, said or allowed goes with it. */
class OwnerDataTest {
    @get:Rule val temp = TemporaryFolder()
    private val app by lazy { FakeContext(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(pinnedNotice = "Dentist at 10"))
    private val notes = PinnedNotes { app.prefs("pinned_notice") }
    private val recordings by lazy { CallRecordings(File(temp.root, "call-recordings"), FakeSealer()) }

    @Test fun theirFilesGoWithThePairingAndTheDevicesStay() {
        val store = GadgetStateStore(File(temp.root, "musegadget"), ownerData = testFeatures().ownerFiles(temp.root))
        store.saveNewPairing(testPairing("owner"))
        // By name, as they are on devices that are in use.
        val folders = listOf("room", "widgets", "voice-samples", "app_icons").map { File(temp.root, it) }
        val files = listOf("notices.json", "phone_notices.sealed", "phone_notices.json", "wake-word.sealed", "quick-actions.json", "sensors.sealed", "sensors.txt").map { File(temp.root, it) }
        folders.forEach { it.mkdirs(); File(it, "something").writeText("of theirs") }
        files.forEach { it.writeText("of theirs") }
        val devices = File(temp.root, "speech-model").apply { writeText("of the device") }
        store.unpair()
        assertEquals(emptyList<File>(), (folders + files).filter { it.exists() })
        assertTrue(devices.exists())
    }

    @Test fun whatTheyAllowedAndRecordedGoesToo() {
        notes.save("owner", "Dentist at 10")
        recordings.save(System.currentTimeMillis(), 0, 60, byteArrayOf(1))
        assertEquals(1, recordings.list().size)
        File(temp.root, WakeWords.FILE).writeBytes(FakeSealer().seal(wakeFile()))
        val words = WakeWords({ app }, { FakeSealer() }).also { it.start() }
        assertTrue(words.use(true))

        val home = FakeHome(words).apply { phone.recorded = recordings }
        MuseReads.entries.forEach { home.readGate.setAlways(it, true) }
        val features = Features.of(home)
        OwnerData(state, notes, features.all, pause = {}).let { it.begin(app); runBlocking { it.forget(app) }; assertFalse(it.unfinished(app)) }
        assertEquals("", notes.saved("owner"))
        assertEquals("", state.value.pinnedNotice)
        assertEquals(emptySet<MuseReads>(), home.readGate.always.value)
        assertEquals(0, recordings.list().size)
        assertEquals(WakeWords.HEY_MUSE, words.state.value.phrase)
        assertFalse(File(temp.root, WakeWords.FILE).exists())
    }

    /** They are on the screen again after a restart, and nothing of them stays in memory for the next owner. */
    @Test fun whatMuseMadeIsReadAtTheStartAndForgottenWithTheOwner() {
        File(temp.root, "widgets").mkdirs()
        File(temp.root, "widgets/weather.html").writeText("<p>Sunny</p>")
        NoticeControls().apply { load(app); schedule(ScheduledNotice("news", LocalTime.of(7, 0), LocalTime.of(9, 0), emptySet(), "left", "card", "The news", null)) }

        val home = FakeHome()
        val features = Features.of(home)
        features.load(app)
        assertEquals(listOf("weather"), home.widgets.widgets.value.map { it.name })
        assertEquals(listOf("news"), home.scheduled.all().map { it.name })

        assertTrue(home.widgets.showFor("weather", 60))
        features.ownerFiles(temp.root).forEach { it.deleteRecursively() }
        runBlocking { for (topic in listOf("widgets", "notices")) features.all.single { it.topic == topic }.forgetOwner(app) }
        assertEquals(emptyList<String>(), home.widgets.widgets.value.map { it.name })
        assertNull(home.widgets.shown.value)
        assertEquals(emptyList<String>(), home.scheduled.all().map { it.name })
    }

    @Test fun theirRoomIsReadAtTheStartAndLeavesTheScreenWithTheOwner() {
        File(temp.root, "room").mkdirs()
        File(temp.root, "room/background.mp4").writeText("their room")
        val home = FakeHome()
        val features = Features.of(home)
        features.load(app)
        assertEquals("background.mp4", home.scene.background.value.file?.name)

        features.ownerFiles(temp.root).forEach { it.deleteRecursively() }
        runBlocking { features.all.single { it.topic == "scene" }.forgetOwner(app) }
        assertNull(home.scene.background.value.file)
    }

    @Test fun theirPhrasesAreReadAtTheStartAndForgottenWithTheOwner() {
        fun started() = FakeHome().also { Features.of(it).load(app) }
        started().quickActions.add(QuickAction("good night", listOf(QuickAction.Step("media.pause"))))

        val home = started()
        assertEquals(listOf("good night"), home.quickActions.actions.value.map { it.phrase })
        runBlocking { Features.of(home).all.filterIsInstance<QuickActionFeature>().single().forgetOwner(app) }
        assertEquals(emptyList<String>(), home.quickActions.actions.value.map { it.phrase })
        assertEquals("nor after a restart", emptyList<String>(), started().quickActions.actions.value.map { it.phrase })
    }

    /** Then it is tried again: they are not left behind without a word. */
    @Test fun recordingsThatCannotBeReachedAreNotTakenForGone() {
        val phone = testFeatures().all.single { it.topic == "phone" }
        assertTrue(runCatching { runBlocking { phone.forgetOwner(app) } }.isFailure)
    }

    @Test fun whatTheOwnerAllowedIsKnownAfterARestart() {
        fun started() = FakeHome().also { Features.of(it).load(app) }.readGate
        started().setAlways(MuseReads.LIGHT, true)
        assertEquals(setOf(MuseReads.LIGHT), started().always.value)
        // By name, as it is on devices that are in use.
        assertTrue(app.prefs("phone_notices").getBoolean("muse_reads_light", false))
    }

    /** Fails the first [times] that it is to forget. */
    private class Stubborn(private val times: Int) : Feature {
        var asked = 0
        override fun commands(scope: FeatureScope) = emptyList<Command>()
        override suspend fun forgetOwner(context: Context) { if (++asked == 1 && times > 0) withTimeout(1) { delay(60_000) } else if (asked <= times) throw IOException("busy") }
    }

    @Test fun oneThatFailsIsTriedAgainAndKeepsNobodyElseFromIt() = runBlocking {
        val first = Stubborn(2)
        val second = Stubborn(0)
        val waits = mutableListOf<Long>()
        OwnerData(state, notes, listOf(first, second)) { waits += it }.forget(app)
        assertEquals(3, first.asked)
        assertEquals("what is gone is not asked again", 1, second.asked)
        assertEquals(listOf(1_000L, 10_000L), waits)
    }

    /** As a widget whose files were still on their way from Muse when the owner left. */
    @Test fun whatWasWrittenAfterThePairingWentGoesToo() {
        val late = File(temp.root, "late")
        var found: Boolean? = null
        val feature = object : Feature {
            override fun commands(scope: FeatureScope) = emptyList<Command>()
            override fun ownerFiles(filesDir: File) = listOf(File(filesDir, "late"))
            override suspend fun forgetOwner(context: Context) { found = late.exists() }
        }
        late.mkdirs(); File(late, "weather.html").writeText("<p>Sunny</p>")
        runBlocking { OwnerData(state, notes, listOf(feature)) { }.forget(app) }
        assertEquals("gone before the feature reads its files again", false, found)
        assertFalse(late.exists())
    }

    @Test fun killedMeanwhileItIsFinishedAtTheNextStart() = runBlocking {
        val before = OwnerData(state, notes, emptyList())
        assertFalse(before.unfinished(app))
        before.begin(app)
        val next = OwnerData(state, notes, listOf(Stubborn(9))) { }
        assertTrue(next.unfinished(app))
        // Also when a part of it never works: the next owner's things must not go at every start.
        next.forget(app)
        assertFalse(next.unfinished(app))
    }

    @Test fun everyStepOfAFeatureIsDone() {
        val done = mutableListOf<Int>()
        val e = runCatching { runBlocking { forgetEach({ done += 1 }, { throw IOException("busy") }, { done += 3 }) } }.exceptionOrNull()
        assertEquals(listOf(1, 3), done)
        assertEquals("busy", e?.message)
    }

    @Test fun aPinnedNoteIsShownToItsOwnerOnly() {
        notes.save("hanako", "Dentist at 10")
        notes.save("taro", "Buy milk")
        assertEquals("Dentist at 10", notes.saved("hanako"))
        notes.save("hanako", "")
        assertEquals("", notes.saved("hanako"))
        assertEquals("Buy milk", notes.saved("taro"))
        // Nobody is paired: nothing is kept or shown.
        notes.save("", "Whose is this?")
        assertEquals("", notes.saved(""))
        assertEquals("", notes.saved(null))
    }
}
