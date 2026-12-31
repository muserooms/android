package io.github.muserooms.ui.room

import android.graphics.Bitmap
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.ui.OnScreen
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The picture of Muse on the cards: loaded once, and anew only when it is another. */
@RunWith(RobolectricTestRunner::class)
class StillPictureTest {
    @get:Rule val temp = TemporaryFolder()
    private val screen = OnScreen()
    private var loaded = 0
    private val still = StillPicture(CoroutineScope(Dispatchers.Main)) { loaded++ }

    private fun picture(name: String, side: Int) = File(temp.root, name).also { file ->
        file.outputStream().use { Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `it is loaded once, and another one takes its place`() {
        assertNull(still.bitmap)
        val first = AvatarAssets(stillFile = picture("a.png", 8))
        still.follow(first)
        screen.until { loaded == 1 }
        assertEquals(8, still.bitmap!!.width)
        // The same picture, told again.
        still.follow(first); still.follow(first.copy())
        screen.pass(500)
        assertEquals(1, loaded)
        still.follow(AvatarAssets(stillFile = picture("b.png", 16)))
        screen.until { loaded == 2 }
        assertEquals(16, still.bitmap!!.width)
    }

    @Test
    fun `without a picture there is none`() {
        still.follow(AvatarAssets(stillFile = picture("a.png", 8)))
        screen.until { loaded == 1 }
        still.follow(AvatarAssets(stillFile = File(temp.root, "gone.png")))
        assertNull(still.bitmap)
    }
}
