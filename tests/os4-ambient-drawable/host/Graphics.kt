package android.graphics

import kotlin.math.max
import kotlin.math.min

class Rect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val isEmpty get() = left >= right || top >= bottom
    fun width() = right - left
    fun height() = bottom - top
}

class ColorFilter
class Paint(var shader: RuntimeShader? = null, var alpha: Int = 255, var colorFilter: ColorFilter? = null)
object PixelFormat { const val TRANSLUCENT = -3 }
object Color {
    const val TRANSPARENT = 0
    fun red(c: Int) = c ushr 16 and 255
    fun green(c: Int) = c ushr 8 and 255
    fun blue(c: Int) = c and 255
    fun alpha(c: Int) = c ushr 24
}

// This is solid simulated coverage if the production alpha uniform is nonzero; no AGSL execution.
class RuntimeShader(source: String) {
    var opacity = 0f
        private set
    fun setFloatUniform(name: String, vararg values: Float) { check(name != "uGradientColor") }
    @JvmName("setFloatUniformArray")
    fun setFloatUniform(name: String, values: FloatArray) {
        if (name == "uGradientColor") opacity = values[3]
    }
    fun setIntUniform(name: String, value: Int) { }
}

class Canvas(val width: Int = 220, val height: Int = 150) {
    data class Clip(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun intersect(o: Clip) = Clip(max(left, o.left), max(top, o.top), min(right, o.right), min(bottom, o.bottom))
        fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
    }
    data class State(val clip: Clip, val x: Float = 0f, val y: Float = 0f)
    private val saves = mutableListOf<State>()
    var state = State(Clip(0f, 0f, width.toFloat(), height.toFloat()))
        private set
    val saveCount get() = saves.size + 1
    private val pixels = BooleanArray(width * height)
    var failOnDraw = false
    fun covered(x: Int, y: Int) = pixels[y * width + x]
    fun save(): Int { saves.add(state); return saves.size }
    fun restoreToCount(count: Int) { while (saves.size >= count) state = saves.removeAt(saves.lastIndex) }
    fun translate(x: Float, y: Float) { state = state.copy(x = state.x + x, y = state.y + y) }
    fun clipRect(r: Rect) {
        state = state.copy(clip = state.clip.intersect(at(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())))
    }
    private fun at(l: Float, t: Float, r: Float, b: Float) = Clip(l + state.x, t + state.y, r + state.x, b + state.y)
    fun drawRect(l: Float, t: Float, r: Float, b: Float, paint: Paint) {
        if (failOnDraw) throw IllegalStateException("test draw failure")
        if (paint.shader?.opacity == 0f || paint.alpha == 0) return
        val area = state.clip.intersect(at(l, t, r, b))
        for (y in 0 until height) for (x in 0 until width) {
            if (area.contains(x + .5f, y + .5f)) pixels[y * width + x] = true
        }
    }
}
