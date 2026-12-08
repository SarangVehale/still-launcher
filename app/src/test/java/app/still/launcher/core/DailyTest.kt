package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyTest {
    @Test fun sumsAreSolvedWithTheUsualPrecedence() {
        assertEquals("14", Calculator.solve("2+3*4"))
        assertEquals("20", Calculator.solve("(2 + 3) x 4"))
        assertEquals("0.3", Calculator.solve("0.1+0.2"))
        assertEquals("180", Calculator.solve("1,200*15%"))
        assertEquals("-2", Calculator.solve("4-6"))
    }

    @Test fun namesAndHalfTypedSumsAreNotSolved() {
        for (text in listOf("", "42", "outlook", "3+", "1/0", "(2+3", "x", "2fa-auth")) {
            assertNull(text, Calculator.solve(text))
        }
    }

    @Test fun homeAndAppChoicesSurviveABackup() {
        val schema = listOf(Field.Keys("favorites", 8), Field.Keys("names", 100), Field.Keys("hidden", 100))
        val values = mapOf(
            "favorites" to listOf("a/b#0", "c/d#0"), "names" to listOf("a/b#0\tWork mail"), "hidden" to listOf("c/d#0"),
        )
        assertEquals(values, BackupCodec.decode(schema, BackupCodec.encode(schema, values)))
    }
}
