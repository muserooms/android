package io.github.muserooms.service

import io.github.muserooms.FakeContext
import io.github.muserooms.command.testFeatures
import io.github.muserooms.muse.audio.SoundPlayer
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.notice.scheduled.NoticeGuide
import io.github.muserooms.room.RoomGuide
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.widget.WidgetGuide
import io.github.muserooms.widget.widgetSize
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * What the app tells Muse about the screen. The golden files under resources/golden/960x480
 * were saved from the app before the sizes came from the screen: on a 960x480 screen every
 * text must stay exactly as it was.
 */
class ScreenTextGoldenTest {
    @get:Rule val temp = TemporaryFolder()

    /** The commands name the steps a quick action may take. */
    @Before fun offered() = QuickActions.load(FakeContext(temp.root), testFeatures().quickSteps)
    @After fun reset() { ScreenGeometry.current = ScreenGeometry.ECHO_SHOW_5 }

    @Suppress("UNCHECKED_CAST")
    private fun params(c: Command, field: String): Map<String, Parameter> =
        Command::class.java.getDeclaredField(field).apply { isAccessible = true }.get(c) as Map<String, Parameter>

    /** Every text Muse reads about the screen, for the screen set in [ScreenGeometry.current]. */
    private fun texts(geo: ScreenGeometry): Map<String, String> {
        ScreenGeometry.current = geo
        val texts = linkedMapOf<String, String>()
        // The version changes with every release: the golden text keeps a placeholder.
        texts["device-guide"] = MuseRoomsRuntime.buildDeviceDescription("test").guide!!
            .replace("MuseRooms v${io.github.muserooms.BuildConfig.VERSION_NAME} ", "MuseRooms vX.Y.Z ")
        texts["scene-brief"] = RoomGuide.brief(geo)
        texts["scene-guide"] = RoomGuide.GUIDE
        texts["widgets-guide"] = WidgetGuide.text(geo)
        texts["notices-guide"] = NoticeGuide.GUIDE
        val session = LinkSession(noiseHost = "localhost", vmId = "vm", vmAuthToken = "token", device = MuseRoomsRuntime.buildDeviceDescription("test"))
        val player = object : SoundPlayer {
            override val state = SoundPlayer.State.IDLE
            override val interruptions = 0L
            override suspend fun play(mp3: ByteArray, limitMs: Int, beforeStart: () -> Unit): Int = 0
        }
        val sb = StringBuilder()
        for (c in MuseRoomsRuntime.buildDeviceCommands(session, "owner", player)) {
            sb.append("## ").append(c.name).append('\n').append(c.description).append('\n')
            for (f in listOf("required", "optional")) for ((k, p) in params(c, f)) {
                sb.append("- ").append(f).append(' ').append(k).append(": ").append(p.description).append('\n')
            }
        }
        texts["commands"] = sb.toString()
        texts["command-shapes"] = MuseRoomsRuntime.buildDeviceCommands(session, "owner", player).joinToString("") { c ->
            val args = params(c, "required").map { (k, p) -> "$k:${p.type}" } + params(c, "optional").map { (k, p) -> "[$k:${p.type}]" }
            "${c.name} ${c.timeoutMs} ${args.joinToString(" ")}".trimEnd() + "\n"
        }
        for (topic in listOf("browser", "phone", "wakeword")) texts["$topic-guide"] = testFeatures().guide(topic)!!
        return texts
    }

    private fun golden(name: String): String =
        requireNotNull(javaClass.classLoader!!.getResourceAsStream("golden/960x480/$name.txt")) { "missing golden $name" }
            .use { it.readBytes().toString(Charsets.UTF_8) }

    @Test fun echoShow5TextsAreUnchanged() {
        for ((name, text) in texts(ScreenGeometry(960, 480, ScreenGeometry.ECHO_SHOW_5_DENSITY))) {
            assertEquals("$name changed on 960x480", golden(name), text)
        }
    }

    @Test fun echoShow5ResultsAreUnchanged() {
        val geo = ScreenGeometry.ECHO_SHOW_5
        assertEquals("960x480 panel, filled by height; wider scenes pan", RoomGuide.screenNote(geo))
        assertEquals("This is 960x480. Scenes and clips must be 1440x480 (3:1): remake it as a wide panorama, see scene.brief",
            RoomGuide.wrongSize(960, 480, geo))
        assertEquals("448x280", geo.widgetSize(false))
        assertEquals("448x360", geo.widgetSize(true))
    }

    @Test fun otherScreensGetTheirOwnSizes() {
        val geo = ScreenGeometry(1280, 800, 1.5f)
        val t = texts(geo)
        assertTrue(t["device-guide"]!!.contains("with a 1280x800 touchscreen"))
        val brief = t["scene-brief"]!!
        assertTrue(brief.contains("The panel is 1280x800. Every scene and clip is exactly 1920x800 (2.4:1)"))
        assertTrue(brief.contains("The panel shows a 1280 px slice"))
        assertTrue(brief.contains("its middle 1280x800"))
        assertFalse(brief.contains("1440x480"))
        assertFalse(brief.contains("960x480"))
        // The design canvas is 960x600 at 4/3: a 448-unit pane is 597 px wide on screen.
        val widgets = t["widgets-guide"]!!
        assertTrue(widgets.contains("card: 448x280 px"))
        assertTrue(widgets.contains("a PNG/JPEG picture at 597x373 or 597x480"))
        assertTrue(widgets.contains("devicePixelRatio reads about 1.50"))
        assertTrue(t["commands"]!!.contains("(panel 1280x800; scenes are 1920x800 panoramas that pan)"))
        assertEquals("This is 1440x480. Scenes and clips must be 1920x800 (2.4:1): remake it as a wide panorama, see scene.brief",
            RoomGuide.wrongSize(1440, 480, geo))
        assertEquals("1280x800 panel, filled by height; wider scenes pan", RoomGuide.screenNote(geo))
    }

    @Test fun wideScreensWidenThePanes() {
        val geo = ScreenGeometry(2400, 1080)
        val t = texts(geo)
        assertTrue(t["widgets-guide"]!!.contains("laid out at exactly ${geo.paneW} CSS px wide"))
        assertTrue(geo.paneW > 448)
        assertTrue(t["scene-brief"]!!.contains("exactly 3600x1080 (3.33:1)"))
    }
}
