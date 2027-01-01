package io.github.muserooms.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.muserooms.screen.ScreenGeometry
import java.util.concurrent.TimeUnit
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/**
 * The screen of an Echo Show 5, drawn on the computer (`robolectric.properties`). For the parts made of plain views; video, the
 * frosted glass and web pages are looked at on the device.
 */
internal class OnScreen private constructor(val activity: Activity, val root: FrameLayout) {
    /** An empty screen, for the parts put on it. */
    constructor(activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()) :
        this(activity, FrameLayout(activity).also { activity.setContentView(it) })

    val geo = ScreenGeometry(960, 480)

    fun show(view: View, w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.MATCH_PARENT) {
        root.addView(view, FrameLayout.LayoutParams(w, h))
        settle()
    }

    /** Lets everything run that waits on the main thread. */
    fun settle() = shadowOf(Looper.getMainLooper()).idle()

    /** Lets [ms] pass, with all that happens in it. */
    fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    /** Waits for what another thread does; [done] looks. */
    fun until(done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!done()) { check(System.nanoTime() < end) { "it did not happen" }; Thread.sleep(5); settle() }
    }

    /** The texts one can read now, from top to bottom as they were added. */
    fun texts(): List<String> = seen().filterIsInstance<TextView>().map { it.text.toString() }.filter { it.isNotEmpty() }

    /** The texts that need more height than their place has. */
    fun cutOff(): List<String> = seen().filterIsInstance<TextView>().filter { v -> v.layout.let { it != null && it.height > v.height } }.map { it.text.toString() }

    /** What reads [text]. */
    fun named(text: String): View = seen().single { (it as? TextView)?.text?.toString() == text }

    /** Presses what reads [text], or is described so to those who cannot see it. */
    fun tap(text: String) {
        val named = seen().filter { it.contentDescription == text || (it as? TextView)?.text?.toString() == text }
        // The name can also stand in what takes the finger.
        val found = named.filter { it.isClickable }.ifEmpty {
            named.mapNotNull { v -> generateSequence(v) { it.parent as? View }.firstOrNull { it.isClickable && it !== root } }.distinct()
        }
        check(found.size == 1) { "${found.size} to press for $text; there is ${texts()}" }
        if (found.single().isEnabled) found.single().performClick()
        settle()
    }

    /** The card over the screen, when one shows. It takes every touch. */
    val dialog: View? get() = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView

    private fun seen(): List<View> = buildList { (dialog ?: root).collect(this) }

    private fun View.collect(into: MutableList<View>) {
        if (visibility != View.VISIBLE || alpha == 0f) return
        into += this
        if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).collect(into)
    }

    companion object {
        /** The screen of an [activity] that has put its own things on it. */
        fun of(activity: Activity) = OnScreen(activity, activity.findViewById(android.R.id.content))
    }
}

/**
 * One pixel in a thousand may differ. Colours less than 2% apart are the same: a Mac and Linux round them differently,
 * at the edges of letters and where one colour fades into another.
 */
private val nearly = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.001f, imageComparator = SimpleImageComparator(maxDistance = 0.02f)))

/** Compares this with its picture in `src/test/screens`; `-Pscreens=record` draws the pictures anew. Only made-up people and texts. */
internal fun View.looksLike(name: String) {
    val file = "src/test/screens/$name.png"
    if (rootView === (context as? Activity)?.window?.decorView) return captureRoboImage(file, nearly)
    // A card over the screen is in a window of its own, where it is not found.
    val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    draw(Canvas(picture))
    picture.captureRoboImage(file, nearly)
}
