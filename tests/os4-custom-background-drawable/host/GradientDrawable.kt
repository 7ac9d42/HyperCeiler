package android.graphics.drawable

import android.graphics.Canvas

class GradientDrawable : Drawable() {
    var gradientType = LINEAR_GRADIENT
    var gradientRadius = 0f
    var orientation = Orientation.LEFT_RIGHT
    var colors = IntArray(0)
    override fun draw(canvas: Canvas) { /* No gradient compositing in the coverage recorder. */ }
    enum class Orientation { LEFT_RIGHT }
    companion object {
        const val LINEAR_GRADIENT = 0
        const val RADIAL_GRADIENT = 1
    }
}
