package app.still.launcher.core

/**
 * Which apps with a wait may come to the front without being asked about. An app gets a pass when
 * Still opens it, and keeps it while in front and for [graceMs] after leaving, so that a look at
 * another app and back does not ask twice. Going to the home screen ends every pass.
 */
class Passes(private val graceMs: Long = 60_000L) {
    private val seen = HashMap<String, Long>()

    /** The app last known to be in front. */
    var front = ""
        private set

    fun grant(packageName: String, now: Long) {
        seen[packageName] = now
    }

    fun clear() = seen.clear()

    /**
     * Takes in that [packageName] came to the front at [now]. False when it arrived from another
     * app without a pass.
     */
    fun arrive(packageName: String, now: Long): Boolean {
        if (packageName == front) return true
        if (front in seen) seen[front] = now
        front = packageName
        val last = seen[packageName] ?: return false
        if (now - last > graceMs) {
            seen.remove(packageName)
            return false
        }
        seen[packageName] = now
        return true
    }
}
