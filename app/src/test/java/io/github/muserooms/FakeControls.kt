package io.github.muserooms

import android.view.Surface
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.command.noSensors
import io.github.muserooms.command.noWidgets
import io.github.muserooms.link.PairingControls
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.phone.CallLine
import io.github.muserooms.phone.CallOut
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.room.RoomControls
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.update.noUpdates
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeControls
import io.github.muserooms.wake.WakeWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** The features as the screens see them: shows [state], and keeps what was asked in [asked]. */
internal class FakeControls(start: MuseRoomsUiState) : TalkControls, PhoneControls, PairingControls, WakeControls {
    val state = MutableStateFlow(start)
    val asked = mutableListOf<String>()
    val all = ScreenControls(state, this, this, this, this, ChatPictures(), CallVolume({ null }), PhoneNotices({ null }) { null }, FakePlayer(phone = false), noWidgets(), NoticeControls(), noSensors(), QuickActions(), noUpdates(), SpaceControls(), RoomControls(), MuseReadGate(), OwnerAsk()) { asked += "update" }

    override fun start(): Boolean { asked += "talk"; return true }
    override fun hangUp() { asked += "hang up" }
    override fun answerMuse() { asked += "answer Muse" }
    override fun declineMuse() { asked += "decline Muse" }
    override fun closeFailure() { asked += "close failure" }
    override fun showVideoOn(surface: Surface?) = Unit
    override fun toggleVideo() { asked += "video"; state.value = state.value.copy(videoCallEnabled = !state.value.videoCallEnabled) }
    override fun setSilenceLength(length: Int) { asked += "silence $length" }
    override suspend fun changeChat(owner: String, name: String, action: ChatAction) { asked += "$action $name" }
    override suspend fun dropGoneChats() = Unit

    override var line: CallLine? = null
    override val callOut = CallOut(CoroutineScope(Dispatchers.Default))
    override val recorded = null
    override val address: String? = null
    override fun bonded() = emptyList<BondedPhone>()
    override fun choose(phone: BondedPhone) = Unit
    override fun setRequired(on: Boolean) { asked += "phone required $on" }
    override fun setAutoConnect(on: Boolean) { asked += "phone by itself $on" }
    override fun canReach() = true
    override fun setRecordCalls(on: Boolean) { asked += "record $on" }
    override fun talkToMuse() { asked += "talk in the call" }

    override fun setToken(raw: String) = Result.success(Unit)
    override fun openSetupStep(step: Int?) { asked += "setup $step" }
    override fun start(force: Boolean) { asked += "pair" }
    override fun stop() { asked += "stop pairing" }

    override val word = MutableStateFlow(WakeWords.State())
    override val enrollment = VoiceRecorder({ null }, EarconPlayer { 1f }).enrollment
    override fun setSensitivity(next: WakeSensitivity) { asked += "sensitivity $next" }
    override fun useOwn(own: Boolean) { asked += "own word $own" }
}
