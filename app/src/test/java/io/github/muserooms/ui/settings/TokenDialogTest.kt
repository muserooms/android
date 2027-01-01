package io.github.muserooms.ui.settings

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import io.github.muserooms.FakeControls
import io.github.muserooms.link.PairingControls
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TokenDialogTest {
    private val screen = OnScreen()
    private val given = mutableListOf<String>()
    private var answer: Result<Unit> = Result.success(Unit)
    private val pairing = object : PairingControls by FakeControls(homeState) {
        override fun setToken(raw: String) = answer.also { given += raw }
    }
    private val dialog = TokenDialog(screen.activity, pairing, MuseCards(screen.activity, screen.geo.scale) {})

    private fun input(v: View = screen.dialog!!): EditText? =
        v as? EditText ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { input(g.getChildAt(it)) } }

    private fun enter(token: String) { dialog.show(); screen.settle(); input()!!.setText(token); screen.settle() }

    @Test
    fun `it tells when the token has the right form, and saves it`() {
        val token = "mgst_" + "a".repeat(42) + "A"
        enter(token.dropLast(1))
        assertTrue(screen.texts().toString(), screen.texts().none { "✓" in it })
        input()!!.setText(token)
        assertTrue(screen.texts().toString(), screen.texts().any { "✓" in it })
        screen.dialog!!.looksLike("token-right")
        screen.tap("保存")
        assertEquals(listOf(token), given)
        assertNull(screen.dialog)
    }

    @Test
    fun `a token that is refused can be entered again`() {
        answer = Result.failure(IllegalArgumentException("not shown to anyone"))
        enter("mgst_short")
        screen.tap("保存")
        assertTrue(screen.texts().toString(), "トークンの形式が正しくありません" in screen.texts())
        assertTrue(screen.texts().none { "not shown" in it })
        screen.dialog!!.looksLike("token-refused")
        screen.tap("再入力")
        assertEquals("mgst_", input()!!.text.toString())
    }

    @Test
    fun `cancelled, nothing is saved`() {
        enter("mgst_abc")
        screen.tap("キャンセル")
        assertTrue(given.isEmpty())
    }
}
