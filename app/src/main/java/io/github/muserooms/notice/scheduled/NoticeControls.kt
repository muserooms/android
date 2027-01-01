package io.github.muserooms.notice.scheduled

import android.content.Context
import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Scheduled notices: Muse asks the device to remind it at a time of day, and at that time the
 * device sends Muse the request in a chat of its own. Muse then
 * makes the widget, for example a morning news summary, and saves it with widget.save.
 */
internal class NoticeControls {
    companion object {
        const val FILE = "notices.json"
        private const val MAX_NOTICES = 8
        private const val MOST_TRIES = 3
    }

    private var store: NoticeStore? = null
    /** The screen reads it too, without waiting for a save. */
    @Volatile private var notices: List<ScheduledNotice> = emptyList()
    /** Being sent now, by name, with the day of the last one that surely went: a restart meanwhile sends it again. */
    private var sending = emptyMap<String, LocalDate?>()
    /** The chat the device writes in; created by the first message and kept. */
    private var chatId: String? = null
    private var tries = emptyMap<String, Int>()

    @Synchronized
    fun load(ctx: Context) {
        val store = NoticeStore(File(ctx.filesDir, FILE)).also { this.store = it }
        sending = emptyMap()
        val saved = store.read()
        chatId = saved.chat
        notices = saved.notices
    }

    @Synchronized
    fun all(): List<ScheduledNotice> = notices

    @Synchronized
    fun named(name: String): ScheduledNotice? = notices.firstOrNull { it.name == name }

    /** Keeps [notice], in place of the one of its name. Set up after today's ask time, it starts tomorrow rather than at once. */
    @Synchronized
    fun schedule(notice: ScheduledNotice) {
        if (notices.none { it.name == notice.name } && notices.size >= MAX_NOTICES) {
            throw CommandFailure("full", "Up to $MAX_NOTICES notices; remove one first")
        }
        val fresh = notice.dueDay(LocalDateTime.now())?.let { notice.copy(lastRun = it) } ?: notice
        sending = sending - notice.name
        keep(notices.filter { it.name != notice.name } + fresh)
    }

    @Synchronized
    fun remove(name: String) {
        if (notices.none { it.name == name }) throw CommandFailure("not_found", "No notice named $name")
        keep(notices.filter { it.name != name })
    }

    /** The chat id for device requests, made on first use. */
    @Synchronized
    fun chat(): String = chatId ?: UUID.randomUUID().toString().also { chatId = it; save() }

    /** Forgets the chat, for example when the first message could not create it. */
    @Synchronized
    fun resetChat() { chatId = null; save() }

    /**
     * Notices to send now: the ask time (the show time less [ScheduledNotice.LEAD_MINUTES]) has passed today,
     * not by more than an hour, on one of its days, and it has not been sent today. A later call
     * does not repeat it. Say what became of each: [settled] or [notSent].
     */
    @Synchronized
    fun takeDue(now: LocalDateTime): List<ScheduledNotice> {
        val due = notices.mapNotNull { n -> n.dueDay(now)?.let { n to it } }
        if (due.isEmpty()) return emptyList()
        sending = sending + due.associate { (n, _) -> n.name to n.lastRun }
        notices = notices.map { n -> due.find { it.first.name == n.name }?.let { n.copy(lastRun = it.second) } ?: n }
        return due.map { it.first }
    }

    /** [n], as [takeDue] gave it, went out, or is given up for this time: it is not sent again, also after a restart. */
    @Synchronized
    fun settled(n: ScheduledNotice) {
        if (n.name !in sending) return
        sending = sending - n.name
        save()
    }

    /** [n], as [takeDue] gave it, never went out: it is due again while its time has not passed. */
    @Synchronized
    fun notSent(n: ScheduledNotice) {
        notices = notices.map { if (it.name == n.name && it.at == n.at) it.copy(lastRun = n.lastRun) else it }
        sending = sending - n.name
        save()
    }

    /** Makes [n] due again after a send that never arrived, up to [MOST_TRIES] sends for one showing. */
    @Synchronized
    fun sendAgain(n: ScheduledNotice): Boolean {
        val key = "${n.name} ${n.lastRun}"
        val sent = (tries[key] ?: 0) + 1
        // Only the ones that fail now matter: a new showing has another key.
        tries = tries.filterKeys { !it.startsWith("${n.name} ") } + (key to sent)
        if (sent >= MOST_TRIES) return false
        notSent(n)
        return true
    }

    /** Whether the notice [name] is for other days than the one on which its showing, daily from [from], began. */
    fun restsNow(name: String, from: LocalTime, now: LocalDateTime): Boolean = notices.find { it.name == name }?.rests(from, now) == true

    /** Muse changed the list to [list]. Muse is told when it could not be saved, and the old one stays. */
    private fun keep(list: List<ScheduledNotice>) {
        val before = notices
        notices = list
        if (save()) return
        notices = before
        throw CommandFailure("failed", "Could not save the notices")
    }

    /** One being sent is saved with the day before it, see [sending]. */
    private fun save(): Boolean =
        store?.write(NoticeStore.Saved(chatId, notices.map { if (it.name in sending) it.copy(lastRun = sending[it.name]) else it })) ?: true
}
