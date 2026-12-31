package io.github.muserooms.phone.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog.Calls
import io.github.muserooms.phone.contacts.CallerNumber

/** The phone's own list of calls, which Android's Bluetooth copies here with the contacts when the phone connects. */
internal class CallList(private val context: Context) {
    val allowed: Boolean get() = context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    /** Empty where the device has no such list, or MuseRooms may not read it; also until it is copied, which takes a minute or two. */
    fun read(): List<PastCall> {
        if (!allowed) return emptyList()
        return context.contentResolver.query(Calls.CONTENT_URI, arrayOf(Calls.DATE, Calls.TYPE, Calls.NUMBER), null, null, null)?.use { c ->
            buildList { while (c.moveToNext()) add(PastCall(c.getLong(0), kind(c.getInt(1)), CallerNumber.of(c.getString(2)))) }
        }.orEmpty()
    }

    private fun kind(type: Int) = when (type) {
        Calls.INCOMING_TYPE -> PastCall.Kind.ANSWERED
        Calls.OUTGOING_TYPE -> PastCall.Kind.OUTGOING
        Calls.MISSED_TYPE, Calls.REJECTED_TYPE -> PastCall.Kind.MISSED
        else -> PastCall.Kind.UNKNOWN
    }
}
