package app.still.launcher.data

import android.graphics.Color
import android.os.Build
import android.graphics.drawable.Drawable
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuff
import android.graphics.Paint
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorMatrix
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import app.still.launcher.core.AppEntry
import java.util.concurrent.Executors

/**
 * Icons are decoded only when a visible row asks for one, scaled to the size drawn, and
 * kept in a small LRU cache. With icons switched off this class does no work at all.
 */
class IconCache(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val main = Handler(Looper.getMainLooper())
    private val worker by lazy { Executors.newSingleThreadExecutor { Thread(it, "icons") } }

    /** With [plain] set to a colour, the icon is drawn as a shape of that colour. */
    fun bind(view: ImageView, app: AppEntry, sizePx: Int, repository: AppRepository, plain: Int? = null) {
        val id = "${app.key}@$sizePx/$plain"
        view.tag = id
        val cached = cache.get(id)
        view.setImageBitmap(cached)
        if (cached != null) return
        worker.execute {
            // The row may have been recycled while this was queued.
            if (view.tag != id) return@execute
            val bitmap = runCatching { render(app, sizePx, repository, plain) }.getOrNull() ?: return@execute
            cache.put(id, bitmap)
            main.post { if (view.tag == id) view.setImageBitmap(bitmap) }
        }
    }

    private fun render(app: AppEntry, sizePx: Int, repository: AppRepository, plain: Int?): Bitmap? {
        val info = repository.activityInfo(app) ?: return null
        val density = context.resources.displayMetrics.densityDpi
        if (plain != null) {
            val icon = info.getIcon(density) ?: return null
            // On a light theme the glyph colour is dark, and a grey icon has to be darkened too.
            val onLight = Color.luminance(plain) < 0.4f
            val clock = if (app.packageName == GOOGLE_CLOCK) clockFace(icon, sizePx, plain) else null
            return clock ?: shape(icon, sizePx, plain) ?: greyed(icon, sizePx, if (onLight) 0.6f else 1f)
        }
        val drawable = info.getBadgedIcon(density) ?: return null
        return draw(drawable, sizePx)
    }

    private fun draw(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * The app's glyph alone, in [color]: its themed layer where it has one, else its foreground.
     * Trimmed to what is drawn, so that every glyph comes out the same size. Null when the
     * icon has no separate glyph.
     */
    private fun shape(icon: Drawable, sizePx: Int, color: Int): Bitmap? {
        if (icon !is AdaptiveIconDrawable) return null
        val themed = if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null
        val layer = themed ?: icon.foreground ?: return null
        val full = draw(layer.mutate(), sizePx * 2)
        val bounds = drawnBounds(full) ?: return null
        // A foreground that fills its whole canvas is a picture, not a glyph.
        if (bounds.width() > full.width * 0.9f && bounds.height() > full.height * 0.9f) return null

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val scale = sizePx * GLYPH / maxOf(bounds.width(), bounds.height())
        val width = bounds.width() * scale
        val height = bounds.height() * scale
        val to = RectF((sizePx - width) / 2, (sizePx - height) / 2, (sizePx + width) / 2, (sizePx + height) / 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        Canvas(out).drawBitmap(full, bounds, to, paint)
        return out
    }

    /** Google's clock supplies only its hands, which on their own read as a tick: ring them. */
    private fun clockFace(icon: Drawable, sizePx: Int, color: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < 33 || icon !is AdaptiveIconDrawable) return null
        val hands = draw(icon.monochrome?.mutate() ?: return null, sizePx * 2)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        val inset = sizePx * (1 - HANDS) / 2
        canvas.drawBitmap(hands, null, RectF(inset, inset, sizePx - inset, sizePx - inset), paint)
        paint.colorFilter = null
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = sizePx * 0.08f
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, (sizePx * GLYPH - paint.strokeWidth) / 2, paint)
        return out
    }

    private fun drawnBounds(bitmap: Bitmap): Rect? {
        val width = bitmap.width
        val pixels = IntArray(width * bitmap.height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, bitmap.height)
        val found = Rect(width, bitmap.height, 0, 0)
        for (i in pixels.indices) {
            if (pixels[i] ushr 24 < FAINT) continue
            val x = i % width
            val y = i / width
            found.left = minOf(found.left, x)
            found.top = minOf(found.top, y)
            found.right = maxOf(found.right, x + 1)
            found.bottom = maxOf(found.bottom, y + 1)
        }
        return found.takeIf { it.left < it.right }
    }

    /** Icons with no glyph of their own: whole, without colour, and a little smaller. */
    private fun greyed(icon: Drawable, sizePx: Int, shade: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val inset = (sizePx * (1 - GLYPH) / 2).toInt()
        val matrix = ColorMatrix().apply {
            setSaturation(0f)
            postConcat(ColorMatrix().apply { setScale(shade, shade, shade, 1f) })
        }
        icon.colorFilter = ColorMatrixColorFilter(matrix)
        icon.setBounds(inset, inset, sizePx - inset, sizePx - inset)
        icon.draw(Canvas(out))
        icon.colorFilter = null
        return out
    }

    fun clear() = cache.evictAll()

    private companion object {
        const val MAX_BYTES = 3 * 1024 * 1024
        /** How much of its square a glyph fills. */
        const val GLYPH = 0.76f
        const val FAINT = 48
        const val HANDS = 1.1f
        const val GOOGLE_CLOCK = "com.google.android.deskclock"
    }
}
