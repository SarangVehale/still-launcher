package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

fun app(label: String, pkg: String = "pkg." + label.lowercase().filter(Char::isLetterOrDigit), user: Long = 0) =
    AppEntry(pkg, "$pkg.Main", user, label)

class SearchEngineTest {
    private val apps = listOf(
        "Calculator", "Calendar", "Camera", "Clock", "Google Maps", "Messages", "Pokémon", "WhatsApp", "ஸ்கேனர்",
    ).map { app(it) }

    private fun search(
        query: String,
        mode: MatchMode = MatchMode.ANYWHERE,
        order: ResultOrder = ResultOrder.BEST_MATCH,
        from: List<AppEntry> = apps,
    ) = SearchEngine.search(from, query, mode, order).map { it.label }

    @Test fun blankQueryHasNoResults() {
        assertEquals(emptyList<String>(), search(""))
        assertEquals(emptyList<String>(), search("   "))
    }

    @Test fun ignoresCaseAndSurroundingSpace() {
        assertEquals(listOf("Camera"), search("  CAMe "))
    }

    @Test fun ignoresLatinAccents() {
        assertEquals(listOf("Pokémon"), search("pokemon"))
        assertEquals(listOf("Pokémon"), search("poké"))
    }

    @Test fun matchesWordStartsAndCamelCaseHumps() {
        assertEquals(listOf("Google Maps"), search("map", MatchMode.WORD_START))
        assertEquals(listOf("WhatsApp"), search("app", MatchMode.WORD_START))
    }

    @Test fun matchesInitials() {
        assertEquals(listOf("Google Maps"), search("gm", MatchMode.WORD_START))
        assertEquals(listOf("WhatsApp"), search("wa", MatchMode.WORD_START))
    }

    @Test fun matchModeControlsMidWordMatches() {
        assertEquals(listOf("Calculator"), search("lcu", MatchMode.ANYWHERE))
        assertEquals(emptyList<String>(), search("lcu", MatchMode.WORD_START))
    }

    @Test fun bestMatchPutsPrefixBeforeMidWord() {
        val list = listOf(app("Amaze"), app("Maps"), app("Google Maps"), app("Ma"))
        assertEquals(listOf("Ma", "Maps", "Google Maps", "Amaze"), search("ma", from = list))
    }

    @Test fun alphabeticalOrderKeepsInputOrder() {
        val list = listOf(app("Amaze"), app("Google Maps"), app("Maps"))
        assertEquals(
            listOf("Amaze", "Google Maps", "Maps"),
            search("ma", order = ResultOrder.ALPHABETICAL, from = list),
        )
    }

    @Test fun nonLatinNamesAreSearchable() {
        assertEquals(listOf("ஸ்கேனர்"), search("ஸ்கே"))
    }

    @Test fun punctuationOnlyLabelDoesNotCrash() {
        assertEquals(listOf("!!!"), search("!", from = listOf(app("!!!", "pkg.x"))))
    }

    /** A loose guard against an accidental quadratic change; typical time is far lower. */
    @Test fun searchingManyAppsIsFast() {
        val many = (1..2000).map { app("Application number $it", "pkg.n$it") }
        repeat(200) { search("num", from = many) }
        val start = System.nanoTime()
        repeat(100) { search("on n", from = many) }
        val perSearchMillis = (System.nanoTime() - start) / 1e6 / 100
        println("search over 2000 apps: %.3f ms".format(perSearchMillis))
        assertTrue(perSearchMillis < 16)
    }
}
