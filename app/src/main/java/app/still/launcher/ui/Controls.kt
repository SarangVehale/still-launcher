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

private fun View.click() = Haptics.tap(this)

/** The base of the wheel: screen readers step it with scroll actions. */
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

enum class Icon { HOME, TIMER, BAG, ROUTINE, STATS, SEARCH, PARACHUTE, SETTINGS, TOMATO, PLAY, BACK, UP, DOWN, PAUSE, SKIP, RESTART, CLOSE, SHIELD, INFO, SUN, SAVE }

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
        Icon.PAUSE -> { line(); path(9f, 6f, 9f, 18f); path(15f, 6f, 15f, 18f) }
        Icon.SKIP -> { fill(); path(6f, 6f, 15f, 12f, 6f, 18f, close = true); line(); path(18f, 6f, 18f, 18f) }
        Icon.RESTART -> {
            line()
            canvas.drawArc(5f, 5f, 19f, 19f, -60f, 300f, false, paint)
            path(9.5f, 3.5f, 6.8f, 7.2f, 11.2f, 8.2f)
        }
        Icon.CLOSE -> { line(); path(7f, 7f, 17f, 17f); path(17f, 7f, 7f, 17f) }
        Icon.SHIELD -> { line(); path(12f, 3f, 19f, 6f, 19f, 12f, 12f, 21f, 5f, 12f, 5f, 6f, close = true) }
        Icon.INFO -> { line(); canvas.drawCircle(12f, 12f, 8.5f, paint); path(12f, 11f, 12f, 16.5f); fill(); canvas.drawCircle(12f, 7.8f, 1.3f, paint) }
        Icon.SUN -> {
            line(); canvas.drawCircle(12f, 12f, 4.2f, paint)
            path(12f, 3f, 12f, 5.5f); path(12f, 18.5f, 12f, 21f); path(3f, 12f, 5.5f, 12f); path(18.5f, 12f, 21f, 12f)
            path(5.6f, 5.6f, 7.4f, 7.4f); path(16.6f, 16.6f, 18.4f, 18.4f); path(5.6f, 18.4f, 7.4f, 16.6f); path(16.6f, 7.4f, 18.4f, 5.6f)
        }
        Icon.SAVE -> { line(); path(12f, 4f, 12f, 15f); path(7f, 10.5f, 12f, 15.5f, 17f, 10.5f); path(5f, 19f, 19f, 19f) }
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
    private var labels = emptyList<String>()
    private var selected = -1

    /** Called with the bar under the finger. */
    var onPick: ((Int) -> Unit)? = null

    fun show(next: IntArray, mark: Int, names: List<String>) {
        values = next
        labels = names
        selected = mark
        isFocusable = true
        invalidate()
    }

    fun mark(index: Int) {
        selected = index
        invalidate()
    }

    private fun pick(index: Int) {
        val bar = index.coerceIn(values.indices)
        if (bar == selected) return
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onPick?.invoke(bar)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (values.isEmpty() || width == 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                // A drag along the bars is ours, not a home screen swipe.
                parent.requestDisallowInterceptTouchEvent(true)
                pick((event.x * values.size / width).toInt())
            }
        }
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        val step = when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 1
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -1
            else -> return super.performAccessibilityAction(action, arguments)
        }
        if (values.isNotEmpty()) pick(selected + step)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val gap = context.dp(if (values.size > 14) 3 else 8).toFloat()
        val wide = (width - gap * (values.size - 1)) / values.size
        val text = context.dp(11).toFloat()
        val foot = height - text - context.dp(8)
        val most = maxOf(values.max(), 1)
        val round = minOf(wide / 2, context.dp(5).toFloat())
        paint.textSize = text
        paint.textAlign = Paint.Align.CENTER
        for ((i, value) in values.withIndex()) {
            val x = i * (wide + gap)
            // An empty bar is a stub, so that the period keeps its shape without clutter.
            paint.color = when {
                i == selected -> colors.accent
                value > 0 -> colors.text
                else -> colors.raised
            }
            val tall = if (value > 0) maxOf(foot * value / most, round * 2) else context.dp(5).toFloat()
            canvas.drawRoundRect(x, foot - tall, x + wide, foot, round, round, paint)
            paint.color = if (i == selected) colors.accent else colors.muted
            val label = labels.getOrElse(i) { "" }
            if (label.isNotEmpty()) canvas.drawText(label, x + wide / 2, height - context.dp(1).toFloat(), paint)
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

/** One circle for each round of a Pomodoro, filled as its focus time is finished. */
class Dots(context: Context, private val colors: Colors) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var count = 0
    private var filled = 0

    fun show(count: Int, filled: Int) {
        if (count == this.count && filled == this.filled) return
        this.count = count
        this.filled = filled
        contentDescription = "$filled of $count rounds done"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = context.dp(5).toFloat()
        val step = radius * 3.2f
        var x = width / 2f - step * (count - 1) / 2f
        for (i in 0 until count) {
            paint.style = if (i < filled) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth = context.dp(1).toFloat() * 1.5f
            paint.color = if (i < filled) colors.accent else colors.muted
            canvas.drawCircle(x, height / 2f, radius, paint)
            x += step
        }
    }
}

/** A line drawing of a potted plant that gains a leaf with each finished round. */
class Plant(context: Context, private val colors: Colors) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var leaves = -1

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun show(rounds: Int) {
        if (rounds == leaves) return
        leaves = rounds
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn in a 100 by 120 box, then fitted.
        val scale = minOf(width / 100f, height / 120f, context.dp(2).toFloat())
        if (scale < context.dp(1) * 0.6f) return
        canvas.translate(width / 2f - 50 * scale, height / 2f - 60 * scale)
        canvas.scale(scale, scale)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        val path = Path()
        paint.color = colors.accent
        path.moveTo(30f, 86f); path.lineTo(70f, 86f); path.lineTo(64f, 114f); path.lineTo(36f, 114f); path.close()
        canvas.drawPath(path, paint)
        canvas.drawLine(27f, 80f, 73f, 80f, paint)
        canvas.drawLine(27f, 80f, 30f, 86f, paint)
        canvas.drawLine(73f, 80f, 70f, 86f, paint)
        paint.color = colors.text
        val tip = 58f - 6f * leaves.coerceIn(0, 8)
        canvas.drawLine(50f, 80f, 50f, tip, paint)
        fun leaf(y: Float, side: Float, size: Float) {
            path.reset()
            path.moveTo(50f, y)
            path.quadTo(50f + side * size * 0.3f, y - size * 0.75f, 50f + side * size, y - size * 0.55f)
            path.quadTo(50f + side * size * 0.7f, y + size * 0.1f, 50f, y)
            canvas.drawPath(path, paint)
        }
        // The first two are there from the start.
        leaf(tip + 2f, -1f, 12f)
        leaf(tip + 2f, 1f, 12f)
        for (i in 0 until leaves.coerceIn(0, 8)) leaf(74f - 6f * i, if (i % 2 == 0) -1f else 1f, 22f - i)
    }
}
