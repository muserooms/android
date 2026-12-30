package io.github.muserooms.base

import android.os.Handler

/** Runs steps on the main thread, now or later, and takes back one that has not run yet. */
internal interface MainSteps {
    fun post(step: Runnable)
    fun after(ms: Long, step: Runnable)
    fun cancel(step: Runnable)
}

/** [MainSteps] on [handler], which is only made when it is first needed. */
internal class HandlerSteps(handler: () -> Handler) : MainSteps {
    private val handler by lazy(handler)
    override fun post(step: Runnable) { handler.post(step) }
    override fun after(ms: Long, step: Runnable) { handler.postDelayed(step, ms) }
    override fun cancel(step: Runnable) = handler.removeCallbacks(step)
}
