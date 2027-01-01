package io.github.muserooms.ui.full

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.widget.FrameLayout
import io.github.muserooms.state.PICTURES_LINE
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.call.CAPTION_SPACING
import io.github.muserooms.ui.call.CaptionPicture
import io.github.muserooms.ui.call.ConversationWindow
import io.github.muserooms.ui.call.addPictures
import io.github.muserooms.ui.call.emphasiseLatest
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.looksLike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChatPicturesLookTest {
    private val screen = OnScreen()

    private fun window(question: String, answer: String, vararg pictures: CaptionPicture) = FrameLayout(screen.activity).apply {
        setBackgroundColor(0xFF2A2530.toInt())
        val window = ConversationWindow(screen.activity, screen.geo.glass, CoroutineScope(Dispatchers.Main), Fades()) {}
        window.placeCard(this)
        window.placeContents(this)
        screen.show(this)
        window.setWords(emphasiseLatest("$USER_LINE$question\n\n$answer\n$PICTURES_LINE${pictures.joinToString(",") { it.id }}") { ids ->
            addPictures(ids.map { id -> pictures.single { it.id == id } }, window.room, CAPTION_SPACING)
        })
        window.slide(true)
        screen.pass(2_000)
    }

    @Test fun one() = window("猫の画像を1枚送って", "はい、どうぞ。窓辺の猫です。", CaptionPicture("a", drawn(1))).looksLike("chat-picture-one")
    @Test fun three() = window("猫の画像を3枚送って", "3枚送りました。", CaptionPicture("a", drawn(1)), CaptionPicture("b", drawn(2)), CaptionPicture("c", drawn(3))).looksLike("chat-picture-three")
    @Test fun video() = window("猫の動画を見せて", "短い動画を作りました。", CaptionPicture("a", drawn(2), video = true)).looksLike("chat-picture-video")

    @Test fun full() {
        val view = FullView(screen.activity, screen.geo, object : FullView.Host { override fun close() = Unit; override fun step(by: Int) = Unit })
        screen.show(view)
        view.show(FullPicture(screen.activity, drawn(1), "a cat", FullContent.Place(1, 3)))
        screen.settle()
        view.looksLike("full-picture")
    }

    /** A made-up cat at a window. */
    private fun drawn(kind: Int): Bitmap = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        val sky = listOf(0xFFF7B977 to 0xFFE0708A, 0xFF8EC5F0 to 0xFFDCEFFB, 0xFF2D3561 to 0xFF8A5A8F)[kind - 1]
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 800f, sky.first.toInt(), sky.second.toInt(), Shader.TileMode.CLAMP) })
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawCircle(950f, 190f, 80f, p.apply { color = 0xFFFFF3D0.toInt() })
        c.drawRect(0f, 660f, 1200f, 800f, p.apply { color = 0xFF6B4A3A.toInt() })
        p.color = listOf(0xFF3A2E33, 0xFFF2F0EC, 0xFFE8A45C)[kind - 1].toInt()
        c.drawOval(430f, 400f, 770f, 720f, p)
        c.drawCircle(600f, 330f, 130f, p)
        for (side in listOf(-1, 1)) c.drawPath(Path().apply { moveTo(600f + side * 125, 290f); lineTo(600f + side * 105, 140f); lineTo(600f + side * 20, 220f); close() }, p)
        c.drawArc(700f, 520f, 920f, 740f, 90f, -200f, false, Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = 44f; strokeCap = Paint.Cap.ROUND })
        p.color = if (kind == 1) 0xFFF5D76E.toInt() else Color.DKGRAY
        for (side in listOf(-1, 1)) c.drawOval(600f + side * 52 - 18, 305f, 600f + side * 52 + 18, 350f, p)
    }
}
