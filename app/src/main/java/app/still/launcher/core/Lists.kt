package app.still.launcher.core

/**
 * Lists of allowed apps. The first, the default, is the one every phone has. Up to [EXTRA]
 * more can be added and named, for a kind of block that needs other apps: "Study", "Writing".
 * A list is a slot number, and a slot that is emptied can be filled again.
 */
object Lists {
    const val EXTRA = 3
    const val NAME_LENGTH = 24

    /** The slots that exist: the default (0), then each extra slot that has a name. */
    fun slots(nameOf: (Int) -> String): List<Int> = listOf(0) + (1..EXTRA).filter { nameOf(it).isNotEmpty() }

    /** [wanted] if that list exists, otherwise the default, so that a list that has gone never leaves a block with none. */
    fun resolve(wanted: Int, slots: List<Int>): Int = if (wanted in slots) wanted else 0

    fun freeSlot(slots: List<Int>): Int? = (1..EXTRA).firstOrNull { it !in slots }

    fun cleanName(raw: String): String = raw.filterNot { it.isISOControl() }
        .replace(Regex("\\s+"), " ").trim().take(NAME_LENGTH)

    fun validName(name: String) = name.length <= NAME_LENGTH && name.none { it.isISOControl() }
}
