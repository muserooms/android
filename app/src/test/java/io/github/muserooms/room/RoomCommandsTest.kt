package io.github.muserooms.room

import io.github.muserooms.FakeContext
import io.github.muserooms.assertRefused
import io.github.muserooms.files.FakeMedia
import io.github.muserooms.files.FakeVm
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.run
import java.io.File
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The scene and clips Muse made: a remake costs its owner a lot, so none may be lost by accident. */
class RoomCommandsTest {
    @get:Rule val temp = TemporaryFolder()
    private var paired = true
    /** Until it has a file, every download fails. */
    private val vm = FakeVm()
    private val media = FakeMedia()
    private val commands = RoomControls.commands(vm.reads, media = media) { if (!paired) throw CommandFailure("unpaired", "This Muse is not paired with the device") }
    private val room get() = File(temp.root, "room")
    private val clips get() = File(room, "actions")

    private fun file(dir: File, name: String, stamp: Long = 1_000_000L) = File(dir, name).apply { parentFile!!.mkdirs(); writeText(name); setLastModified(stamp) }
    private fun start() = RoomControls.load(FakeContext(temp.root))
    private fun saved() = room.walkTopDown().filter { it.isFile }.map { it.name }.toSet()

    @Before fun aRoom() {
        file(room, "background.mp4"); file(room, "background-night.mp4", 2_000_000L)
        file(clips, "listen.mp4"); file(clips, "wave.mp4")
        start()
    }

    @After fun forget() { room.deleteRecursively(); RoomControls.refreshTime() }

    @Test fun aNewRoomIsNotHiddenByTheNightOfTheOldOne() {
        file(room, "background.mp4", 3_000_000L)
        RoomControls.refreshTime()
        // At any hour.
        assertEquals("background.mp4", RoomControls.background.value.file?.name)
    }

    @Test fun clearingTheNightKeepsTheDayAndTheClips() {
        assertEquals("kept", commands.run("display.clear_scene", "time" to "night").getString("scene"))
        assertEquals(setOf("background.mp4", "listen.mp4", "wave.mp4"), saved())
        assertRefused("invalid_params") { commands.run("display.clear_scene", "time" to "evening") }
        assertEquals("avatar", commands.run("display.clear_scene").getString("scene"))
        assertEquals(setOf("listen.mp4", "wave.mp4"), saved())
    }

    @Test fun aFailedDownloadKeepsWhatThereWas() {
        val before = saved()
        repeat(2) {
            // Not "busy" the second time: a failure ends the download.
            assertThrows(IOException::class.java) { commands.run("display.set_scene", "path" to "w/room.mp4") }
            assertThrows(IOException::class.java) { commands.run("scene.add_action", "name" to "wave", "path" to "w/wave.mp4") }
        }
        assertEquals(before, saved())
    }

    @Test fun onlyVideosAndPicturesAreTaken() {
        for (path in listOf("w/room.html", "w/room")) assertRefused("unsupported") { commands.run("display.set_scene", "path" to path) }
        assertRefused("unsupported") { commands.run("scene.add_action", "name" to "wave", "path" to "w/wave.png") }
        assertRefused("bad_params") { commands.run("display.set_scene", "path" to "../room.mp4") }
    }

    @Test fun sixteenClipsAreTheMostButOneOfThemCanBeRemade() {
        for (i in 3..16) file(clips, "clip$i.mp4")
        assertRefused("full") { commands.run("scene.add_action", "name" to "jump", "path" to "w/jump.mp4") }
        // "listening" is saved as "listen", which is there: it gets as far as the download.
        assertThrows(IOException::class.java) { commands.run("scene.add_action", "name" to "listening", "path" to "w/listen.mp4") }
    }

    @Test fun clipsUnderOldNamesAreKeptUnderTheNewOnes() {
        file(clips, "thinking.mp4"); file(clips, "listening.mp4")
        start()
        assertTrue(File(clips, "think.mp4").isFile)
        // The newer name is taken: nothing is written over.
        assertEquals("listen.mp4", File(clips, "listen.mp4").readText())
    }

    @Test fun aMissingClipNamesTheSavedOnes() {
        assertTrue(assertRefused("not_found") { commands.run("scene.action", "name" to "jump") }.contains("listen, wave"))
        assertEquals("once", commands.run("scene.action", "name" to "wave").getString("plays"))
        assertTrue(commands.run("scene.remove_action", "name" to "wave").getBoolean("removed"))
        assertFalse(File(clips, "wave.mp4").exists())
        assertTrue(File(clips, "listen.mp4").exists())
    }

    @Test fun anotherOwnersMuseCannotChangeTheRoom() {
        paired = false
        val before = saved()
        for (command in commands.map { it.name } - "scene.brief") assertRefused("unpaired") { commands.run(command, "name" to "wave", "path" to "w/a.mp4") }
        assertEquals(before, saved())
    }

    @Test fun aNewSceneTakesThePlaceOfTheOldOne() {
        vm.has("w/room.png", "a new room")
        val told = commands.run("display.set_scene", "path" to "/w/room.png")
        assertEquals("day image 1440x480 10", "${told["saved"]} ${told["kind"]} ${told["width"]}x${told["height"]} ${told["bytes"]}")
        assertEquals(setOf("background.png", "background-night.mp4", "listen.mp4", "wave.mp4"), saved())
        assertEquals("a new room", File(room, "background.png").readText())
        // The night of the old room does not come back at night.
        assertEquals("background.png", RoomControls.background.value.file?.name)
        assertEquals(true, told["shown_now"])
    }

    @Test fun theNightVersionLeavesTheDay() {
        vm.has("w/night.mp4", "the same room, dark")
        assertEquals("night", commands.run("display.set_scene", "path" to "w/night.mp4", "time" to "Night").getString("saved"))
        assertEquals(setOf("background.mp4", "background-night.mp4", "listen.mp4", "wave.mp4"), saved())
        assertEquals("the same room, dark", File(room, "background-night.mp4").readText())
        assertRefused("invalid_params") { commands.run("display.set_scene", "path" to "w/night.mp4", "time" to "evening") }
    }

    @Test fun aClipIsSavedUnderTheNameTheScreenLooksFor() {
        vm.has("w/a.mp4", "listens better")
        assertEquals("listen", commands.run("scene.add_action", "name" to "listening", "path" to "w/a.mp4").getString("saved"))
        assertEquals("listens better", File(clips, "listen.mp4").readText())
        assertEquals("wave", commands.run("scene.action", "name" to "wave").getString("playing"))
        assertEquals(2.5, commands.run("scene.action", "name" to "wave").getDouble("seconds"), 0.0)
    }

    @Test fun whatDoesNotFitTheScreenIsRefusedAndTheRoomStays() {
        val before = saved()
        vm.has("w/room.mp4", "x"); vm.has("w/room.png", "x")
        fun refused(code: String) {
            assertRefused(code) { commands.run("display.set_scene", "path" to "w/room.mp4") }
            assertRefused(code) { commands.run("scene.add_action", "name" to "wave", "path" to "w/room.mp4") }
        }
        media.frames = List(3) { FakeMedia.grey(80) }
        refused("still")
        media.frames = emptyList(); media.plays = false
        refused("not_playable")
        media.plays = true
        media.size = 720 to 480
        refused("wrong_size")
        assertRefused("wrong_size") { commands.run("display.set_scene", "path" to "w/room.png") }
        media.size = null
        refused("not_video")
        assertRefused("not_image") { commands.run("display.set_scene", "path" to "w/room.png") }
        assertEquals(before, saved())
        assertEquals("wave.mp4", File(clips, "wave.mp4").readText())
    }

    /** Unpaired while the file was on its way. */
    @Test fun aFileForTheLastOwnerIsNotKept() {
        val before = saved()
        vm.has("w/room.mp4", "theirs")
        vm.meanwhile = { paired = false }
        assertRefused("unpaired") { commands.run("display.set_scene", "path" to "w/room.mp4") }
        paired = true
        assertRefused("unpaired") { commands.run("scene.add_action", "name" to "wave", "path" to "w/room.mp4") }
        assertEquals(before, saved())
    }

    @Test fun theListTellsWhatIsThere() {
        val list = commands.run("scene.list")
        assertEquals("true true [\"listen\",\"wave\"]", "${list["day"]} ${list["night"]} ${list["actions"]}")
        assertEquals(true, commands.run("scene.remove_action", "name" to "wave")["removed"])
        assertEquals(false, commands.run("scene.remove_action", "name" to "wave")["removed"])
        assertEquals("[\"listen\"]", commands.run("scene.list")["actions"].toString())
    }
}
