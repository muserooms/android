package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.View
import io.github.muserooms.R
import io.github.muserooms.talk.quick.BuiltInPhrases
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.widget.WidgetControls

/**
 * The phrases that work after "Hey Muse": the ones Muse registered (with a button to remove
 * each), then the built-in ones (music, each widget by what the owner calls it), each with a switch.
 */
internal class QuickActionsCard(
    private val activity: Activity, private val cards: MuseCards, private val quick: QuickActions, private val widgets: WidgetControls,
) {
    fun show() {
        val card = cards.card(680)
        // As much of the card as possible goes to the list: a tighter frame and header.
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(activity.getString(R.string.dialog_quick_title), 24, bold = true)
        card.text(activity.getString(R.string.dialog_quick_lead), 16, 0x99FFFFFF.toInt(), top = 4)
        val cl = CardList(activity, card)
        val list = cl.list
        fun heading(text: String) = cl.heading(text)
        fun entry(title: String, detail: String, trailing: View, trailingW: Int) = cl.entry(title, detail, trailing, trailingW)
        fun builtIn(key: String, title: String, detail: String) {
            val sw = activity.museSwitch(title) { on -> quick.setBuiltIn(key, on) }
            sw.isChecked = key !in quick.off.value
            entry(title, detail, sw, card.s(90))
        }

        heading(activity.getString(R.string.dialog_quick_music))
        val music = listOf(
            R.string.quick_say_next to R.string.quick_also_next, R.string.quick_say_previous to R.string.quick_also_previous,
            R.string.quick_say_play to R.string.quick_also_play, R.string.quick_say_pause to R.string.quick_also_pause,
            R.string.quick_say_restart to R.string.quick_also_restart, R.string.quick_say_queue to R.string.quick_also_queue,
        )
        BuiltInPhrases.musicKeys.zip(music).forEach { (key, texts) -> builtIn(key, activity.getString(texts.first), activity.getString(texts.second)) }

        heading(activity.getString(R.string.dialog_quick_device))
        builtIn(BuiltInPhrases.VOLUME_KEY, activity.getString(R.string.quick_say_volume), activity.getString(R.string.quick_also_volume))
        builtIn(BuiltInPhrases.BRIGHTNESS_KEY, activity.getString(R.string.quick_say_brightness), activity.getString(R.string.quick_also_brightness))

        heading(activity.getString(R.string.dialog_quick_widgets))
        widgets.widgets.value.sortedBy { it.stamp }.forEach { w ->
            builtIn(BuiltInPhrases.widgetKey(w.name), activity.getString(R.string.quick_say_widget, w.words.firstOrNull() ?: w.name),
                activity.getString(R.string.quick_widget_detail, w.name))
        }
        builtIn(BuiltInPhrases.widgetKey(WidgetControls.PLAYER), activity.getString(R.string.quick_say_widget, activity.getString(R.string.quick_player)),
            activity.getString(R.string.quick_widget_detail, activity.getString(R.string.quick_player)))
        builtIn(BuiltInPhrases.WIDGET_ANY, activity.getString(R.string.quick_say_widget_any), activity.getString(R.string.quick_widget_any_detail))
        builtIn(BuiltInPhrases.WIDGET_HIDE, activity.getString(R.string.quick_say_widget_hide), activity.getString(R.string.quick_widget_hide_detail))

        heading(activity.getString(R.string.dialog_quick_registered))
        val actions = quick.actions.value
        if (actions.isEmpty()) cl.note(activity.getString(R.string.dialog_quick_none))
        actions.forEach { a ->
            val remove = cl.pill(activity.getString(R.string.action_remove)).apply {
                // Laid out again from the start, so the card fits what is left.
                setOnClickListener { quick.remove(a.phrase); card.dialog.dismiss(); show() }
            }
            entry(a.phrase, android.icu.text.ListFormatter.getInstance(activity.resources.configuration.locales[0]).format(a.steps.map { quick.label(activity.resources, it) }), remove, card.s(90))
        }

        showList(activity, card, list, 282)
    }
}
