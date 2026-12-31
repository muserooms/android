package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Outline
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundedBg

/** The tag of the picture in an app's badge. */
internal const val NOTICE_ICON = "notice-icon"
private const val NOTICE_LETTER = "notice-letter"
private val NOTICE_COLORS = intArrayOf(
    0xFF34A853.toInt(), 0xFF1A6EF0.toInt(), 0xFFE8453C.toInt(), 0xFFF29900.toInt(),
    0xFF8E44AD.toInt(), 0xFF00897B.toInt(), 0xFF5C6BC0.toInt(), 0xFFD81B60.toInt(),
)

internal fun showNoticeIcon(view: ImageView, bmp: Bitmap) {
    view.setImageBitmap(bmp)
    (view.parent as? View)?.background = null
    ((view.parent as? android.view.ViewGroup)?.findViewWithTag<View>(NOTICE_LETTER))?.visibility = View.GONE
}

/** A rounded square like the phone's own icons; the initial on the app's colour until its icon loads. */
internal fun Context.appBadge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float): FrameLayout {
    val badge = FrameLayout(this).apply {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
        background = roundedBg(noticeColor(app), radius)
    }
    badge.addView(label(name.take(1).uppercase(), letterSize, true).apply { tag = NOTICE_LETTER },
        FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; tag = NOTICE_ICON }
    badge.addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    icon?.let { showNoticeIcon(image, it) }
    return badge
}

/** A steady colour per app for the initial, before or without its icon. */
internal fun noticeColor(app: String): Int = NOTICE_COLORS[(app.hashCode() and 0x7fffffff) % NOTICE_COLORS.size]
