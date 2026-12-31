package io.github.muserooms.ui.call

import android.graphics.Bitmap
import io.github.muserooms.state.PhoneCaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Has the photo of whoever the call card shows; [onChange] when it came or went. For the main thread. */
internal class CallerPhoto(
    private val scope: CoroutineScope,
    private val load: (PhoneCaller) -> Bitmap?,
    private val onChange: () -> Unit,
) {
    private var caller: PhoneCaller? = null
    private var job: Job? = null
    var bitmap: Bitmap? = null
        private set

    /** The number can come after the name: the photo is looked for again then. */
    fun follow(now: PhoneCaller?) {
        if (now == caller) return
        caller = now
        job?.cancel()
        if (now == null) { bitmap = null; return }
        job = scope.launch {
            bitmap = withContext(Dispatchers.IO) { load(now) }
            onChange()
        }
    }
}
