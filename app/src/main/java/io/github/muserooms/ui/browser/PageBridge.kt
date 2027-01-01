package io.github.muserooms.ui.browser

import io.github.muserooms.browser.BrowserControls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Muse reads and uses the page on [panel]; each step counts as use ([onUsed]), so the browser stays open. */
internal class PageBridge(private val panel: MuseWebPanel, private val onUsed: () -> Unit) : BrowserControls.Bridge {
    override suspend fun eval(script: String): String? = withContext(Dispatchers.Main) {
        onUsed()
        panel.eval(script)
    }

    override suspend fun back(): Boolean = withContext(Dispatchers.Main) {
        onUsed()
        panel.isOpen && panel.back(fromMuse = true)
    }

    override suspend fun desktop(): Boolean = withContext(Dispatchers.Main) { panel.desktop }

    override suspend fun setDesktop(on: Boolean) = withContext(Dispatchers.Main) {
        onUsed()
        panel.isOpen.also { open -> if (open) panel.desktop = on }
    }

    override suspend fun settle(maxMs: Long) = withContext(Dispatchers.Main) { panel.settle(maxMs) }
}
