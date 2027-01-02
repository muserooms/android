package io.github.muserooms.link

import android.content.Context
import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.ble.AndroidBlePairingServer
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The time in which the Muse app on a phone can pair with this device, over BLE. */
internal class PairingWindow(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val texts: AppTexts,
    private val radio: Radio,
    private val owner: Owner,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** Makes the servers that a phone pairs with; each is for one window. */
    interface Radio {
        /** The app has started, so there can be one. */
        val ready: Boolean
        fun newServer(events: Events): Server
    }

    interface Server {
        /** Advertises for [timeoutSec] and returns the name shown on the phone. Throws when it cannot. */
        fun start(timeoutSec: Int, force: Boolean): String
        fun stop()
    }

    /** What a server tells. */
    interface Events {
        fun status(message: String)
        /** The new pairing is saved; the phone is still on. */
        fun committed()
        fun paired(ownerKey: String)
        /** The server closed by itself (its time is over, it failed, it is done) or was stopped. */
        fun closed(reason: String)
    }

    /** Who takes over a new pairing. */
    interface Owner {
        fun committed()
        fun paired(ownerKey: String)
    }

    private val words = PairingWords(texts)
    private var server: Server? = null
    private var countdown: Job? = null

    private val events = object : Events {
        override fun status(message: String) { _state.update { it.copy(pairingStatusText = words.of(message)) } }
        override fun committed() = owner.committed()
        override fun paired(ownerKey: String) = owner.paired(ownerKey)
        override fun closed(reason: String) = onClosed(reason)
    }

    /** Opens it anew. [force]: also while this device is paired; that pairing stays until the new one is made. */
    fun open(timeoutSec: Int, force: Boolean) {
        if (!radio.ready) return
        stop()

        val server = radio.newServer(events)
        try {
            val bleName = server.start(timeoutSec, force)
            this.server = server
            _state.update {
                it.copy(
                    bleName = bleName,
                    pairingWindowOpen = true,
                    pairingRemainingSec = timeoutSec,
                    pairingStatusText = texts.get(R.string.ble_starting, "Starting BLE advertising…"),
                )
            }
            countdown?.cancel()
            countdown = scope.launch {
                var rem = timeoutSec
                while (rem > 0 && isActive && _state.value.pairingWindowOpen) {
                    pause(1000L)
                    rem -= 1
                    _state.update { s -> if (s.pairingWindowOpen) s.copy(pairingRemainingSec = rem) else s }
                }
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    pairingWindowOpen = false,
                    pairingStatusText = texts.format(R.string.ble_start_error, "BLE start error: %1\$s", e.message?.let(words::of) ?: e.javaClass.simpleName),
                )
            }
        }
    }

    private fun onClosed(reason: String) {
        countdown?.cancel()
        _state.update {
            it.copy(
                pairingWindowOpen = false,
                pairingRemainingSec = 0,
                pairingStatusText = if (reason.isNotEmpty()) words.of(reason) else it.pairingStatusText,
            )
        }
    }

    fun stop() {
        countdown?.cancel()
        server?.stop()
        server = null
        _state.update { it.copy(pairingWindowOpen = false, pairingRemainingSec = 0) }
    }
}

/** The SDK's pairing server on this device's Bluetooth. */
internal class BlePairingRadio(
    private val context: () -> Context?,
    private val store: () -> GadgetStateStore?,
) : PairingWindow.Radio {
    override val ready get() = context() != null && store() != null

    override fun newServer(events: PairingWindow.Events): PairingWindow.Server {
        val server = AndroidBlePairingServer(
            context = checkNotNull(context()),
            store = checkNotNull(store()),
            onStatusUpdate = events::status,
            onProvisionCommitted = events::committed,
            onPairedSuccess = { saved -> events.paired(saved.pairingId) },
            onClosed = events::closed,
        )
        return object : PairingWindow.Server {
            override fun start(timeoutSec: Int, force: Boolean) = server.start(timeoutSec, force = force).bleName
            override fun stop() = server.stop()
        }
    }
}
