package io.github.muserooms.ui.room

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneClipsTest {
    private val day = File("background.mp4")
    private val night = File("background-night.mp4")
    private val photo = File("background.png")
    private val wave = File("wave.mp4")
    private val bow = File("bow.mp4")
    private val speak = File("speak.mp4")
    private val avatar = File("idle.mp4")

    private val clips = SceneClips().apply { setActive(true) }

    private fun loop(file: File) = Clip(file, inFrame = false, loops = true)
    private fun once(file: File) = Clip(file, inFrame = false, loops = false)

    @Test fun `a one-shot clip plays once and hands back to the scene`() {
        clips.setScene(day, true, 1L)
        assertEquals(loop(day), clips.due())
        assertTrue(clips.act(wave))
        assertEquals(once(wave), clips.due())
        clips.actionOver()
        assertEquals(loop(day), clips.due())
    }

    @Test fun `a one-shot clip that cannot play does not come again`() {
        clips.setScene(day, true, 1L)
        assertFalse("the room's own loop is no one-shot", clips.actionOver())
        assertEquals(loop(day), clips.due())
        clips.act(wave)
        assertTrue(clips.actionOver())
        assertEquals(loop(day), clips.due())
    }

    @Test fun `a loop that comes during a one-shot waits for its end`() {
        clips.setScene(day, true, 1L)
        clips.act(wave)
        assertFalse("not at once", clips.setStateLoop(speak))
        assertEquals(once(wave), clips.due())
        clips.actionOver()
        assertEquals(loop(speak), clips.due())
    }

    @Test fun `the loop of the call state takes the scene's place and gives it back`() {
        clips.setScene(day, true, 1L)
        assertTrue(clips.setStateLoop(speak))
        assertEquals(loop(speak), clips.due())
        assertFalse("it plays already", clips.setStateLoop(speak))
        assertTrue(clips.setStateLoop(null))
        assertEquals(loop(day), clips.due())
    }

    @Test fun `a state Muse made no clip for keeps the scene playing`() {
        clips.setScene(day, true, 1L)
        assertFalse(clips.setStateLoop(null))
        assertEquals(loop(day), clips.due())
    }

    @Test fun `a second one-shot replaces the first`() {
        clips.setScene(day, true, 1L)
        clips.act(wave)
        clips.act(bow)
        assertEquals(once(bow), clips.due())
        clips.actionOver()
        assertEquals(loop(day), clips.due())
    }

    @Test fun `the night scene replaces the day one and all of its clips`() {
        clips.setScene(day, true, 1L)
        clips.setStateLoop(speak)
        clips.act(wave)
        assertTrue(clips.setScene(night, true, 2L))
        assertEquals(loop(night), clips.due())
        clips.actionOver()
        assertEquals(loop(night), clips.due())
    }

    @Test fun `the same scene again does not start over, a remade one does`() {
        clips.setScene(day, true, 1L)
        val key = clips.sceneKey
        clips.act(wave)
        assertFalse(clips.setScene(day, true, 1L))
        assertEquals(once(wave), clips.due())
        assertTrue(clips.setScene(day, true, 2L))
        assertNotEquals(key, clips.sceneKey)
        assertFalse("a picture read for the old one comes too late", clips.isScene(day, 1L))
        assertTrue(clips.isScene(day, 2L))
    }

    @Test fun `a picture needs no player until a clip plays over it`() {
        clips.setScene(photo, false, 1L)
        assertNull(clips.due())
        assertEquals(Layers(emptyRoom = false, frame = false, waiting = false, picture = true, video = false), clips.layers())
        clips.act(wave)
        assertEquals(once(wave), clips.due())
        assertEquals(Layers(emptyRoom = false, frame = false, waiting = false, picture = false, video = true), clips.layers())
        clips.actionOver()
        assertTrue(clips.layers().picture)
    }

    @Test fun `without a scene the avatar plays in its frame in the empty room`() {
        assertTrue(clips.setAvatar(true, avatar))
        assertEquals(Clip(avatar, inFrame = true, loops = true), clips.due())
        assertEquals(Layers(emptyRoom = true, frame = true, waiting = false, picture = false, video = false), clips.layers())
        assertFalse("no room to act in", clips.act(wave))
        assertFalse(clips.setStateLoop(speak))
        assertEquals(avatar, clips.due()?.file)
    }

    @Test fun `a loop asked for in the empty room does not play in the scene that comes later`() {
        clips.setStateLoop(speak)
        clips.setScene(day, true, 1L)
        assertEquals(loop(day), clips.due())
    }

    @Test fun `the scene hides the frame, and taking it away brings the avatar back`() {
        clips.setAvatar(true, avatar)
        clips.setScene(day, true, 1L)
        assertFalse(clips.layers().frame)
        assertEquals(loop(day), clips.due())
        clips.setScene(null, false, 0L)
        assertTrue(clips.layers().frame)
        assertEquals(avatar, clips.due()?.file)
        assertEquals(-1L, clips.sceneKey)
    }

    @Test fun `an avatar without a clip stands still in its frame`() {
        assertTrue(clips.setAvatar(true, null))
        assertNull(clips.due())
        assertTrue(clips.layers().frame)
        assertFalse(clips.setAvatar(true, null))
    }

    @Test fun `the frame never shows empty`() {
        assertFalse(clips.layers().frame)
        assertTrue(clips.layers().emptyRoom)
    }

    @Test fun `the ring waits for the avatar, but not in a call`() {
        clips.loading = true
        assertTrue(clips.layers().waiting && clips.layers().frame)
        clips.inCall = true
        assertFalse(clips.layers().waiting || clips.layers().frame)
        clips.inCall = false
        clips.setAvatar(true, null)
        assertFalse(clips.waiting)
        assertTrue(clips.layers().frame)
    }

    @Test fun `a one-shot ends when the room goes out of sight, and none starts there`() {
        clips.setScene(day, true, 1L)
        clips.setStateLoop(speak)
        clips.act(wave)
        assertTrue(clips.setActive(false))
        assertFalse(clips.act(bow))
        assertTrue(clips.setActive(true))
        assertEquals(loop(speak), clips.due())
        assertFalse(clips.setActive(true))
    }
}
