package app.still.launcher.core

/** The clock's own 5x7 dot figures. Each row is five bits, left to right. */
object Glyphs {
    const val ROWS = 7

    private val digits = listOf(
        intArrayOf(0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110),
        intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110),
        intArrayOf(0b01110, 0b10001, 0b00001, 0b00010, 0b00100, 0b01000, 0b11111),
        intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110),
        intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010),
        intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110),
        intArrayOf(0b00110, 0b01000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110),
        intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000),
        intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110),
        intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00010, 0b01100),
    )
    private val colon = intArrayOf(0, 0, 1, 0, 1, 0, 0)

    /** Solid figures on a 3x5 grid, drawn with the cells touching. A 1 is a single bar. */
    const val BLOCK_ROWS = 5

    private val blocks = listOf(
        "### #.# #.# #.# ###", "# # # # #", "### ..# ### #.. ###", "### ..# ### ..# ###",
        "#.# #.# ### ..# ..#", "### #.. ### ..# ###", "### #.. ### #.# ###", "### ..# ..# ..# ..#",
        "### #.# ### #.# ###", "### #.# ### ..# ###",
    ).map { it.split(' ') }
    private val blockColon = listOf(".", "#", ".", "#", ".")

    /** Rows of '#' and '.' for one character. */
    fun block(c: Char): List<String> = if (c == ':') blockColon else blocks[c.digitToInt()]

    /** The name in the same blocks. The first row holds the dot of the i. */
    val WORDMARK = listOf(
        listOf("...", "###", "#..", "###", "..#", "###"),
        listOf("#.", "#.", "##", "#.", "#.", "##"),
        listOf("#", ".", "#", "#", "#", "#"),
        listOf("#", "#", "#", "#", "#", "#"),
        listOf("#", "#", "#", "#", "#", "#"),
    )

    fun width(c: Char) = if (c == ':') 1 else 5
    fun rows(c: Char): IntArray = if (c == ':') colon else digits[c.digitToInt()]

    /** Columns needed for [text], with one empty column between figures. */
    fun columns(text: String) = text.sumOf { width(it) } + (text.length - 1).coerceAtLeast(0)
}

/** The letters shown on the A to Z rail. */
object LetterIndex {
    const val OTHER = '#'

    fun letterOf(app: AppEntry): Char {
        val first = app.searchText.text.firstOrNull { it.isLetterOrDigit() } ?: return OTHER
        return if (first.isLetter()) first.uppercaseChar() else OTHER
    }

    /** One entry per letter in use, in the order the alphabetical list reaches it. */
    fun letters(apps: List<AppEntry>): List<Char> = apps.map(::letterOf).distinct()
}
