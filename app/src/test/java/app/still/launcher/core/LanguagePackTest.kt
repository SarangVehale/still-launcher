package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePackTest {
    // What the English text takes: one name per placeholder, plurals may drop the number.
    private val english = mapOf(
        "hello" to listOf<String>(),
        "greet" to listOf("1:s"),
        "range" to listOf("1:d", "2:d"),
    ) + (1..30).associate { "filler_$it" to listOf<String>() }
    private val plurals = mapOf("apps" to listOf("1:d"))

    private fun reference(name: String, plural: Boolean): List<String>? =
        if (plural) plurals[name] else english[name]

    private fun file(vararg lines: String, head: String = "#still-language 1\n#lang es\n#name Español\n") =
        head + (1..30).joinToString("") { "filler_$it\tx$it\n" } + lines.joinToString("\n")

    @Test
    fun readsStringsAndPlurals() {
        val pack = LanguagePack.parse(file("hello\tHola\ngreet\tHola, %1\$s\napps#one\tuna\napps#other\t%d apps"), ::reference)
        assertEquals("es", pack.tag)
        assertEquals("Español", pack.name)
        assertEquals("Hola", pack.string("hello"))
        assertEquals("una", pack.plural("apps", "one"))
        // A form the file lacks falls back to its "other" form.
        assertEquals("%d apps", pack.plural("apps", "few"))
        assertNull(pack.string("missing"))
    }

    @Test
    fun unescapesNewlinesTabsAndBackslashes() {
        val pack = LanguagePack.parse(file("hello\ta\\nb\\tc\\\\d"), ::reference)
        assertEquals("a\nb\tc\\d", pack.string("hello"))
    }

    @Test
    fun skipsNamesThisVersionDoesNotKnow() {
        val pack = LanguagePack.parse(file("brand_new\tNueva", "hello\tHola"), ::reference)
        assertNull(pack.string("brand_new"))
        assertEquals("Hola", pack.string("hello"))
    }

    @Test
    fun placeholdersMustMatchEnglishExactly() {
        assertThrows(PackException::class.java) { LanguagePack.parse(file("greet\tHola"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("greet\t%1\$s %2\$s"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("greet\t%1\$d"), ::reference) }
        // Order may change with positions.
        LanguagePack.parse(file("range\t%2\$d a %1\$d"), ::reference)
    }

    @Test
    fun aPluralFormMayDropTheNumberButNotAddOne() {
        LanguagePack.parse(file("apps#one\tuna"), ::reference)
        assertThrows(PackException::class.java) { LanguagePack.parse(file("apps#other\t%s %d"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("apps#other\t%2\$d"), ::reference) }
    }

    @Test
    fun rejectsStrayPercentSigns() {
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\t100% sure"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\t%n"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\t%1\$x"), ::reference) }
        LanguagePack.parse(file("hello\t100%% sure"), ::reference)
    }

    @Test
    fun rejectsBadFiles() {
        assertThrows(PackException::class.java) { LanguagePack.parse("{\"json\": true}", ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\tHola", head = "#lang es\n#name X\n"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\tHola", head = "#still-language 2\n#lang es\n#name X\n"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\tHola", head = "#still-language 1\n#lang ../x\n#name X\n"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\tHola", head = "#still-language 1\n#lang es\n"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("Bad Key\tHola"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\tbad \\q escape"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\tbad \u0007 bell"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("apps#lots\tx"), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello without a tab"), ::reference) }
    }

    @Test
    fun rejectsFilesTooBigOrAlmostEmpty() {
        assertThrows(PackException::class.java) { LanguagePack.parse("#still-language 1\n#lang es\n#name X\n" + "a".repeat(LanguagePack.MAX_BYTES), ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse("#still-language 1\n#lang es\n#name X\nhello\tHola\n", ::reference) }
        assertThrows(PackException::class.java) { LanguagePack.parse(file("hello\t" + "a".repeat(2001)), ::reference) }
    }

    @Test
    fun placeholderListsIgnoreEscapedPercentAndNumberUnindexedOnesInOrder() {
        assertEquals(listOf("1:d", "2:s"), LanguagePack.placeholders("%d of %s, 5%%"))
        assertEquals(listOf("1:s", "2:d"), LanguagePack.placeholders("%2\$d then %1\$s"))
        assertNull(LanguagePack.placeholders("50% off"))
        assertTrue(LanguagePack.placeholders("none")!!.isEmpty())
    }
}
