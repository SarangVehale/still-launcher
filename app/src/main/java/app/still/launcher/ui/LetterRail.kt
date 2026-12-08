package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min

/**
 * A to Z down the right edge. Touch and slide: the letters bend away from the thumb and
 * the app list follows. Only the narrow strip at the edge takes touches, so the room the
 * bend needs does not block anything underneath.
 *
 * Screen readers skip it: All apps is reachable from search.
 */
@SuppressLint("ViewConstructor")
class LetterRail(context: Context, private val style: Style, private val onLetter: (Char) -> Unit) :
    View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = this@LetterRail.style.strong
    }
    private val row = 22 * density
    private val strip = 36 * density
    private val reach = 80 * density
    private val bend = 52 * density

    private val edge = Rect()
    private val excluded = listOf(edge)

    private var touch = -1f
    private var active = -1

    var letters: List<Char> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wanted = (letters.size * row).toInt()
        val available = MeasureSpec.getSize(heightMeasureSpec)
        // Letters squeezed below a readable size are worse than none.
        val fits = available >= letters.size * 11 * density
        setMeasuredDimension((strip + bend + 40 * density).toInt(), if (fits) min(wanted, available) else 0)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // Ask the system not to read a drag on the rail as the back gesture.
        if (Build.VERSION.SDK_INT >= 29) {
            edge.set((width - strip).toInt(), 0, width, height)
            systemGestureExclusionRects = excluded
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty() || height == 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.x < width - strip) return false
                parent.requestDisallowInterceptTouchEvent(true)
                follow(event.y)
            }
            MotionEvent.ACTION_MOVE -> follow(event.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private fun follow(y: Float) {
        touch = y
        val index = (y / (height.toFloat() / letters.size)).toInt().coerceIn(0, letters.lastIndex)
        if (index != active) {
            active = index
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onLetter(letters[index])
        }
        invalidate()
    }

    private fun release() {
        touch = -1f
        active = -1
        invalidate()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) release()
    }

    override fun onDraw(canvas: Canvas) {
        if (letters.isEmpty() || height == 0) return
        val slot = height.toFloat() / letters.size
        val x = width - strip / 2
        val size = min(11 * density, slot * 0.75f)
        for ((i, letter) in letters.withIndex()) {
            val y = (i + 0.5f) * slot
            val distance = if (touch < 0) reach else min(abs(y - touch), reach)
            val pull = if (touch < 0) 0f else ((cos(Math.PI * distance / reach) + 1) / 2).toFloat()
            val chosen = i == active
            paint.textSize = size * (1 + pull * 0.5f) * if (chosen) 1.8f else 1f
            val cx = x - bend * pull - if (chosen) 18 * density else 0f
            // The letter under the thumb sits in a round block of the accent colour.
            if (chosen) {
                paint.color = style.colors.accent
                canvas.drawRoundRect(cx - 20 * density, y - 20 * density, cx + 20 * density, y + 20 * density,
                    14 * density, 14 * density, paint)
            }
            paint.color = when {
                chosen -> style.colors.onAccent
                pull > 0.3f -> style.colors.text
                else -> style.colors.muted
            }
            canvas.drawText(letter.toString(), cx, y + paint.textSize * 0.35f, paint)
        }
    }
}
