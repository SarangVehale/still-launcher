package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/**
 * A month as a calendar, Monday first, with a bunny stamped on each day that had focus enough to
 * count. [minutes] holds the focus time of each day of the month, in order.
 */
class Stamps(context: Context, private val colors: Colors) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var minutes = IntArray(0)
    private var blank = 0
    private var enough = 1
    private var selected = -1

    /** Called with the day under the finger, counted from 0. */
    var onPick: ((Int) -> Unit)? = null

    /** [leading] is how many weekdays of the first week belong to the month before. */
    fun show(next: IntArray, leading: Int, atLeast: Int, mark: Int) {
        minutes = next
        blank = leading
        enough = atLeast
        selected = mark
        isFocusable = true
        invalidate()
    }

    fun mark(index: Int) {
        selected = index
        invalidate()
    }

    private val rows get() = (blank + minutes.size + 6) / 7

    override fun onDraw(canvas: Canvas) {
        if (minutes.isEmpty()) return
        val wide = width / 7f
        val high = height.toFloat() / rows
        val radius = minOf(wide, high) * 0.4f
        for (day in minutes.indices) {
            val cell = day + blank
            val x = wide * (cell % 7 + 0.5f)
            val y = high * (cell / 7 + 0.5f)
            if (day == selected) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dp(2).toFloat()
                paint.color = colors.text
                canvas.drawCircle(x, y, radius * 1.15f, paint)
            }
            if (minutes[day] >= enough) {
                stamp(canvas, x, y, radius)
            } else {
                paint.style = Paint.Style.FILL
                paint.color = colors.muted
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = minOf(radius * 0.95f, context.dp(13).toFloat())
                canvas.drawText("${day + 1}", x, y + paint.textSize * 0.36f, paint)
            }
        }
    }

    /** The bunny's face in a disc of the accent colour. */
    private fun stamp(canvas: Canvas, x: Float, y: Float, r: Float) {
        paint.style = Paint.Style.FILL
        paint.color = colors.accent
        canvas.drawCircle(x, y, r, paint)
        paint.color = colors.surface
        canvas.drawOval(x - r * 0.4f, y - r * 0.78f, x - r * 0.08f, y + r * 0.1f, paint)
        canvas.drawOval(x + r * 0.08f, y - r * 0.78f, x + r * 0.4f, y + r * 0.1f, paint)
        canvas.drawOval(x - r * 0.62f, y - r * 0.18f, x + r * 0.62f, y + r * 0.68f, paint)
        paint.color = colors.accent
        canvas.drawCircle(x - r * 0.26f, y + r * 0.2f, r * 0.09f, paint)
        canvas.drawCircle(x + r * 0.26f, y + r * 0.2f, r * 0.09f, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (minutes.isEmpty()) return false
        if (event.action == MotionEvent.ACTION_UP) {
            val column = (event.x / (width / 7f)).toInt().coerceIn(0, 6)
            val row = (event.y / (height.toFloat() / rows)).toInt().coerceIn(0, rows - 1)
            val day = row * 7 + column - blank
            if (day in minutes.indices) {
                performClick()
                onPick?.invoke(day)
            }
        }
        return true
    }
}
