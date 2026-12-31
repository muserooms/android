package io.github.muserooms.ui.rest

/** What an Echo Show nobody touches does next, looked at once a second. */
internal object IdleScreen {
    enum class Step {
        NONE,
        /** The browser goes. */
        CLOSE_PAGE,
        /** The settings, the passcode pad and open questions go: they would stay open for whoever comes by. */
        CLOSE_COVERS,
        /** Muse goes to sleep, but still hears its name. */
        REST,
    }

    /** A page or a cover closes after this at the latest, also with resting turned off. */
    const val CLOSE_MS = 15 * 60_000L

    /**
     * [idleMs]: untouched for so long. [restMs]: when the owner lets it rest, or null for never.
     * [playing]: the open page plays something, so someone is watching without touching it. What lies over the page closes all the same.
     */
    fun step(idleMs: Long, restMs: Long?, page: Boolean, playing: Boolean, covered: Boolean): Step = when {
        covered && idleMs >= minOf(restMs ?: CLOSE_MS, CLOSE_MS) -> Step.CLOSE_COVERS
        page && playing -> Step.NONE
        page && idleMs >= CLOSE_MS -> Step.CLOSE_PAGE
        restMs != null && idleMs >= restMs -> Step.REST
        else -> Step.NONE
    }
}
