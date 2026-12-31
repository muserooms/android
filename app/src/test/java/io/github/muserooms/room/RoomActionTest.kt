package io.github.muserooms.room

import java.io.File
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomActionTest {
    private val files = listOf(File("wave.mp4"), File("wave-night.mp4"), File("bow.mp4"))

    @Test fun theDayClipByDay() {
        assertEquals("wave.mp4", SceneStore.pickClip(files, "wave", night = false)?.name)
    }

    @Test fun theNightClipAtNight() {
        assertEquals("wave-night.mp4", SceneStore.pickClip(files, "wave", night = true)?.name)
    }

    @Test fun theDayClipAtNightWhenThereIsNoNightOne() {
        assertEquals("bow.mp4", SceneStore.pickClip(files, "bow", night = true)?.name)
    }

    @Test fun noClip() {
        assertNull(SceneStore.pickClip(files, "jump", night = false))
        assertNull(SceneStore.pickClip(emptyList(), "wave", night = true))
    }

    @Test fun stateLoopsUnderOlderNamesGetTheirNamesNow() {
        val names = listOf("speaking", "listening-night", "waking", "wave", "think", "thinking")
        assertEquals(
            mapOf("speaking" to "speak", "listening-night" to "listen-night", "waking" to "connect"),
            SceneStore.renames(names),
        )
    }

    @Test fun twoOlderNamesForOneLoopRenameOnlyTheFirst() {
        assertEquals(mapOf("connecting" to "connect"), SceneStore.renames(listOf("connecting", "waking")))
    }

    @Test fun nightIsSixInTheEveningToSixInTheMorning() {
        assertTrue(SceneStore.isNight(LocalTime.of(18, 0)))
        assertTrue(SceneStore.isNight(LocalTime.of(5, 59)))
        assertFalse(SceneStore.isNight(LocalTime.of(6, 0)))
        assertFalse(SceneStore.isNight(LocalTime.of(17, 59)))
    }
}
