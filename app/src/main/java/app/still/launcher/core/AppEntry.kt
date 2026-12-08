package app.still.launcher.core

/** One launchable activity. [key] is stable across restarts and is what preferences store. */
class AppEntry(
    val packageName: String,
    val className: String,
    /** Serial number of the owning user profile (personal, work, ...). */
    val userSerial: Long,
    val label: String,
) {
    val key: String = AppKey.of(packageName, className, userSerial)

    /** Computed once per entry so that typing does no repeated normalisation. */
    val searchText: SearchText = SearchText.of(label)

    /** The maker's name from the package, to tell apart apps that share a label. */
    val maker: String get() = packageName.split('.').let { it.getOrElse(1) { _ -> it[0] } }

    override fun equals(other: Any?) = other is AppEntry && other.key == key && other.label == label
    override fun hashCode() = key.hashCode() * 31 + label.hashCode()
    override fun toString() = "$label ($key)"
}

object AppKey {
    fun of(packageName: String, className: String, userSerial: Long) = "$packageName/$className#$userSerial"
    fun packageOf(key: String) = key.substringBefore('/')
    fun userOf(key: String) = key.substringAfterLast('#').toLongOrNull()

    /**
     * Finds the entry for a stored key. Some apps rename their launcher activity in an update
     * (for example to switch icons), so fall back to the same package in the same profile.
     */
    fun resolve(key: String, byKey: Map<String, AppEntry>, apps: List<AppEntry>): AppEntry? =
        byKey[key] ?: apps.firstOrNull { it.packageName == packageOf(key) && it.userSerial == userOf(key) }

    fun resolveAll(keys: List<String>, apps: List<AppEntry>): List<AppEntry> {
        val byKey = apps.associateBy { it.key }
        return keys.mapNotNull { resolve(it, byKey, apps) }.distinct()
    }
}
