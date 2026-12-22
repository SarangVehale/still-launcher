package app.still.launcher.core

import app.still.launcher.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class LabelsTest {
    private val day = LocalDate.of(2026, 12, 8)

    @Test
    fun minutesAreAddedUnderTheLabelAndTheDay() {
        val hours = mapOf(LocalDateTime.of(2026, 12, 8, 9, 0) to 25, LocalDateTime.of(2026, 12, 8, 10, 0) to 10)
        var entries = Labels.add(emptyMap(), "Thesis", hours)
        entries = Labels.add(entries, "Thesis", mapOf(LocalDateTime.of(2026, 12, 9, 9, 0) to 5))
        entries = Labels.add(entries, "Email", mapOf(LocalDateTime.of(2026, 12, 8, 11, 0) to 7))
        assertEquals(35, entries[day to "Thesis"])
        assertEquals(5, entries[day.plusDays(1) to "Thesis"])
        assertEquals(7, entries[day to "Email"])
    }

    @Test
    fun noLabelIsNeverRecorded() {
        assertTrue(Labels.add(emptyMap(), "", mapOf(LocalDateTime.of(2026, 12, 8, 9, 0) to 25)).isEmpty())
    }

    @Test
    fun aPeriodListsTheMostFirst() {
        val entries = mapOf(
            (day to "Email") to 30, (day to "Thesis") to 20, (day.plusDays(2) to "Thesis") to 25,
            (day.minusDays(20) to "Old") to 99,
        )
        val week = Period(Period.Span.WEEK, day)
        assertEquals(listOf("Thesis" to 45, "Email" to 30), Labels.during(entries, week))
        assertTrue(Labels.during(entries, Period(Period.Span.DAY, day.plusDays(5))).isEmpty())
    }

    @Test
    fun storingAndReadingGivesTheSameBack() {
        val entries = mapOf((day to "Deep work") to 40, (day.plusDays(1) to "Email") to 12)
        assertEquals(entries, Labels.decode(Labels.encode(entries)))
    }

    @Test
    fun damagedLinesAreSkipped() {
        val read = Labels.decode(listOf("nonsense", "2026-13-40\t5\tX", "2026-12-08\t-3\tX", "2026-12-08\tx\tX", "2026-12-08\t5\t", "2026-12-08\t9\tKept"))
        assertEquals(mapOf((day to "Kept") to 9), read)
    }

    @Test
    fun namesAreTidiedAndBackupsCarryLabels() {
        assertEquals("Deep work", Labels.clean("  Deep \t work\u0000"))
        val saved = BackupCodec.encode(
            Prefs.SCHEMA,
            mapOf("labels" to Labels.encode(mapOf((day to "Thesis") to 25)), "label_names" to listOf("Thesis"), "label_next" to "Thesis"),
        )
        val back = BackupCodec.decode(Prefs.SCHEMA, saved)
        assertEquals("Thesis", back["label_next"])
        assertEquals(listOf("Thesis"), back["label_names"])
        assertEquals(listOf("2026-12-08\t25\tThesis"), back["labels"])
    }
}
