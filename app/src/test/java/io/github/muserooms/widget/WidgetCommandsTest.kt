package io.github.muserooms.widget

import io.github.muserooms.assertRefused
import io.github.muserooms.base.QuickStep
import io.github.muserooms.files.FakeMedia
import io.github.muserooms.files.FakeVm
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.run
import java.io.File
import java.io.IOException
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What Muse can do with the widgets, and which one the screen shows. */
class WidgetCommandsTest {
    @get:Rule val temp = TemporaryFolder()
    private val dir get() = temp.root
    private var paired = true
    private val ran = mutableListOf<String>()
    /** Until it has a file, every download fails. */
    private val vm = FakeVm()
    private val media = FakeMedia()
    private var music = FakePlayer(phone = false)
    private val commands by lazy { WidgetControls.commands(vm.reads, music, media = media, ran = { ran += it }) { if (!paired) throw CommandFailure("unpaired", "This Muse is not paired with the device") } }
    private val inCall = WidgetControls.inCall
    private val names get() = WidgetControls.widgets.value.map { it.name }
    private val shown get() = WidgetControls.shown.value

    private fun widget(name: String, stamp: Long, vararg meta: Pair<String, Any>) {
        File(dir, "$name.html").apply { writeText("<p>$name</p>"); setLastModified(stamp) }
        File(dir, "$name.json").apply { writeText(JSONObject(meta.toMap()).toString()); setLastModified(stamp) }
    }

    @Before fun saved() {
        widget("weather", 2_000_000L, "words" to JSONArray(listOf("天気")))
        widget("news", 1_000_000L, "from" to "07:00", "to" to "09:00")
        widget("night", 3_000_000L, "from" to "22:00", "to" to "06:00", "side" to "right")
        WidgetControls.attachDirForTest(dir)
        WidgetControls.inCall = { false }
    }

    @After fun forget() {
        WidgetControls.inCall = inCall
        WidgetControls.hideShown()
        WidgetControls.attachDirForTest(null)
    }

    private fun at(time: String, ms: Long = 0L) = WidgetControls.current(ms, LocalTime.parse(time))?.name

    @Test fun theOneAskedForComesBeforeTheScheduledOneUntilItsTimeIsOver() {
        assertEquals("news", at("08:00"))
        commands.run("widget.show", "name" to "weather", "seconds" to 20)
        val until = shown!!.until
        assertEquals("weather", at("08:00", until - 1))
        assertEquals("news", at("08:00", until))
        assertNull(shown)
    }

    @Test fun hidingTakesAwayWhatWasAskedFor() {
        commands.run("widget.show", "name" to "weather")
        assertTrue(commands.run("widget.hide").getBoolean("hidden"))
        assertNull(shown)
        assertFalse("there is none any more", commands.run("widget.hide").getBoolean("hidden"))
    }

    @Test fun theListTellsWhatEachIsAndWhatShows() {
        commands.run("widget.show", "name" to "weather")
        val list = commands.run("widget.list")
        val all = list.getJSONArray("widgets").let { a -> (0 until a.length()).map(a::getJSONObject) }.associateBy { it.getString("name") }
        assertEquals(setOf("weather", "news", "night"), all.keys)
        assertEquals("right", all.getValue("night").getString("side"))
        assertEquals("07:00", all.getValue("news").getString("from"))
        assertTrue(all.getValue("weather").isNull("from"))
        assertEquals("天気", all.getValue("weather").getJSONArray("words").getString(0))
        assertEquals("weather", list.getString("showing"))
        assertEquals("no phone plays music", 0, list.getJSONArray("built_in").length())
    }

    @Test fun aWindowMayRunPastMidnight() {
        for ((time, name) in mapOf("06:59" to null, "07:00" to "news", "09:00" to null, "22:00" to "night", "02:00" to "night", "06:00" to null)) assertEquals(time, name, at(time))
    }

    @Test fun aTapOnASideShowsWhatIsDueThereElseTheNewest() {
        fun side(right: Boolean, time: String) = WidgetControls.forSide(right, 0L, LocalTime.parse(time))?.name
        assertEquals("news", side(false, "08:00"))
        assertEquals("weather", side(false, "12:00"))
        assertEquals("night", side(true, "12:00"))
    }

    /** As one of a notice for weekdays does on a Sunday. */
    @Test fun oneThatRestsTodayDoesNotShowByItself() {
        val eight = LocalTime.parse("08:00")
        assertNull(WidgetControls.current(0L, eight) { it.name == "news" })
        assertEquals("weather", WidgetControls.forSide(false, 0L, eight) { it.name == "news" }?.name)
        commands.run("widget.show", "name" to "news")
        assertEquals("asked for, it does", "news", WidgetControls.current(0L, eight) { true }?.name)
    }

    @Test fun aWidgetStaysOnlyBrieflyInACall() {
        fun seconds(vararg more: Pair<String, Any?>) = commands.run("widget.show", "name" to "weather", *more).getInt("seconds")
        assertEquals(600, seconds())
        WidgetControls.inCall = { true }
        assertEquals(WidgetControls.CALL_SECONDS, seconds())
        assertEquals(5, seconds("seconds" to 0))
        assertEquals(WidgetControls.MAX_SECONDS, seconds("seconds" to 86_400))
        assertEquals(720 * 60, seconds("minutes" to 100_000))
    }

    @Test fun whatIsNotThereIsNotShown() {
        assertRefused("not_found") { commands.run("widget.show", "name" to "missing") }
        assertRefused("invalid_params") { commands.run("widget.show", "name" to "../news") }
        assertRefused("not_connected") { commands.run("widget.show", "name" to WidgetControls.PLAYER) }
        assertNull(shown)
        assertEquals(emptyList<String>(), ran)
    }

    @Test fun thePlayerIsShownAndPutAwayByItsName() {
        music = FakePlayer()
        commands.run("widget.show", "name" to WidgetControls.PLAYER)
        assertEquals(WidgetControls.PLAYER, commands.run("widget.list").getJSONArray("built_in").getString(0))
        commands.run("widget.hide")
        assertEquals(listOf("show", "hide"), music.done)
        assertNull("it is not one of the saved", shown)
    }

    @Test fun aQuickActionAndAdbShowThePlayerToo() {
        val player = FakePlayer()
        val device = object : QuickStep.Device {
            override val context = null
            override fun command(name: String, params: JSONObject) = error(name)
        }
        for (step in WidgetControls.quickSteps { player }) step.run?.invoke(device, JSONObject().put("name", WidgetControls.PLAYER))
        assertEquals("OK: showing music_player", WidgetControls.showLocally(WidgetControls.PLAYER, 1, player))
        assertEquals("OK: hidden", WidgetControls.showLocally(WidgetControls.PLAYER, 0, player))
        assertEquals(listOf("show", "hide", "show", "hide"), player.done)
        assertEquals("ERROR: no phone is connected for music", WidgetControls.showLocally(WidgetControls.PLAYER, 1, music))
    }

    @Test fun removingTakesItOffTheScreenAndLeavesTheOthers() {
        commands.run("widget.show", "name" to "weather")
        assertTrue(commands.run("widget.remove", "name" to "weather").getBoolean("removed"))
        assertNull(shown)
        assertEquals(listOf("news", "night"), names)
        assertFalse(File(dir, "weather.json").exists())
        assertFalse(commands.run("widget.remove", "name" to "weather").getBoolean("removed"))
    }

    @Test fun newWordsKeepTheWindow() {
        commands.run("widget.words", "name" to "news", "words" to JSONArray(listOf(" ニュース ", "ニュース", "x".repeat(17), "")))
        val news = WidgetControls.widgets.value.single { it.name == "news" }
        assertEquals(listOf("ニュース"), news.words)
        assertEquals(LocalTime.of(7, 0), news.from)
        assertRefused("not_found") { commands.run("widget.words", "name" to "missing", "words" to JSONArray(listOf("a"))) }
        assertFalse(File(dir, "missing.json").exists())
    }

    @Test fun whatTheOwnerCalledItIsKnownNextTime() {
        val first = commands.run("widget.show", "name" to "news", "word" to "ニュース")
        assertEquals("news", shown?.name)
        assertFalse(first.has("note"))
        commands.run("widget.show", "name" to "news", "word" to "朝刊")
        commands.run("widget.show", "name" to "news", "word" to "ニュース")
        val news = WidgetControls.widgets.value.single { it.name == "news" }
        assertEquals(listOf("ニュース", "朝刊"), news.words)
        assertEquals(LocalTime.of(7, 0), news.from)
        // Too long for a name, or none at all: it is shown all the same.
        commands.run("widget.show", "name" to "weather", "word" to "x".repeat(17))
        assertEquals(listOf("天気"), WidgetControls.widgets.value.single { it.name == "weather" }.words)
        assertEquals("weather", shown?.name)
        assertTrue(commands.run("widget.show", "name" to "night").getString("note").contains("widget.words"))
    }

    @Test fun aSaveThatFailsKeepsTheWidgetThereWas() {
        val before = File(dir, "weather.html").readText()
        assertThrows(IOException::class.java) { commands.run("widget.save", "name" to "weather", "path" to "w/weather.html") }
        assertEquals(before, File(dir, "weather.html").readText())
        assertEquals(listOf("天気"), WidgetControls.widgets.value.single { it.name == "weather" }.words)
        assertTrue(dir.list()!!.none { it.startsWith(".") })
    }

    @Test fun aSaveThatMakesNoSenseIsRefusedBeforeTheDownload() {
        fun save(vararg p: Pair<String, Any?>) = commands.run("widget.save", *(mapOf<String, Any?>("name" to "new", "path" to "w/new.html") + p).toList().toTypedArray())
        assertRefused("unsupported") { save("path" to "w/new.exe") }
        assertRefused("bad_params") { save("path" to "w/../../secret.html") }
        assertRefused("invalid_params") { save("from" to "07:00") }
        assertRefused("invalid_params") { save("from" to "7 am", "to" to "09:00") }
        assertRefused("invalid_params") { save("from" to "07:00", "to" to "07:00") }
        assertRefused("invalid_params") { save("side" to "top") }
        assertRefused("invalid_params") { save("path" to "w/new.png", "hosts" to JSONArray(listOf("api.example.com"))) }
        assertRefused("invalid_params") { save("hosts" to JSONArray(listOf("192.168.1.2"))) }
        for (i in 4..12) widget("w$i", 1_000L)
        WidgetControls.refresh()
        assertRefused("full") { save() }
        assertRefused("not_found") { commands.run("widget.save_data", "name" to "weather", "path" to "w/data.json") }
    }

    @Test fun anotherOwnersMuseCanDoNothing() {
        paired = false
        val all = mapOf("widget.show" to "weather", "widget.hide" to "weather", "widget.list" to "weather", "widget.words" to "weather",
            "widget.remove" to "weather", "widget.save" to "weather", "widget.save_data" to "weather")
        assertEquals(commands.map { it.name }.toSet(), all.keys)
        WidgetControls.showFor("news", 60)
        for ((command, name) in all) assertRefused("unpaired") { commands.run(command, "name" to name, "path" to "w/a.html") }
        assertEquals("news", shown?.name)
        assertEquals(3, names.size)
    }

    @Test fun aFolderIsAWidgetOnlyWithItsPage() {
        val board = File(dir, "board").apply { mkdirs() }
        val page = File(board, "index.html").apply { writeText("<p>board</p>"); setLastModified(4_000_000L) }
        File(dir, "empty").mkdirs()
        // Left over from a download that was cut off.
        File(dir, ".incoming-dir-1").mkdirs(); File(dir, ".incoming-dir-1/index.html").writeText("half")
        File(dir, "notes.txt").writeText("no widget")
        WidgetControls.refresh()
        assertEquals(listOf("board", "news", "night", "weather"), names)
        fun saved() = WidgetControls.widgets.value.first { it.name == "board" }
        assertTrue(saved().bundle && saved().html)
        assertEquals(page, saved().file)
        // New data alone has the screen load the page again.
        File(board, WidgetStore.DATA_FILE).apply { writeText("{}"); setLastModified(9_000_000L) }
        WidgetControls.refresh()
        assertEquals(9_000_000L, saved().stamp)
    }

    @Test fun aWidgetWithDamagedSettingsStillShowsWhenAskedFor() {
        File(dir, "news.json").writeText("{\"from\":")
        WidgetControls.refresh()
        assertNull(at("08:00"))
        assertEquals("news", commands.run("widget.show", "name" to "news").getString("showing"))
        assertEquals("news", at("12:00"))
    }

    @Test fun dataThatDoesNotArriveKeepsTheOldData() {
        val data = File(dir, "board/${WidgetStore.DATA_FILE}").apply { parentFile!!.mkdirs(); writeText("[1]") }
        File(dir, "board/index.html").writeText("<p>board</p>")
        WidgetControls.refresh()
        assertRefused("unsupported") { commands.run("widget.save_data", "name" to "board", "path" to "w/data.csv") }
        assertThrows(IOException::class.java) { commands.run("widget.save_data", "name" to "board", "path" to "w/data.json") }
        assertEquals("[1]", data.readText())
        assertTrue(dir.list()!!.none { it.startsWith(".") })
        assertNull(shown)
    }

    private fun zip(vararg entries: Pair<String, String>) = java.io.ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> for ((name, body) in entries) { z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray()); z.closeEntry() } }
    }.toByteArray()
    private fun widgetNow(name: String) = WidgetControls.widgets.value.single { it.name == name }

    @Test fun aSavedPageIsAWidgetWithItsWindow() {
        vm.has("w/tv.html", "<p>tv</p>")
        val told = commands.run("widget.save", "name" to "tv", "path" to "w/tv.html", "from" to "19:00", "to" to "23:00", "side" to "Right", "size" to "full",
            "words" to JSONArray(listOf("番組表")))
        assertEquals("tv 9 right 19:00-23:00 daily", "${told["saved"]} ${told["bytes"]} ${told["side"]} ${told["window"]}")
        assertEquals(false, told["shown_in_call"])
        assertTrue(widgetNow("tv").let { it.right && it.full && it.html && !it.bundle && it.words == listOf("番組表") })
        assertEquals("tv", at("20:00"))
        assertNull("not in a call", shown)
        assertTrue(dir.list()!!.none { it.startsWith(".") })
    }

    @Test fun anUpdateKeepsTheWordsAndTheAnswersOfTheOwner() {
        vm.has("w/a.html", "<p>new</p>")
        fun save() = commands.run("widget.save", "name" to "weather", "path" to "w/a.html", "hosts" to JSONArray(listOf("api.example.com")))
        assertTrue(save().getJSONObject("hosts").getString("note").contains("asked"))
        WidgetControls.decideHosts("weather", listOf("api.example.com"), true)
        assertFalse("answered before", save().getJSONObject("hosts").has("note"))
        assertEquals(listOf("天気"), widgetNow("weather").words)
        assertEquals("<p>new</p>", File(dir, "weather.html").readText())
        // Words given are the words; none given on purpose too.
        commands.run("widget.save", "name" to "weather", "path" to "w/a.html", "words" to JSONArray())
        assertEquals(emptyList<String>(), widgetNow("weather").words)
    }

    @Test fun aWidgetMadeInAConversationShowsThere() {
        WidgetControls.inCall = { true }
        vm.has("w/a.html", "<p>new</p>")
        assertEquals(true, commands.run("widget.save", "name" to "weather", "path" to "w/a.html")["shown_in_call"])
        assertEquals("weather", shown?.name)
    }

    @Test fun aZipTakesThePlaceOfAPageAndGetsNewData() {
        vm.has("w/a.zip", zip("board/index.html" to "<p>board</p>", "board/data.json" to "[1]"))
        assertEquals("zip 2", commands.run("widget.save", "name" to "weather", "path" to "w/a.zip").let { "${it["kind"]} ${it["files"]}" })
        assertFalse(File(dir, "weather.html").exists())
        assertTrue(widgetNow("weather").bundle)
        assertEquals(listOf("天気"), widgetNow("weather").words)

        val data = File(dir, "weather/${WidgetStore.DATA_FILE}")
        vm.has("w/d.json", " {\"now\":2}")
        assertEquals("weather/data.json", commands.run("widget.save_data", "name" to "weather", "path" to "w/d.json").getString("saved"))
        assertEquals(" {\"now\":2}", data.readText())
        vm.has("w/d.json", "[2,")
        assertRefused("invalid_json") { commands.run("widget.save_data", "name" to "weather", "path" to "w/d.json") }
        vm.has("w/d.json", "[3]")
        vm.meanwhile = { paired = false }
        assertRefused("unpaired") { commands.run("widget.save_data", "name" to "weather", "path" to "w/d.json") }
        assertEquals(" {\"now\":2}", data.readText())
        assertTrue(dir.list()!!.none { it.startsWith(".") })
    }

    @Test fun whatIsNoWidgetLeavesTheOneThereWas() {
        val before = File(dir, "weather.html").readText()
        vm.has("w/a.zip", zip("page.html" to "no index"))
        assertRefused("no_index") { commands.run("widget.save", "name" to "weather", "path" to "w/a.zip") }
        vm.has("w/a.png", "no picture")
        media.size = null
        assertRefused("not_image") { commands.run("widget.save", "name" to "weather", "path" to "w/a.png") }
        vm.has("w/a.html", "theirs")
        vm.meanwhile = { paired = false }
        assertRefused("unpaired") { commands.run("widget.save", "name" to "weather", "path" to "w/a.html") }
        assertEquals(before, File(dir, "weather.html").readText())
        assertTrue(dir.list()!!.none { it.startsWith(".") })
    }

    @Test fun whenThereIsNoPlaceForANewOneThoseThereStillTakeUpdates() {
        for (n in 4..12) widget("more$n", n * 1_000L)
        WidgetControls.attachDirForTest(dir)
        vm.has("w/a.html", "<p>new</p>")
        assertRefused("full") { commands.run("widget.save", "name" to "another", "path" to "w/a.html") }
        commands.run("widget.save", "name" to "weather", "path" to "w/a.html")
        assertEquals("<p>new</p>", File(dir, "weather.html").readText())
        commands.run("widget.remove", "name" to "night")
        commands.run("widget.save", "name" to "another", "path" to "w/a.html")
        assertEquals(12, names.size)
    }

    @Test fun aPictureOfAnotherShapeIsTakenWithANote() {
        vm.has("w/a.png", "a picture")
        media.size = 100 to 100
        val told = commands.run("widget.save", "name" to "photo", "path" to "w/a.png")
        assertTrue(told.getString("note").contains("cropped"))
        assertFalse(widgetNow("photo").html)
    }
}
