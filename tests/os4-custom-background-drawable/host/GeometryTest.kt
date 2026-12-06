import android.graphics.Canvas
import android.graphics.Canvas.Area
import android.graphics.Paint
import android.graphics.drawable.Drawable
import com.sevtinge.hyperceiler.libhook.rules.systemui.controlcenter.media3.CustomBackgroundDrawableOS4
import com.sevtinge.hyperceiler.libhook.utils.hookapi.systemui.controlcenter.media.MediaViewColorConfig

private val cover = Paint(color = 1)

private fun artwork(style: Int, right: Int, bottom: Int): Canvas.Draw {
    val art = object : Drawable() {
        override fun draw(canvas: Canvas) = canvas.drawRect(
            bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(), cover
        )
    }
    val d = CustomBackgroundDrawableOS4(art, MediaViewColorConfig(0, 0, 0, 0), style, false)
    val canvas = Canvas()
    d.setBounds(20, 5, right, bottom)
    d.draw(canvas)
    return canvas.draws.single { it.color == cover.color }
}

fun main() {
    val cases = listOf(
        Triple("tall style 4", artwork(4, 80, 105).visible, Area(20f, 25f, 80f, 85f)),
        Triple("wide style 4", artwork(4, 120, 65).visible, Area(60f, 5f, 120f, 65f)),
        Triple("square style 4", artwork(4, 80, 65).visible, Area(20f, 5f, 80f, 65f)),
        Triple("wide style 1 keeps centered oversized artwork", artwork(1, 120, 65).requested, Area(20f, -15f, 120f, 85f))
    )
    val failures = cases.count { (name, actual, expected) ->
        println("${if (actual == expected) "PASS" else "FAIL"} $name actual=$actual expected=$expected")
        actual != expected
    }
    check(failures == 0) { "$failures coverage mismatch(es)" }
}
