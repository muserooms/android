package io.github.muserooms.ui.browser

import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import io.github.muserooms.ui.settings.MuseCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The cards for what a page asks by itself. */
@RunWith(RobolectricTestRunner::class)
class PageDialogsTest {
    private val screen = OnScreen()
    private val dialogs = PageDialogs(screen.activity, MuseCards(screen.activity, screen.geo.scale) {})
    private val answers = mutableListOf<String?>()

    private fun ask(kind: PageQuestion.Kind, message: String = "", preset: String = ""): () -> Unit =
        dialogs.ask(PageQuestion(kind, "shop.example.com", message, preset) { answers += it }).also { screen.settle() }

    @Test
    fun `an alert names its site and has one button`() {
        ask(PageQuestion.Kind.ALERT, "カートに商品を追加しました。")
        assertEquals(listOf("shop.example.comからのメッセージ", "カートに商品を追加しました。", "OK"), screen.texts())
        screen.dialog!!.looksLike("page-alert")
        screen.tap("OK")
        assertEquals(listOf<String?>(""), answers)
        assertNull(screen.dialog)
    }

    @Test
    fun `cancel and closing the browser are a no`() {
        ask(PageQuestion.Kind.CONFIRM, "この商品をカートから削除しますか？")
        screen.dialog!!.looksLike("page-confirm")
        screen.tap("キャンセル")
        val close = ask(PageQuestion.Kind.LEAVE)
        screen.dialog!!.looksLike("page-leave")
        close(); screen.settle()
        assertEquals(listOf<String?>(null, null), answers)
        assertNull(screen.dialog)
    }

    @Test
    fun `a prompt hands over what is in its field`() {
        ask(PageQuestion.Kind.PROMPT, "お名前を入力してください。", "Muse")
        screen.dialog!!.looksLike("page-prompt")
        screen.tap("OK")
        assertEquals(listOf<String?>("Muse"), answers)
    }

    @Test
    fun `a long message leaves room for the button`() {
        ask(PageQuestion.Kind.ALERT, "長い文章です。".repeat(500))
        screen.dialog!!.looksLike("page-long")
        screen.tap("OK")
    }
}
