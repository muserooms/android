package io.github.muserooms.words

import io.github.muserooms.words.language.SpokenLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndWordsTest {
    @Test fun endWordsAlone() {
        for (t in listOf("終わり", "終わり。", "終了", "終了ー", "もういいよ", "もういい", "終わり。終わり。", "バイバイバイバイ", "キャンセルです", "Stop.", "never mind", "バイバイ！", "バイバーイ", "じゃあね", "Bye-bye.")) {
            assertTrue(t, EndWords.matches(t))
        }
    }

    @Test fun laterOnlyGoodbyes() {
        assertTrue(EndWords.matches("バイバイ", first = false))
        assertTrue(EndWords.matches("終了します", first = false))
        assertFalse(EndWords.matches("ストップ", first = false))
        assertFalse(EndWords.matches("大丈夫", first = false))
    }

    @Test fun aGoodbyeMayHaveAWordOrTheNameAroundIt() {
        for (t in listOf("はい、バイバイ", "じゃあ、バイバイ。", "ありがとう、またね", "うん、じゃあバイバイ！", "じゃあね、バイバイ", "ポチ、バイバイ", "バイバイ、ポチ", "もうバイバイね",
            "Hey Muse, bye!", "OK, thanks, goodbye.", "好的，再见")) assertTrue(t, EndWords.matches(t, first = false, name = "ポチ"))
        for (t in listOf("はい", "ありがとう", "ポチ", "バイバイって英語で何て言うの？", "友だちにバイバイした", "はい、終わり", "バイバイの歌を流して", "バイクの話", "goodbye song"))
            assertFalse(t, EndWords.matches(t, first = false, name = "ポチ"))
        assertFalse(EndWords.matches("ポチ、バイバイ", first = false))
    }

    /** In one breath, the wake word is written down with the rest. */
    @Test fun theFirstWordsMayHaveTheWakeWordBeforeThem() {
        for (t in listOf("Hey Muse, never mind", "Hey Muse, stop.", "ヘイミューズ、キャンセル", "ヘイ、ミューズ。終了", "Hey Muse，取消")) {
            assertTrue(t, EndWords.matches(t))
            assertFalse("$t, later", EndWords.matches(t, first = false))
        }
        assertFalse("it may mean the phone call", EndWords.matches("ヘイミューズ、終了", phoneHeld = true))
        for (t in listOf("Hey Muse", "ヘイミューズ", "Hey Muse, stop the music", "Hey Muse, stop?")) assertFalse(t, EndWords.matches(t))
    }

    /** Asking whether it is over does not end it; a goodbye is one however it is written down. */
    @Test fun aQuestionEndsNothing() {
        for (t in listOf("終わり？", "終了？", "大丈夫？", "That's all?", "Stop?", "结束？", "结束对话？", "終わり?。")) assertFalse(t, EndWords.matches(t))
        for (t in listOf("バイバイ？", "Bye?", "はい、バイバイ？", "That's all.", "OK, that's all", "结束对话")) assertTrue(t, EndWords.matches(t, first = false))
    }

    @Test fun sentencesWithEndWordsAreNot() {
        for (t in listOf("終わりの時間を教えて", "今日の予定は？", "ストップウォッチ", "")) {
            assertFalse(t, EndWords.matches(t))
        }
    }

    /** Whatever language the screen is in, and with the words written as people write them. */
    @Test fun everyWordOfEveryLanguageCounts() {
        for (words in SpokenLanguage.all.map { it.endWords }) {
            assertTrue(words.goodbyes.isNotEmpty() && words.endings.isNotEmpty() && words.firstOnly.isNotEmpty())
            for (t in words.goodbyes) assertTrue(t, EndWords.matches(t, first = false, phoneHeld = true))
            for (t in words.endings) {
                assertTrue(t, EndWords.matches(t, first = false))
                assertTrue(t, EndWords.mayMeanCall(t))
                assertFalse(t, EndWords.matches(t, phoneHeld = true))
            }
            for (t in words.firstOnly) {
                assertTrue(t, EndWords.matches(t))
                assertFalse(t, EndWords.matches(t, first = false))
            }
            for (t in words.leads) {
                assertFalse(t, EndWords.matches(t, first = false))
                assertTrue(t, EndWords.matches("$t, ${words.goodbyes[0]}", first = false))
            }
        }
    }

    @Test fun chinese() {
        for (t in listOf("再见", "再見！", "拜拜", "拜拜拜拜")) assertTrue(t, EndWords.matches(t, first = false))
        assertTrue(EndWords.matches("取消"))
        assertFalse(EndWords.matches("取消", first = false))
        assertFalse(EndWords.matches("什么时候结束"))
    }

    @Test fun theCallToMuseIsNotPartOfWhatIsAsked() {
        for (said in listOf("Hey Muse, 天気", "ヘイ、ミューズ。天気", "ねえミューズ、天気", "Muse 天気", "みゅーず天気", "天気")) assertEquals(said, "天気", SpokenWords.asked(said))
        // Without her name it is part of the words.
        assertEquals("ねえ天気", SpokenWords.asked("ねえ、天気"))
    }

    @Test fun norIsTheOwnersOwnWakeWord() = try {
        SpokenWords.ownWakeWord = { "おはようハナ" }
        assertEquals("天気", SpokenWords.asked("おはようハナ、天気"))
    } finally {
        SpokenWords.ownWakeWord = { null }
    }
}
