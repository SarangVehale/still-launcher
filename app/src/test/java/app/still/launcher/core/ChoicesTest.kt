package app.still.launcher.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChoicesTest {
    private fun at(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test fun theAutomaticThemeIsDarkAcrossMidnight() {
        fun dark(now: Int) = ThemeClock.isDark(now, darkFrom = at(20), lightFrom = at(7))
        assertTrue(dark(at(20)) && dark(at(23, 59)) && dark(0) && dark(at(6, 59)))
        assertFalse(dark(at(7)) || dark(at(12)) || dark(at(19, 59)))
        assertTrue(ThemeClock.isDark(at(14), at(13), at(15)))
        assertFalse(ThemeClock.isDark(at(14), at(8), at(8)))
    }

    @Test fun onlyTheAutomaticThemesAreResolved() {
        fun resolve(theme: Theme, now: Int, system: Boolean) = ThemeClock.resolve(theme, now, at(20), at(7), system)
        assertEquals(Theme.GRAPHITE, resolve(Theme.AUTO, at(21), false))
        assertEquals(Theme.PAPER, resolve(Theme.AUTO, at(9), true))
        assertEquals(Theme.GRAPHITE, resolve(Theme.SYSTEM, at(9), true))
        assertEquals(Theme.CLASSIC, resolve(Theme.CLASSIC, at(9), false))
    }

    @Test fun parachutesStayWithinTheirBounds() {
        val none = Parachutes(0, 2)
        assertEquals(none, none.adjusted(-1))
        assertEquals(Parachutes(1, 2), none.adjusted(1))
        assertEquals(Parachutes.MAX, Parachutes(Parachutes.MAX, 0).adjusted(1).count)
    }

    @Test fun youTubeIsNeverMusic() {
        assertFalse(MusicApps.matches("com.google.android.youtube", declaredAudio = true))
        assertTrue(MusicApps.matches("com.google.android.apps.youtube.music", declaredAudio = false))
        assertTrue(MusicApps.matches("org.example.player", declaredAudio = true))
        assertFalse(MusicApps.matches("com.reddit.frontpage", declaredAudio = false))
    }

    @Test fun theTallyCountsByDayAndApp() {
        val day = LocalDate.of(2026, 12, 8)
        var lines = Tally.add(emptyList(), day, Tally.DONE)
        lines = Tally.add(lines, day, Tally.stop("a.b"))
        lines = Tally.add(lines, day.plusDays(1), Tally.stop("a.b"))
        lines = Tally.add(lines, day, Tally.stop("c.d"))
        val counts = Tally.decode(lines)
        assertEquals(1, Tally.total(counts, Tally.DONE))
        assertEquals(0, Tally.total(counts, Tally.LEFT))
        assertEquals(listOf("a.b" to 2, "c.d" to 1), Tally.stopped(counts))
    }
}
