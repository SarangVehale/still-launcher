package app.still.launcher

import android.content.Context
import android.icu.text.PluralRules
import app.still.launcher.core.LanguagePack
import app.still.launcher.core.PackException
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The language file the person added, if any. Still itself ships in English only and has no
 * network permission, so a language comes as a small file that is downloaded in the browser and
 * picked with the system file picker. Words the file lacks stay in English.
 */
object Packs {
    @Volatile
    var active: LanguagePack? = null
        private set

    /** Changes whenever the words change, so that open screens know to redraw. */
    @Volatile
    var stamp = 0
        private set

    private var rules: PluralRules? = null
    private val names = ConcurrentHashMap<Int, String>()

    /** The locale for dates and capitals: the file's language, or the phone's. */
    val locale: Locale get() = active?.let { Locale.forLanguageTag(it.tag) } ?: Locale.getDefault()

    private fun file(context: Context) = File(context.filesDir, "language.pack")
    private fun flags(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    /** Whether a file is stored, whether or not it is switched on. */
    fun stored(context: Context): LanguagePack? = readStored(context)

    fun enabled(context: Context) = flags(context).getBoolean("on", false)

    fun load(context: Context) {
        val pack = if (enabled(context)) readStored(context) else null
        apply(pack)
    }

    /** Checks [text] against the English words, stores it and switches it on. */
    fun install(context: Context, text: String): LanguagePack {
        val pack = LanguagePack.parse(text) { name, plural -> english(context, name, plural) }
        val target = file(context)
        val temporary = File(context.filesDir, "language.pack.new")
        temporary.writeText(text)
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw PackException("Could not store the file")
        }
        flags(context).edit().putBoolean("on", true).apply()
        apply(pack)
        return pack
    }

    fun enable(context: Context, on: Boolean) {
        flags(context).edit().putBoolean("on", on).apply()
        load(context)
    }

    fun remove(context: Context) {
        file(context).delete()
        flags(context).edit().putBoolean("on", false).apply()
        apply(null)
    }

    private fun readStored(context: Context): LanguagePack? {
        val stored = file(context)
        if (!stored.isFile || stored.length() > LanguagePack.MAX_BYTES) return null
        return runCatching {
            LanguagePack.parse(stored.readText()) { name, plural -> english(context, name, plural) }
        }.getOrNull()
    }

    private fun apply(pack: LanguagePack?) {
        active = pack
        rules = pack?.let { PluralRules.forLocale(Locale.forLanguageTag(it.tag)) }
        stamp++
    }

    /** The placeholders of the English text called [name], from the app's own resources. */
    private fun english(context: Context, name: String, plural: Boolean): List<String>? {
        val resources = context.resources
        if (!plural) {
            val id = resources.getIdentifier(name, "string", context.packageName)
            return if (id == 0) null else LanguagePack.placeholders(resources.getString(id))
        }
        val id = resources.getIdentifier(name, "plurals", context.packageName)
        if (id == 0) return null
        // The widest form: every number the English forms take.
        return listOf(0, 1, 2, 5).flatMap { LanguagePack.placeholders(resources.getQuantityString(id, it)).orEmpty() }.distinct()
    }

    fun entryName(id: Int): String = names.getOrPut(id) { StillApp.instance.resources.getResourceEntryName(id) }

    fun string(id: Int, args: Array<out Any>): String? {
        val text = active?.string(entryName(id)) ?: return null
        return if (args.isEmpty()) text else runCatching { String.format(locale, text, *args) }.getOrNull()
    }

    fun plural(id: Int, count: Int, args: Array<out Any>): String? {
        val pack = active ?: return null
        val category = rules?.select(count.toDouble()) ?: "other"
        val text = pack.plural(entryName(id), category) ?: return null
        return runCatching { String.format(locale, text, *args) }.getOrNull()
    }
}
