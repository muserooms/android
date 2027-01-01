package io.github.muserooms.link

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.os.Looper
import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.ble.AndroidBlePairingServer
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.MuseRoomsUiState
import java.io.DataInputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** While a phone pairs the screen speaks the language of the app, whatever the SDK says. */
@RunWith(RobolectricTestRunner::class)
class PairingWordsTest {
    @get:Rule val disk = TemporaryFolder()
    private val app = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val words = PairingWords(AppTexts { app })
    private val japanese = Regex("[ぁ-んァ-ヶ一-龠]")

    @After fun done() = scope.cancel()

    private val state = MutableStateFlow(MuseRoomsUiState())
    private fun told() = state.value.pairingStatusText

    private fun window(newServer: (PairingWindow.Events) -> PairingWindow.Server) = PairingWindow(scope, state, AppTexts { app }, object : PairingWindow.Radio {
        override val ready = true
        override fun newServer(events: PairingWindow.Events) = newServer(events)
    }, object : PairingWindow.Owner {
        override fun committed() = Unit
        override fun paired(ownerKey: String) = Unit
    }, { awaitCancellation() })

    private fun speak(language: String) = RuntimeEnvironment.setQualifiers("+$language")

    /** The SDK's own server, with a phone that comes near and does nothing more. */
    @Test fun aPairingInEnglishTellsNothingInJapanese() {
        speak("en-rUS")
        val adapter = app.getSystemService(BluetoothManager::class.java).adapter
        shadowOf(adapter).setEnabled(true)
        val store = GadgetStateStore(disk.root).apply { saveSdkToken("mgst_" + "A".repeat(43)) }
        val radio = BlePairingRadio({ app }, { store })
        lateinit var server: PairingWindow.Server
        val window = window { events -> radio.newServer(events).also { server = it } }

        window.open(5, force = false)
        val phone = shadowOf(server.part<AndroidBlePairingServer>().part<BluetoothGattServer>()).gattServerCallback
        phone.onServiceAdded(BluetoothGatt.GATT_SUCCESS, BluetoothGattService(UUID.randomUUID(), BluetoothGattService.SERVICE_TYPE_PRIMARY))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Ready to pair. Add this device in the Muse app on your phone.", told())
        phone.onConnectionStateChange(adapter.getRemoteDevice("02:00:00:00:00:01"), 0, BluetoothProfile.STATE_CONNECTED)
        assertEquals("Your phone is connected. Authenticating…", told())
        shadowOf(Looper.getMainLooper()).idleFor(6, TimeUnit.SECONDS)
        assertEquals("The time for pairing is over.", told())
    }

    @Test fun whyItCannotStartIsToldInEnglishToo() {
        speak("en-rUS")
        window {
            object : PairingWindow.Server {
                override fun start(timeoutSec: Int, force: Boolean): String = error("GATTサーバーの起動に失敗しました")
                override fun stop() = Unit
            }
        }.open(5, force = false)
        assertEquals("BLE start error: The GATT server could not start.", told())
    }

    private inline fun <reified P> Any.part(): P =
        javaClass.declaredFields.onEach { it.isAccessible = true }.firstNotNullOf { it.get(this) as? P }

    @Test fun everyTextIsThereInEveryLanguage() {
        for (language in listOf("en-rUS", "zh-rCN", "zh-rTW", "ja-rJP")) {
            speak(language)
            val texts = PairingWords.known.map { words.of(it.replace("%d", "503")) }
            assertEquals(language, texts.size, texts.distinct().size)
            if (language == "en-rUS") assertEquals(emptyList<String>(), texts.filter { japanese.containsMatchIn(it) })
        }
    }

    @Test fun aFailureTellsWhyAndItsNumberStays() {
        speak("en-rUS")
        assertEquals("Setup failed. Sign-in or access was refused (HTTP 403).", words.of("設定に失敗しました。認証またはアクセスが拒否されました（HTTP 403）"))
        assertEquals("BLE advertising could not start (error 2).", words.of("BLEアドバタイズ開始失敗 (error=2)"))
        assertEquals("Bluetooth must be enabled before pairing", words.of("Bluetooth must be enabled before pairing"))
        assertEquals("何か新しいこと 7", words.of("何か新しいこと 7"))
    }

    /** A text that a newer SDK adds or changes has to be added here, too. */
    @Test fun noTextOfTheSdkIsMissing() {
        val loader = AndroidBlePairingServer::class.java.classLoader!!
        val parts = listOf("ble/AndroidBlePairingServer", "ble/AndroidBlePairingServer\$advertiseCallback\$1", "ble/AndroidBlePairingServer\$startServer\$gattCallback\$1",
            "ble/AndroidBleGattServerKt", "ble/AndroidSetupNetwork", "protocol/BleSetupController", "protocol/ApiReachability\$Result")
        val texts = parts.flatMap { part ->
            checkNotNull(loader.getResourceAsStream("io/github/muserooms/muse/$part.class")) { part }.use { constants(DataInputStream(it)) }
        }.filter { japanese.containsMatchIn(it) }.toSet()
        assertTrue("too few: $texts", texts.size > 20)
        // Online is no failure, so it is never told.
        val unknown = (texts - "API に接続できます").filter { text ->
            // Before the number, for one that is put in only then.
            val start = text.substringBefore('\u0001').replace(Regex("[0-9]+"), "%d")
            PairingWords.known.none { it == start || start.length > 5 && it.startsWith(start) }
        }
        assertEquals(emptyList<String>(), unknown)
    }

    /** The texts in a class file. */
    private fun constants(file: DataInputStream): List<String> = buildList {
        file.skipBytes(8)
        val count = file.readUnsignedShort()
        var i = 1
        while (i < count) {
            when (val tag = file.readUnsignedByte()) {
                1 -> add(file.readUTF())
                3, 4, 9, 10, 11, 12, 17, 18 -> file.skipBytes(4)
                5, 6 -> { file.skipBytes(8); i++ }
                7, 8, 16, 19, 20 -> file.skipBytes(2)
                15 -> file.skipBytes(3)
                else -> error("constant $tag")
            }
            i++
        }
    }
}
