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
import android.view.accessibility.AccessibilityNodeInfo
import app.still.launcher.tracking
import kotlin.math.max

/** An on/off switch: a pill with a square knob that sits left or right. */
@SuppressLint("ViewConstructor")
class Switch(context: Context, private val colors: Colors, private val on: Boolean) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(context.dp(44), context.dp(26))

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val flat = colors.raised == colors.background
        paint.color = if (on) colors.accent else if (flat) colors.muted else colors.raised
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, paint)
        val inset = context.dp(4).toFloat()
        val size = h - inset * 2
        val left = if (on) width - inset - size else inset
        paint.color = if (on) colors.onAccent else if (flat) colors.background else colors.muted
        canvas.drawRoundRect(left, inset, left + size, inset + size, size * 0.35f, size * 0.35f, paint)
    }
}

/**
 * Drag the block to the far end to act: deliberate, without a dialog's worth of reading.
 * Screen readers and keyboards simply activate it.
 */
@SuppressLint("ViewConstructor")
class SlideControl(
    context: Context,
    private val style: Style,
    private val caption: String,
    private val icon: Icon,
    private val onSlid: () -> Unit,
) : View(context) {
    private val colors = style.colors
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inset = context.dp(6).toFloat()
    private var offset = 0f
    private var start = 0f

    init {
        isFocusable = true
        contentDescription = caption
        setOnClickListener { onSlid() }
    }

    private val thumb get() = height - inset * 2
    private val travel get() = max(1f, width - inset * 2 - thumb)

    private val iconPaint = Paint()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(context.dp(72), heightMeasureSpec))

    /** The block starts inside the back-gesture edge, which would otherwise take the drag. */
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, right - left, bottom - top))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Only a drag that begins on the block counts.
                if (event.x > inset * 2 + thumb) return false
                parent.requestDisallowInterceptTouchEvent(true)
                start = event.x - offset
            }
            MotionEvent.ACTION_MOVE -> offset = (event.x - start).coerceIn(0f, travel)
            MotionEvent.ACTION_UP -> {
                // A quick flick can lift well past the last movement reported.
                offset = (event.x - start).coerceIn(0f, travel)
                val done = offset >= travel * 0.85f
                offset = 0f
                if (done) {
                    let { Haptics.click(it) }
                    onSlid()
                }
            }
            MotionEvent.ACTION_CANCEL -> offset = 0f
        }
        invalidate()
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Button"
    }

    override fun onDraw(canvas: Canvas) {
        val round = style.radius
        paint.color = colors.raised
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), round, round, paint)

        paint.color = colors.muted
        paint.typeface = style.strong
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = context.dp(12).toFloat()
        paint.letterSpacing = tracking(0.16f)
        canvas.drawText(caption.uppercase(), width / 2f + thumb / 3, height / 2 + paint.textSize * 0.35f, paint)

        paint.color = colors.text
        val left = inset + offset
        canvas.drawRoundRect(left, inset, left + thumb, inset + thumb, round * 0.7f, round * 0.7f, paint)
        val side = thumb * 0.4f
        drawIcon(canvas, icon, left + (thumb - side) / 2, inset + (thumb - side) / 2, side, colors.surface, iconPaint)
    }
}
