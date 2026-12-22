package app.still.launcher.core

import app.still.launcher.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListsTest {
    private val names = mapOf(1 to "Study", 3 to "Writing")
    private val slots = Lists.slots { names[it].orEmpty() }

    @Test
    fun theDefaultIsAlwaysThereAndNamedListsFollowIt() {
        assertEquals(listOf(0, 1, 3), slots)
        assertEquals(listOf(0), Lists.slots { "" })
    }

    @Test
    fun aListThatHasGoneFallsBackToTheDefault() {
        assertEquals(3, Lists.resolve(3, slots))
        assertEquals(0, Lists.resolve(2, slots))
        assertEquals(0, Lists.resolve(7, slots))
        assertEquals(0, Lists.resolve(-1, slots))
    }

    @Test
    fun anEmptiedSlotIsFilledFirstAndNothingIsOfferedWhenFull() {
        assertEquals(2, Lists.freeSlot(slots))
        assertNull(Lists.freeSlot(listOf(0, 1, 2, 3)))
        assertEquals(1, Lists.freeSlot(listOf(0)))
    }

    @Test
    fun namesAreTidied() {
        assertEquals("Deep work", Lists.cleanName("  Deep \n  work\u0000 "))
        assertEquals(Lists.NAME_LENGTH, Lists.cleanName("x".repeat(100)).length)
        assertEquals("", Lists.cleanName("   "))
        assertTrue(Lists.validName("Study"))
        assertFalse(Lists.validName("a\nb"))
        assertFalse(Lists.validName("x".repeat(Lists.NAME_LENGTH + 1)))
    }

    @Test
    fun backupsCarryTheListsAndOldBackupsStillRestore() {
        val saved = BackupCodec.encode(
            Prefs.SCHEMA,
            mapOf(
                "bag_0" to listOf("a/b#0"),
                "list_name_2" to "Study", "list_keys_2" to listOf("c/d#0", "e/f#0"),
                "list_selected" to 2, "routine_list_1" to 2,
            ),
        )
        val back = BackupCodec.decode(Prefs.SCHEMA, saved)
        assertEquals("Study", back["list_name_2"])
        assertEquals(listOf("c/d#0", "e/f#0"), back["list_keys_2"])
        assertEquals(2, back["list_selected"])
        assertEquals(2, back["routine_list_1"])
        // A backup made before lists has none of these, and restores as it did.
        val old = BackupCodec.encode(Prefs.SCHEMA, mapOf("bag_0" to listOf("a/b#0"), "music" to true))
        val restored = BackupCodec.decode(Prefs.SCHEMA, old)
        assertEquals(listOf("a/b#0"), restored["bag_0"])
        assertFalse(restored.containsKey("list_selected"))
    }

    @Test
    fun aBackupCannotNameAListThatDoesNotExist() {
        val bad = BackupCodec.encode(Prefs.SCHEMA, mapOf("list_selected" to 9))
        try {
            BackupCodec.decode(Prefs.SCHEMA, bad)
            throw AssertionError("accepted a list that cannot exist")
        } catch (e: BackupException) {
            // expected
        }
    }
}
