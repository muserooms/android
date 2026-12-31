package io.github.muserooms.talk.chat

import io.github.muserooms.state.ChatTargets
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatWordsTest {
    private val chats = ChatTargets(selected = "料理", threads = mapOf("料理" to "a", "Living Room" to "b", "做菜" to "c"))

    private fun assertChosen(name: String?, vararg said: String) =
        said.forEach { assertEquals(it, name, ChatWords.chosen(it, chats)) }

    @Test fun backToMain() = assertChosen(ChatTargets.MAIN,
        "メインに戻して", "メインに、戻して。", "じゃあメインチャットに戻って", "メインのチャットに切り替えてください", "メインに切り替えて", "ねえミューズ、メインに戻して",
        "Go back to main.", "Switch to the main chat, please", "Can you switch back to the main chat?", "切换到主聊天", "回到主對話吧")

    @Test fun aSideChatByItsName() {
        assertChosen("料理", "料理のチャットに切り替えて", "料理チャットに変えてくれる？", "料理のサイドチャットに戻してください")
        assertChosen("Living Room", "Switch to the living room chat", "Go to my side chat Living Room please")
        assertChosen("做菜", "切换到做菜的分支对话")
    }

    @Test fun otherWordsAreForMuse() = assertChosen(null,
        "リビングに切り替えて", "料理に変えて", "旅行のチャットに切り替えて", "メインの料理は何がいい？", "メイン", "音量を元に戻して",
        "メインに戻してって言ったらどうなる？", "料理のチャットを作って", "Switch to the living room", "What is the main chat?")
}
