package io.github.muserooms.talk.quick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class QuickMusicTest {
    @Before fun reset() = QuickMusic.resetForTest()

    @Test fun musicControlsAlone() {
        val cases = mapOf(
            "次の曲" to "media.next", "次の曲。" to "media.next", "次の曲にして" to "media.next", "次の曲お願い" to "media.next",
            "スキップ" to "media.next", "Next song." to "media.next",
            "前の曲" to "media.previous", "前の曲に戻して" to "media.previous", "ひとつ前" to "media.previous", "前の曲にしてください" to "media.previous",
            "音楽再生" to "media.play", "音楽かけて" to "media.play", "再生して" to "media.play",
            "止めて" to "media.pause", "音楽止めて" to "media.pause", "一時停止" to "media.pause", "ストップ" to "media.pause",
            "最初から" to "media.restart", "音楽を止めて" to "media.pause", "Play music." to "media.play", "プレイミュージック" to "media.play",
            "Hey Muse, play music" to "media.play", "ミューズ、次の曲" to "media.next", "音楽を止めてください。" to "media.pause",
            "曲を一時停止して" to "media.pause", "音楽を再生して" to "media.play", "次の曲をかけて" to null, "今の曲を最初からお願い" to "media.restart",
        )
        for ((said, want) in cases) assertEquals(said, want, QuickMusic.match(said))
    }

    @Test fun sentencesAreNot() {
        for (t in listOf("次の曲は何？", "前の曲のタイトル教えて", "音楽について話そう", "今日の天気", "次の予定", "")) {
            assertNull(t, QuickMusic.match(t))
        }
    }

    @Test fun museDoesNotRepeatWhatTheDeviceRan() {
        assertTrue(QuickMusic.deviceMayRun("media.next", callStartedAt = 1_000L, now = 2_000L))
        assertFalse(QuickMusic.museMayRun("media.next", now = 3_000L))
        assertTrue(QuickMusic.museMayRun("media.now_playing", now = 3_000L))
        assertTrue(QuickMusic.museMayRun("media.next", now = 2_000L + QuickMusic.GUARD_MS))
    }

    @Test fun deviceDoesNotRepeatWhatMuseRan() {
        assertTrue(QuickMusic.museMayRun("media.next", now = 1_500L))
        assertFalse(QuickMusic.deviceMayRun("media.next", callStartedAt = 1_000L, now = 2_000L))
        QuickMusic.resetForTest()
        assertTrue(QuickMusic.museMayRun("media.next", now = 500L))
        assertTrue(QuickMusic.deviceMayRun("media.next", callStartedAt = 1_000L, now = 2_000L))
    }
}
