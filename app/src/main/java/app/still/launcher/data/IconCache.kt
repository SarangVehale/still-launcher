package app.still.launcher.data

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

    fun bind(view: ImageView, app: AppEntry, sizePx: Int, repository: AppRepository) {
        val id = "${app.key}@$sizePx"
        view.tag = id
        val cached = cache.get(id)
        view.setImageBitmap(cached)
        if (cached != null) return
        worker.execute {
            // The row may have been recycled while this was queued.
            if (view.tag != id) return@execute
            val bitmap = runCatching { render(app, sizePx, repository) }.getOrNull() ?: return@execute
            cache.put(id, bitmap)
            main.post { if (view.tag == id) view.setImageBitmap(bitmap) }
        }
    }

    private fun render(app: AppEntry, sizePx: Int, repository: AppRepository): Bitmap? {
        val info = repository.activityInfo(app) ?: return null
        val drawable = info.getBadgedIcon(context.resources.displayMetrics.densityDpi) ?: return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    fun clear() = cache.evictAll()

    private companion object {
        const val MAX_BYTES = 3 * 1024 * 1024
    }
}
