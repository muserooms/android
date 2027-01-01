package io.github.muserooms.ui.room

import android.graphics.Bitmap
import io.github.muserooms.files.Pictures
import io.github.muserooms.muse.protocol.AvatarAssets
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Has the still picture of Muse's avatar; [onLoaded] when a new one is there. For the main thread. */
internal class StillPicture(private val scope: CoroutineScope, private val onLoaded: () -> Unit) {
    private var assets: AvatarAssets? = null
    private var key: String? = null
    var bitmap: Bitmap? = null
        private set

    fun follow(now: AvatarAssets) {
        // The same assets object means nothing changed; skip the file checks on every render.
        if (now === assets) return
        assets = now
        val wanted = cacheKey(now)
        if (wanted == key) return
        key = wanted
        val path = now.stillFile?.takeIf { it.isFile }?.absolutePath
        if (path == null) {
            bitmap = null
            return
        }
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { Pictures.load(File(path)) }
            // The call card shows it small.
            loaded?.setHasMipMap(true)
            if (key != wanted) return@launch
            bitmap = loaded
            onLoaded()
        }
    }

    private fun cacheKey(assets: AvatarAssets): String? {
        val file = assets.stillFile?.takeIf { it.isFile } ?: return null
        return "${assets.ownerKey}|${file.absolutePath}|${assets.revision}|${assets.stillVersion}|${file.lastModified()}|${file.length()}"
    }
}
