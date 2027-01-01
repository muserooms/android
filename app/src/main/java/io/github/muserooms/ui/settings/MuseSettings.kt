package io.github.muserooms.ui.settings

import android.app.Activity
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.MuseRoomsUiState

/** The link to Muse: the pairing and the token. */
internal class MuseSettings(
    private val activity: Activity, private val app: ScreenControls, private val tokenDialog: TokenDialog, private val host: SettingsHost,
) : SettingsGroup {
    override val title = R.string.settings_section_muse
    override val icon = R.drawable.ic_bluetooth

    private lateinit var pairStatus: TextView
    private lateinit var tokenStatus: TextView

    override fun addRows(pane: SettingsPane) {
        val pairing = pane.row(activity.getString(R.string.settings_row_pairing))
        pairStatus = pairing.status()
        pairing.option(activity.getString(R.string.settings_action_repair)) {
            host.close()
            app.pairing.openSetupStep(2)
        }
        val token = pane.row(activity.getString(R.string.settings_row_token))
        tokenStatus = token.status()
        token.option(activity.getString(R.string.settings_action_change)) {
            host.close()
            tokenDialog.show()
        }
    }

    override fun render(st: MuseRoomsUiState) {
        tokenStatus.text = activity.getString(if (st.hasSdkToken) R.string.settings_token_registered else R.string.settings_token_unregistered)
        pairStatus.text = activity.getString(R.string.settings_pair_status, st.bleName,
            if (st.isPaired) st.linkStatusText else activity.getString(R.string.settings_pair_disconnected))
    }
}
