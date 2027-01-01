package io.github.muserooms.notice

import android.graphics.Bitmap
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which apps the owner has on their iPhone shows in the icons: they are kept for the owner, and go with them. */
class AppIconsTest {
    @get:Rule val temp = TemporaryFolder()
    private val folder by lazy { File(temp.root, AppIcons.FOLDER) }
    private val picture = Bitmap::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
    private var asked = 0
    private var store: () -> ByteArray? = { byteArrayOf(1) }

    private fun icons() = AppIcons(CoroutineScope(Dispatchers.Unconfined), { folder }, { picture }) { _, _ -> asked++; store() }
    private fun kept() = folder.list().orEmpty().toList()

    @Test fun anIconIsAskedForOnce() {
        val first = icons()
        first.load(NoticeApp.of("com.example.mail"))
        first.load(NoticeApp.of("com.example.mail"))
        assertEquals(setOf("com.example.mail"), first.loaded.value.keys)
        assertEquals(listOf("com.example.mail.png"), kept())
        val afterARestart = icons()
        afterARestart.load(NoticeApp.of("com.example.mail"))
        assertEquals(1, afterARestart.loaded.value.size)
        assertEquals(1, asked)
    }

    @Test fun withTheOwnerTheirIconsGo() {
        val icons = icons()
        icons.load(NoticeApp.of("com.example.mail"))
        store = { null }
        icons.load(NoticeApp.of("com.example.unknown"))
        assertEquals(2, kept().size)
        icons.forget()
        assertFalse(folder.exists())
        assertTrue(icons.loaded.value.isEmpty())
        // The next owner's come as usual.
        store = { byteArrayOf(2) }
        icons.load(NoticeApp.of("com.example.chat"))
        assertEquals(listOf("com.example.chat.png"), kept())
    }

    @Test fun anAnswerThatComesAfterTheOwnerLeftIsNotKept() {
        val icons = icons()
        store = { icons.forget(); byteArrayOf(1) }
        icons.load(NoticeApp.of("com.example.mail"))
        assertFalse(folder.exists())
        assertTrue(icons.loaded.value.isEmpty())
    }

    @Test fun noAnswerIsNotTakenAsNoIcon() {
        store = { throw IOException("offline") }
        icons().load(NoticeApp.of("com.example.mail"))
        assertTrue(kept().isEmpty())
        store = { byteArrayOf(1) }
        val later = icons()
        later.load(NoticeApp.of("com.example.mail"))
        assertEquals(1, later.loaded.value.size)
    }

    @Test fun onlyAnIphonesAppIsAskedAbout() {
        val icons = icons()
        icons.load(NoticeApp(NoticeSource("other"), "com.example.mail"))
        assertEquals(0, asked)
        assertTrue(icons.loaded.value.isEmpty())
    }
}
