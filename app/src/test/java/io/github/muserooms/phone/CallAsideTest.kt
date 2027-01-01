package io.github.muserooms.phone

import io.github.muserooms.words.EndWords
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAsideTest {
    @Test
    fun `the call is held before Muse listens and goes on after the conversation`() = runBlocking {
        val events = mutableListOf<String>()
        var talking = false
        val aside = CallAside(this, { events += if (it) "held" else "goes on" }, { events += "talk"; talking = true; true }, { talking }, { true })
        aside.begin()
        aside.begin()
        assertEquals(listOf("held", "talk"), events)
        delay(150)
        assertTrue(aside.on)
        talking = false
        withTimeout(5_000) { while (aside.on) delay(10) }
        assertEquals(listOf("held", "talk", "goes on"), events)
        coroutineContext.cancelChildren()
    }

    @Test
    fun `when the phone call is over first, nothing is held for the talk any more`() = runBlocking {
        val held = mutableListOf<Boolean>()
        var onPhone = true
        val aside = CallAside(this, { held += it }, { true }, { true }, { onPhone })
        aside.begin()
        delay(150)
        assertTrue(aside.on)
        onPhone = false
        withTimeout(5_000) { while (aside.on) delay(10) }
        assertEquals(listOf(true, false), held)
    }

    @Test
    fun `the call goes on at once when Muse cannot talk`() = runBlocking {
        val held = mutableListOf<Boolean>()
        val aside = CallAside(this, { held += it }, { false }, { false }, { true })
        aside.begin()
        assertEquals(listOf(true, false), held)
        assertFalse(aside.on)
    }
}

class PhoneWordsTest {
    @Test
    fun `words that end the phone call`() {
        for (t in listOf("電話切って", "電話を切ってください。", "Hey Muse、電話切って", "切って", "通話終了", "通話を終わらせて", "hang up", "Hang up the phone, please", "End the call",
            "通話を切って", "この電話もう切ってもらえる？", "じゃあ通話を切ってくれない？", "電話を切りたい", "つわきって", "つうわきって", "でんわをきってください", "ツーワ切って", "Can you hang up the call?", "可以帮我挂断电话吗", "挂断",
            "終了", "終了。", "Hey Muse、終了", "終了して", "終わり", "終わりにして", "おしまい", "结束"))
            assertTrue(t, PhoneWords.endCall(t))
        for (t in listOf("バイバイ", "終わりの時間を教えて", "キャンセル", "電話して", "電話を切らないで", "電気切って", "昨日の電話切ってごめんって送って", "明日の予定は？", "大丈夫", "call mom",
            "電話切っていい？", "つわり、きつい", "電話が切れた"))
            assertFalse(t, PhoneWords.endCall(t))
    }

    @Test
    fun `later in the talk only words that name the call end it`() {
        for (t in listOf("電話切って", "通話を切って", "End the call", "把电话挂了")) assertTrue(t, PhoneWords.endCall(t, first = false))
        for (t in listOf("切って", "切ってください", "hang up", "挂断", "終わり", "終了")) assertFalse(t, PhoneWords.endCall(t, first = false))
    }

    @Test
    fun `with a phone call held, an ending that may mean either does not end the talk`() {
        for (t in listOf("終わり", "終了", "終わりにして", "切ってください", "结束")) {
            assertTrue(t, EndWords.matches(t))
            assertFalse(t, EndWords.matches(t, phoneHeld = true))
        }
        for (t in listOf("バイバイ", "キャンセル", "大丈夫です", "bye")) assertTrue(t, EndWords.matches(t, phoneHeld = true))
    }

    @Test fun askingWhetherTheCallIsOverDoesNotEndIt() {
        for (said in listOf("电话挂了吗", "電話掛了嗎")) assertFalse(said, PhoneWords.endCall(said))
        for (said in listOf("电话挂了", "电话挂了吧", "可以挂电话吗", "電話掛了")) assertTrue(said, PhoneWords.endCall(said))
    }
}
