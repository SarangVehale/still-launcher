package app.still.launcher.core

/** What kind of screen this is, and how a folding one is being held. */
object ScreenShape {
    enum class Posture { FLAT, TABLETOP, BOOK }

    /** Half folded between these angles, in degrees; 0 is shut and 180 is flat. */
    private val HALF = 60f..140f

    /**
     * Much wider than tall: a phone on its side, or a landscape tablet. Android calls any
     * screen a little wider than tall "landscape", which would take in an unfolded or a
     * square cover screen held upright.
     */
    fun sideways(widthDp: Int, heightDp: Int) = widthDp * 10 > heightDp * 13

    /**
     * [large] is an inner screen as big as a book-style foldable's, whose hinge runs top to
     * bottom; a flip phone's runs side to side. [turned] is a quarter turn from the way the
     * device is normally held, which swaps the two.
     */
    fun posture(angle: Float?, large: Boolean, turned: Boolean): Posture = when {
        angle == null || angle !in HALF -> Posture.FLAT
        large == turned -> Posture.TABLETOP
        else -> Posture.BOOK
    }
}
