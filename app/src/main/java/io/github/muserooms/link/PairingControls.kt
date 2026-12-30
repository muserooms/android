package io.github.muserooms.link

/** What the setup and the settings ask of the pairing. */
internal interface PairingControls {
    fun setToken(raw: String): Result<Unit>
    /** Opens the setup at [step]; null closes it. */
    fun openSetupStep(step: Int?)
    /** Lets the Muse app on a phone pair with this device. [force]: also when it is paired already. */
    fun start(force: Boolean)
    fun stop()
}
