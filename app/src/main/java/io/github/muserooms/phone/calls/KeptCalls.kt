package io.github.muserooms.phone.calls

import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.notice.NoticeKind
import io.github.muserooms.notice.NoticeLog

/** A call that is over, with all the phone said about it, as the log of the notifications keeps it. */
internal fun CallRecord.toEntry() = NoticeLog.Entry(at, true, notice?.app.orEmpty(), notice?.appName.orEmpty(), notice?.title.orEmpty(),
    notice?.body.orEmpty(), notice?.subtitle.orEmpty(), notice?.date.orEmpty(), NoticeKind.ofApple(notice?.category ?: 0), number, outcome.name.lowercase(), here, talkMs / 1000)

/** One of the log's calls, for the call history. */
internal fun NoticeLog.Entry.toPastCall() = PastCall(at, when (outcome) {
    "answered" -> PastCall.Kind.ANSWERED
    "not_answered" -> PastCall.Kind.MISSED
    "outgoing" -> PastCall.Kind.OUTGOING
    else -> PastCall.Kind.UNKNOWN
}, number, title.ifEmpty { message }, if (app.isEmpty() || app == NoticeApp.IPHONE_PHONE) "" else appName.ifEmpty { app }, talkSeconds, here)
