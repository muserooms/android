package io.github.muserooms.notice.iphone

import io.github.muserooms.notice.Notice
import io.github.muserooms.notice.NoticeApp
import io.github.muserooms.notice.NoticeId
import io.github.muserooms.notice.NoticeKind
import io.github.muserooms.notice.NoticeSource

/** The Muse app on the iPhone. */
private const val MUSE_APP = "com.facebook.hatch"

/** The iPhone's number for a notice, as an id among all sources. */
internal fun iPhoneNoticeId(uid: Int) = NoticeId(NoticeSource.IPHONE, uid.toString())

/** What the iPhone told, as a notice like any other. */
internal fun PhoneNotice.toNotice() = Notice(
    iPhoneNoticeId(uid), NoticeApp(NoticeSource.IPHONE, app), appName, title, message, body, subtitle, date,
    NoticeKind.ofApple(category), fromMuse = app == MUSE_APP,
)
