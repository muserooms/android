package io.github.muserooms.talk.pictures

import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.PictureWords.Act
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullPicturesTest {
    private var now = 1_000_000L
    private val pictures = FullPictures { now }
    private val shown get() = pictures.look.value.shown?.id
    private fun media(vararg ids: String) = ids.map { ChatMedia(it, ChatMedia.Kind.IMAGE, "workspace/$it.png") }

    @Test fun `the first picture comes by voice and the others from there`() {
        pictures.have(media("a", "b", "c"))
        assertTrue(pictures.take("全画面で見せて"))
        assertEquals("a", shown)
        assertTrue(pictures.take("次の画像"))
        assertEquals("b", shown)
        assertTrue(pictures.take("前"))
        assertEquals("a", shown)
        pictures.take("次")
        pictures.take("次")
        assertEquals("c", shown)
        assertTrue("there is none after it, and the word is still about pictures", pictures.take("次"))
        assertEquals("c", shown)
        assertTrue(pictures.take("閉じて"))
        assertNull(shown)
    }

    private fun enlarged(): String? { pictures.close(); pictures.take("拡大して"); return shown }

    @Test fun `those sent one by one belong together`() {
        pictures.have(media("a"))
        now += 40_000
        pictures.have(media("a", "b"))
        now += 40_000
        pictures.have(media("a", "b", "c"))
        assertEquals("a", enlarged())
    }

    @Test fun `those asked for later begin with their own first one, and the older ones are still before it`() {
        pictures.have(media("a", "b"))
        pictures.take("犬の画像も2枚送って")
        pictures.have(media("a", "b", "c"))
        pictures.have(media("a", "b", "c", "d"))
        assertEquals("c", enlarged())
        pictures.take("前")
        assertEquals("b", shown)
    }

    @Test fun `those that come much later are others too`() {
        pictures.have(media("a", "b"))
        now += 60_000
        pictures.have(media("a", "b", "c"))
        assertEquals("c", enlarged())
    }

    @Test fun `words for the pictures do not part them`() {
        pictures.have(media("a"))
        assertEquals("a", enlarged())
        pictures.have(media("a", "b"))
        assertEquals("a", enlarged())
    }

    @Test fun `a new conversation begins at its first one`() {
        pictures.have(media("a", "b"))
        pictures.take("ありがとう")
        pictures.have(media("a", "b", "c"))
        pictures.have(emptyList())
        pictures.have(media("d", "e"))
        assertEquals("d", enlarged())
    }

    /** Else "next" would no longer change the track. */
    @Test fun `short words are about pictures only while one has the screen`() {
        pictures.have(media("a"))
        for (said in listOf("次", "前", "閉じて", "next", "下一张")) assertFalse(said, pictures.take(said))
    }

    @Test fun `without a picture no word is about one`() = assertFalse(pictures.take("全画面で"))

    @Test fun `a picture that comes meanwhile does not take the place of the one shown`() {
        pictures.have(media("a", "b"))
        pictures.open("b")
        pictures.have(media("a", "b", "c"))
        assertEquals("b", shown)
        pictures.have(emptyList())
        assertNull("a new conversation has none of them", shown)
    }

    @Test fun `an unknown one opens nothing`() {
        pictures.have(media("a"))
        pictures.open("b")
        assertNull(shown)
    }

    @Test fun `in every language, with the picture named and politely`() {
        val cases = mapOf(
            "画像を大きくして" to Act.OPEN, "フルスクリーンにしてください" to Act.OPEN, "Hey Muse, full screen please" to Act.OPEN, "Enlarge the picture" to Act.OPEN, "图片放大" to Act.OPEN,
            "次の動画" to Act.NEXT, "次の写真お願い" to Act.NEXT, "next picture" to Act.NEXT, "Show me the next one" to Act.NEXT, "下一张图片" to Act.NEXT,
            "前の画像" to Act.PREVIOUS, "go back" to Act.PREVIOUS, "上一張" to Act.PREVIOUS,
            "画像を閉じて" to Act.CLOSE, "Close the picture" to Act.CLOSE, "关闭" to Act.CLOSE,
        )
        for ((said, want) in cases) assertEquals(said, want, PictureWords.asked(said, open = true))
        val freely = mapOf(
            "画像全画面表示して。" to Act.OPEN, "この画像を全画面で見たいな" to Act.OPEN, "さっきの写真フルスクリーンで表示してくれる？" to Act.OPEN, "can you show that in full screen?" to Act.OPEN, "把图片全屏给我看" to Act.OPEN,
            "全画面をやめて" to Act.CLOSE, "全画面解除" to Act.CLOSE, "画面閉じて。" to Act.CLOSE, "もう閉じていいよ" to Act.CLOSE, "それ閉じてくれる？" to Act.CLOSE, "leave full screen" to Act.CLOSE,
            "次の画像を見せて" to Act.NEXT, "前の写真を見せてくれる？" to Act.PREVIOUS, "show me the next picture please" to Act.NEXT,
        )
        for ((said, want) in freely) assertEquals(said, want, PictureWords.asked(said, open = true))
        for (said in listOf("全画面をやめて", "画面閉じて", "次の画像を見せて")) assertNull("$said, with none open", PictureWords.asked(said, open = false))
        for (said in listOf("YouTubeを全画面で", "ブラウザを閉じて", "部屋の背景を全画面にして", "open the web page in full screen")) assertNull(said, PictureWords.asked(said, open = true))
        for (said in listOf("次の予定は？", "前に言ったこと", "画像", "猫の画像を送って", "音量を大きくして", "what's next", "")) assertNull(said, PictureWords.asked(said, open = true))
    }
}
