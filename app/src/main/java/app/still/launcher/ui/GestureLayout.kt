package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Recognises swipes that may start anywhere, including on top of an app name. A direction
 * in which the content can still scroll is left to the scroll view.
 */
@SuppressLint("ViewConstructor")
class GestureLayout(context: Context, private val onSwipe: (Direction) -> Unit) : FrameLayout(context) {
    enum class Direction { UP, DOWN, LEFT, RIGHT }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val distance = context.dp(56)
    private var downX = 0f
    private var downY = 0f
    private var fired = false
    /** The finger went down on [scrollable]; elsewhere a swipe is always a gesture. */
    private var onScrollable = false

    var scrollable: View? = null

    /** True while a finger is down: rebuilding then would drop a slide or a drag. */
    var touching = false
        private set
    var pending: (() -> Unit)? = null

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) touching = true
        val handled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touching = false
            pending?.let {
                pending = null
                post(it)
            }
        }
        return handled
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                start(event)
                onScrollable = scrollable?.let { isOn(it, event) } == true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) < slop * 2 && abs(dy) < slop * 2) return false
                if (abs(dx) > abs(dy)) return true
                val canScroll = onScrollable && scrollable?.canScrollVertically(if (dy > 0) -1 else 1) == true
                return !canScroll
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(event)
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> if (!fired) detect(event)
        }
        return true
    }

    private fun isOn(view: View, event: MotionEvent): Boolean {
        // The visible window of a scrolled view starts at its scroll position, not at zero.
        val bounds = Rect(view.scrollX, view.scrollY, view.scrollX + view.width, view.scrollY + view.height)
        offsetDescendantRectToMyCoords(view, bounds)
        return bounds.contains(event.x.toInt(), event.y.toInt())
    }

    private fun start(event: MotionEvent) {
        downX = event.x
        downY = event.y
        fired = false
    }

    private fun detect(event: MotionEvent) {
        val dx = event.x - downX
        val dy = event.y - downY
        if (maxOf(abs(dx), abs(dy)) < distance) return
        fired = true
        onSwipe(
            if (abs(dy) >= abs(dx)) {
                if (dy > 0) Direction.DOWN else Direction.UP
            } else {
                if (dx > 0) Direction.RIGHT else Direction.LEFT
            },
        )
    }
}
