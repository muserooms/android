package io.github.muserooms.ui.glass

import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import io.github.muserooms.ui.room.RoomView
import io.github.muserooms.ui.standby.CardGlass
import io.github.muserooms.ui.standby.roundedOutline

/**
 * Frosted glass behind the cards over the [room], drawn with every frame of its video ([SceneGl]).
 * Where GL fails, the cards are plain grey.
 */
internal class LiveGlass(private val room: RoomView, private val scene: SceneGl) : CardGlass {
    private class Glass(val host: FrameLayout, val view: TextureView)

    private val glasses = mutableListOf<Glass>()
    private var last = emptyList<SceneGl.Pane>()
    private val origin = IntArray(2)
    private val at = IntArray(2)

    init {
        // Before each frame of the screen: a card, or the scene, may be on its way.
        val follow = ViewTreeObserver.OnPreDrawListener { refresh(); true }
        room.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(follow)
            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(follow)
        })
        if (room.isAttachedToWindow) room.viewTreeObserver.addOnPreDrawListener(follow)
    }

    override fun frost(card: FrameLayout, radius: Float, tint: Int): FrameLayout {
        card.clipToOutline = true
        card.outlineProvider = roundedOutline(radius)
        card.background = null
        val view = TextureView(card.context).apply {
            isOpaque = false
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = refresh(force = true)
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = refresh(force = true)
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { scene.leave(st); return true }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
        card.addView(view, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        card.addView(View(card.context).apply { setBackgroundColor(tint) }, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        glasses += Glass(card, view)
        return card
    }

    override fun forget(card: FrameLayout) { glasses.removeAll { it.host === card } }

    private fun goPlain() {
        for (g in glasses) {
            g.view.visibility = View.INVISIBLE
            g.host.setBackgroundColor(PLAIN)
        }
        glasses.clear()
    }

    /** Tells where the cards are now, if any has moved. New frames of the video need no word from here. */
    private fun refresh(force: Boolean = false) {
        if (scene.failed) return goPlain()
        val box = room.sceneBox()
        room.getLocationOnScreen(origin)
        val now = if (box == null) emptyList() else glasses.mapNotNull { g ->
            val texture = g.view.surfaceTexture
            if (texture == null || !g.host.isShown || g.host.width == 0) return@mapNotNull null
            g.host.getLocationOnScreen(at)
            // In screen px: the cards' layer may be scaled.
            val w = g.host.width * room.cardScale
            val h = g.host.height * room.cardScale
            val part = box.behind((at[0] - origin[0]).toFloat(), (at[1] - origin[1]).toFloat(), w, h) ?: return@mapNotNull null
            SceneGl.Pane(texture, (w / 2).toInt().coerceAtLeast(2), (h / 2).toInt().coerceAtLeast(2), part)
        }
        glasses.forEach { g -> g.view.alpha = if (box == null) 0f else 1f }
        if (!force && now == last) return
        last = now
        scene.setPanes(now)
    }

    private companion object {
        /** Under the card's tint. */
        const val PLAIN = 0xFF4A4D55.toInt()
    }
}
