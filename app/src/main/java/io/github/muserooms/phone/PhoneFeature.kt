package io.github.muserooms.phone

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.QuickStep
import io.github.muserooms.base.forgetEach
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.notice.AppIcons
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.recording.CallSummary
import java.io.File
import org.json.JSONObject

/** What Muse may ask of the owner's phone; the phone itself is [OwnerPhone]. [sendRecording] sends the recording of a call by its number (1: the latest) to Muse. */
internal class PhoneFeature(
    private val phone: () -> AskedPhone, private val sendRecording: suspend (LinkSession, Int) -> JSONObject,
) : Feature {
    override val topic = "phone"
    override fun guide() = PhoneGuide.GUIDE
    override fun commands(scope: FeatureScope) =
        PhoneCommands.commands(scope.checkPaired, scope.context, phone()) { sendRecording(scope.session, it) } +
            RecordingCommands.commands(scope.checkPaired, scope.context, phone())
    override val quickSteps get() = listOf(QuickStep("phone.hang_up", inPhrases = false))
    override fun ownerFiles(filesDir: File) =
        listOf(PhoneNotices.LOG_FILE, PhoneNotices.PLAIN_LOG_FILE, AppIcons.FOLDER).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context) = forgetEach(
        { PhoneNotices.forgetOwner() },
        // A call being recorded now: the tape stops here, and what it has is kept, for a day like any other.
        { phone().echo?.recording = false },
        { CallSummary.recordings(context).clear() },
        { phone().recordCalls(false) },
    )
}
