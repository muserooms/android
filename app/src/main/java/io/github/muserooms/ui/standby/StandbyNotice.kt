package io.github.muserooms.ui.standby

import io.github.muserooms.R
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem

/** What the notice line can tell of, besides the state of the app. */
internal data class NoticeFacts(
    /** Muse has been out of reach for a good while ([LinkOutage]). */
    val outage: Boolean = false,
    /** Right after pairing: Muse's avatar is on its way. */
    val avatarWaited: Boolean = false,
    /** Muse has no room yet and stands in the middle. */
    val roomless: Boolean = false,
    /** The talk card is up; its hint is where the line would be. */
    val talkCard: Boolean = false,
    /** The call card is up, with a call or the question whether to make one. */
    val callCard: Boolean = false,
    /** The owner's own wake word cannot be read. */
    val wakeUnreadable: Boolean = false,
    /** The track playing, or empty. */
    val track: String = "",
    /** The words for a newer version, or empty. */
    val update: String = "",
)

/** The line at the bottom of the home screen: tapping Muse starts a call, so it only shows when something needs attention. */
internal data class StandbyNotice(
    val kind: Kind,
    /** Empty when there is nothing to say. */
    val text: String,
    /** White on dark glass; else dark on white, to be noticed. */
    val calm: Boolean,
    val icon: Icon?,
    val tap: Tap,
    /** A long press opens the Wi-Fi settings. */
    val wifiOnHold: Boolean,
) {
    enum class Kind { NONE, PAIR_AGAIN, OUTAGE, AVATAR_ON_ITS_WAY, NO_ROOM, PHONE_AWAY, WAKE_WORD, TAP_TO_TALK, TRACK, UPDATE }
    enum class Icon { TRACK, UPDATE, MIC }
    enum class Tap { PLAYER, UPDATE, WAKE_WORD, PAIR_AGAIN, RECONNECT, TALK, MIC_HINT }

    /**
     * Only a real notice keeps the widgets away; the track name (also while it fades out) and a
     * newer version or an unreadable wake word, which may wait for days, do not.
     * The room hint and the avatar loading line are only hints: the owner can still look around.
     */
    val real: Boolean get() = when (kind) {
        Kind.NONE, Kind.TRACK, Kind.UPDATE, Kind.WAKE_WORD, Kind.NO_ROOM, Kind.AVATAR_ON_ITS_WAY -> false
        Kind.PAIR_AGAIN, Kind.OUTAGE, Kind.PHONE_AWAY, Kind.TAP_TO_TALK -> true
    }

    companion object {
        fun of(st: MuseRoomsUiState, facts: NoticeFacts, string: (Int) -> String): StandbyNotice {
            val blocked = st.hardwareMicMuted && st.errorSeverity == ErrorSeverity.NONE
            val hasAvatar = st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia
            val phoneAway = st.phoneRequired && st.phoneName.isNotEmpty() && !st.phoneConnected
            val kind = kindOf(st, facts, hasAvatar, phoneAway)
            val quiet = kind == Kind.TRACK || kind == Kind.UPDATE || kind == Kind.WAKE_WORD
            return StandbyNotice(
                kind,
                text = when (kind) {
                    Kind.NONE -> ""
                    Kind.PAIR_AGAIN -> st.errorMessage.ifEmpty { string(R.string.standby_action_repair) }
                    Kind.OUTAGE -> string(when {
                        st.problem?.kind == Problem.Kind.NO_WIFI -> R.string.standby_no_wifi
                        // The server may refuse to wake the VM for a device; opening Muse elsewhere does it.
                        st.vmUnreachable -> R.string.standby_open_muse
                        else -> R.string.standby_no_link
                    })
                    Kind.AVATAR_ON_ITS_WAY -> string(R.string.standby_avatar_loading)
                    Kind.NO_ROOM -> string(R.string.standby_room_hint)
                    Kind.PHONE_AWAY -> string(R.string.standby_phone_away)
                    Kind.WAKE_WORD -> string(R.string.standby_wake_unreadable)
                    Kind.TAP_TO_TALK -> string(R.string.standby_action_tap_to_talk)
                    Kind.TRACK -> facts.track
                    Kind.UPDATE -> facts.update
                },
                calm = blocked || phoneAway || facts.roomless || facts.avatarWaited || quiet,
                icon = when {
                    kind == Kind.TRACK -> Icon.TRACK
                    kind == Kind.UPDATE -> Icon.UPDATE
                    // A tap connects again; it does not talk.
                    kind == Kind.WAKE_WORD || kind == Kind.OUTAGE -> null
                    !hasAvatar && !facts.avatarWaited && st.errorSeverity == ErrorSeverity.NONE && !blocked && !phoneAway -> Icon.MIC
                    else -> null
                },
                tap = when {
                    kind == Kind.TRACK -> Tap.PLAYER
                    kind == Kind.UPDATE -> Tap.UPDATE
                    kind == Kind.WAKE_WORD -> Tap.WAKE_WORD
                    st.errorSeverity == ErrorSeverity.AUTH_REQUIRED -> Tap.PAIR_AGAIN
                    facts.outage || st.errorSeverity == ErrorSeverity.NETWORK_WARNING -> Tap.RECONNECT
                    // Refused while the device is away; the refusal flashes the edge red.
                    phoneAway || !blocked -> Tap.TALK
                    else -> Tap.MIC_HINT
                },
                wifiOnHold = st.errorSeverity == ErrorSeverity.NETWORK_WARNING,
            )
        }

        private fun kindOf(st: MuseRoomsUiState, facts: NoticeFacts, hasAvatar: Boolean, phoneAway: Boolean): Kind = when {
            // A call, of the phone or of Muse, has the whole screen (RingCard); the line waits.
            st.callFace != null || st.museCalling || facts.callCard -> Kind.NONE
            st.errorSeverity == ErrorSeverity.AUTH_REQUIRED -> Kind.PAIR_AGAIN
            // The device sends a pending call end again on its own; no button for that.
            // It reconnects by itself (at once when Wi-Fi returns); the grey mark says it is offline.
            // Words only when Wi-Fi has stayed away a good while.
            facts.outage -> Kind.OUTAGE
            // A link problem makes hasAvatar false; tapping would only reconnect, so say nothing yet.
            st.errorSeverity != ErrorSeverity.NONE -> Kind.NONE
            // Both hints step aside for the talk card.
            facts.avatarWaited && !facts.talkCard -> Kind.AVATAR_ON_ITS_WAY
            // How to get a room, in place of the other notices.
            facts.roomless && !facts.talkCard -> Kind.NO_ROOM
            phoneAway -> Kind.PHONE_AWAY
            facts.wakeUnreadable && !facts.talkCard -> Kind.WAKE_WORD
            !hasAvatar && !facts.talkCard -> Kind.TAP_TO_TALK
            // The last three would lie over the talk card's hint; they come back when it goes.
            facts.talkCard -> Kind.NONE
            // The track playing comes first; a newer version waits behind it.
            facts.track.isNotEmpty() -> Kind.TRACK
            facts.update.isNotEmpty() -> Kind.UPDATE
            else -> Kind.NONE
        }
    }
}
