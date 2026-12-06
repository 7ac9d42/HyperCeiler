import android.graphics.Canvas
import android.graphics.Rect
import android.os.SystemClock
import com.sevtinge.hyperceiler.libhook.utils.hookapi.systemui.controlcenter.drawable.AmbientLightDrawable

private fun drawable(animate: Boolean, left: Int, top: Int, right: Int, bottom: Int): AmbientLightDrawable {
    SystemClock.now = 0
    val d = AmbientLightDrawable(animate)
    check(d.isReady)
    d.setBounds(left, top, right, bottom)
    d.setGradientColor(0xffff0000.toInt(), true)
    SystemClock.now = 800 // Past initial alpha ramp; coverage assertions cannot pass on transparent output.
    return d
}

private fun assertCoverage(canvas: Canvas, l: Int, t: Int, r: Int, b: Int) {
    var mismatches = 0
    var inside = 0
    var outside = 0
    for (y in 0 until canvas.height) for (x in 0 until canvas.width) {
        val expected = x in l until r && y in t until b
        val covered = canvas.covered(x, y)
        if (covered != expected) mismatches++
        if (covered && expected) inside++
        if (covered && !expected) outside++
    }
    check(mismatches == 0) { "simulated coverage expected [$l,$r)×[$t,$b); inside=$inside outside=$outside mismatches=$mismatches" }
}

fun main() {
    val tests = listOf<Pair<String, () -> Unit>>(
        "shifted bounds nonempty, no outside coverage" to {
            val canvas = Canvas()
            drawable(false, 17, 23, 177, 103).draw(canvas)
            assertCoverage(canvas, 17, 23, 177, 103)
        },
        "resizing old height is clipped to new bounds" to {
            val canvas = Canvas()
            val d = drawable(true, 17, 23, 177, 123)
            d.animateNextResize()
            d.setBounds(17, 23, 177, 103)
            d.draw(canvas)
            assertCoverage(canvas, 17, 23, 177, 103)
        },
        "origin bounds" to {
            val canvas = Canvas()
            drawable(false, 0, 0, 160, 80).draw(canvas)
            assertCoverage(canvas, 0, 0, 160, 80)
        },
        "empty bounds leave canvas untouched" to {
            val canvas = Canvas()
            val before = canvas.state
            drawable(false, 17, 23, 17, 103).draw(canvas)
            assertCoverage(canvas, 0, 0, 0, 0)
            check(canvas.state == before && canvas.saveCount == 1)
        },
        "caller clip and translation are honored and restored" to {
            val canvas = Canvas()
            canvas.save()
            canvas.translate(5f, 7f)
            canvas.clipRect(Rect(30, 40, 100, 90))
            val before = canvas.state
            drawable(false, 17, 23, 177, 103).draw(canvas)
            assertCoverage(canvas, 35, 47, 105, 97)
            check(canvas.state == before && canvas.saveCount == 2)
        },
        "draw exception restores caller state" to {
            val canvas = Canvas()
            canvas.translate(5f, 7f)
            val before = canvas.state
            canvas.failOnDraw = true
            val result = runCatching { drawable(false, 17, 23, 177, 103).draw(canvas) }
            check(result.exceptionOrNull()?.message == "test draw failure")
            check(canvas.state == before && canvas.saveCount == 1)
        }
    )
    val failures = tests.count { (name, test) ->
        val error = runCatching(test).exceptionOrNull()
        println(if (error == null) "PASS $name" else "FAIL $name: ${error.message}")
        error != null
    }
    check(failures == 0) { "$failures coverage/state mismatch(es)" }
}
