// SPDX-License-Identifier: AGPL-3.0-or-later

import android.content.Context
import android.view.MotionEvent
import android.view.View
import com.sevtinge.hyperceiler.libhook.rules.systemui.lockscreen.LockScreenDoubleTapToSleep
import com.sevtinge.hyperceiler.libhook.rules.systemui.lockscreen.System as TouchClock
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.InflateHook

private data class Touch(val time: Long, val x: Float, val y: Float)

private val first = Touch(10_000L, 40f, 60f)
private val second = Touch(10_100L, 44f, 65f)

private fun View.press(touch: Touch): Boolean {
    TouchClock.now = touch.time
    return dispatch(MotionEvent(MotionEvent.ACTION_DOWN, touch.x, touch.y))
}

private fun newView(locked: Boolean = true) = View(Context(locked)).also {
    InflateHook.callback(InflateHook.Param(it))
}

private fun verifyThreshold(label: String, touch: Touch, matched: Boolean, locked: Boolean = true) {
    val view = newView(locked)
    check(!view.press(first))
    check(!view.press(touch))
    check(view.clicks == 2) { "$label: click dispatch changed" }
    check(view.context.keyguardReads == (if (matched) 1 else 0)) { "$label: lock check count changed" }
    val expectedSleep = if (matched && locked) listOf(1_000L) else emptyList()
    check(view.context.sleepRequests == expectedSleep) { "$label: unexpected power requests" }
    println("$label: lock checks=${view.context.keyguardReads}, sleep requests=${view.context.sleepRequests.size}")
}

fun main() {
    LockScreenDoubleTapToSleep.init()
    val view = newView()
    check(!view.press(first))
    val other = newView()
    check(!other.press(second) && other.context.sleepRequests.isEmpty())
    check(!view.press(second) && view.context.sleepRequests == listOf(1_000L))
    check(!view.dispatch(MotionEvent(1, second.x, second.y)) && view.clicks == 2)
    check(!view.press(second) && view.context.sleepRequests.size == 1) // matched pair was reset

    verifyThreshold("249 ms and 99 px on both axes", Touch(first.time + 249L, first.x + 99f, first.y + 99f), true)
    verifyThreshold("250 ms", second.copy(time = first.time + 250L), false)
    verifyThreshold("100 px horizontally", second.copy(x = first.x + 100f), false)
    verifyThreshold("100 px vertically", second.copy(y = first.y + 100f), false)
    verifyThreshold("valid pair while unlocked", second, true, locked = false)
    println("PASS: repeated presses, thresholds, lock gate and clicks")
}
