package io.github.muserooms.notice

/** The Muse app on the iPhone. */
private const val MUSE_APP = "com.facebook.hatch"

/** The iPhone's number for a notice, as an id among all sources. */
internal fun iPhoneNoticeId(uid: Int) = NoticeId(NoticeSource.IPHONE, uid.toString())

/** What the iPhone told, as a notice like any other. */
internal fun PhoneNotice.toNotice() = Notice(
    iPhoneNoticeId(uid), NoticeApp(NoticeSource.IPHONE, app), appName, title, message, body, subtitle, date,
    Ancs.kind(category), fromMuse = app == MUSE_APP,
)
