package io.github.muserooms.ui.full

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.ImageView

/** A picture, whole and as large as the screen lets it be. */
internal class FullPicture(context: Context, picture: Bitmap, override val title: String, override val place: FullContent.Place? = null) : FullContent {
    override val view: View = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageBitmap(picture)
    }
}
