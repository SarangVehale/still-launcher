package app.still.launcher.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Describes one preference that is included in backups, and how to validate it. */
sealed class Field(val name: String) {
    class Flag(name: String) : Field(name)
    class Text(name: String, val isValid: (String) -> Boolean) : Field(name)
    class Number(name: String, val allowed: List<Int>) : Field(name)
    class Keys(name: String, val max: Int) : Field(name)

    companion object {
        inline fun <reified E : Enum<E>> choice(name: String) =
            Text(name) { value -> enumValues<E>().any { it.name == value } }
    }
}

class BackupException(message: String) : Exception(message)

/** Reads and writes the backup file. Values are Boolean, String, Int or List<String>. */
object BackupCodec {
    private const val FORMAT = "still-launcher-backup"
    private const val VERSION = 1
    private const val MAX_TEXT = 1000

    fun encode(schema: List<Field>, values: Map<String, Any>): String {
        val settings = JSONObject()
        for (field in schema) {
            val value = values[field.name] ?: continue
            settings.put(field.name, if (value is List<*>) JSONArray(value) else value)
        }
        return JSONObject().put("format", FORMAT).put("version", VERSION).put("settings", settings).toString(2)
    }

    /**
     * The whole file is validated before anything is returned, so a bad file never
     * leaves settings half restored. Unknown names are ignored; invalid values are errors.
     */
    fun decode(schema: List<Field>, json: String): Map<String, Any> {
        try {
            val root = JSONObject(json)
            if (root.optString("format") != FORMAT) throw BackupException("Not a Still backup file")
            if (root.getInt("version") > VERSION) throw BackupException("Backup is from a newer version")
            val settings = root.getJSONObject("settings")
            val out = LinkedHashMap<String, Any>()
            for (field in schema) {
                if (!settings.has(field.name)) continue
                out[field.name] = read(field, settings.get(field.name))
            }
            if (out.isEmpty()) throw BackupException("Backup contains no settings")
            return out
        } catch (e: JSONException) {
            throw BackupException("File is damaged or not a backup")
        } catch (e: StackOverflowError) {
            // Android's parser recurses once per level, with no limit of its own.
            throw BackupException("File is damaged or not a backup")
        }
    }

    private fun read(field: Field, raw: Any): Any {
        fun fail(): Nothing = throw BackupException("Invalid value for ${field.name}")
        return when (field) {
            is Field.Flag -> raw as? Boolean ?: fail()
            is Field.Text -> (raw as? String)?.takeIf { it.length <= MAX_TEXT && field.isValid(it) } ?: fail()
            is Field.Number -> (raw as? Int)?.takeIf { it in field.allowed } ?: fail()
            is Field.Keys -> {
                val array = raw as? JSONArray ?: fail()
                if (array.length() > field.max) fail()
                List(array.length()) { i ->
                    (array.get(i) as? String)?.takeIf { it.length <= MAX_TEXT && '\n' !in it } ?: fail()
                }
            }
        }
    }
}
