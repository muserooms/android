package io.github.muserooms.music.bluetooth

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** A cover the phone sends as a file. */
@RunWith(RobolectricTestRunner::class)
class MusicArtFileTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val cover = "content://org.example.music/cover"

    private fun decoded(bytes: ByteArray): Bitmap? {
        shadowOf(app.contentResolver).registerInputStreamSupplier(Uri.parse(cover)) { bytes.inputStream() }
        return MusicArt.decode(app, cover)
    }
    private fun png(width: Int, height: Int) =
        ByteArrayOutputStream().also { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** The Echo Show has little memory. */
    @Test
    fun `a large cover is read smaller, a small one as it is`() {
        assertEquals(500 to 400, decoded(png(2_000, 1_600))!!.let { it.width to it.height })
        assertEquals(300 to 300, decoded(png(300, 300))!!.let { it.width to it.height })
    }

    @Test
    fun `a broken or missing cover is none`() {
        assertNull(decoded(byteArrayOf(1, 2, 3)))
        assertNull(MusicArt.decode(app, "content://org.example.music/other"))
    }
}
