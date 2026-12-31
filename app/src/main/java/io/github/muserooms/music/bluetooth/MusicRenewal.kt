package io.github.muserooms.music.bluetooth

import io.github.muserooms.base.MainSteps

/**
 * When the phone's music is connected anew ([MusicLink]): once the phone's word on its playing is stuck at an old one.
 * All on the main thread, except [now] and [play].
 *
 * [onPhone]: a phone call is on. [streaming]: the music sounds, or null when that cannot be told. [again] has the
 * music looked at anew.
 */
internal class MusicRenewal(
    private val later: MainSteps,
    private val link: () -> Link?,
    private val onPhone: () -> Boolean,
    private val streaming: () -> Boolean?,
    private val again: () -> Unit,
) {
    interface Link {
        /** Not over and over, should it not help. */
        val ready: Boolean
        /** Runs [then] when the music is connected again, or cannot be. */
        fun renew(then: () -> Unit)
    }

    /** The phone says that it plays while no sound comes: its word is an old one. */
    private var stuck = false
    private var stuckAt = 0L
    private val renew = Runnable { renew() }

    /** [stuckNow]: the word is an old one at [now]; the phone gave it at [saidAt]. */
    fun follow(stuckNow: Boolean, saidAt: Long, now: Long) {
        if (stuckNow && !stuck) { later.cancel(renew); later.after(RENEW_AFTER_MS, renew) }
        // Playing on does not mend it; a new word does.
        if (stuckNow || saidAt > stuckAt) stuck = stuckNow
        if (stuckNow) stuckAt = now
    }

    /** Whatever the phone's word. */
    fun now() = later.post { link()?.renew(again) }

    /** Runs [then], which plays the music, after a new connection when the phone's word is stuck. */
    fun play(then: () -> Unit) = later.post { val l = link(); if (stuck && l != null) l.renew(then) else then() }

    /** Only in silence, which it does not break, and after a call, not during it. */
    private fun renew() {
        if (!stuck) return
        if (onPhone()) { later.after(RENEW_AFTER_MS, renew); return }
        link()?.takeIf { it.ready && streaming() == false }?.renew(again)
    }

    private companion object {
        /** The phone may only be late with its word. */
        const val RENEW_AFTER_MS = 3_000L
    }
}
