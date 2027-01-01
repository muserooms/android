package io.github.muserooms.ui.common

import android.content.Context
import android.widget.ScrollView

/** As tall as what it holds, up to [most] px. More than that scrolls in [whenMore] px, which should cut a row: that tells there are more. */
internal class ShortScroll(context: Context, private val most: Int, private val whenMore: Int) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        if (measuredHeight > most) super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(whenMore, MeasureSpec.EXACTLY))
    }
}
