package io.github.muserooms.ui.settings

import android.app.Activity
import android.content.Context
import io.github.muserooms.R
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.update.WhatsNew
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What changed in each version, for the owner. */
internal class WhatsNewCard(private val activity: Activity, private val cards: MuseCards) {
    fun show() {
        val card = cards.card(680)
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(activity.getString(R.string.settings_row_whats_new), 24, bold = true)
        val cl = CardList(activity, card)
        WhatsNew.run { forPeople(read(activity)) }.forEach { v ->
            cl.heading(if (v.released) activity.versionAndDay(v.name, v.date) else v.name)
            v.changes.forEach { cl.point(it.text) }
        }

        showList(activity, card, cl.list, 314)
    }
}

/** "v1.0.0 (2026/12/28)" in the screen's language; the version alone without a day. */
internal fun Context.versionAndDay(version: String, day: String): String {
    val text = dayText(day, resources.configuration.locales[0]) ?: return "v$version"
    return getString(R.string.settings_version_day, version, text)
}

/** [day] (2026-12-28) as [locale] writes it, or null when it is no day. */
internal fun dayText(day: String, locale: Locale): String? {
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
    return date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
}
