package app.still.launcher

/**
 * The words on screen. They come from the app context, which follows the language chosen for
 * Still in Android's settings. Call these when the text is shown, never when a class or an enum
 * is set up, or the text stays in the language it started in.
 */
fun str(id: Int, vararg args: Any): String =
    if (args.isEmpty()) StillApp.instance.getString(id) else StillApp.instance.getString(id, *args)

fun plural(id: Int, count: Int, vararg args: Any): String =
    StillApp.instance.resources.getQuantityString(id, count, *args)

/**
 * Letter spacing for small capitals. Scripts that join their letters (Devanagari) or have no
 * capitals (Japanese) are set without it, as spacing breaks the joins.
 */
fun tracking(base: Float): Float =
    if (java.util.Locale.getDefault().language in setOf("hi", "mr", "ja", "zh", "ko")) 0f else base
