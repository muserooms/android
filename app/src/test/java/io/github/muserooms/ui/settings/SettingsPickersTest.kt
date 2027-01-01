package io.github.muserooms.ui.settings

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.RadioButton
import android.widget.ScrollView
import io.github.muserooms.FakeControls
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.command.noSensors
import io.github.muserooms.command.noWidgets
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.room.RoomControls
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import io.github.muserooms.update.noUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsPickersTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val app = FakeControls(homeState.copy(chats = ChatTargets("台所", mapOf("台所" to "a", "書斎" to "b"))))
    private var paired = listOf(BondedPhone("AA:BB:CC:DD:EE:01", "Test phone"))
    /** Chats Muse no longer has. */
    private var gone = emptySet<String>()

    private val talk = object : TalkControls by app {
        override suspend fun dropGoneChats() { app.state.value = app.state.value.run { copy(chats = chats?.without(gone)) } }
    }
    private val phone = object : PhoneControls by app {
        override fun bonded() = paired
        override fun choose(phone: BondedPhone) { app.asked += "phone ${phone.name}" }
    }
    private val updater = noUpdates()
    private val pickers = SettingsPickers(screen.activity, scope, ScreenControls(app.state, talk, phone, app, app, ChatPictures(), CallVolume({ null }), PhoneNotices({ null }) { null }, FakePlayer(phone = false), noWidgets(), NoticeControls(), noSensors(), QuickActions(), updater, SpaceControls(), RoomControls(), MuseReadGate(), OwnerAsk()) {}, MuseCards(screen.activity, screen.geo.scale) {})

    @After
    fun done() = scope.cancel()

    private fun all(v: View = screen.dialog!!): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } }).orEmpty()
    private inline fun <reified T : View> find(): T = all().filterIsInstance<T>().first()
    private fun rows() = all().filterIsInstance<RadioButton>()
    private fun list() = rows().map { it.text.toString() }
    /** The one in use, by its place. */
    private fun marked() = rows().indices.single { rows()[it].isChecked }
    private fun pick(index: Int) { rows()[index].performClick(); screen.settle() }

    @Test
    fun `the chats are listed with the one in use marked, and another is chosen`() {
        pickers.showChat(); screen.settle()
        assertEquals(listOf("メイン", "台所", "書斎"), list())
        assertEquals(1, marked())
        screen.dialog!!.looksLike("pick-chat")
        pick(2)
        assertEquals(listOf("${ChatAction.SELECT} 書斎"), app.asked)
        assertFalse(pickers.isShowing)
    }

    @Test
    fun `a chat deleted in Muse goes off the open list`() {
        gone = setOf("台所")
        pickers.showChat(); screen.settle()
        assertTrue(pickers.isShowing)
        assertEquals(listOf("メイン", "書斎"), list())
        assertEquals("the main one is in use", 0, marked())
    }

    @Test
    fun `a new chat is made with its name and used at once`() {
        pickers.showChat(); screen.settle()
        screen.tap("＋ 新規作成")
        find<EditText>().setText("寝室")
        screen.dialog!!.looksLike("new-chat")
        screen.tap("作成して切り替え")
        assertEquals(listOf("${ChatAction.CREATE_AND_SELECT} 寝室"), app.asked)
    }

    /** The switch waits for a phone: it goes on only once there is one. */
    @Test
    fun `without a learned word there is only the usual one`() {
        pickers.showWakeWord(); screen.settle()
        assertEquals(listOf("「Hey Muse」"), list())
        assertEquals(0, marked())
        pick(0)
        assertEquals(listOf("own word false"), app.asked)
    }

    @Test
    fun `picking a phone for the switch turns the switch on`() {
        pickers.showPhone(turnOn = false); screen.settle()
        pick(0)
        assertEquals(listOf("phone Test phone"), app.asked)
        pickers.showPhone(turnOn = true); screen.settle()
        pick(0)
        assertEquals(listOf("phone Test phone", "phone Test phone", "phone required true"), app.asked)
    }

    @Test
    fun `without a paired phone it tells where to pair one`() {
        paired = emptyList()
        pickers.showPhone(turnOn = true); screen.settle()
        assertTrue(screen.texts().toString(), "Bluetoothの設定でペアリングした端末が、ここに表示されます。" in screen.texts())
        screen.dialog!!.looksLike("pick-phone-none")
    }

    @Test
    fun `the updates' hour and whether they come by themselves are chosen`() {
        var told = 0
        updater.setAutoHour(14)
        pickers.showAutoUpdate { told++ }; screen.settle()
        assertEquals(24, rows().size)
        assertTrue("the hour in use is in view", find<ScrollView>().scrollY > 0)
        screen.dialog!!.looksLike("pick-hour")
        pick(5)
        assertEquals(5, updater.autoHour.value)
        pickers.showAutoRepeat { told++ }; screen.settle()
        pick(0)
        assertFalse(updater.autoOn.value)
        pickers.showAutoRepeat { told++ }; screen.settle()
        pick(1)
        assertTrue(updater.autoOn.value)
        assertEquals(3, told)
    }
}
