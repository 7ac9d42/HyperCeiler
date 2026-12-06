package com.sevtinge.hyperceiler.libhook.utils.api

// Host substitute for the resize helper; clip tests observe STARTING before interpolation.
object MathUtils {
    fun linearInterpolate(start: Int, stop: Int, fraction: Float) = start + ((stop - start) * fraction).toInt()
}
