package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import app.still.launcher.R
import app.still.launcher.core.ClockStyle
import app.still.launcher.core.Glyphs
import app.still.launcher.str
import kotlin.math.min

/**
 * Large figures such as "00:15", as solid blocks, dots or the chosen typeface, centred in the
 * space given. With [segments] above zero a line of small squares sits underneath, the ones in
 * [lit] filled.
 */
@SuppressLint("ViewConstructor")
class Figures(
    context: Context,
    private val style: Style,
    private val look: ClockStyle,
    var color: Int,
    /** The largest height of the figures, in dp. */
    private val tall: Int = 112,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var text = ""
        set(value) {
            if (field == value) return
            field = value
            contentDescription = value
            invalidate()
        }

    private var segments = 0
    private var lit = 0 until 0
    private var litColor = style.colors.accent

    fun line(count: Int, filled: IntRange, fill: Int = style.colors.accent) {
        segments = count
        lit = filled
        litColor = fill
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        // With no text this is only the line of squares.
        if (text.isEmpty()) {
            if (segments > 0) drawLine(canvas, height / 2f - context.dp(4))
            return
        }
        val lineSpace = if (segments > 0) context.dp(18).toFloat() else 0f
        val room = height - lineSpace
        // Leave air above and below in a shallow tile.
        val limit = min(context.dp(tall).toFloat(), room * 0.76f)
        val used = when (look) {
            ClockStyle.BLOCKS -> drawBlocks(canvas, limit, lineSpace)
            ClockStyle.DOTS -> drawDots(canvas, limit, lineSpace)
            ClockStyle.TYPE -> drawType(canvas, limit, lineSpace)
        }
        if (segments > 0) drawLine(canvas, used + context.dp(10))
    }

    private fun drawBlocks(canvas: Canvas, limit: Float, lineSpace: Float): Float {
        // A cell is a little taller than wide; figures are 0.7 of a cell apart.
        val glyphs = text.map(Glyphs::block)
        val columns = glyphs.sumOf { it[0].length } + (glyphs.size - 1) * 0.7f
        val cell = min(width / columns, limit / (Glyphs.BLOCK_ROWS * TALLNESS))
        val rise = cell * TALLNESS
        var x = (width - columns * cell) / 2
        val top = (height - lineSpace - rise * Glyphs.BLOCK_ROWS) / 2
        for ((index, glyph) in glyphs.withIndex()) {
            val alpha = if (text[index] == ':') 0x99 else 0xFF
            paint.color = color
            paint.alpha = alpha
            for ((row, line) in glyph.withIndex()) {
                for ((column, mark) in line.withIndex()) {
                    // Half a pixel of overlap hides seams between touching cells.
                    if (mark == '#') canvas.drawRect(
                        x + column * cell, top + row * rise,
                        x + (column + 1) * cell + 0.5f, top + (row + 1) * rise + 0.5f, paint,
                    )
                }
            }
            x += (glyph[0].length + 0.7f) * cell
        }
        return top + rise * Glyphs.BLOCK_ROWS
    }

    private fun drawDots(canvas: Canvas, limit: Float, lineSpace: Float): Float {
        val columns = Glyphs.columns(text)
        val pitch = min(width / columns.toFloat(), limit / Glyphs.ROWS)
        var x = (width - columns * pitch) / 2
        val top = (height - lineSpace - pitch * Glyphs.ROWS) / 2
        paint.color = color
        for (c in text) {
            val rows = Glyphs.rows(c)
            for (row in rows.indices) {
                for (column in 0 until Glyphs.width(c)) {
                    if (rows[row] and (1 shl (Glyphs.width(c) - 1 - column)) != 0) {
                        canvas.drawCircle(
                            x + (column + 0.5f) * pitch, top + (row + 0.5f) * pitch, pitch * 0.44f, paint,
                        )
                    }
                }
            }
            x += (Glyphs.width(c) + 1) * pitch
        }
        return top + pitch * Glyphs.ROWS
    }

    private fun drawType(canvas: Canvas, limit: Float, lineSpace: Float): Float {
        paint.color = color
        paint.typeface = style.strong
        paint.textAlign = Paint.Align.CENTER
        paint.fontFeatureSettings = "tnum"
        paint.textSize = limit * 1.2f
        val wide = paint.measureText(text)
        if (wide > width) paint.textSize *= width / wide
        val baseline = (height - lineSpace + paint.textSize * 0.72f) / 2
        canvas.drawText(text, width / 2f, baseline, paint)
        return baseline
    }

    private fun drawLine(canvas: Canvas, top: Float) {
        val gap = context.dp(2).toFloat()
        val size = min((width - gap * (segments - 1)) / segments, context.dp(8).toFloat())
        var x = (width - segments * size - (segments - 1) * gap) / 2
        for (i in 0 until segments) {
            paint.color = if (i in lit) litColor else style.colors.raised
            canvas.drawRect(x, top, x + size, top + size, paint)
            x += size + gap
        }
    }

    private companion object {
        const val TALLNESS = 1.35f
    }
}

/** "still" in blocks, with the dot of the i in the accent colour. */
@SuppressLint("ViewConstructor")
class Wordmark(context: Context, private val colors: Colors) : View(context) {
    private val paint = Paint()
    private val cell = context.dp(3).toFloat()
    private val columns = Glyphs.WORDMARK.sumOf { it[0].length } + Glyphs.WORDMARK.size - 1

    init {
        contentDescription = str(R.string.still)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((columns * cell).toInt(), (Glyphs.WORDMARK[0].size * cell).toInt())

    override fun onDraw(canvas: Canvas) {
        var x = 0f
        for ((letter, rows) in Glyphs.WORDMARK.withIndex()) {
            for ((row, line) in rows.withIndex()) {
                for ((column, mark) in line.withIndex()) {
                    if (mark != '#') continue
                    paint.color = if (letter == 2 && row == 0) colors.accent else colors.text
                    canvas.drawRect(
                        x + column * cell, row * cell, x + (column + 1) * cell, (row + 1) * cell, paint,
                    )
                }
            }
            x += (rows[0].length + 1) * cell
        }
    }
}
