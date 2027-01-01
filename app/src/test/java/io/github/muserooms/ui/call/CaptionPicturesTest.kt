package io.github.muserooms.ui.call

import android.graphics.Bitmap
import io.github.muserooms.files.FakeVm
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.ui.OnScreen
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptionPicturesTest {
    private val dir = Files.createTempDirectory("caption-pictures").toFile()
    private val pictures = ChatPictures {}.apply { load(dir) }
    private val vm = FakeVm(mapOf("cat" to byteArrayOf(1), "broken" to byteArrayOf(2), "film" to byteArrayOf(3)))
    private val bitmap = Bitmap.createBitmap(30, 20, Bitmap.Config.ARGB_8888)
    private var now = 5_000L
    private val captions = CaptionPictures(pictures, OnScreen().geo, { _, file -> bitmap.takeIf { file.readBytes().single() != 2.toByte() } }, { now })
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var changes = 0

    @After fun clean() { scope.cancel(); dir.deleteRecursively() }

    @Test
    fun `they show once all have come, without one that cannot be shown`() {
        val all = listOf(ChatMedia("a", ChatMedia.Kind.IMAGE, "cat"), ChatMedia("b", ChatMedia.Kind.IMAGE, "broken"),
            ChatMedia("c", ChatMedia.Kind.IMAGE, "gone"), ChatMedia("d", ChatMedia.Kind.VIDEO, "film"))
        val ids = all.map { it.id }
        pictures.expect(all)
        captions.follow(scope) { changes++ }
        assertEquals(emptyList<CaptionPicture>(), captions.of(ids))
        runBlocking { pictures.fetch(all.take(2), vm.reads) }
        assertEquals("two are still on their way", emptyList<CaptionPicture>(), captions.of(ids))
        runBlocking { pictures.fetch(all, vm.reads) }
        assertEquals(listOf("a" to false, "d" to true), captions.of(ids).map { it.id to it.video })
        assertSame(bitmap, captions.of(ids).first().picture)
        assertEquals("the screen hears of each", 4, changes)
        // Words that come meanwhile draw them again, and must not start the fade again.
        now += 150
        assertEquals(127, captions.of(ids).first().alpha(now))
        now += 150
        assertEquals(255, captions.of(ids).first().alpha(now))
        pictures.clear()
        assertEquals(emptyList<CaptionPicture>(), captions.of(ids))
    }
}
