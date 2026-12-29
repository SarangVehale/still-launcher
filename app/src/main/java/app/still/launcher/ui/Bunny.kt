package app.still.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import app.still.launcher.StillApp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * A round little bunny with one floppy ear that keeps the timer company: it writes or types while
 * you focus, naps, bathes or paints through a break, and sits when nothing is running. Drawn here
 * about seven times a second, only while it is on screen.
 *
 * It breathes, blinks and lets the floppy ear lag behind, and each scene has something it does
 * every few seconds. Its own colours are fixed, like a sticker's; whatever lies on the background
 * takes the theme's.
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
        wake()
    }

    /** The bunny alone and still, centred on [x], [y] inside a disc of radius [r]: the calendar's stamp. */
    fun stamp(canvas: Canvas, x: Float, y: Float, r: Float) {
        // It spans x 29 to 91 and y 24 to 90 of its own box.
        val scale = r * 1.64f / 66f
        canvas.save()
        canvas.translate(x - 60f * scale, y - 57f * scale)
        canvas.scale(scale, scale)
        bunny(canvas, 0f, 60f, 90f, 60f, 50f, Eyes.OPEN)
        canvas.restore()
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn in a 120 by 100 box, then fitted.
        val scale = minOf(width / 120f, height / 100f, context.dp(2).toFloat())
        if (scale < context.dp(1) * 0.6f) return
        val now = SystemClock.uptimeMillis()
        val allowed = ValueAnimator.areAnimatorsEnabled() && StillApp.instance.prefs.bunnyMoves
        // It moves for a little while after something happens, then sits still: a screen that is
        // not changing should cost the phone nothing.
        val moving = allowed && now < awakeUntil
        // Seconds, kept small so that a Float holds it finely. A still picture stands in when
        // animations are off.
        val t = if (moving) (now % LOOP_MS) / 1000f else STILL_AT
        // A moving frame is drawn small into a bitmap and enlarged, which costs the phone much less
        // than having every curve rebuilt at full size on each frame. A still picture is drawn once, sharp.
        val c = if (moving) frame() else canvas
        c.translate(width / 2f - 60 * scale, height / 2f - 50 * scale)
        c.scale(scale, scale)
        val since = now - hopFrom
        if (moving && since < HOP_MS) hop(c, since / HOP_MS.toFloat())
        when (mood) {
            // Late at night it is asleep, which says what the hour says.
            Mood.IDLE -> if (lateNight()) nap(c, t) else sit(c, t)
            Mood.FOCUS -> if (round % 2 == 0) write(c, t) else type(c, t)
            Mood.BREAK -> when (round % 3) {
                0 -> nap(c, t)
                1 -> bathe(c, t)
                else -> paintPicture(c, t)
            }
        }
        if (moving) {
            canvas.drawBitmap(frame!!, null, target.apply { set(0, 0, width, height) }, enlarge)
            val next = if (since < HOP_MS) HOP_FRAME_MS else FRAME_MS
            // One more picture when it settles, so that the still one replaces the last moving one.
            postInvalidateDelayed(if (now + next >= awakeUntil) maxOf(awakeUntil - now, 1L) + 20 else next)
        } else if (allowed) {
            // Sitting still, it stirs briefly now and then so that it is plainly not frozen.
            removeCallbacks(stir)
            postDelayed(stir, STIR_EVERY_MS)
        }
    }

    private var awakeUntil = 0L

    private val stir = Runnable { wake(STIR_MS) }

    /** Moves it for a little while: something has happened, or someone has touched the screen. */
    fun wake(forMs: Long = ACTIVE_MS) {
        val until = SystemClock.uptimeMillis() + forMs
        if (until <= awakeUntil) return
        awakeUntil = until
        invalidate()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) wake() else removeCallbacks(stir)
    }

    private var frame: Bitmap? = null
    private val frameCanvas = Canvas()
    private val target = Rect()
    private val enlarge = Paint(Paint.FILTER_BITMAP_FLAG)

    /** A cleared canvas over the small bitmap, scaled so that drawing still uses the view's own pixels. */
    private fun frame(): Canvas {
        val w = (width * SMALL).toInt().coerceAtLeast(1)
        val h = (height * SMALL).toInt().coerceAtLeast(1)
        var bitmap = frame
        if (bitmap == null || bitmap.width != w || bitmap.height != h) {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            frame = bitmap
            frameCanvas.setBitmap(bitmap)
        }
        bitmap.eraseColor(Color.TRANSPARENT)
        frameCanvas.setMatrix(null)
        frameCanvas.scale(w / width.toFloat(), h / height.toFloat())
        return frameCanvas
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(stir)
        super.onDetachedFromWindow()
        frameCanvas.setBitmap(null)
        frame = null
    }

    private fun lateNight() = java.time.LocalTime.now().hour.let { it >= 23 || it < 5 }

    // --- Scenes ---

    private fun sit(canvas: Canvas, t: Float) {
        // Now and then it looks about, and every so often it bounces for joy.
        val look = 2.6f * (during(t, 9f, 2f, 1.6f) - during(t, 9f, 4.2f, 1.6f))
        val joy = t % 11f - 7.5f
        shadow(canvas, 60f, 91f, 34f)
        canvas.save()
        if (joy in 0f..0.9f) hop(canvas, joy / 0.9f)
        breathe(canvas, t, 60f, 90f)
        bunny(canvas, t, 60f, 90f, 60f, 50f, if (joy in 0f..1.6f) Eyes.HAPPY else blink(t), look = look)
        feet(canvas, 60f, 91f, 13f)
        curve(canvas, 45f, 70f, 45f, 78f, 52f, 77f, INK)
        curve(canvas, 75f, 70f, 75f, 78f, 68f, 77f, INK)
        canvas.restore()
        val rise = t % 11f - 8.3f
        if (rise in 0f..2f) heart(canvas, 22f, 48f - 10f * rise, 3.4f)
        twinkle(canvas, t, 98f, 40f)
    }

    private fun write(canvas: Canvas, t: Float) {
        val beat = t % 10f
        val rubbing = beat in 6.4f..8.2f
        // It writes in little bursts, the paw creeping along the line.
        val busy = !rubbing && beat % 1.7f < 1.2f
        val scribble = if (busy) sin(t * 10f) * 1.6f else 0f
        val along = if (rubbing) 0f else (beat % 3.4f) * 1.4f
        canvas.save()
        breathe(canvas, t, 60f, 86f)
        bunny(canvas, t, 60f, 86f, 60f, 48f, if (rubbing) Eyes.SHUT else blink(t), tilt = scribble * 0.5f)
        canvas.restore()
        line(canvas, 8f, 84f, 112f, 84f)
        // The notebook.
        shape(WHITE) { moveTo(58f, 84f); lineTo(40f, 80f); lineTo(43f, 72f); lineTo(58f, 75f); lineTo(73f, 72f); lineTo(80f, 80f); close() }
            .let { canvas.draw(it, WHITE) }
        line(canvas, 58f, 75f, 58f, 84f, INK, 1.3f)
        line(canvas, 45f, 76f, 54f, 77.5f, PENCIL, 1f)
        line(canvas, 45f, 79f, 52f, 80f, PENCIL, 1f)
        line(canvas, 63f, 77.5f, 63f + 3f * along.coerceAtMost(3f), 77.5f - along.coerceAtMost(3f) * 0.5f, PENCIL, 1f)
        // Every other time round, a page goes over.
        val turn = (t % 20f - 4f) / 0.6f
        if (turn in 0f..1f) {
            val x = 78f - 36f * ease(turn)
            curve(canvas, 58f, 75f, (58f + x) / 2, 62f, x, 77f, INK)
        }
        if (rubbing) {
            // A paw up to rub one eye.
            val round = sin(t * 9f) * 1.8f
            val up = ease(minOf((beat - 6.4f) * 4f, (8.2f - beat) * 4f, 1f))
            paw(canvas, 40f + 8f * up + round, 80f - 17f * up, 7f, 5.5f, -30f * up)
        } else {
            paw(canvas, 40f, 80f, 7f, 5.5f, -12f)
        }
        canvas.save()
        canvas.translate(scribble + along - 2f, scribble * 0.4f)
        canvas.save()
        canvas.rotate(28f, 78f, 74f)
        shape(colors.accent) { moveTo(75.5f, 58f); lineTo(80.5f, 58f); lineTo(80.5f, 76f); lineTo(78f, 81f); lineTo(75.5f, 76f); close() }
            .let { canvas.draw(it, colors.accent, 1.5f) }
        line(canvas, 75.5f, 62f, 80.5f, 62f, INK, 1.2f)
        canvas.restore()
        paw(canvas, 77f, 78f, 7f, 5.5f, 12f)
        canvas.restore()
        drink(canvas, 16f, 84f)
        box(canvas, 92f, 78f, 114f, 84f, colors.accent)
        box(canvas, 94f, 72f, 112f, 78f, WHITE)
    }

    private fun type(canvas: Canvas, t: Float) {
        val beat = t % 11f
        // Pleased with itself once in a while.
        val pleased = beat in 7.5f..9.3f
        val busy = !pleased && beat % 2.3f < 1.7f
        val left = if (busy) abs(sin(t * 6f)) * 3f else 0f
        val right = if (busy) abs(sin(t * 6f + 1.6f)) * 3f else 0f
        canvas.save()
        breathe(canvas, t, 62f, 82f)
        bunny(canvas, t, 62f, 82f, 60f, 49f, if (pleased) Eyes.HAPPY else blink(t))
        ring(canvas, 50.5f, 57.5f, 6.4f, INK, 1.3f)
        ring(canvas, 73.5f, 57.5f, 6.4f, INK, 1.3f)
        curve(canvas, 56.9f, 57f, 62f, 54.5f, 67.1f, 57f, INK, 1.3f)
        canvas.restore()
        line(canvas, 8f, 86f, 112f, 86f)
        // The laptop, its lid towards us.
        shape(colors.accent) { moveTo(44f, 70.5f); lineTo(80f, 70.5f); lineTo(77.5f, 86f); lineTo(46.5f, 86f); close() }
            .let { canvas.draw(it, colors.accent) }
        heart(canvas, 62f, 78f, 2.8f)
        paw(canvas, 40f, 84f - left, 7f, 5f)
        paw(canvas, 84f, 84f - right, 7f, 5f)
        drink(canvas, 18f, 86f)
        val rise = beat - 7.5f
        if (rise in 0f..1.8f) heart(canvas, 100f, 52f - 10f * rise, 3.2f)
    }

    private fun nap(canvas: Canvas, t: Float) {
        // One slow breath every four seconds, and a bubble that grows and shrinks with it.
        val breath = wave(t, 4f)
        shape(CLOUD) {
            moveTo(18f, 86f)
            cubicTo(6f, 86f, 8f, 70f, 22f, 72f); cubicTo(22f, 62f, 40f, 60f, 46f, 68f)
            cubicTo(56f, 58f, 80f, 58f, 86f, 68f); cubicTo(100f, 62f, 116f, 72f, 108f, 80f)
            cubicTo(116f, 86f, 104f, 92f, 94f, 90f); lineTo(26f, 90f); cubicTo(20f, 92f, 14f, 90f, 18f, 86f); close()
        }.let { canvas.draw(it, CLOUD) }
        canvas.save()
        canvas.scale(1f - 0.02f * breath, 1f + 0.045f * breath, 54f, 82f)
        canvas.rotate(-9f, 54f, 70f)
        earUp(canvas, 42f, 52f, -62f + 2f * breath + 9f * flick(t, 7f))
        earFlop(canvas, 58f, 50f, 6f + 3f * wave(t - 0.5f, 4f))
        blob(canvas, 54f, 82f, 62f, 36f)
        face(canvas, 52f, 66f, Eyes.SHUT)
        canvas.restore()
        paw(canvas, 42f, 79f, 6.5f, 4.5f)
        paw(canvas, 66f, 78f, 6.5f, 4.5f)
        val size = 3.6f + 2.2f * breath
        oval(canvas, 57f + size * 0.4f, 71f - size * 0.3f, size, size, BUBBLE, 1.1f)
        for (i in 0..2) {
            val p = (t / 3.6f + i / 3f) % 1f
            zed(canvas, 80f + 24f * p + 3f * sin(p * 6f), 46f - 34f * p, 3f + 4f * p, fade(p))
        }
    }

    private fun bathe(canvas: Canvas, t: Float) {
        val bob = 1.4f * wave(t, 2.6f)
        canvas.save()
        canvas.translate(0f, bob)
        breathe(canvas, t, 60f, 82f)
        bunny(canvas, t, 60f, 82f, 54f, 44f, if (t % 9f in 6f..7.4f) blink(t) else Eyes.HAPPY)
        // A folded towel on its head.
        shape(WHITE) {
            moveTo(46f, 38f); cubicTo(46f, 30f, 74f, 30f, 74f, 38f); cubicTo(74f, 43f, 46f, 43f, 46f, 38f); close()
        }.let { canvas.draw(it, WHITE) }
        line(canvas, 50f, 35f, 51f, 41f, colors.accent, 1.8f)
        line(canvas, 70f, 35f, 69f, 41f, colors.accent, 1.8f)
        canvas.restore()
        shape(WHITE) {
            moveTo(16f, 70f); lineTo(104f, 70f); cubicTo(104f, 88f, 94f, 92f, 84f, 92f); lineTo(36f, 92f)
            cubicTo(26f, 92f, 16f, 88f, 16f, 70f); close()
        }.let { canvas.draw(it, WHITE) }
        line(canvas, 19f, 80f, 101f, 80f, colors.accent, 2.5f)
        for (i in FOAM.indices step 3) {
            val jiggle = 0.7f * wave(t + i * 0.21f, 1.9f)
            oval(canvas, FOAM[i], FOAM[i + 1] + jiggle, FOAM[i + 2], FOAM[i + 2], FOAM_FILL, 1.4f)
        }
        paw(canvas, 46f, 70f + bob * 0.5f, 6f, 5f)
        paw(canvas, 74f, 70f - bob * 0.5f, 6f, 5f)
        // The duck rocks on the foam.
        canvas.save()
        canvas.rotate(9f * wave(t, 1.8f), 93f, 60f)
        oval(canvas, 93f, 56f, 6f, 5f, YELLOW)
        oval(canvas, 97f, 50f, 4f, 3.8f, YELLOW)
        dot(canvas, 98f, 49.5f, 0.8f, INK)
        shape(colors.accent) { moveTo(100f, 50f); lineTo(104f, 51f); lineTo(100f, 52.5f); close() }
            .let { canvas.draw(it, colors.accent, 1f) }
        canvas.restore()
        for (i in 0..2) {
            val p = (t / 3f + i * 0.37f) % 1f
            val x = STEAM[i]
            val y = 46f - 24f * p
            curve(canvas, x, y, x + 6f, y - 5f, x, y - 11f, faded(colors.text, fade(p)), 1.4f)
        }
    }

    private fun paintPicture(canvas: Canvas, t: Float) {
        // A picture takes twelve seconds, the last three spent admiring it.
        val beat = t % 12f
        val done = beat > 9f
        val dab = if (done) 0f else sin(t * 5.5f)
        shadow(canvas, 42f, 92f, 30f)
        // The easel.
        line(canvas, 80f, 72f, 73f, 92f)
        line(canvas, 104f, 72f, 111f, 92f)
        line(canvas, 92f, 72f, 92f, 88f)
        box(canvas, 72f, 40f, 112f, 72f, WHITE)
        val grass = ease(((beat - 0.5f) / 2.5f).coerceIn(0f, 1f))
        if (grass > 0f) curve(canvas, 76f, 68f, 76f + 16f * grass, 68f - 16f * grass, 76f + 32f * grass, 68f, GRASS, 3f)
        val bloom = ease(((beat - 3.3f) / 2.5f).coerceIn(0f, 1f))
        if (bloom > 0f) dot(canvas, 92f, 56f, 9f * bloom, BLUSH)
        val sun = ease(((beat - 6.2f) / 2f).coerceIn(0f, 1f))
        if (sun > 0f) dot(canvas, 101f, 48f, 4f * sun, YELLOW)
        canvas.save()
        breathe(canvas, t, 42f, 90f)
        bunny(canvas, t, 42f, 90f, 54f, 46f, if (done) Eyes.HAPPY else blink(t), look = if (done) 0f else 2f, tilt = dab)
        feet(canvas, 42f, 91f, 12f)
        // A beret.
        shape(colors.accent) { moveTo(36f, 46f); cubicTo(30f, 36f, 56f, 34f, 52f, 44f); close() }
            .let { canvas.draw(it, colors.accent, 1.6f) }
        oval(canvas, 45f, 40f, 2f, 1.6f, colors.accent, 1.2f)
        canvas.restore()
        val x = 62f + 2.5f * dab
        val y = 76f + 3f * (if (done) 0f else sin(t * 3.5f))
        line(canvas, x, y, x + 14f, y - 14f)
        canvas.save()
        canvas.rotate(45f, x + 15f, y - 15f)
        oval(canvas, x + 15f, y - 15f, 2.6f, 3.4f, colors.accent, 1f)
        canvas.restore()
        paw(canvas, x, y, 6f, 5.5f)
        paw(canvas, 30f, 78f, 5f, 6f, 20f)
        if (done) {
            twinkle(canvas, t, 67f, 36f)
            twinkle(canvas, t + 0.5f, 115f, 34f)
        }
    }

    // --- The bunny ---

    private enum class Eyes { OPEN, SHUT, HAPPY }

    /** Ears, body and face, standing on [ground]. [look] shifts the face, [tilt] leans the head. */
    private fun bunny(
        canvas: Canvas, t: Float, x: Float, ground: Float, width: Float, height: Float, eyes: Eyes,
        look: Float = 0f, tilt: Float = 0f,
    ) {
        val top = ground - height
        canvas.save()
        canvas.rotate(tilt, x, ground)
        earUp(canvas, x - 13f, top + 9f, -8f + 10f * flick(t, 5.3f) - look)
        // The floppy ear follows the breath a moment late.
        earFlop(canvas, x + 11f, top + 9f, 5f * wave(t - 0.55f, BREATH) - look + tilt)
        blob(canvas, x, ground, width, height)
        face(canvas, x + look, ground - height * 0.5f, eyes)
        canvas.restore()
    }

    /** Head and body in one soft shape, a little wider at the bottom. */
    private fun blob(canvas: Canvas, x: Float, ground: Float, width: Float, height: Float) {
        val top = ground - height
        fun px(f: Float) = x + f * width
        fun py(f: Float) = top + f * height
        shape(CREAM) {
            moveTo(px(0f), py(0f))
            cubicTo(px(0.29f), py(0f), px(0.45f), py(0.19f), px(0.45f), py(0.43f))
            cubicTo(px(0.45f), py(0.54f), px(0.52f), py(0.63f), px(0.51f), py(0.78f))
            cubicTo(px(0.50f), py(0.93f), px(0.40f), py(1f), px(0.24f), py(1f))
            lineTo(px(-0.24f), py(1f))
            cubicTo(px(-0.40f), py(1f), px(-0.50f), py(0.93f), px(-0.51f), py(0.78f))
            cubicTo(px(-0.52f), py(0.63f), px(-0.45f), py(0.54f), px(-0.45f), py(0.43f))
            cubicTo(px(-0.45f), py(0.19f), px(-0.29f), py(0f), px(0f), py(0f))
            close()
        }.let { canvas.draw(it, CREAM) }
    }

    private fun face(canvas: Canvas, x: Float, y: Float, eyes: Eyes) {
        for (side in SIDES) {
            val eye = x + side * 11.5f
            fill(BLUSH and 0x00FFFFFF or (0x8C shl 24))
            canvas.drawOval(x + side * 17f - 5.2f, y + 1.7f, x + side * 17f + 5.2f, y + 7.9f, paint)
            when (eyes) {
                Eyes.OPEN -> {
                    fill(INK)
                    canvas.drawOval(eye - 2.3f, y - 2.7f, eye + 2.3f, y + 2.7f, paint)
                    dot(canvas, eye - 0.7f, y - 1f, 0.8f, WHITE)
                }
                Eyes.SHUT -> curve(canvas, eye - 3f, y, eye, y + 2.4f, eye + 3f, y, INK, 1.6f)
                Eyes.HAPPY -> curve(canvas, eye - 3f, y + 1f, eye, y - 3f, eye + 3f, y + 1f, INK, 1.6f)
            }
        }
        val mouth = y + 3.6f
        curve(canvas, x - 3.4f, mouth, x - 1.7f, mouth + 2.8f, x, mouth + 0.4f, INK, 1.3f)
        curve(canvas, x, mouth + 0.4f, x + 1.7f, mouth + 2.8f, x + 3.4f, mouth, INK, 1.3f)
        fill(NOSE)
        canvas.drawOval(x - 1.3f, mouth - 1.2f, x + 1.3f, mouth + 0.6f, paint)
    }

    private fun earUp(canvas: Canvas, x: Float, y: Float, angle: Float) {
        canvas.save()
        canvas.rotate(angle, x, y)
        shape(CREAM) {
            moveTo(x - 7f, y + 5f)
            cubicTo(x - 10f, y - 12f, x - 8f, y - 25f, x, y - 25f)
            cubicTo(x + 8f, y - 25f, x + 10f, y - 12f, x + 7f, y + 5f)
        }.let { canvas.draw(it, CREAM) }
        shape(PINK) {
            moveTo(x - 3f, y - 3f)
            cubicTo(x - 5f, y - 13f, x - 4f, y - 20f, x, y - 20f)
            cubicTo(x + 4f, y - 20f, x + 5f, y - 13f, x + 3f, y - 3f)
            close()
        }
        fill(PINK)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    private fun earFlop(canvas: Canvas, x: Float, y: Float, angle: Float) {
        canvas.save()
        canvas.rotate(angle, x, y)
        shape(CREAM) {
            moveTo(x - 7f, y + 4f)
            cubicTo(x - 8f, y - 14f, x + 1f, y - 22f, x + 11f, y - 19f)
            cubicTo(x + 21f, y - 16f, x + 25f, y - 4f, x + 19f, y - 1f)
            cubicTo(x + 13f, y + 2f, x + 10f, y - 9f, x + 6f, y - 9f)
            cubicTo(x + 6f, y - 4f, x + 7f, y, x + 7f, y + 4f)
        }.let { canvas.draw(it, CREAM) }
        shape(PINK) {
            moveTo(x + 9f, y - 14f)
            cubicTo(x + 15f, y - 13f, x + 20f, y - 7f, x + 18f, y - 4f)
            cubicTo(x + 15f, y - 3f, x + 13f, y - 11f, x + 9f, y - 14f)
            close()
        }
        fill(PINK)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    private fun paw(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float, angle: Float = 0f) {
        canvas.save()
        canvas.rotate(angle, x, y)
        oval(canvas, x, y, rx, ry, CREAM)
        canvas.restore()
    }

    private fun feet(canvas: Canvas, x: Float, ground: Float, gap: Float) {
        for (side in SIDES) {
            oval(canvas, x + side * gap, ground - 2.5f, 8f, 5.5f, CREAM)
            fill(PINK)
            canvas.drawOval(x + side * gap - 3.4f, ground - 4.3f, x + side * gap + 3.4f, ground + 0.7f, paint)
        }
    }

    // --- Motion ---

    /** A swing between -1 and 1 every [period] seconds. */
    private fun wave(t: Float, period: Float) = sin(t * 2f * PI.toFloat() / period)

    private fun ease(p: Float) = p * p * (3f - 2f * p)

    /** Rises to 1 and falls back, for [length] seconds from [from] in each [period]. */
    private fun during(t: Float, period: Float, from: Float, length: Float): Float {
        val p = (t % period - from) / length
        return if (p < 0f || p > 1f) 0f else ease(minOf(p * 4f, (1f - p) * 4f, 1f))
    }

    /** Two quick twitches every [period] seconds. */
    private fun flick(t: Float, period: Float): Float {
        val p = t % period
        return if (p < 0.5f) abs(sin(p * 4f * PI.toFloat())) else 0f
    }

    /** Eyes shut for a moment every few seconds, and twice in a row every third time. */
    private fun blink(t: Float): Eyes {
        val p = t % 10.5f
        val shut = p in 3.1f..3.28f || p in 6.7f..6.88f || p in 10f..10.16f || p in 10.3f..10.46f
        return if (shut) Eyes.SHUT else Eyes.OPEN
    }

    private fun breathe(canvas: Canvas, t: Float, x: Float, ground: Float) {
        val b = wave(t, BREATH)
        canvas.scale(1f - 0.012f * b, 1f + 0.024f * b, x, ground)
    }

    /** A crouch, a stretched leap and a squashed landing, [p] running from 0 to 1. */
    private fun hop(canvas: Canvas, p: Float) {
        val (up, squash) = when {
            p < 0.2f -> 0f to 0.12f * sin(p / 0.2f * PI.toFloat() / 2)
            p < 0.75f -> sin((p - 0.2f) / 0.55f * PI.toFloat()) * 11f to -0.08f
            else -> 0f to 0.14f * sin((p - 0.75f) / 0.25f * PI.toFloat())
        }
        canvas.translate(0f, -up)
        canvas.scale(1f + squash * 0.7f, 1f - squash, 60f, 90f)
    }

    private fun fade(p: Float) = (minOf(p * 5f, (1f - p) * 3f, 1f) * 255).toInt().coerceIn(0, 255)

    private fun faded(color: Int, alpha: Int) = color and 0x00FFFFFF or (alpha shl 24)

    // --- Pieces ---

    private fun shadow(canvas: Canvas, x: Float, y: Float, half: Float) {
        fill(faded(colors.text, 0x1A))
        canvas.drawOval(x - half, y - 3.2f, x + half, y + 3.2f, paint)
    }

    private fun drink(canvas: Canvas, x: Float, ground: Float) {
        shape(WHITE) { moveTo(x - 7f, ground - 17f); lineTo(x + 7f, ground - 17f); lineTo(x + 5f, ground); lineTo(x - 5f, ground); close() }
            .let { canvas.draw(it, WHITE) }
        shape(TEA) { moveTo(x - 6f, ground - 11f); lineTo(x + 6f, ground - 11f); lineTo(x + 4.5f, ground - 1f); lineTo(x - 4.5f, ground - 1f); close() }
        fill(TEA)
        canvas.drawPath(path, paint)
        // The straw is ink in the glass and the theme's colour above it, where it meets the background.
        line(canvas, x + 1f, ground - 10f, x + 3f, ground - 17f, INK, 1.8f)
        line(canvas, x + 3f, ground - 17f, x + 6f, ground - 27f, colors.text, 1.8f)
        line(canvas, x + 6f, ground - 27f, x + 10f, ground - 27f, colors.text, 1.8f)
        dot(canvas, x - 1.5f, ground - 5f, 1.2f, INK)
        dot(canvas, x + 2f, ground - 3f, 1.2f, INK)
    }

    private fun heart(canvas: Canvas, x: Float, y: Float, r: Float) {
        shape(BLUSH) {
            moveTo(x, y + r)
            cubicTo(x - 2 * r, y - r * 0.4f, x - r * 0.6f, y - r * 1.6f, x, y - r * 0.5f)
            cubicTo(x + r * 0.6f, y - r * 1.6f, x + 2 * r, y - r * 0.4f, x, y + r)
            close()
        }.let { canvas.draw(it, BLUSH, 1.2f) }
    }

    /** A four-pointed sparkle that swells and shrinks. */
    private fun twinkle(canvas: Canvas, t: Float, x: Float, y: Float) {
        val r = 3.4f + 1.4f * wave(t, 1.4f)
        shape(colors.accent) {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r); quadTo(x, y, x - r, y); quadTo(x, y, x, y - r); close()
        }.let { canvas.draw(it, colors.accent, 0.8f, colors.accent) }
    }

    private fun zed(canvas: Canvas, x: Float, y: Float, size: Float, alpha: Int) {
        val color = faded(colors.text, alpha)
        line(canvas, x, y, x + size, y, color, 1.6f)
        line(canvas, x + size, y, x, y + size, color, 1.6f)
        line(canvas, x, y + size, x + size, y + size, color, 1.6f)
    }

    private fun fill(color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    private fun stroke(color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
    }

    private fun shape(fill: Int, build: Path.() -> Unit): Path = path.apply { reset(); build() }

    /** Fills, then outlines, so that what is drawn later covers what came before. */
    private fun Canvas.draw(shape: Path, fill: Int, width: Float = LINE, outline: Int = INK) {
        fill(fill)
        drawPath(shape, paint)
        stroke(outline, width)
        drawPath(shape, paint)
    }

    private fun oval(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float, fill: Int, width: Float = LINE) {
        fill(fill)
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, paint)
        stroke(INK, width)
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, paint)
    }

    private fun box(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, fill: Int) {
        fill(fill)
        canvas.drawRoundRect(left, top, right, bottom, 2f, 2f, paint)
        stroke(INK, LINE)
        canvas.drawRoundRect(left, top, right, bottom, 2f, 2f, paint)
    }

    private fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int = colors.text, width: Float = LINE) {
        stroke(color, width)
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun curve(
        canvas: Canvas, x1: Float, y1: Float, cx: Float, cy: Float, x2: Float, y2: Float,
        color: Int, width: Float = LINE,
    ) {
        stroke(color, width)
        path.reset()
        path.moveTo(x1, y1)
        path.quadTo(cx, cy, x2, y2)
        canvas.drawPath(path, paint)
    }

    private fun ring(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int, width: Float) {
        stroke(color, width)
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun dot(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        fill(color)
        canvas.drawCircle(x, y, radius, paint)
    }

    private companion object {
        const val FRAME_MS = 130L
        /** How long it moves after something happens, how often it stirs when still, and for how long. */
        const val ACTIVE_MS = 12_000L
        const val STIR_EVERY_MS = 60_000L
        const val STIR_MS = 4_000L
        /** The share of the view's size that a moving frame is drawn at. */
        const val SMALL = 0.5f
        const val HOP_FRAME_MS = 40L
        const val HOP_MS = 900L
        /** Where the clock wraps: a whole number of most scenes' beats. */
        const val LOOP_MS = 3_960_000L
        const val STILL_AT = 1f
        const val BREATH = 3.2f
        const val LINE = 2f

        const val INK = 0xFF4A3B38.toInt()
        const val CREAM = 0xFFFFF9F1.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val PINK = 0xFFFFC2CC.toInt()
        const val BLUSH = 0xFFFF8FA3.toInt()
        const val NOSE = 0xFFE8707F.toInt()
        const val YELLOW = 0xFFFFD95A.toInt()
        const val TEA = 0xFFF3C9A0.toInt()
        const val CLOUD = 0xFFDCEBFF.toInt()
        const val BUBBLE = 0xD9CFEAFF.toInt()
        const val FOAM_FILL = 0xFFEAF6FF.toInt()
        const val GRASS = 0xFF8BC47A.toInt()
        const val PENCIL = 0xFF9B8F8C.toInt()

        val SIDES = floatArrayOf(-1f, 1f)
        val STEAM = floatArrayOf(16f, 26f, 104f)
        val FOAM = floatArrayOf(22f, 69f, 7f, 32f, 66f, 8f, 44f, 70f, 6f, 78f, 69f, 7f, 90f, 66f, 8f, 100f, 70f, 5f)
    }
}
