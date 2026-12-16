package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassesTest {
    private val passes = Passes(graceMs = 60_000)

    @Test
    fun anAppOpenedFromOutsideHasNoPass() {
        passes.arrive("chat", 0)
        assertFalse(passes.arrive("video", 1_000))
    }

    @Test
    fun anAppStillOpenedKeepsItsPassWhileUsedAndBrieflyAfter() {
        passes.grant("video", 0)
        assertTrue(passes.arrive("video", 500))
        // Ten minutes in it, then half a minute in another app.
        assertFalse(passes.arrive("chat", 600_000))
        assertTrue(passes.arrive("video", 630_000))
    }

    @Test
    fun aPassRunsOutOnceTheAppHasBeenAwayTooLong() {
        passes.grant("video", 0)
        passes.arrive("video", 500)
        passes.arrive("chat", 1_000)
        assertFalse(passes.arrive("video", 62_000))
    }

    @Test
    fun goingHomeEndsThePass() {
        passes.grant("video", 0)
        passes.arrive("video", 500)
        passes.clear()
        passes.arrive("still", 1_000)
        assertFalse(passes.arrive("video", 2_000))
    }

    @Test
    fun stayingInFrontIsNotArrivingAgain() {
        passes.arrive("video", 0)
        assertTrue(passes.arrive("video", 900_000))
    }
}
