package io.github.muserooms.files

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import io.github.muserooms.assertRefused
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

/** What the device reads of the pictures and videos Muse sends. */
@RunWith(RobolectricTestRunner::class)
class DeviceMediaTest {
    @get:Rule val temp = TemporaryFolder()
    private val video by lazy { temp.newFile("clip.mp4") }

    @After
    fun forget() = ShadowMediaMetadataRetriever.reset()

    private fun has(key: Int, value: Any) = ShadowMediaMetadataRetriever.addMetadata(video.path, key, "$value")

    private fun runs(ms: Long, vararg shades: Int) {
        has(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH, 1680)
        has(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT, 720)
        has(MediaMetadataRetriever.METADATA_KEY_DURATION, ms)
        for ((at, shade) in listOf(0.2, 0.5, 0.8).zip(shades.toList())) {
            val frame = Bitmap.createBitmap(96, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(shade, shade, shade)) }
            ShadowMediaMetadataRetriever.addScaledFrame(DataSource.toDataSource(video.path), (ms * 1000 * at).toLong(), 96, 32, frame)
        }
    }

    @Test
    fun `a clip that moves is taken, with its size and length`() {
        runs(10_000, 10, 60, 120)
        val clip = DeviceMedia.clip(video)
        assertEquals(1680 to 720, ClipCheck.size(clip))
        assertEquals(3, clip.frames.size)
        ClipCheck.moves(clip)
        ClipCheck.plays(clip)
        assertEquals(10_000, DeviceMedia.lengthMs(video))
    }

    @Test
    fun `a still picture saved as a video is refused`() {
        runs(10_000, 60, 60, 60)
        assertRefused("still") { ClipCheck.moves(DeviceMedia.clip(video)) }
    }

    /** Too short to tell. */
    @Test
    fun `a very short one is not looked at for movement`() {
        runs(400, 60, 60, 60)
        val clip = DeviceMedia.clip(video)
        assertTrue(clip.frames.isEmpty())
        ClipCheck.moves(clip)
    }

    @Test
    fun `what cannot be read is no video, and has no length`() {
        ShadowMediaMetadataRetriever.addException(DataSource.toDataSource(video.path), RuntimeException("broken"))
        assertRefused("not_video") { DeviceMedia.clip(video) }
        assertEquals(0, DeviceMedia.lengthMs(video))
    }

    @Test
    fun `a picture is made no finer than the screen can use`() {
        val file = File(temp.root, "room.png")
        file.outputStream().use { Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(800 to 400, DeviceMedia.picture(file))
        assertEquals(800, Pictures.load(file)!!.width)
        assertEquals(400, Pictures.load(file, budget = 400L * 200)!!.width)
    }

    @Test
    fun `what is no picture is refused, and not shown`() {
        val file = File(temp.root, "room.png").apply { writeText("words") }
        assertRefused("not_image") { DeviceMedia.picture(file) }
        assertNull(Pictures.load(file))
    }
}
