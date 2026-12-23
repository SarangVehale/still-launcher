package app.still.launcher.core

/** A language file that cannot be used, with the reason in plain words. */
class PackException(message: String) : Exception(message)

/**
 * The words of one language, read from a small text file the person picked. The file is data
 * only: it is checked line by line, and its text is shown as plain text, never run or read as
 * markup. Anything it leaves out stays in English.
 *
 * Format, one item per line:
 * ```
 * #still-language 1
 * #lang es
 * #name Español
 * some_key<TAB>The words
 * some_count#one<TAB>One thing
 * some_count#other<TAB>%d things
 * ```
 * `\n`, `\t` and `\\` are the only escapes. Plural forms are named after the CLDR categories.
 */
class LanguagePack(
    val tag: String,
    val name: String,
    private val strings: Map<String, String>,
    private val plurals: Map<String, String>,
) {
    fun string(name: String): String? = strings[name]

    /** The form for [category], or the "other" form when the language file has no such form. */
    fun plural(name: String, category: String): String? = plurals["$name#$category"] ?: plurals["$name#other"]

    val size get() = strings.size + plurals.size

    companion object {
        const val FORMAT = 1
        const val MAX_BYTES = 512 * 1024
        private const val MAX_LINES = 4000
        private const val MAX_VALUE = 2000
        private const val MIN_KNOWN = 20

        private val KEY = Regex("[a-z][a-z0-9_]{0,80}")
        private val TAG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})?")
        private val CATEGORY = setOf("zero", "one", "two", "few", "many", "other")
        private val PLACEHOLDER = Regex("%(?:(\\d+)\\$)?([sd%])")

        /**
         * The arguments a string takes, as "position:type" in order of position, or null when it
         * holds a `%` that is not one of `%s`, `%d`, `%1$s`, `%1$d` or `%%`. A placeholder the
         * English text does not have would make formatting throw, so this is what packs are held to.
         */
        fun placeholders(text: String): List<String>? {
            val found = mutableListOf<String>()
            var next = 1
            for (match in PLACEHOLDER.findAll(text)) {
                val type = match.groupValues[2]
                if (type == "%") continue
                val position = match.groupValues[1].ifEmpty { (next++).toString() }
                found += "$position:$type"
            }
            if (PLACEHOLDER.replace(text, "").contains('%')) return null
            return found.sorted()
        }

        /**
         * Reads and checks a language file. [reference] gives the placeholders of the English
         * text for a name: `(name, isPlural)`, or null when Still has no such text. Names Still
         * does not know are skipped, so a file made for another version still works.
         */
        fun parse(text: String, reference: (String, Boolean) -> List<String>?): LanguagePack {
            if (text.length > MAX_BYTES) throw PackException("File is too large")
            val lines = text.split('\n')
            if (lines.size > MAX_LINES) throw PackException("File has too many lines")
            var format = 0
            var tag = ""
            var label = ""
            val strings = linkedMapOf<String, String>()
            val plurals = linkedMapOf<String, String>()
            for ((index, raw) in lines.withIndex()) {
                val line = raw.removeSuffix("\r")
                if (line.isBlank()) continue
                if (line.startsWith("#")) {
                    val head = line.removePrefix("#").trim()
                    when {
                        head.startsWith("still-language ") -> format = head.removePrefix("still-language ").trim().toIntOrNull() ?: 0
                        head.startsWith("lang ") -> tag = head.removePrefix("lang ").trim()
                        head.startsWith("name ") -> label = head.removePrefix("name ").trim()
                    }
                    continue
                }
                if (format != FORMAT) throw PackException("Not a Still language file")
                val tab = line.indexOf('\t')
                if (tab <= 0) throw PackException("Line ${index + 1} is not a name and its words")
                val key = line.substring(0, tab)
                val value = unescape(line.substring(tab + 1), index + 1)
                val hash = key.indexOf('#')
                val base = if (hash < 0) key else key.substring(0, hash)
                val category = if (hash < 0) null else key.substring(hash + 1)
                if (!KEY.matches(base)) throw PackException("Line ${index + 1} has a bad name")
                if (category != null && category !in CATEGORY) throw PackException("Line ${index + 1} has a bad plural form")
                if (value.length > MAX_VALUE) throw PackException("Line ${index + 1} is too long")
                val english = reference(base, category != null) ?: continue
                val mine = placeholders(value) ?: throw PackException("Line ${index + 1} has a stray %")
                if (category == null) {
                    if (mine != english.sorted()) throw PackException("Line ${index + 1} does not match the English placeholders")
                    strings[base] = value
                } else {
                    // Each form of a count may leave the number out ("one thing"), but never add one.
                    if (!english.containsAll(mine)) throw PackException("Line ${index + 1} has a placeholder English does not")
                    plurals[key] = value
                }
            }
            if (format != FORMAT) throw PackException("Not a Still language file")
            if (!TAG.matches(tag)) throw PackException("Missing or bad language code")
            if (label.isEmpty() || label.length > 40 || label.any { it.isISOControl() }) throw PackException("Missing or bad language name")
            if (strings.size + plurals.size < MIN_KNOWN) throw PackException("Almost nothing in the file is known to this version")
            return LanguagePack(tag, label, strings, plurals)
        }

        private fun unescape(text: String, line: Int): String {
            if ('\\' !in text) return check(text, line)
            val out = StringBuilder()
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c != '\\') {
                    out.append(c)
                    i++
                    continue
                }
                if (i + 1 >= text.length) throw PackException("Line $line ends in a backslash")
                when (text[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    '\\' -> out.append('\\')
                    else -> throw PackException("Line $line has an unknown escape")
                }
                i += 2
            }
            return check(out.toString(), line)
        }

        private fun check(text: String, line: Int): String {
            if (text.any { it.isISOControl() && it != '\n' && it != '\t' }) throw PackException("Line $line has a control character")
            return text
        }
    }
}
