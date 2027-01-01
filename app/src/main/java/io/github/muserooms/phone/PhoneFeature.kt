package io.github.muserooms.phone

import android.content.Context
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.QuickStep
import io.github.muserooms.base.forgetEach
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.notice.AppIcons
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.sensor.SensorLog
import io.github.muserooms.sensor.Sensors
import java.io.File
import org.json.JSONObject

/** What Muse may ask of the owner's phone; the phone itself is [OwnerPhone]. [sendRecording] sends the recording of a call by its number (1: the latest) to Muse. */
internal class PhoneFeature(
    private val phone: () -> AskedPhone, private val notices: () -> PhoneNotices,
    private val nearby: () -> PhoneNearby, private val sensors: () -> Sensors, private val gate: () -> MuseReadGate,
    private val sendRecording: suspend (LinkSession, Int) -> JSONObject,
) : Feature {
    override val topic = "phone"
    override fun guide() = PhoneGuide.GUIDE
    override fun commands(scope: FeatureScope) =
        PhoneCommands.commands(scope.checkPaired, scope.context, phone(), notices(), nearby(), gate(),
            nearbyLog = { sensors().tell(gate(), MuseReads.NEARBY, SensorLog.NEARBY) }) { sendRecording(scope.session, it) } +
            RecordingCommands.commands(scope.checkPaired, phone())
    override val quickSteps get() = listOf(QuickStep("phone.hang_up", inPhrases = false))
    override fun ownerFiles(filesDir: File) =
        listOf(PhoneNotices.LOG_FILE, PhoneNotices.PLAIN_LOG_FILE, AppIcons.FOLDER).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context) = forgetEach(
        { notices().forgetOwner() },
        // A call being recorded now: the tape stops here, and what it has is kept, for a day like any other.
        { phone().echo?.recording = false },
        // Not skipped when they cannot be reached: it is tried again.
        { checkNotNull(phone().recorded).clear() },
        { phone().recordCalls(false) },
    )
}
