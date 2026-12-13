package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureActionTest {
    /** Backups made by 2.4.0 name the screen lock; a restore must not fail on it. */
    @Test
    fun aBackupNamingTheOldScreenLockIsStillAccepted() {
        assertTrue(GestureAction.isValid(GestureAction.LOCK))
        assertFalse(GestureAction.LOCK in GestureAction.FIXED)
    }
}
