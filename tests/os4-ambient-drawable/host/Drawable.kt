package android.graphics.drawable

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Rect

abstract class Drawable {
    var bounds = Rect(0, 0, 0, 0)
        private set
    val callback: Any? = null
    var isVisible = true
        private set
    fun setBounds(l: Int, t: Int, r: Int, b: Int) {
        bounds = Rect(l, t, r, b)
        onBoundsChange(bounds)
    }
    fun invalidateSelf() { }
    protected open fun onBoundsChange(bounds: Rect) { }
    abstract fun draw(p0: Canvas)
    abstract fun getOpacity(): Int
    abstract fun setAlpha(p0: Int)
    abstract fun setColorFilter(p0: ColorFilter?)
    open fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = visible != isVisible
        isVisible = visible
        return changed
    }
}
