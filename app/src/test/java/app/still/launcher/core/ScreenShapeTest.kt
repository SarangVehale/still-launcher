package app.still.launcher.core

import app.still.launcher.core.ScreenShape.Posture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenShapeTest {
    @Test
    fun onlyAMuchWiderScreenIsSideways() {
        assertTrue(ScreenShape.sideways(891, 411))
        assertTrue(ScreenShape.sideways(1024, 768))
        // Unfolded screens and cover screens that are a little wider than tall.
        assertFalse(ScreenShape.sideways(841, 701))
        assertFalse(ScreenShape.sideways(390, 380))
        assertFalse(ScreenShape.sideways(411, 891))
    }

    @Test
    fun aFlipHalfFoldedUprightIsATable() {
        assertEquals(Posture.TABLETOP, ScreenShape.posture(90f, large = false, turned = false))
        assertEquals(Posture.BOOK, ScreenShape.posture(90f, large = false, turned = true))
    }

    @Test
    fun aFoldHalfFoldedUprightIsABook() {
        assertEquals(Posture.BOOK, ScreenShape.posture(100f, large = true, turned = false))
        assertEquals(Posture.TABLETOP, ScreenShape.posture(100f, large = true, turned = true))
    }

    @Test
    fun openShutOrWithoutAHingeIsFlat() {
        for (angle in listOf(null, 0f, 30f, 170f, 180f)) {
            assertEquals(Posture.FLAT, ScreenShape.posture(angle, large = false, turned = false))
        }
    }
}
