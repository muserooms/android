package io.github.muserooms.ui

import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.room.RoomGuide
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage
import java.io.File

/**
 * Which layers the screen shows for the state [st], from the room at the bottom to the settings on top.
 *
 * [callOpen]: the conversation has come into view. [stageChanged]: the last plan had another stage.
 * [settingsOpen], [pageOpen]: the owner has the settings, or a page in the browser, open. [callAsked]: a card
 * asks whether to call someone. [sleepLoop] is Muse's own sleeping clip if it left one; the VM cannot make one while it sleeps.
 */
internal class ScreenPlan(
    st: MuseRoomsUiState,
    callOpen: Boolean,
    stageChanged: Boolean = false,
    settingsOpen: Boolean = false,
    pageOpen: Boolean = false,
    callAsked: Boolean = false,
    sleepLoop: () -> File? = { null },
) {
    val stage = st.effectiveStage
    /** The conversation with Muse is in view. */
    val conversation = stage == ScreenStage.CALL && callOpen
    /** A conversation without video: its window has the right side. */
    val captions = conversation && !st.talkHasVideo
    val suspended = stage == ScreenStage.STANDBY && st.suspendedVmId != null
    /** At rest, with the room dimmed. */
    val resting = stage == ScreenStage.STANDBY && st.resting && !suspended
    /** The panel's brightness goes down. */
    val low = stage == ScreenStage.STANDBY && st.resting
    /** The clock and the cards: on the home screen, and while a call has not come into view yet. */
    val home = (stage == ScreenStage.STANDBY || (stage == ScreenStage.CALL && !callOpen && !(st.talkHasVideo && callAsked))) && !suspended && !resting
    val setup = stage == ScreenStage.SETUP
    val sleepClip: File? = if (suspended || resting) sleepLoop() else null
    /** Live H.264 and avatar clips share the hardware decoder, so the room steps aside for live video. */
    val liveVideo = stage == ScreenStage.CALL && st.talkHasVideo
    /** Muse's live video is on the screen: also beside the card that asks whether to call someone. */
    val videoInView = liveVideo && (callOpen || callAsked)
    val room = !setup && (!suspended || sleepClip != null)
    /** muse.ai covers everything but the call edge; the room pauses underneath. */
    val page = pageOpen && room
    /** The settings stay open, unless a conversation has just begun: it takes them away. */
    val settings = settingsOpen && !(stageChanged && stage == ScreenStage.CALL)
    /** The room moves. Settings cover the whole screen; the scene need not decode underneath. */
    val roomPlays = room && !liveVideo && !page && !settings
    /** Muse's mark; a widget beside a conversation hides it as well. */
    val mark = !setup && !page
    /** The button that ends the conversation; a call's card has its own. */
    val canHangUp = stage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE && !st.museCalling && !st.phoneHeld && !callAsked
}

/** The phone's notices show on the home screen, out of the way of a drag, the talk card and a call; in a conversation with Muse too, over its side of the screen. */
internal fun noticesAllowed(stage: ScreenStage, homeBusy: Boolean, settingsOpen: Boolean, pageOpen: Boolean): Boolean =
    ((stage == ScreenStage.STANDBY && !homeBusy) || stage == ScreenStage.CALL) && !settingsOpen && !pageOpen

/**
 * Which way the panorama slides so Muse stands clear of what is on screen: left of the captions in a
 * call, right of a widget on the home screen. RoomGuide.brief tells Muse these zones.
 */
internal enum class MuseStand {
    MIDDLE,
    /** In the middle of the left pane, beside the window of a call or the talk card. */
    BESIDE_CARD,
    BESIDE_LEFT_WIDGET, BESIDE_RIGHT_WIDGET;

    companion object {
        /**
         * [card]: the talk card or a call's card is up. [widgetRight]: the side of the widget, null for none.
         * [noticesRight]: the side of the phone's notices, null for none.
         */
        fun of(plan: ScreenPlan, card: Boolean, widgetRight: Boolean?, noticesRight: Boolean?): MuseStand = when {
            plan.resting -> MIDDLE
            plan.captions || (card && !plan.conversation) -> BESIDE_CARD
            // Notices over an empty column: Muse makes room as for a widget.
            else -> when (widgetRight ?: noticesRight) {
                null -> MIDDLE
                true -> BESIDE_RIGHT_WIDGET
                false -> BESIDE_LEFT_WIDGET
            }
        }
    }
}

/**
 * No room yet: on the home screen with nothing beside it, Muse stands in the middle, and
 * so does the ring while Muse's avatar is still on its way.
 */
internal fun museAlone(plan: ScreenPlan, st: MuseRoomsUiState, hasScene: Boolean, widgetUp: Boolean): Boolean =
    !hasScene && !plan.setup && !plan.suspended && !widgetUp &&
        st.errorSeverity == ErrorSeverity.NONE && (st.avatarAssets.hasAnyMedia || st.avatarLoading)

/** The avatar's clip for where the call stands. */
internal fun avatarClip(phase: CallPhase, assets: AvatarAssets): File? = when (phase) {
    CallPhase.CONNECTING, CallPhase.WAKING_VM -> assets.wakingClip ?: assets.idleClip
    CallPhase.THINKING -> assets.workingClip ?: assets.idleClip
    else -> assets.idleClip
}
