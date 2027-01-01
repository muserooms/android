package io.github.muserooms.words

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionsTest {
    @Test fun aQuestionIsOneWhateverMarksFollow() {
        for (said in listOf("どうする？", "どうする？😊", "どっちがいい？（笑）", "「今日はどう？」", "Ready? 🎵", "你想听什么？😊", "天気を見る?!", "明日は行く？\n")) {
            assertTrue(said, Questions.endsIn(said))
        }
    }

    @Test fun aQuestionWithoutAMarkIsOneToo() {
        for (said in listOf("始めましょうか。", "どれにしますか", "一緒に行きませんかー！", "どこだったっけ…", "どうする", "好きな曲を教えてね♪", "Let me know!", "要继续吗", "你呢～")) {
            assertTrue(said, Questions.endsIn(said))
        }
    }

    @Test fun otherRepliesAreNot() {
        for (said in listOf("", "😊", "電気を消したよ。", "なるほど、そうですか？わかりました。", "静かな曲にしたよ", "Done.", "已经好了", "音量を上げました！")) {
            assertFalse(said, Questions.endsIn(said))
        }
    }
}
