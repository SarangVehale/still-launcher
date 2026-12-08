package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LookBackupTest {
    private val schema = listOf(
        Field.choice<Theme>("theme"), Field.choice<Accent>("accent"),
        Field.choice<Typeface>("typeface"), Field.choice<ClockStyle>("clock_style"),
    )

    @Test
    fun lookSurvivesARoundTrip() {
        val values = mapOf("theme" to "PAPER", "accent" to "LIME", "typeface" to "GROTESK", "clock_style" to "BLOCKS")
        assertEquals(values, BackupCodec.decode(schema, BackupCodec.encode(schema, values)))
    }

    @Test
    fun olderChoicesStillRestoreAndUnknownOnesAreRefused() {
        val old = mapOf("typeface" to "LIGHT", "clock_style" to "DOTS")
        assertEquals(old, BackupCodec.decode(schema, BackupCodec.encode(schema, old)))
        assertThrows(BackupException::class.java) {
            BackupCodec.decode(schema, BackupCodec.encode(schema, mapOf("theme" to "NEON")))
        }
    }
}
