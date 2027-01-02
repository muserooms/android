package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.notice.iphone.Ancs
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.phone.PhoneLists
import io.github.muserooms.sensor.LightCommands
import io.github.muserooms.sensor.SensorLog
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import kotlinx.coroutines.launch

/** The phone from ADB: its calls, and samples of a call, a notice and Muse's questions. */
internal val PHONE_ADMIN: Map<String, AdminCommand> = mapOf(
    "io.github.muserooms.ACTION_PHONE" to AdminCommand { context, intent -> phone(context, intent) },
    "io.github.muserooms.ACTION_TEST_INCOMING_CALL" to AdminCommand { _, intent -> testIncomingCall(intent) },
    "io.github.muserooms.ACTION_TEST_NOTICE" to AdminCommand { _, intent -> testNotice(intent) },
    "io.github.muserooms.ACTION_TEST_MUSE_READS" to AdminCommand { context, intent -> testMuseReads(context, intent) },
)

private fun BroadcastReceiver.phone(context: Context, intent: Intent) {
    // The set phone's call from a computer: --es op answer|decline|hang_up|to_phone|here|mute|unmute.
    // renew_music connects the phone's music anew.
    // sound_on and sound_off run the call's sound without a call.
    val phone = MuseRoomsRuntime.echoPhone
    val known = phone != null && when (intent.getStringExtra("op")) {
        "answer" -> { phone.line.answer(); true }
        "decline" -> { phone.line.decline(); true }
        "hang_up" -> { phone.line.hangUp(); true }
        "renew_music" -> { MuseRoomsRuntime.music.renewLinkNow(); true }
        // The question with a made-up person; calls nobody.
        "call_sample" -> {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { MuseRoomsRuntime.askedPhone.callOut.sample(PreviewSamples.of(context.resources.configuration.locales[0])) }
            true
        }
        // Logs the strength of the iPhone's signal once a second, --ei seconds N (60).
        "signal" -> {
            val seconds = intent.getIntExtra("seconds", 60).coerceIn(1, 300)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                repeat(seconds) {
                    android.util.Log.i("MuseRoomsSignal", "phone signal " + (MuseRoomsRuntime.askedPhone.readSignal()?.let { "$it dBm" } ?: "none"))
                    kotlinx.coroutines.delay(1_000)
                }
            }
            true
        }
        // --es to NAME or number: as phone.call does, with the question to the owner.
        "call" -> {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val r = runCatching { MuseRoomsRuntime.askedPhone.callOut.call(MuseRoomsRuntime.readGate, context, intent.getStringExtra("to").orEmpty(), MuseRoomsRuntime.askedPhone) }
                android.util.Log.i("MuseRooms", "Test call out: " + (r.exceptionOrNull()?.message ?: "calling"))
            }
            true
        }
        "to_phone" -> { phone.line.moveToPhone(); true }
        "here" -> { phone.line.moveHere(); true }
        "sound_on" -> { phone.testSound(true); true }
        "sound_off" -> { phone.testSound(false); true }
        "mute" -> { phone.muted = true; true }
        "unmute" -> { phone.muted = false; true }
        else -> false
    }
    resultCode = if (known) 0 else 1
    resultData = when { phone == null -> "ERROR: no callaudio"; known -> "OK"; else -> "ERROR: op" }
}

private fun BroadcastReceiver.testIncomingCall(intent: Intent) {
    // Screen check without a phone call: --es caller <name> [--es detail <area>] [--es number <n>] rings, --es op talk
    // answers it, --es op stop ends it.
    MuseRoomsRuntime.onPhoneCalls(when (intent.getStringExtra("op")) {
        "stop" -> PhoneCalls()
        "talk" -> PhoneCalls(talking = true)
        else -> PhoneCalls(PhoneCaller(intent.getStringExtra("caller").orEmpty(), intent.getStringExtra("detail").orEmpty(),
            intent.getStringExtra("number").orEmpty()))
    })
    resultCode = 0
    resultData = "OK: incoming call"
}

private fun BroadcastReceiver.testNotice(intent: Intent) {
    // Screen check without a phone: --es app <bundle id> --es name <app> --es title <t> --es message <m>.
    val n = PhoneNotice(
        (System.nanoTime() and 0x7fffffff).toInt(),
        intent.getStringExtra("app").orEmpty().ifEmpty { "io.github.muserooms.test" },
        intent.getStringExtra("name").orEmpty(),
        intent.getStringExtra("title").orEmpty(),
        Ancs.firstLine(intent.getStringExtra("message").orEmpty()),
    )
    android.os.Handler(android.os.Looper.getMainLooper()).post { MuseRoomsRuntime.phoneNotices.sample(n.toNotice()) }
    resultCode = 0
    resultData = "OK: notice"
}

private fun BroadcastReceiver.testMuseReads(context: Context, intent: Intent) {
    // Screen check of Muse asking to read the notices, as phone.notifications does;
    // --es query NAME asks for the contacts instead, as phone.contacts does, --ez calls true for the calls, --es sensors light|light_log|nearby|nearby_log for those;
    // --es answer once|always|deny answers the question showing (this one or a widget's), as words said aloud do.
    val answer = when (intent.getStringExtra("answer")) {
        "once" -> OwnerAsk.Answer.ONCE
        "always" -> OwnerAsk.Answer.ALWAYS
        "deny" -> OwnerAsk.Answer.DENY
        else -> null
    }
    when {
        answer != null -> MuseRoomsRuntime.ownerAsk.voiceTarget?.let { t -> android.os.Handler(android.os.Looper.getMainLooper()).post { t.take(answer) } }
        else -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val query = intent.getStringExtra("query")
            val sensors = intent.getStringExtra("sensors")
            val r = runCatching {
                when {
                    sensors == "light" -> LightCommands(MuseRoomsRuntime.sensors, MuseRoomsRuntime.readGate).now()
                    sensors == "light_log" -> LightCommands(MuseRoomsRuntime.sensors, MuseRoomsRuntime.readGate).log()
                    sensors == "nearby" -> MuseRoomsRuntime.nearby.tell(MuseRoomsRuntime.readGate)
                    sensors == "nearby_log" -> MuseRoomsRuntime.sensors.tell(MuseRoomsRuntime.readGate, MuseReads.NEARBY, SensorLog.NEARBY)
                    intent.getBooleanExtra("calls", false) -> PhoneLists.calls(MuseRoomsRuntime.readGate, context, MuseRoomsRuntime.phoneNotices, null, query.orEmpty(), 100)
                    query != null -> PhoneLists.contacts(MuseRoomsRuntime.readGate, context, query)
                    else -> MuseRoomsRuntime.phoneNotices.listForMuse(MuseRoomsRuntime.readGate, 1)
                }
            }
            android.util.Log.i("MuseRooms", "Test Muse reads: " + (r.exceptionOrNull()?.message ?: "allowed, ${r.getOrNull()?.let { it.optInt("count", it.optInt("total")) }} found"))
        }
    }
    resultCode = 0
    resultData = "OK: muse reads"
}
