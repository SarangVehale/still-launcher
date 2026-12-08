package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private fun View.click() = performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

/** Shared by the wheel and the knob: screen readers step them with scroll actions. */
abstract class Stepper(context: Context, private val onStep: (Int) -> Unit) : View(context) {
    protected fun step(delta: Int) {
        if (delta == 0) return
        click()
        onStep(delta)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isScrollable = true
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean = when (action) {
        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> true.also { step(1) }
        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> true.also { step(-1) }
        else -> super.performAccessibilityAction(action, arguments)
    }
}

/**
 * A strip of notches that turns under the finger, one step per notch, with a fixed mark in
 * the middle. Dragging up (or right to left) increases.
 */
@SuppressLint("ViewConstructor")
class Wheel(
    context: Context,
    private val colors: Colors,
    private val vertical: Boolean,
    description: String,
    onStep: (Int) -> Unit,
) : Stepper(context, onStep) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val notch = context.dp(12).toFloat()
    private var last = 0f
    private var carried = 0f
    private var turned = 0f
    private var stepped = false

    /** Called when a drag that changed something ends. */
    var onRelease: () -> Unit = {}

    init {
        contentDescription = description
        isFocusable = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val at = if (vertical) event.y else event.x
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                last = at
                carried = 0f
                stepped = false
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = last - at
                last = at
                carried += moved
                turned = (turned + moved) % notch
                val steps = (carried / notch).toInt()
                carried -= steps * notch
                step(steps)
                if (steps != 0) stepped = true
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (stepped) {
                // After this event, so that a rebuild does not remove the view mid-touch.
                post { onRelease() }
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val length = if (vertical) height else width
        val across = if (vertical) width else height
        paint.strokeWidth = context.dp(1).toFloat()
        paint.color = colors.muted
        paint.alpha = 0x55
        var at = notch - turned
        while (at < length - notch / 2) {
            stroke(canvas, at, across * 0.25f, across * 0.75f)
            at += notch
        }
        paint.color = colors.accent
        paint.strokeWidth = context.dp(3).toFloat()
        stroke(canvas, length / 2f, across * 0.22f, across * 0.78f)
    }

    private fun stroke(canvas: Canvas, at: Float, from: Float, to: Float) {
        if (vertical) canvas.drawLine(from, at, to, at, paint) else canvas.drawLine(at, from, at, to, paint)
    }
}

/** A round dial: turning it clockwise steps forward. */
@SuppressLint("ViewConstructor")
class Knob(context: Context, private val colors: Colors, description: String, onStep: (Int) -> Unit) :
    Stepper(context, onStep) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angle = -PI / 2
    private var last = 0.0
    private var carried = 0.0

    init {
        contentDescription = description
        isFocusable = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val now = atan2((event.y - height / 2f).toDouble(), (event.x - width / 2f).toDouble())
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                last = now
                carried = 0.0
            }
            MotionEvent.ACTION_MOVE -> {
                var turn = now - last
                if (turn > PI) turn -= 2 * PI
                if (turn < -PI) turn += 2 * PI
                last = now
                angle += turn
                carried += turn
                val steps = (carried / DETENT).toInt()
                carried -= steps * DETENT
                step(steps)
                invalidate()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val radius = minOf(width, height) / 2f - context.dp(4)
        paint.strokeWidth = context.dp(1).toFloat()
        paint.color = colors.muted
        paint.alpha = 0x66
        for (i in 0 until 40) {
            val a = i * PI / 20
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            canvas.drawLine(x + c * radius * 0.92f, y + s * radius * 0.92f, x + c * radius, y + s * radius, paint)
        }
        paint.color = colors.background
        canvas.drawCircle(x, y, radius * 0.82f, paint)
        paint.color = colors.accent
        canvas.drawCircle(
            x + cos(angle).toFloat() * radius * 0.6f, y + sin(angle).toFloat() * radius * 0.6f,
            context.dp(7).toFloat(), paint,
        )
    }

    private companion object {
        const val DETENT = PI / 10
    }
}

enum class Icon { HOME, TIMER, BAG, ROUTINE, STATS, SEARCH, PARACHUTE, SETTINGS, TOMATO, PLAY, BACK, UP, DOWN }

/** The launcher's own icons, drawn in a 24 by 24 box. */
fun drawIcon(canvas: Canvas, icon: Icon, left: Float, top: Float, size: Float, color: Int, paint: Paint) {
    val save = canvas.save()
    canvas.translate(left, top)
    canvas.scale(size / 24f, size / 24f)
    paint.reset()
    paint.isAntiAlias = true
    paint.color = color
    paint.strokeWidth = 2.2f
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    fun fill() { paint.style = Paint.Style.FILL }
    fun line() { paint.style = Paint.Style.STROKE }
    fun box(l: Float, t: Float, r: Float, b: Float, corner: Float = 2f) =
        canvas.drawRoundRect(l, t, r, b, corner, corner, paint)
    fun path(vararg points: Float, close: Boolean = false) {
        val p = Path()
        p.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) p.lineTo(points[i], points[i + 1])
        if (close) p.close()
        canvas.drawPath(p, paint)
    }
    when (icon) {
        Icon.HOME -> { line(); path(4f, 11f, 12f, 4f, 20f, 11f); path(6f, 10f, 6f, 20f, 18f, 20f, 18f, 10f) }
        Icon.TIMER -> {
            line(); canvas.drawCircle(12f, 13.5f, 7.5f, paint); path(12f, 13.5f, 12f, 9.5f); path(9.5f, 2.5f, 14.5f, 2.5f)
        }
        Icon.BAG -> {
            line(); box(4.5f, 8f, 19.5f, 21f, 4f); path(9f, 8f, 9f, 4f, 15f, 4f, 15f, 8f); path(8.5f, 14f, 15.5f, 14f)
        }
        Icon.ROUTINE -> {
            fill(); box(4f, 4f, 11f, 11f); box(13f, 4f, 20f, 11f); box(4f, 13f, 11f, 20f); box(13f, 13f, 20f, 20f)
        }
        Icon.STATS -> {
            fill(); box(4f, 12f, 7.5f, 20f, 1f); box(10.25f, 4f, 13.75f, 20f, 1f); box(16.5f, 9f, 20f, 20f, 1f)
        }
        Icon.SEARCH -> {
            line(); canvas.drawCircle(10.5f, 10.5f, 6f, paint); path(15f, 15f, 20f, 20f)
        }
        Icon.PARACHUTE -> {
            fill(); canvas.drawArc(3f, 3f, 21f, 19f, 180f, 180f, true, paint)
            line(); paint.strokeWidth = 1.5f; path(3.5f, 11.5f, 12f, 21f, 20.5f, 11.5f); path(12f, 11f, 12f, 21f)
        }
        Icon.SETTINGS -> {
            line(); path(4f, 7f, 20f, 7f); path(4f, 17f, 20f, 17f)
            fill(); box(13f, 4f, 18f, 10f, 1.5f); box(6f, 14f, 11f, 20f, 1.5f)
        }
        Icon.TOMATO -> {
            fill(); canvas.drawCircle(12f, 14f, 7.5f, paint)
            line(); path(8f, 5f, 12f, 7f, 16f, 5f); path(12f, 7f, 12f, 3f)
        }
        Icon.PLAY -> { fill(); path(8f, 5f, 19f, 12f, 8f, 19f, close = true) }
        Icon.BACK -> { line(); path(19f, 12f, 5f, 12f); path(11f, 6f, 5f, 12f, 11f, 18f) }
        Icon.UP -> { line(); path(6f, 15f, 12f, 9f, 18f, 15f) }
        Icon.DOWN -> { line(); path(6f, 9f, 12f, 15f, 18f, 9f) }
    }
    canvas.restoreToCount(save)
}

/** A square view holding one icon, centred. */
@SuppressLint("ViewConstructor")
class IconView(context: Context, private val icon: Icon, private val color: Int, private val size: Int = 22) :
    View(context) {
    private val paint = Paint()

    override fun onDraw(canvas: Canvas) {
        val side = context.dp(size).toFloat()
        drawIcon(canvas, icon, (width - side) / 2, (height - side) / 2, side, color, paint)
    }
}

/** Bars for a period; the selected one is in the accent colour. */
@SuppressLint("ViewConstructor")
class Bars(context: Context, private val colors: Colors) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var values = IntArray(0)
    private var selected = 0

    fun show(next: IntArray, mark: Int) {
        values = next
        selected = mark
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val gap = context.dp(3).toFloat()
        val wide = (width - gap * (values.size - 1)) / values.size
        val foot = height - context.dp(14).toFloat()
        val most = maxOf(values.max(), 1)
        for ((i, value) in values.withIndex()) {
            val x = i * (wide + gap)
            val tall = foot * value / most
            paint.color = if (i == selected) colors.accent else colors.text
            if (value > 0) canvas.drawRect(x, foot - maxOf(tall, gap), x + wide, foot, paint)
            paint.color = if (i == selected) colors.accent else colors.raised
            canvas.drawRect(x, height - wide.coerceAtMost(context.dp(6).toFloat()), x + wide, height.toFloat(), paint)
        }
    }
}

/** One block for each day of the unbroken run, six to a floor, built from the bottom. */
@SuppressLint("ViewConstructor")
class Tower(context: Context, private val colors: Colors, private val bricks: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        contentDescription = "Tower of $bricks blocks"
    }

    override fun onDraw(canvas: Canvas) {
        val gap = context.dp(4).toFloat()
        val side = (width - gap * (ACROSS - 1)) / ACROSS
        val floors = (height / (side + gap)).toInt()
        // Only the top floors of a very tall tower are shown.
        val skipped = maxOf(0, (bricks + ACROSS - 1) / ACROSS - floors)
        for (floor in 0 until floors) {
            for (column in 0 until ACROSS) {
                val index = (floor + skipped) * ACROSS + column
                paint.color = when {
                    index == bricks - 1 -> colors.accent
                    index < bricks -> colors.text
                    floor == 0 -> colors.raised
                    else -> continue
                }
                val x = column * (side + gap)
                val y = height - (floor + 1) * (side + gap) + gap
                canvas.drawRoundRect(x, y, x + side, y + side, gap, gap, paint)
            }
        }
    }

    private companion object {
        const val ACROSS = 6
    }
}
