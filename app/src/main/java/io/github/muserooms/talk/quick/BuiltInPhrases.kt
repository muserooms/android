package io.github.muserooms.talk.quick

import io.github.muserooms.widget.WidgetControls
import org.json.JSONObject

/**
 * The phrases that work without registering, each with a key the owner can switch off in the settings: music.next and the
 * other music controls, the volume, the brightness, widget.any ("ウィジェット表示して"), widget.hide, and widget:NAME for each
 * saved widget.
 */
internal object BuiltInPhrases {
    val musicKeys = listOf("music.next", "music.previous", "music.play", "music.pause", "music.restart", "music.show_queue")
    const val VOLUME_KEY = "volume"
    const val BRIGHTNESS_KEY = "brightness"
    const val WIDGET_ANY = "widget.any"
    const val WIDGET_HIDE = "widget.hide"
    fun widgetKey(name: String) = "widget:$name"

    /**
     * What [said] asks for in any wording ([QuickIntent]), if the phrase is [on]. [musicActive]: the phone's music can be
     * controlled. [saved]: the saved widgets, newest last.
     */
    fun find(said: String, musicActive: Boolean, saved: List<WidgetRef>, on: (key: String) -> Boolean): QuickAction.Step? {
        val widgets = saved.filter { on(widgetKey(it.name)) }
        val intent = QuickIntent.parse(said, widgets) ?: return null
        val command = intent.act.command
        return when (intent.act) {
            QuickIntent.Act.SHOW -> {
                // The built-in player, unless a saved widget has its name: only with music to play.
                if (intent.widget == WidgetControls.PLAYER && widgets.none { it.name == WidgetControls.PLAYER } &&
                    !(musicActive && on(widgetKey(WidgetControls.PLAYER)))) return null
                val name = intent.widget ?: widgets.lastOrNull()?.name?.takeIf { on(WIDGET_ANY) } ?: return null
                QuickAction.Step(command, JSONObject().put("name", name))
            }
            QuickIntent.Act.HIDE -> if (on(WIDGET_HIDE)) QuickAction.Step(command) else null
            QuickIntent.Act.VOLUME_UP, QuickIntent.Act.VOLUME_DOWN ->
                if (on(VOLUME_KEY)) QuickAction.Step(command, JSONObject().put("small", intent.small)) else null
            QuickIntent.Act.BRIGHTER, QuickIntent.Act.DARKER ->
                if (on(BRIGHTNESS_KEY)) QuickAction.Step(command, JSONObject().put("small", intent.small)) else null
            else -> if (musicActive && on("music." + command.removePrefix("media."))) QuickAction.Step(command) else null
        }
    }
}
