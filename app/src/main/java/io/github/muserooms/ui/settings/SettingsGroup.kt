package io.github.muserooms.ui.settings

import io.github.muserooms.state.MuseRoomsUiState

/** One group of the settings, with its tab at the left. A new group is one of these, and a place in [SettingsScreen]'s list. */
internal interface SettingsGroup {
    /** The name and the picture of its tab, as resources. */
    val title: Int
    val icon: Int

    /** Adds its rows, once. */
    fun addRows(pane: SettingsPane)
    fun render(st: MuseRoomsUiState)
}
