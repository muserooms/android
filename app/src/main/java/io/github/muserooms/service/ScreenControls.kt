package io.github.muserooms.service

import android.view.Surface
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.link.PairingControls
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.room.RoomControls
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.pictures.conversationPictures
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.wake.WakeControls
import io.github.muserooms.widget.WidgetControls
import kotlinx.coroutines.flow.StateFlow

/**
 * What the screens show and what they can ask of the features. A part of the screen takes only the
 * controls it uses, so it can be tried without the app running; only the settings use nearly all.
 */
internal class ScreenControls(
    val state: StateFlow<MuseRoomsUiState>,
    val talk: TalkControls,
    val phone: PhoneControls,
    val pairing: PairingControls,
    val wake: WakeControls,
    val pictures: ChatPictures,
    val volume: CallVolume,
    val notices: PhoneNotices,
    val music: MusicPlayer,
    val widgets: WidgetControls,
    val scheduled: NoticeControls,
    val sensors: Sensors,
    val quickActions: QuickActions,
    val updater: AppUpdater,
    val pages: SpaceControls,
    val scene: RoomControls,
    val readGate: MuseReadGate,
    val ownerAsk: OwnerAsk,
    /** Installs a newer version of the app. */
    val updateApp: () -> Unit,
)

/** The controls of the running app. */
internal fun runtimeControls() =
    ScreenControls(MuseRoomsRuntime.state, RuntimeTalk, RuntimePhone, RuntimePairing, RuntimeWake, conversationPictures, MuseRoomsRuntime.volume, MuseRoomsRuntime.phoneNotices,
        MuseRoomsRuntime.music, MuseRoomsRuntime.widgets, MuseRoomsRuntime.scheduled, MuseRoomsRuntime.sensors, MuseRoomsRuntime.quickActions, MuseRoomsRuntime.updater, MuseRoomsRuntime.pages, MuseRoomsRuntime.scene, MuseRoomsRuntime.readGate, MuseRoomsRuntime.ownerAsk, MuseRoomsRuntime::updateAppAsync)

private object RuntimeTalk : TalkControls {
    override fun start() = MuseRoomsRuntime.startVoiceCall()
    override fun hangUp() = MuseRoomsRuntime.hangupCall()
    override fun answerMuse() = MuseRoomsRuntime.answerMuseCall()
    override fun declineMuse() = MuseRoomsRuntime.declineMuseCall()
    override fun closeFailure() = MuseRoomsRuntime.closeCallFailure()
    override fun showVideoOn(surface: Surface?) = MuseRoomsRuntime.attachVideoSurface(surface)
    override fun toggleVideo() = MuseRoomsRuntime.toggleVideoCallMode()
    override fun setSilenceLength(length: Int) = MuseRoomsRuntime.setSilenceLength(length)
    override suspend fun changeChat(owner: String, name: String, action: ChatAction) {
        MuseRoomsRuntime.changeChat(owner, name, action)
    }
    override suspend fun dropGoneChats() { MuseRoomsRuntime.dropGoneChats() }
}

private object RuntimePhone : PhoneControls {
    override val line get() = MuseRoomsRuntime.askedPhone.line
    override val callOut get() = MuseRoomsRuntime.askedPhone.callOut
    override val address get() = MuseRoomsRuntime.askedPhone.address
    override fun bonded() = MuseRoomsRuntime.bondedPhones()
    override fun choose(phone: BondedPhone) { MuseRoomsRuntime.setPhone(phone) }
    override fun setRequired(on: Boolean) { MuseRoomsRuntime.setPhoneRequired(on) }
    override fun setAutoConnect(on: Boolean) { MuseRoomsRuntime.setPhoneAutoConnect(on) }
    override fun canReach() = MuseRoomsRuntime.canReachPhone()
    override val recorded get() = MuseRoomsRuntime.askedPhone.recorded
    override fun setRecordCalls(on: Boolean) { MuseRoomsRuntime.setRecordCalls(on) }
    override fun talkToMuse() { MuseRoomsRuntime.talkInPhoneCall() }
}

private object RuntimePairing : PairingControls {
    override fun setToken(raw: String) = MuseRoomsRuntime.setSdkToken(raw)
    override fun openSetupStep(step: Int?) { MuseRoomsRuntime.openSetupStep(step) }
    override fun start(force: Boolean) { MuseRoomsRuntime.startBlePairing(force = force) }
    override fun stop() { MuseRoomsRuntime.stopBlePairing() }
}

private object RuntimeWake : WakeControls {
    override val word get() = MuseRoomsRuntime.wakeWords.state
    override val enrollment get() = MuseRoomsRuntime.voiceRecorder.enrollment
    override fun setSensitivity(next: WakeSensitivity) { MuseRoomsRuntime.setWakeSensitivity(next) }
    override fun useOwn(own: Boolean) { MuseRoomsRuntime.useOwnWakeWord(own) }
}
