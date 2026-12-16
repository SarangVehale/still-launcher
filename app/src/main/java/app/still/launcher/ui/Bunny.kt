package app.still.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * A line-drawn bunny that keeps the timer company: it works or reads while you focus, naps,
 * bathes or paints through a break, and sits when nothing is running. Drawn here frame by frame,
 * a few times a second and only while it is on screen.
 */
class Bunny(context: Context, private val colors: Colors) : View(context) {
    enum class Mood { IDLE, FOCUS, BREAK }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private var mood = Mood.IDLE
    private var round = 0
    private var hopFrom = -HOP_MS
    private var shown = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** [round] picks the scene, so that each round brings a different one. */
    fun show(mood: Mood, round: Int) {
        if (shown && mood == this.mood && round == this.round) return
        // A little hop when one round or break gives way to the next.
        if (shown && mood != Mood.IDLE && this.mood != Mood.IDLE) hopFrom = SystemClock.uptimeMillis()
        shown = true
        this.mood = mood
        this.round = round
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn in a 120 by 100 box, then fitted.
        val scale = minOf(width / 120f, height / 100f, context.dp(2).toFloat())
        if (scale < context.dp(1) * 0.6f) return
        val moving = ValueAnimator.areAnimatorsEnabled()
        val time = SystemClock.uptimeMillis()
        // A frame with the eyes open stands in when animations are turned off.
        val frame = if (moving) (time / FRAME_MS).toInt() else 5
        canvas.translate(width / 2f - 60 * scale, height / 2f - 50 * scale)
        canvas.scale(scale, scale)
        val since = time - hopFrom
        if (moving && since < HOP_MS) canvas.translate(0f, -9f * abs(sin(since * 2 * PI / HOP_MS)).toFloat())
        when (mood) {
            Mood.IDLE -> sit(canvas, frame)
            Mood.FOCUS -> if (round % 2 == 0) read(canvas, frame) else type(canvas, frame)
            Mood.BREAK -> when (round % 3) {
                0 -> nap(canvas, frame)
                1 -> bathe(canvas, frame)
                else -> paintPicture(canvas, frame)
            }
        }
        if (moving) postInvalidateDelayed(if (since < HOP_MS) 40L else FRAME_MS)
    }

    // --- Scenes ---

    private fun sit(canvas: Canvas, frame: Int) {
        ground(canvas, 90f)
        oval(canvas, 40f, 56f, 80f, 90f)
        oval(canvas, 42f, 82f, 56f, 92f)
        oval(canvas, 64f, 82f, 78f, 92f)
        val twitch = if (frame % 29 in 0..1) 8f else 0f
        head(canvas, 60f, 46f, if (frame % 23 == 0) Eyes.SHUT else Eyes.OPEN, twitch)
    }

    private fun type(canvas: Canvas, frame: Int) {
        oval(canvas, 44f, 52f, 84f, 84f)
        head(canvas, 64f, 42f, if (frame % 27 == 0) Eyes.SHUT else Eyes.OPEN)
        // Glasses.
        ring(canvas, 55f, 45f, 6f)
        ring(canvas, 73f, 45f, 6f)
        line(canvas, 61f, 45f, 67f, 45f)
        // The laptop, its lid towards us.
        shape(colors.accent) {
            moveTo(46f, 60f); lineTo(84f, 60f); lineTo(80f, 84f); lineTo(50f, 84f); close()
        }.let { canvas.draw(it, colors.accent) }
        dot(canvas, 65f, 72f, 2.2f)
        line(canvas, 8f, 84f, 112f, 84f)
        val left = if (frame % 4 < 2) 0f else 2f
        oval(canvas, 36f, 74f + left, 48f, 83f + left)
        oval(canvas, 82f, 76f - left, 94f, 85f - left)
        // A glass with a straw.
        shape(colors.background) { moveTo(16f, 66f); lineTo(30f, 66f); lineTo(27f, 84f); lineTo(19f, 84f); close() }
            .let { canvas.draw(it, colors.background) }
        line(canvas, 18f, 72f, 29f, 72f)
        line(canvas, 25f, 72f, 30f, 56f)
    }

    private fun read(canvas: Canvas, frame: Int) {
        ground(canvas, 90f)
        oval(canvas, 40f, 54f, 80f, 90f)
        head(canvas, 60f, 42f, if (frame % 31 == 0) Eyes.SHUT else Eyes.DOWN)
        val book = shape(colors.accent) {
            moveTo(60f, 66f); quadTo(48f, 58f, 34f, 64f); lineTo(36f, 84f); quadTo(48f, 79f, 60f, 86f)
            quadTo(72f, 79f, 84f, 84f); lineTo(86f, 64f); quadTo(72f, 58f, 60f, 66f); close()
        }
        canvas.draw(book, colors.accent)
        line(canvas, 60f, 66f, 60f, 86f)
        line(canvas, 41f, 69f, 53f, 70f)
        line(canvas, 67f, 70f, 79f, 69f)
        // Every so often a page goes over.
        val turn = frame % 40
        if (turn < 4) {
            val x = 80f - 13f * turn
            curve(canvas, 60f, 66f, (60f + x) / 2, 50f, x, 66f)
        }
        oval(canvas, 29f, 70f, 40f, 80f)
        oval(canvas, 80f, 70f, 91f, 80f)
    }

    private fun nap(canvas: Canvas, frame: Int) {
        val breath = (sin(frame * 2 * PI / 20) * 1.6).toFloat()
        ground(canvas, 86f)
        oval(canvas, 48f, 58f - breath, 100f, 86f)
        oval(canvas, 90f, 62f, 104f, 76f)
        canvas.save()
        canvas.rotate(-14f, 42f, 66f)
        head(canvas, 42f, 66f, Eyes.SHUT, 0f, lying = true)
        canvas.restore()
        oval(canvas, 52f, 78f, 66f, 87f)
        flower(canvas, 16f, 82f)
        flower(canvas, 108f, 84f)
        flower(canvas, 78f, 92f)
        flower(canvas, 30f, 93f)
        for (i in 0..2) {
            val t = (frame + i * 8) % 24 / 24f
            zed(canvas, 58f + 22f * t + 3f * i, 44f - 34f * t, 3f + 3f * t)
        }
    }

    private fun bathe(canvas: Canvas, frame: Int) {
        val bob = if (frame % 12 < 6) 0f else 1f
        head(canvas, 60f, 52f + bob, Eyes.HAPPY)
        // A folded towel on its head.
        box(canvas, 50f, 31f + bob, 70f, 40f + bob, colors.accent)
        // The water hides the rest of the bunny.
        box(canvas, 18f, 66f, 102f, 82f, colors.background, outline = false)
        line(canvas, 20f, 66f, 40f, 66f)
        line(canvas, 80f, 66f, 100f, 66f)
        curve(canvas, 44f, 70f, 60f, 74f, 76f, 70f)
        val stones = floatArrayOf(16f, 70f, 20f, 82f, 34f, 88f, 50f, 90f, 68f, 90f, 84f, 88f, 100f, 82f, 104f, 70f)
        for (i in stones.indices step 2) {
            oval(canvas, stones[i] - 10f, stones[i + 1] - 6f, stones[i] + 10f, stones[i + 1] + 7f)
        }
        for (i in 0..2) {
            val t = (frame + i * 7) % 21 / 21f
            val x = 24f + 36f * i
            val y = 46f - 30f * t
            if (t < 0.85f) curve(canvas, x, y, x + 7f, y - 5f, x, y - 11f)
        }
    }

    private fun paintPicture(canvas: Canvas, frame: Int) {
        ground(canvas, 92f)
        oval(canvas, 24f, 56f, 60f, 92f)
        head(canvas, 42f, 46f, if (frame % 25 == 0) Eyes.SHUT else Eyes.OPEN)
        // The easel and its canvas, which fills stroke by stroke.
        line(canvas, 78f, 70f, 72f, 92f)
        line(canvas, 104f, 70f, 110f, 92f)
        box(canvas, 74f, 36f, 108f, 70f, colors.background)
        val strokes = frame / 8 % 5
        if (strokes > 0) curve(canvas, 79f, 62f, 86f, 48f, 92f, 62f, colors.accent)
        if (strokes > 1) curve(canvas, 89f, 62f, 96f, 52f, 103f, 62f, colors.accent)
        if (strokes > 2) ring(canvas, 98f, 45f, 4f, colors.accent)
        if (strokes > 3) line(canvas, 79f, 64f, 103f, 64f, colors.accent)
        val reach = if (frame % 6 < 3) 0f else 4f
        line(canvas, 62f, 70f, 76f + reach, 56f - reach)
        dot(canvas, 76f + reach, 56f - reach, 2.4f, colors.accent)
        oval(canvas, 56f, 64f, 68f, 74f)
    }

    // --- The bunny's head ---

    private enum class Eyes { OPEN, DOWN, SHUT, HAPPY }

    private fun head(canvas: Canvas, x: Float, y: Float, eyes: Eyes, twitch: Float = 0f, lying: Boolean = false) {
        ear(canvas, x - 10f, y - 14f, if (lying) -55f else -10f)
        ear(canvas, x + 10f, y - 14f, (if (lying) -25f else 12f) + twitch)
        // Wider than tall, so that it reads as soft.
        oval(canvas, x - 23f, y - 18f, x + 23f, y + 17f)
        val eye = if (eyes == Eyes.DOWN) y + 5f else y + 2f
        for (side in floatArrayOf(-9f, 9f)) {
            when (eyes) {
                Eyes.OPEN, Eyes.DOWN -> dot(canvas, x + side, eye, 1.9f)
                Eyes.SHUT -> curve(canvas, x + side - 3f, eye, x + side, eye + 2.5f, x + side + 3f, eye)
                Eyes.HAPPY -> curve(canvas, x + side - 3f, eye + 1f, x + side, eye - 3f, x + side + 3f, eye + 1f)
            }
        }
        paint.style = Paint.Style.FILL
        paint.color = BLUSH
        canvas.drawOval(x - 19f, y + 4f, x - 11f, y + 9f, paint)
        canvas.drawOval(x + 11f, y + 4f, x + 19f, y + 9f, paint)
        curve(canvas, x - 3f, y + 7f, x - 1.5f, y + 9.5f, x, y + 7f)
        curve(canvas, x, y + 7f, x + 1.5f, y + 9.5f, x + 3f, y + 7f)
    }

    private fun ear(canvas: Canvas, x: Float, y: Float, angle: Float) {
        canvas.save()
        canvas.rotate(angle, x, y)
        oval(canvas, x - 6.5f, y - 26f, x + 6.5f, y + 6f)
        paint.style = Paint.Style.FILL
        paint.color = BLUSH
        canvas.drawOval(x - 2.5f, y - 20f, x + 2.5f, y - 4f, paint)
        canvas.restore()
    }

    // --- Pieces ---

    private fun flower(canvas: Canvas, x: Float, y: Float) {
        for ((dx, dy) in PETALS) oval(canvas, x + dx - 3f, y + dy - 3f, x + dx + 3f, y + dy + 3f)
        dot(canvas, x, y, 2f, colors.accent)
    }

    private fun zed(canvas: Canvas, x: Float, y: Float, size: Float) {
        line(canvas, x, y, x + size, y)
        line(canvas, x + size, y, x, y + size)
        line(canvas, x, y + size, x + size, y + size)
    }

    private fun ground(canvas: Canvas, y: Float) = line(canvas, 14f, y, 106f, y)

    private fun stroke(color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = color
    }

    private fun shape(fill: Int, build: Path.() -> Unit): Path = path.apply { reset(); build() }

    /** Fills, then outlines, so that what is drawn later covers what came before. */
    private fun Canvas.draw(shape: Path, fill: Int) {
        paint.style = Paint.Style.FILL
        paint.color = fill
        drawPath(shape, paint)
        stroke(colors.text)
        drawPath(shape, paint)
    }

    private fun oval(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        paint.style = Paint.Style.FILL
        paint.color = colors.background
        canvas.drawOval(left, top, right, bottom, paint)
        stroke(colors.text)
        canvas.drawOval(left, top, right, bottom, paint)
    }

    private fun box(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, fill: Int, outline: Boolean = true) {
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawRoundRect(left, top, right, bottom, 3f, 3f, paint)
        if (!outline) return
        stroke(colors.text)
        canvas.drawRoundRect(left, top, right, bottom, 3f, 3f, paint)
    }

    private fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int = colors.text) {
        stroke(color)
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun curve(canvas: Canvas, x1: Float, y1: Float, cx: Float, cy: Float, x2: Float, y2: Float, color: Int = colors.text) {
        stroke(color)
        path.reset()
        path.moveTo(x1, y1)
        path.quadTo(cx, cy, x2, y2)
        canvas.drawPath(path, paint)
    }

    private fun ring(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int = colors.text) {
        stroke(color)
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun dot(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int = colors.text) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    private companion object {
        const val FRAME_MS = 170L
        const val HOP_MS = 900L
        const val BLUSH = 0x70FF8FA3
        val PETALS = listOf(0f to -4f, 4f to -1f, 2f to 3.5f, -2f to 3.5f, -4f to -1f)
    }
}
