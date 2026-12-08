package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class BlockTest {
    // 2026-12-07 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)
    private val monday = 1 shl 1

    @Test fun routineRunsOnlyOnItsDaysAndHours() {
        val routine = Routine(true, monday, 9 * 60, 10 * 60)
        assertNull(routine.window(at(7, 8, 59)))
        assertEquals(at(7, 9) to at(7, 10), routine.window(at(7, 9)))
        assertNull(routine.window(at(7, 10)))
        assertNull(routine.window(at(8, 9, 30)))
        assertNull(routine.copy(enabled = false).window(at(7, 9, 30)))
    }

    @Test fun overnightRoutineBelongsToTheDayItStarts() {
        val routine = Routine(true, monday, 22 * 60, 7 * 60)
        assertEquals(at(7, 22) to at(8, 7), routine.window(at(8, 6, 59)))
        assertNotNull(routine.window(at(7, 23)))
        assertNull(routine.window(at(7, 6)))
        assertNull(routine.window(at(8, 23)))
    }

    @Test fun routineTextRoundTripsAndRefusesNonsense() {
        val routine = Routine(true, 127, 0, 1439)
        assertEquals(routine, Routine.decode(routine.encode()))
        assertNull(Routine.decode("1,128,0,0"))
        assertNull(Routine.decode("1,2,3"))
        assertNull(Routine.decode("x"))
    }

    @Test fun historySplitsMinutesBetweenHoursAndDays() {
        val from = at(7, 23, 50).toInstant(ZoneOffset.UTC).toEpochMilli()
        val hours = History.add(emptyMap(), listOf(from until from + 25 * FocusSession.MINUTE), ZoneOffset.UTC)
        assertEquals(mapOf(at(7, 23) to 10, at(8, 0) to 15), hours)
        assertEquals(hours, History.decode(History.encode(hours)))
        assertEquals(listOf("2026-12-07 23=10", "2026-12-08 00=15"), History.encode(hours))
        assertEquals(emptyMap<LocalDateTime, Int>(), History.decode(listOf("junk", "2026-13-99 99=3", "x=1")))
    }

    @Test fun streakAllowsAnUnfinishedTodayAndNeedsFiveMinutes() {
        val today = LocalDate.of(2026, 12, 8)
        val days = mapOf(
            today.minusDays(1) to 5, today.minusDays(2) to 60, today.minusDays(3) to 4,
            today.minusDays(4) to 30, today.minusDays(5) to 30, today.minusDays(6) to 30,
        )
        assertEquals(2, History.streak(days, today))
        assertEquals(3, History.streak(days + (today to 9), today))
        assertEquals(0, History.streak(days, today.plusDays(1)))
        assertEquals(3, History.tallest(days))
    }

    @Test fun bagsRoutinesAndHistorySurviveABackup() {
        val schema = listOf(
            Field.Keys("bag_0", 6), Field.Keys("history", History.MAX_ENTRIES),
            Field.Text("routine_0") { Routine.decode(it) != null },
            Field.Number("parachutes", (0..Parachutes.MAX).toList()),
        )
        val values = mapOf(
            "bag_0" to listOf("a.b/c#0", "d.e/f#10"), "history" to listOf("2026-12-07 23=10"),
            "routine_0" to Routine(true, 62, 540, 600).encode(), "parachutes" to 2,
        )
        assertEquals(values, BackupCodec.decode(schema, BackupCodec.encode(schema, values)))
    }

    @Test fun aWeekOfTowerEarnsAParachuteOnce() {
        val start = Parachutes(1, 0)
        assertEquals(start, start.earn(6))
        assertEquals(Parachutes(2, 1), start.earn(7))
        assertEquals(Parachutes(2, 1), start.earn(7).earn(8))
        assertEquals(Parachutes(21, 20), start.earn(140))
        assertEquals(Parachutes.MAX, Parachutes(Parachutes.MAX - 1, 0).earn(140).count)
        // A fallen tower can earn again as it is rebuilt.
        assertEquals(Parachutes(3, 1), Parachutes(2, 3).earn(0).earn(7))
    }
}
