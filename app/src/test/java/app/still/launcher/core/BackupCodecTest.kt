package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCodecTest {
    private val schema = listOf(
        Field.Flag("flag"),
        Field.choice<TextSize>("size"),
        Field.Number("minutes", listOf(25, 45, 60, 0)),
        Field.Keys("pins", 2),
        Field.Text("gesture", GestureAction::isValid),
    )
    private val values: Map<String, Any> = mapOf(
        "flag" to false, "size" to "LARGE", "minutes" to 45,
        "pins" to listOf("a/b#0", "c/d#10"), "gesture" to "app:a/b#0",
    )

    private fun wrap(settings: String, version: Int = 1) =
        """{"format":"still-launcher-backup","version":$version,"settings":$settings}"""

    @Test fun roundTrips() {
        assertEquals(values, BackupCodec.decode(schema, BackupCodec.encode(schema, values)))
    }

    @Test fun frictionSettingsSurviveABackup() {
        val friction = listOf(
            Field.Flag("friction_distracting"), Field.Flag("rising_pause"), Field.Flag("ask_why"),
            Field.Flag("gray_blocks"), Field.Number("daily_limit", Friction.LIMIT_CHOICES),
        )
        val set: Map<String, Any> = mapOf(
            "friction_distracting" to true, "rising_pause" to false, "ask_why" to true,
            "gray_blocks" to true, "daily_limit" to 45,
        )
        assertEquals(set, BackupCodec.decode(friction, BackupCodec.encode(friction, set)))
        assertThrows(BackupException::class.java) {
            BackupCodec.decode(friction, wrap("""{"daily_limit":7}"""))
        }
    }

    @Test fun ignoresUnknownSettings() {
        assertEquals(mapOf("flag" to true), BackupCodec.decode(schema, wrap("""{"flag":true,"later":1}""")))
    }

    @Test fun rejectsBadFiles() {
        val bad = listOf(
            "not json", "{}", """{"format":"other","version":1,"settings":{"flag":true}}""",
            wrap("""{"flag":true}""", version = 2), wrap("{}"),
            wrap("""{"flag":"yes"}"""), wrap("""{"size":"ENORMOUS"}"""), wrap("""{"minutes":7}"""),
            wrap("""{"pins":["a","b","c"]}"""), wrap("""{"pins":[1]}"""), wrap("""{"pins":["a\nb"]}"""),
            wrap("""{"gesture":"lock_screen"}"""),
        )
        for (json in bad) {
            assertThrows(json, BackupException::class.java) { BackupCodec.decode(schema, json) }
        }
    }

    @Test fun deeplyNestedFilesAreRefusedWithoutCrashing() {
        val deep = "[".repeat(100_000) + "]".repeat(100_000)
        for (file in listOf(deep, wrap("""{"x":$deep}"""), "{\"a\":".repeat(30_000))) {
            assertThrows(BackupException::class.java) { BackupCodec.decode(schema, file) }
        }
    }

    @Test fun oneInvalidValueRejectsTheWholeFile() {
        assertThrows(BackupException::class.java) {
            BackupCodec.decode(schema, wrap("""{"flag":true,"minutes":7}"""))
        }
    }
}
