package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTest {
    private val phone = app("Phone")
    private val mail = app("Mail")
    private val video = app("Video")
    private val work = app("Mail", mail.packageName, user = 10)
    private val all = listOf(mail, phone, video, work)

    @Test fun sessionExpiresExactlyAtItsEnd() {
        val session = FocusSession.start(now = 1_000, minutes = 25)
        assertFalse(session.isExpired(1_000 + 25 * 60_000 - 1))
        assertTrue(session.isExpired(1_000 + 25 * 60_000))
        assertEquals(0, session.remaining(Long.MAX_VALUE))
    }

    @Test fun leftoverUnlimitedSessionCountsNothing() {
        val old = FocusSession(startAt = 50_000, endAt = 0)
        assertTrue(old.isExpired(60_000))
        assertEquals(emptyList<LongRange>(), old.focused(old.endAt))
    }

    @Test fun lengthIsKeptWithinTwelveHours() {
        assertEquals(60_000, FocusSession.start(0, 0).endAt)
        assertEquals(12 * 60 * 60_000L, FocusSession.start(0, 10_000).endAt)
    }

    @Test fun pomodoroAlternatesAndCountsOnlyWork() {
        val m = FocusSession.MINUTE
        val session = FocusSession.pomodoro(0)
        assertEquals(115 * m, session.endAt)
        assertFalse(session.isBreak(25 * m - 1))
        assertTrue(session.isBreak(25 * m))
        assertFalse(session.isBreak(30 * m))
        assertEquals(5 * m, session.periodRemaining(25 * m))
        assertEquals(25 * m, session.periodRemaining(30 * m))
        assertEquals(100 * m, session.focused(session.endAt).sumOf { it.last + 1 - it.first })
        assertEquals(25 * m, session.focused(28 * m).sumOf { it.last + 1 - it.first })
    }

    @Test fun everythingIsVisibleWhenNotLocked() {
        assertEquals(all, Visibility.visible(all, false, emptyList()))
    }

    @Test fun lockedShowsOnlyTheAllowedApps() {
        assertEquals(listOf(phone), Visibility.visible(all, true, listOf(phone.key)))
        assertEquals(emptyList<AppEntry>(), Visibility.visible(all, true, emptyList()))
    }

    @Test fun workProfileCopyIsASeparateApp() {
        assertEquals(listOf(mail), Visibility.visible(all, true, listOf(mail.key)))
    }

    @Test fun renamedLauncherActivityStillResolvesInTheSameProfile() {
        val stored = AppKey.of(mail.packageName, "old.Activity", 0)
        assertEquals(listOf(mail), AppKey.resolveAll(listOf(stored), all))
        assertEquals(emptyList<AppEntry>(), AppKey.resolveAll(listOf(AppKey.of(mail.packageName, "x", 99)), all))
    }

    @Test fun keyPartsRoundTrip() {
        assertEquals(mail.packageName, AppKey.packageOf(work.key))
        assertEquals(10L, AppKey.userOf(work.key))
        assertNull(AppKey.userOf("garbage"))
    }

    @Test fun pausedFocusTimeCanBeSkippedToItsBreakAndStaysPaused() {
        val start = FocusSession.pomodoro(now = 0, work = 25, rest = 5, cycles = 4)
        val paused = start.pause(10 * 60_000L)
        val skipped = paused.skip(10 * 60_000L)
        assertTrue(skipped.isBreak(10 * 60_000L))
        assertTrue(skipped.paused)
        assertEquals(1, skipped.round(10 * 60_000L))
    }
}
