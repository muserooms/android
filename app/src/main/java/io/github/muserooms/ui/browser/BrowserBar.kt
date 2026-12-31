package io.github.muserooms.ui.browser

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.MUSE_BLUE

/**
 * The bar over the page: back, the address, the switch for desktop pages, the one that lets Muse work the page, and close. The settings screen's look (its
 * colour, round outlined buttons, line icons), kept low ([tall] px) for the page.
 */
internal class BrowserBar(context: Context, private val geo: ScreenGeometry, private val host: Host) : FrameLayout(context) {
    interface Host {
        /** Where the page shown is, or null without one. */
        val address: String?
        fun back()
        fun go(url: String)
        fun switchControl()
        fun switchDesktop()
        fun close()
    }

    val tall = geo.px(52)
    private var museWorks = false
    /** Back while typing closes the keyboard and leaves typing too, back to the site's name. */
    private val address = object : EditText(context) {
        override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP && hasFocus()) {
                endTyping()
                return true
            }
            return super.onKeyPreIme(keyCode, event)
        }
    }
    private val progress = View(context)
    /** The switch "let Muse do it", between the address and close. */
    private val control = TextView(context)

    /** The switch for the pages sites make for computers, beside the address. */
    private val desktop = ImageView(context)

    private fun outline(radius: Float) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(0x12FFFFFF)
        setStroke(maxOf(1, geo.px(1)), 0x2BFFFFFF)
    }

    init {
        val height = tall
        // A hairline under the bar, as under the settings title.
        addView(View(context).apply { setBackgroundColor(0x14FFFFFF) }, LayoutParams(LayoutParams.MATCH_PARENT, maxOf(1, geo.px(1))).apply { topMargin = height - maxOf(1, geo.px(1)) })
        val size = geo.px(40)
        val top = (height - size) / 2
        fun button(icon: Int, description: String, view: ImageView = ImageView(context), action: () -> Unit) = view.apply {
            setImageResource(icon)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = geo.px(10)
            setPadding(pad, pad, pad, pad)
            background = outline(size / 2f)
            contentDescription = description
            setOnClickListener { action() }
        }
        addView(button(R.drawable.ic_chevron_left, context.getString(R.string.cd_back)) { host.back() },
            LayoutParams(size, size).apply { leftMargin = geo.px(12); topMargin = top })
        address.apply {
            setTextColor(0xE6FFFFFF.toInt())
            setHintTextColor(0x80FFFFFF.toInt())
            highlightColor = 0x661A6EF0
            hint = context.getString(R.string.browser_address_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, geo.pxF(16f))
            gravity = Gravity.CENTER
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(geo.px(16), 0, geo.px(16), 0)
            background = outline(size / 2f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            setSelectAllOnFocus(true)
            // Typing only after a tap: never focused on its own when the panel opens.
            isFocusable = false
            isFocusableInTouchMode = false
            setOnClickListener {
                if (hasFocus()) return@setOnClickListener
                isFocusableInTouchMode = true
                requestFocus()
            }
            // Typing shows the whole address; otherwise the site's name.
            setOnFocusChangeListener { _, focused ->
                if (focused) {
                    // Readable: %E3%83... shown as the letters it stands for.
                    setText(host.address?.let { runCatching { Uri.decode(it) }.getOrDefault(it) }.orEmpty())
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    selectAll()
                    context.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, 0)
                } else {
                    context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    gravity = Gravity.CENTER
                    showSite()
                }
            }
            setOnEditorActionListener { _, action, _ ->
                if (action != EditorInfo.IME_ACTION_GO && action != EditorInfo.IME_NULL) return@setOnEditorActionListener false
                val url = runCatching { SpaceControls.addressFor(text.toString()) }.getOrNull()
                endTyping()
                if (url != null) host.go(url)
                true
            }
        }
        // Back, the address, the desktop and control buttons and close, 8 apart.
        val gap = geo.px(8)
        val controlW = geo.px(150)
        val closeLeft = geo.widthPx - geo.px(12) - size
        val controlLeft = closeLeft - gap - controlW
        val desktopLeft = controlLeft - gap - size
        val addressLeft = geo.px(12) + size + gap
        addView(address, LayoutParams(desktopLeft - gap - addressLeft, size).apply { leftMargin = addressLeft; topMargin = top })
        addView(button(R.drawable.ic_desktop, context.getString(R.string.browser_desktop), desktop) { host.switchDesktop() },
            LayoutParams(size, size).apply { leftMargin = desktopLeft; topMargin = top })
        control.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, geo.pxF(15f))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setOnClickListener {
                host.switchControl()
            }
        }
        addView(control, LayoutParams(controlW, size).apply { leftMargin = controlLeft; topMargin = top })
        // A thin line under the bar while a page loads.
        progress.setBackgroundColor(MUSE_BLUE)
        progress.visibility = View.INVISIBLE
        addView(progress, LayoutParams(0, geo.px(2)).apply { topMargin = height - geo.px(2) })
        addView(button(R.drawable.ic_close, context.getString(R.string.cd_close)) { host.close() },
            LayoutParams(size, size).apply { leftMargin = closeLeft; topMargin = top })
    }

    val typing get() = address.hasFocus()

    /** The site shown, and that Muse works on it; not while someone types. */
    fun showSite() {
        if (typing) return
        val site = SpaceControls.label(host.address)
        address.setText(if (museWorks) context.getString(R.string.browser_muse_working, site) else site)
    }

    fun showSite(url: String) = address.setText(SpaceControls.label(url))

    /** Muse works the page ([muse]), so nobody types; or the person does. */
    fun setMuseWorks(muse: Boolean) {
        museWorks = muse
        if (muse) endTyping()
        address.isClickable = !muse
        showSite()
    }

    /** The switch as it stands: blue while on. */
    fun showControl(on: Boolean) {
        val r = geo.pxF(20f)
        control.setText(R.string.browser_hand_to_muse)
        control.setTextColor(if (on) Color.WHITE else 0xB3FFFFFF.toInt())
        control.background = if (on) GradientDrawable().apply { cornerRadius = r; setColor(MUSE_BLUE) } else outline(r)
        control.isSelected = on
    }

    /** The desktop switch as it stands: blue while on. */
    fun showDesktop(on: Boolean) {
        val r = geo.pxF(20f)
        desktop.background = if (on) GradientDrawable().apply { cornerRadius = r; setColor(MUSE_BLUE) } else outline(r)
        desktop.isSelected = on
    }

    /** Points at the switch: a touch on the page did nothing because Muse works it. */
    fun nudgeControl() {
        control.animate().cancel()
        control.scaleX = 1.12f; control.scaleY = 1.12f
        control.animate().scaleX(1f).scaleY(1f).setDuration(260L).start()
    }

    fun endTyping() {
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(address.windowToken, 0)
        address.clearFocus()
    }

    /** How far the page has loaded; 100 takes the line away. */
    fun showProgress(percent: Int) {
        if (percent >= 100) { progress.visibility = View.INVISIBLE; return }
        progress.layoutParams = progress.layoutParams.apply { width = geo.widthPx * maxOf(percent, 5) / 100 }
        progress.visibility = View.VISIBLE
    }
}
