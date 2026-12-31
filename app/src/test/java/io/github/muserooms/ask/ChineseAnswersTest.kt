package io.github.muserooms.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChineseAnswersTest {
    @Test fun aWholeAnswerInEitherScriptCounts() {
        listOf("可以", "没问题", "沒問題", "打给他", "打給他").forEach { assertEquals(it, true, ChineseAnswers.yesOrNo(it)) }
        listOf("不可以", "不用了", "拒绝", "拒絕", "别打", "別打").forEach { assertEquals(it, false, ChineseAnswers.yesOrNo(it)) }
    }

    @Test fun anAnswerInsideALongerSentenceDoesNot() =
        listOf("可以吗", "可以嗎", "不可以吗", "好不好", "对不起", "是谁", "允许什么", "").forEach {
            assertNull(it, ChineseAnswers.yesOrNo(it))
            assertNull(it, ChineseAnswers.permission(it))
            assertFalse(it, ChineseAnswers.clearYes(it))
        }

    @Test fun onlyTheWordsForGoodAllowForGood() {
        listOf("允许", "允許一次", "好的").forEach { assertEquals(it, OwnerAsk.Answer.ONCE, ChineseAnswers.permission(it)) }
        listOf("始终允许", "以後都可以").forEach { assertEquals(it, OwnerAsk.Answer.ALWAYS, ChineseAnswers.permission(it)) }
        listOf("不允许", "不同意").forEach { assertEquals(it, OwnerAsk.Answer.DENY, ChineseAnswers.permission(it)) }
    }

    @Test fun musesCallIsTakenWithAYesOrWhatFollowsIt() {
        listOf("好的", "怎么了", "好的怎麼了").forEach { assertTrue(it, ChineseAnswers.clearYes(it)) }
        listOf("不好怎么了", "等一下怎么了", "不行").forEach { assertFalse(it, ChineseAnswers.clearYes(it)) }
    }
}
