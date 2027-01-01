package io.github.muserooms.update

/** The app keeps GitHub's last answer for a minute; a test that needs it to ask anew forgets it. */
internal fun forgetLastCheck() {
    val releases = AppUpdater::class.java.getDeclaredField("releases").apply { isAccessible = true }.get(null)
    UpdateCheck::class.java.getDeclaredField("lastAnswer").apply { isAccessible = true }.set(releases, null)
}
