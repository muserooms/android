package io.github.muserooms.notice.scheduled

/** What Muse reads about scheduled notices. */
internal object NoticeGuide {
    const val GUIDE = """
## Scheduled notices
For something to see at the same time each day (a morning news summary), use `notice.schedule`. Ten minutes before, the device asks you in its own chat (waking your VM); then make the widget and `widget.save` it as asked. `notice.list`, `notice.remove`."""
}
