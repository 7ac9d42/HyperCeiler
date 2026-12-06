package android.graphics

import kotlin.math.max
import kotlin.math.min

class Rect(var left: Int = 0, var top: Int = 0, var right: Int = 0, var bottom: Int = 0) {
    val isEmpty get() = left >= right || top >= bottom
    fun width() = right - left
    fun height() = bottom - top
    fun set(l: Int, t: Int, r: Int, b: Int) { left = l; top = t; right = r; bottom = b }
    fun set(other: Rect) = set(other.left, other.top, other.right, other.bottom)
}

class ColorFilter
class Paint(var color: Int = 0, var alpha: Int = 255, var colorFilter: ColorFilter? = null)
object PixelFormat { const val TRANSLUCENT = -3 }

// An axis-aligned coverage recorder, not a color compositor or a Skia implementation.
class Canvas {
    data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun intersect(o: Area) = Area(max(left, o.left), max(top, o.top), min(right, o.right), min(bottom, o.bottom))
    }
    data class Draw(val requested: Area, val visible: Area, val color: Int)
    private data class State(val x: Float, val y: Float, val clip: Area?)
    private var state = State(0f, 0f, null)
    private val saves = mutableListOf<State>()
    val draws = mutableListOf<Draw>()
    fun save(): Int { saves.add(state); return saves.size }
    fun restoreToCount(count: Int) { while (saves.size >= count) state = saves.removeAt(saves.lastIndex) }
    fun translate(x: Float, y: Float) { state = state.copy(x = state.x + x, y = state.y + y) }
    private fun area(l: Float, t: Float, r: Float, b: Float) = Area(l + state.x, t + state.y, r + state.x, b + state.y)
    fun clipRect(rect: Rect) {
        val clip = area(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat())
        state = state.copy(clip = state.clip?.intersect(clip) ?: clip)
    }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, paint: Paint) {
        val box = area(l, t, r, b)
        draws.add(Draw(box, state.clip?.intersect(box) ?: box, paint.color))
    }
    fun saveLayer(l: Float, t: Float, r: Float, b: Float, paint: Paint): Int = error("Alpha compositing is not modeled")
    fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, alpha: Int): Int = error("Crossfade is not modeled")
}
