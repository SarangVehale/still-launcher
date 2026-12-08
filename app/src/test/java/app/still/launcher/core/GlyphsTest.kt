package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphsTest {
    @Test
    fun everyFigureFitsItsCell() {
        for (c in "0123456789:") {
            assertEquals(Glyphs.ROWS, Glyphs.rows(c).size)
            assertTrue(Glyphs.rows(c).all { it < (1 shl Glyphs.width(c)) })
        }
    }

    @Test
    fun blockFiguresAreFiveEvenRows() {
        for (c in "0123456789:") {
            val rows = Glyphs.block(c)
            assertEquals(Glyphs.BLOCK_ROWS, rows.size)
            assertEquals(1, rows.map { it.length }.distinct().size)
        }
        assertTrue(Glyphs.WORDMARK.all { letter -> letter.map { it.length }.distinct().size == 1 })
    }

    @Test
    fun columnsCountTheSpacesBetweenFigures() {
        assertEquals(25, Glyphs.columns("12:34"))
        assertEquals(19, Glyphs.columns("1:23"))
    }

    @Test
    fun railLettersFollowTheListAndGroupDigits() {
        val apps = listOf("1Password", "Éclair", "email", "(beta) Zoom", "Zed").mapIndexed { i, label ->
            AppEntry("p$i", "A", 0, label)
        }
        assertEquals(listOf('#', 'E', 'B', 'Z'), LetterIndex.letters(apps))
    }
}
