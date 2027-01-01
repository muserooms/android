package io.github.muserooms.notice

/** The notices on screen, newest first. Pure; [ShownNotices] holds one. */
internal class NoticeShelf(private val max: Int = 2) {
    var shown: List<Notice> = emptyList()
        private set

    /** Puts [n] on top; the oldest beyond [max] drops off. A notice the phone sent again replaces itself. */
    fun add(n: Notice) {
        shown = (listOf(n) + shown.filter { it.id != n.id }).take(max)
    }

    /** Takes [id] off; whether it was shown. */
    fun remove(id: NoticeId): Boolean {
        val before = shown.size
        shown = shown.filter { it.id != id }
        return shown.size != before
    }

    fun clear() { shown = emptyList() }
}
