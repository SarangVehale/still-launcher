package app.still.launcher.core

import java.text.Normalizer
import java.util.Locale

/** A label prepared for matching: lower-cased, accent-free, with word starts recorded. */
class SearchText(val text: String, private val wordStarts: IntArray) {
    /** First letter of every word, e.g. "gm" for "Google Maps". */
    val initials: String = String(CharArray(wordStarts.size) { text[wordStarts[it]] })

    fun startsWordAt(index: Int) = wordStarts.binarySearch(index) >= 0
    fun wordStarts(): IntArray = wordStarts

    companion object {
        // Only Latin/Greek/Cyrillic accents. Marks in other scripts (e.g. Devanagari
        // vowel signs) carry meaning and are kept.
        private val ACCENTS = Regex("[\\u0300-\\u036F]")

        fun fold(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)

        fun of(label: String): SearchText {
            val out = StringBuilder(label.length)
            val starts = ArrayList<Int>(4)
            var previous = ' '
            for (c in Normalizer.normalize(label, Normalizer.Form.NFD).replace(ACCENTS, "")) {
                val isWordChar = c.isLetterOrDigit()
                // A word starts after a separator, or at a camel-case hump ("WhatsApp").
                if (isWordChar && (!previous.isLetterOrDigit() && !isMark(previous) ||
                        previous.isLowerCase() && c.isUpperCase())
                ) {
                    starts.add(out.length)
                }
                out.append(c.lowercaseChar())
                previous = c
            }
            return SearchText(out.toString(), starts.toIntArray())
        }

        private fun isMark(c: Char): Boolean {
            val type = Character.getType(c)
            return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt()
        }
    }
}

enum class MatchMode { ANYWHERE, WORD_START }

enum class ResultOrder { BEST_MATCH, ALPHABETICAL }

/**
 * Linear scan over the installed apps. With a few hundred entries and pre-folded labels this
 * is far below one frame, so no index is needed.
 */
object SearchEngine {
    private const val NO_MATCH = Int.MAX_VALUE

    /** Lower is better. */
    private fun rank(target: SearchText, query: String, mode: MatchMode): Int {
        val text = target.text
        if (text == query) return 0
        if (text.startsWith(query)) return 1
        for (start in target.wordStarts()) {
            if (text.startsWith(query, start)) return 2
        }
        if (query.length >= 2 && target.initials.startsWith(query)) return 3
        if (mode == MatchMode.ANYWHERE && text.contains(query)) return 4
        return NO_MATCH
    }

    /** [apps] must already be in alphabetical order; ties keep that order. */
    fun search(apps: List<AppEntry>, rawQuery: String, mode: MatchMode, order: ResultOrder): List<AppEntry> {
        val query = SearchText.fold(rawQuery.trim())
        if (query.isEmpty()) return emptyList()
        val buckets = arrayOfNulls<ArrayList<AppEntry>>(5)
        val flat = ArrayList<AppEntry>()
        for (app in apps) {
            val rank = rank(app.searchText, query, mode)
            if (rank == NO_MATCH) continue
            if (order == ResultOrder.ALPHABETICAL) {
                flat.add(app)
            } else {
                (buckets[rank] ?: ArrayList<AppEntry>().also { buckets[rank] = it }).add(app)
            }
        }
        if (order == ResultOrder.BEST_MATCH) buckets.forEach { if (it != null) flat.addAll(it) }
        return flat
    }
}
