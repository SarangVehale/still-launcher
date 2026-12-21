package app.still.launcher.core

import app.still.launcher.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Throws damaged and hostile backup files at the reader, with the real list of settings. It may
 * refuse a file only with [BackupException], and what it accepts must have the right type.
 */
class BackupFuzzTest {
    private val random = Random(20261221)

    private val words = listOf(
        "", "true", "0", "-1", "OFF", "RAIN", "NOTES", "a/b#0", "app:a/b#0", "a\nb", "a\tb", "\u0000",
        "../../etc/passwd", "file:///data", "javascript:alert(1)", "%s%n", "x".repeat(2000), "\uD800",
    )

    private fun value(depth: Int = 0): Any = when (random.nextInt(if (depth < 3) 9 else 7)) {
        0 -> random.nextBoolean()
        1 -> random.nextInt()
        2 -> random.nextInt(-2, 200)
        3 -> random.nextLong()
        4 -> random.nextDouble() * 1e300
        5 -> words.random(random)
        6 -> JSONObject.NULL
        7 -> JSONArray(List(random.nextInt(5)) { value(depth + 1) })
        else -> JSONObject().put(words.random(random), value(depth + 1))
    }

    private fun check(text: String) {
        val read = try {
            BackupCodec.decode(Prefs.SCHEMA, text)
        } catch (e: BackupException) {
            return
        }
        for ((name, got) in read) {
            val field = Prefs.SCHEMA.first { it.name == name }
            assertTrue(
                name,
                when (field) {
                    is Field.Flag -> got is Boolean
                    is Field.Text -> got is String && field.isValid(got)
                    is Field.Number -> got in field.allowed
                    is Field.Keys -> got is List<*> && got.size <= field.max && got.all { it is String && '\n' !in it }
                },
            )
        }
    }

    private fun file(settings: JSONObject) =
        JSONObject().put("format", "still-launcher-backup").put("version", 1).put("settings", settings).toString()

    @Test fun wrongValuesForEverySetting() {
        for (field in Prefs.SCHEMA) repeat(400) { check(file(JSONObject().put(field.name, value()))) }
    }

    @Test fun manyWrongValuesAtOnce() {
        repeat(4000) {
            val settings = JSONObject()
            repeat(random.nextInt(1, 12)) { settings.put(Prefs.SCHEMA.random(random).name, value()) }
            check(file(settings))
        }
    }

    @Test fun damagedFiles() {
        val whole = file(JSONObject().put("chime_tone", "BELL").put("pomo_long", 15).put("music_apps", JSONArray(listOf("a/b#0"))))
        val marks = "{}[]\",:\\0123456789eE.-+ \nntf"
        repeat(30_000) {
            val text = StringBuilder(whole)
            repeat(random.nextInt(1, 6)) {
                val at = random.nextInt(text.length + 1)
                when (random.nextInt(4)) {
                    0 -> text.insert(at, marks.random(random))
                    1 -> if (at < text.length) text.deleteCharAt(at)
                    2 -> if (at < text.length) text.setCharAt(at, marks.random(random))
                    else -> text.setLength(at)
                }
                if (text.isEmpty()) text.append('{')
            }
            check(text.toString())
        }
    }
}
