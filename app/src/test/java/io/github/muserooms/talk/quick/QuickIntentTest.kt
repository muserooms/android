package io.github.muserooms.talk.quick

import io.github.muserooms.talk.quick.QuickIntent.Act
import io.github.muserooms.widget.WidgetControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickIntentTest {
    private val widgets = listOf(WidgetRef("morning-news", listOf("ニュース")),
        WidgetRef("weather-week", listOf("天気予報", "天気", "weather")))

    private fun act(said: String) = QuickIntent.parse(said, widgets)

    @Test fun musicInManyWordings() {
        val cases = mapOf(
            "音楽ちょっと止めて" to Act.PAUSE, "一旦音楽止めてください" to Act.PAUSE, "Stop the music." to Act.PAUSE, "pause" to Act.PAUSE,
            "曲を飛ばして" to Act.NEXT, "次の曲お願い" to Act.NEXT, "Skip this song" to Act.NEXT, "next track please" to Act.NEXT,
            "一つ前の曲に戻して" to Act.PREVIOUS, "Go back" to Act.PREVIOUS,
            "音楽かけて" to Act.PLAY, "Play some music" to Act.PLAY, "Play music" to Act.PLAY, "続きから再開して" to null,
            "今の曲をもう最初から" to Act.RESTART, "Start over" to Act.RESTART,
        )
        for ((said, want) in cases) assertEquals(said, want, act(said)?.act)
    }

    /** The music command [said] asks for on its own, or null. */
    private fun music(said: String) = QuickIntent.parse(said, emptyList())?.act?.command?.takeIf { it.startsWith("media.") }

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
        for ((said, want) in cases) assertEquals(said, want, music(said))
    }

    @Test fun sentencesAboutMusicAreNot() {
        for (t in listOf("次の曲は何？", "前の曲のタイトル教えて", "音楽について話そう", "今日の天気", "次の予定", "")) assertNull(t, music(t))
    }

    @Test fun widgetsInManyWordings() {
        assertEquals("weather-week", act("天気予報見せて")?.widget)
        assertEquals("weather-week", act("天気をちょっと表示して")?.widget)
        assertEquals("weather-week", act("Show me the weather")?.widget)
        assertEquals("morning-news", act("ニュース出して")?.widget)
        assertEquals(Act.SHOW, act("ウィジェット見せて")?.act)
        assertNull(act("ウィジェット見せて")?.widget)
        assertEquals(Act.HIDE, act("それ閉じて")?.act.let { if (it == null) Act.HIDE else it }) // それ is not known: conversation is fine too
        assertEquals(Act.HIDE, act("Close the widget")?.act)
        assertEquals(Act.HIDE, act("天気予報消して")?.act)
    }

    @Test fun theMusicPlayer() {
        for (said in listOf("音楽プレイヤー表示して", "音楽プレーヤーを出して", "音楽のウィジェット表示して", "プレイヤー見せて", "Show the music player", "Show me the music widget")) {
            assertEquals(said, QuickIntent.Intent(Act.SHOW, WidgetControls.PLAYER), act(said))
        }
        for (said in listOf("音楽プレイヤーを閉じて", "音楽のウィジェット消して", "Close the player")) assertEquals(said, Act.HIDE, act(said)?.act)
        for (said in listOf("音楽プレイヤーって何", "DVDプレイヤーを表示して", "音楽を消して")) assertNull(said, act(said))
        assertEquals(Act.PLAY, act("play music")?.act)
    }

    @Test fun talkIsNotAQuickAction() {
        for (said in listOf("次の予定", "天気を教えて", "次の曲は何？", "音楽について話そう", "名前を表示して", "What's the weather?",
                "前に言ったこと覚えてる", "出かけてくる", "カレンダーを表示して", "")) {
            assertNull(said, act(said))
        }
    }

    /** Which of the two is meant is for Muse to ask. */
    @Test fun aWidgetBesideTheMusicIsNotGuessedAt() {
        for (said in listOf("次のニュース", "天気を再生して", "play the weather", "ニュースのプレイリストを見せて", "プレイリストのウィジェットを見せて", "show the weather playlist")) {
            assertNull(said, act(said))
        }
    }

    @Test fun timesAreNotTracks() {
        for (said in listOf("この前の", "この前の曲", "その前に", "次は", "次は？", "前は？")) assertNull(said, act(said))
        for (said in listOf("次", "次の曲", "次にして")) assertEquals(said, Act.NEXT, act(said)?.act)
        for (said in listOf("前", "前の曲", "前に戻して")) assertEquals(said, Act.PREVIOUS, act(said)?.act)
    }

    @Test fun volumeAndScreen() {
        val cases = mapOf(
            "音量ちょっと下げて" to Act.VOLUME_DOWN, "音量上げて" to Act.VOLUME_UP, "ボリューム大きくして" to Act.VOLUME_UP,
            "音を小さく" to Act.VOLUME_DOWN, "うるさい" to Act.VOLUME_DOWN, "too loud" to Act.VOLUME_DOWN, "音楽をもう少し小さくして" to Act.VOLUME_DOWN,
            "Turn the volume down" to Act.VOLUME_DOWN, "volume up" to Act.VOLUME_UP, "louder" to null,
            "画面を明るくして" to Act.BRIGHTER, "画面ちょっと暗くして" to Act.DARKER, "明るさを下げて" to Act.DARKER,
            "Screen brighter" to Act.BRIGHTER,
            "上げて" to null, "音量上げて下げて" to null, "天気の音量を上げて" to null,
        )
        for ((said, want) in cases) assertEquals(said, want, act(said)?.act)
        assertEquals(true, act("音量ちょっと下げて")?.small)
        assertEquals(false, act("音量下げて")?.small)
    }

    @Test fun playlist() {
        for (said in listOf("プレイリストを開いて", "プレイリスト見せて", "キューを表示して", "Show the playlist", "Open the queue")) {
            assertEquals(said, Act.QUEUE, act(said)?.act)
        }
        for (said in listOf("プレイリストを閉じて", "プレイリストについて教えて", "プレイリスト")) assertNull(said, act(said))
    }

    /** What the phrase list on the screen says also works (quick_also_* in both languages). */
    @Test
    fun `the phrases the screen suggests are understood`() {
        val said = mapOf(
            "次" to Act.NEXT, "スキップ" to Act.NEXT, "next" to Act.NEXT, "skip" to Act.NEXT,
            "前" to Act.PREVIOUS, "ひとつ前" to Act.PREVIOUS, "previous" to Act.PREVIOUS,
            "再生" to Act.PLAY, "音楽かけて" to Act.PLAY, "play" to Act.PLAY, "resume" to Act.PLAY,
            "一時停止" to Act.PAUSE, "ストップ" to Act.PAUSE, "pause" to Act.PAUSE, "頭から" to Act.RESTART,
            "キューを見せて" to Act.QUEUE, "show the queue" to Act.QUEUE,
            "音量ちょっと下げて" to Act.VOLUME_DOWN, "うるさい" to Act.VOLUME_DOWN,
            "volume up a little" to Act.VOLUME_UP, "too loud" to Act.VOLUME_DOWN,
            "画面をちょっと明るく" to Act.BRIGHTER, "screen a little darker" to Act.DARKER,
        )
        said.forEach { (words, act) -> assertEquals(words, act, QuickIntent.parse(words, emptyList())?.act) }
    }

    /** Every phrase the Chinese screens name, and some more. */
    @Test fun chinese() {
        val cases = mapOf(
            "下一首" to Act.NEXT, "切歌" to Act.NEXT, "下一曲" to Act.NEXT, "上一首" to Act.PREVIOUS, "上一曲" to Act.PREVIOUS,
            "播放音乐" to Act.PLAY, "播放音樂" to Act.PLAY, "播放" to Act.PLAY, "继续播放" to Act.PLAY, "繼續播放" to Act.PLAY,
            "暂停" to Act.PAUSE, "暫停" to Act.PAUSE, "停止播放" to Act.PAUSE, "暂停音乐" to Act.PAUSE, "从头播放" to Act.RESTART, "從頭播放" to Act.RESTART,
            "打开播放列表" to Act.QUEUE, "打開播放清單" to Act.QUEUE, "显示播放列表" to Act.QUEUE, "顯示播放清單" to Act.QUEUE,
            "调高音量" to Act.VOLUME_UP, "調低音量" to Act.VOLUME_DOWN, "音量调高一点" to Act.VOLUME_UP, "太吵了" to Act.VOLUME_DOWN, "把音量調低" to Act.VOLUME_DOWN,
            "调亮屏幕" to Act.BRIGHTER, "調暗螢幕" to Act.DARKER, "显示小组件" to Act.SHOW, "關閉小工具" to Act.HIDE, "关闭小组件" to Act.HIDE,
        )
        for ((said, want) in cases) assertEquals(said, want, QuickIntent.parse(said, emptyList())?.act)
        assertEquals(true, QuickIntent.parse("音量调高一点", emptyList())?.small)
        for (said in listOf("显示音乐播放器", "顯示音樂播放器")) assertEquals(said, WidgetControls.PLAYER, QuickIntent.parse(said, emptyList())?.widget)
        for (said in listOf("今天天气怎么样", "下一首是什么歌", "播放周杰伦的歌", "可以暂停吗", "关闭电视")) assertNull(said, QuickIntent.parse(said, emptyList()))
    }

    @Test fun onlyAShortRequestMayBecomeAQuickAction() {
        listOf("Hey Muse、照明を消して", "turn off the light", "关灯").forEach { assertTrue(it, QuickIntent.mayBeRequest(it)) }
        listOf("", "天気を教えて", "what's the weather", "这是什么", "あ".repeat(31)).forEach { assertFalse(it, QuickIntent.mayBeRequest(it)) }
    }
}
