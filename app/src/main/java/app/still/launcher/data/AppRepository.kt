package app.still.launcher.data

import android.content.pm.PackageManager
import app.still.launcher.core.PaymentApps
import android.nfc.cardemulation.HostApduService
import android.net.Uri
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Telephony
import android.util.Log
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.Essentials
import app.still.launcher.core.MusicApps
import java.text.Collator
import java.util.concurrent.Executors

/**
 * The single, process-wide list of launchable apps. It is scanned once; afterwards only
 * the package named in a system callback is queried again.
 */
class AppRepository(private val context: Context, private val prefs: Prefs, private val icons: IconCache) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "app-list") }
    private val listeners = LinkedHashSet<() -> Unit>()

    /** Alphabetical. Replaced, never mutated; read on the main thread. */
    var apps: List<AppEntry> = emptyList()
        private set
    var loaded = false
        private set

    // Touched only on the worker thread.
    private var snapshot: List<AppEntry> = emptyList()

    fun start() {
        launcherApps.registerCallback(callback, main)
        reload()
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /** Full scan: at start-up and when profiles or the language change. */
    fun reload() = worker.execute {
        try {
            val all = ArrayList<AppEntry>(256)
            for (user in launcherApps.profiles) {
                launcherApps.getActivityList(null, user).mapNotNullTo(all) { toEntry(it, user) }
            }
            publish(all)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not list apps", e)
        }
    }

    private fun refreshPackages(packages: Array<out String>, user: UserHandle) = worker.execute {
        try {
            val serial = userManager.getSerialNumberForUser(user)
            val changed = packages.toHashSet()
            val next = snapshot.filterNotTo(ArrayList()) { it.userSerial == serial && it.packageName in changed }
            for (name in changed) {
                launcherApps.getActivityList(name, user).mapNotNullTo(next) { toEntry(it, user) }
            }
            publish(next)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not refresh packages", e)
        }
    }

    private fun toEntry(info: LauncherActivityInfo, user: UserHandle): AppEntry? {
        val component = info.componentName
        if (component.packageName == context.packageName) return null
        // Tabs and newlines are collapsed: the home cache is line-based.
        var label: CharSequence = info.label.toString().replace(WHITESPACE, " ").trim()
            .ifEmpty { component.packageName }
        if (user != Process.myUserHandle()) label = context.packageManager.getUserBadgedLabel(label, user)
        return AppEntry(
            component.packageName, component.className,
            userManager.getSerialNumberForUser(user), label.toString(),
        )
    }

    private fun publish(unsorted: List<AppEntry>) {
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        val sorted = unsorted.sortedWith { a, b -> collator.compare(a.label, b.label) }
        snapshot = sorted
        val players = sorted.map { it.packageName }.distinct().filterTo(HashSet(), ::isMusic)
        val payers = paymentPackages(sorted)
        main.post {
            val names = prefs.names()
            apps = if (names.isEmpty()) sorted else sorted.map { app ->
                names[app.key]?.let { AppEntry(app.packageName, app.className, app.userSerial, it) } ?: app
            }.sortedWith { a, b -> collator.compare(a.label, b.label) }
            loaded = true
            audio = apps.filter { it.packageName in players }
            banking = apps.filter { it.packageName in payers }
            if (sorted.isNotEmpty()) {
                always = alwaysAllowed(sorted)
                if (!prefs.hasAllowed) seedAllowed(sorted) else if (!prefs.essentialsAdded) addEssentials(sorted)
                if (!prefs.hasFavorites) seedFavorites(sorted)
            }
            listeners.toList().forEach { it() }
        }
    }

    /** The detected banking apps that stay open: all but the ones switched off. */
    val bankingOpen: List<AppEntry> get() = banking.filter { it.packageName !in prefs.bankingOff }

    /** The audio apps on this phone, to choose from. */
    var audio: List<AppEntry> = emptyList()
        private set

    /** The apps the music switch keeps open. */
    val music: List<AppEntry>
        get() {
            if (!prefs.hasMusicApps) return audio.filter { MusicApps.player(it.packageName) }
            val picked = prefs.musicApps.toHashSet()
            return audio.filter { it.packageName in picked }
        }

    private fun isMusic(packageName: String): Boolean {
        val audio = runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).category == ApplicationInfo.CATEGORY_AUDIO
        }.getOrDefault(false)
        return MusicApps.offered(packageName, audio)
    }

    /** Banking and payment apps, which the "Banking" setting keeps open. */
    var banking: List<AppEntry> = emptyList()
        private set

    private fun paymentPackages(list: List<AppEntry>): Set<String> {
        val pm = context.packageManager
        val links = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")), 0)
                .mapTo(HashSet()) { it.activityInfo.packageName }
        }.getOrDefault(HashSet())
        val cards = runCatching {
            pm.queryIntentServices(Intent(HostApduService.SERVICE_INTERFACE), 0)
                .mapTo(HashSet()) { it.serviceInfo.packageName }
        }.getOrDefault(HashSet())
        return list.filter { app ->
            val game = runCatching {
                pm.getApplicationInfo(app.packageName, 0).category == ApplicationInfo.CATEGORY_GAME
            }.getOrDefault(false)
            PaymentApps.matches(app.packageName, app.label, app.packageName in links, app.packageName in cards, game)
        }.mapTo(HashSet()) { it.packageName }
    }

    /** Phone, messages and camera: usable during a block without being listed. */
    var always: List<AppEntry> = emptyList()
        private set

    private fun alwaysAllowed(list: List<AppEntry>): List<AppEntry> {
        val pm = context.packageManager
        fun handler(action: String) = Intent(action).resolveActivity(pm)?.packageName
        val own = userManager.getSerialNumberForUser(Process.myUserHandle())
        return listOfNotNull(
            handler(Intent.ACTION_DIAL),
            runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
            handler(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        ).mapNotNull { name -> list.firstOrNull { it.packageName == name && it.userSerial == own } }.distinct()
    }

    /**
     * The allowed apps start with what was on home before, plus the everyday apps: nobody loses an
     * hour to a calculator.
     */
    private fun seedAllowed(list: List<AppEntry>) {
        val earlier = AppKey.resolveAll(prefs.legacyApps + prefs.legacyEssentials, list)
        val covered = always.mapTo(HashSet()) { it.key }
        prefs.defaultAllowed = (earlier + essentials(list)).map { it.key }.distinct().filterNot { it in covered }
        prefs.essentialsAdded = true
    }

    /** Once, for a phone that had its allowed apps before the everyday ones were added. */
    private fun addEssentials(list: List<AppEntry>) {
        val covered = always.mapTo(HashSet()) { it.key }
        val have = prefs.defaultAllowed
        val missing = essentials(list).map { it.key }.filterNot { it in covered || it in have }
        prefs.essentialsAdded = true
        if (missing.isNotEmpty()) prefs.defaultAllowed = have + missing
    }

    /** The clock, a calculator, mail (Gmail and Outlook, whichever are there) and maps. */
    fun essentials(list: List<AppEntry>): List<AppEntry> {
        val pm = context.packageManager
        fun handler(category: String) = runCatching {
            pm.resolveActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        }.getOrNull()
        val clock = Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(pm)?.packageName
        val names = Essentials.names(clock, handler(Intent.CATEGORY_APP_CALCULATOR), handler(Intent.CATEGORY_APP_EMAIL), list.mapTo(HashSet()) { it.packageName })
        val own = userManager.getSerialNumberForUser(Process.myUserHandle())
        return names.mapNotNull { name -> list.firstOrNull { it.packageName == name && it.userSerial == own } }
    }

    /** Home starts with what was pinned before, or the everyday and allowed apps. */
    private fun seedFavorites(list: List<AppEntry>) {
        val pinned = AppKey.resolveAll(prefs.legacyApps, list)
        val start = pinned.ifEmpty { (always + AppKey.resolveAll(prefs.defaultAllowed, list)).distinct() }
        prefs.favorites = start.take(Prefs.FAVORITES).map { it.key }
    }

    private fun userFor(serial: Long): UserHandle? = userManager.getUserForSerialNumber(serial)

    fun activityInfo(app: AppEntry): LauncherActivityInfo? {
        val user = userFor(app.userSerial) ?: return null
        val intent = Intent().setComponent(ComponentName(app.packageName, app.className))
        return launcherApps.resolveActivity(intent, user)
    }

    /** Returns false if Android refused, for example because the app was just removed. */
    fun launch(app: AppEntry, bounds: Rect?): Boolean = attempt {
        val user = userFor(app.userSerial) ?: return false
        val component = ComponentName(app.packageName, app.className)
        if (isPersonal(app) && prefs.leftOutOfRecents(app.key)) {
            // Only an intent of our own can ask Android to leave the app out of recent apps. It
            // holds for a task that starts here; one that is already listed stays listed.
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                )
            intent.sourceBounds = bounds
            context.startActivity(intent)
        } else {
            launcherApps.startMainActivity(component, user, bounds, null)
        }
    }

    /** Whether the app belongs to this profile rather than, say, a work profile. */
    fun isPersonal(app: AppEntry) = userFor(app.userSerial) == Process.myUserHandle()

    /**
     * The app's own quick actions ("Compose", "New event"). Android only gives these to the
     * default launcher, so this is empty until Still is the default.
     */
    fun shortcuts(app: AppEntry, limit: Int): List<ShortcutInfo> = try {
        val user = userFor(app.userSerial)
        if (user == null || !launcherApps.hasShortcutHostPermission()) {
            emptyList()
        } else {
            val query = LauncherApps.ShortcutQuery().setPackage(app.packageName).setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
            launcherApps.getShortcuts(query, user).orEmpty()
                .filter { it.isEnabled && (it.activity == null || it.activity?.className == app.className) }
                .sortedWith(compareBy<ShortcutInfo> { !it.isDeclaredInManifest }.thenBy { it.rank })
                .take(limit)
        }
    } catch (e: RuntimeException) {
        // SecurityException or IllegalStateException (profile locked).
        Log.w(TAG, "Could not read shortcuts", e)
        emptyList()
    }

    fun startShortcut(shortcut: ShortcutInfo, bounds: Rect?): Boolean = attempt {
        launcherApps.startShortcut(shortcut, bounds, null)
    }

    fun showAppInfo(app: AppEntry): Boolean = attempt {
        val user = userFor(app.userSerial) ?: return false
        launcherApps.startAppDetailsActivity(ComponentName(app.packageName, app.className), user, null, null)
    }

    private inline fun attempt(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: RuntimeException) {
        // SecurityException and ActivityNotFoundException are both possible here.
        Log.w(TAG, "Launch failed", e)
        false
    }

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) =
            refreshPackages(arrayOf(packageName), user)

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            icons.clear()
            refreshPackages(arrayOf(packageName), user)
        }

        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            icons.clear()
            val serial = userManager.getSerialNumberForUser(user)
            prefs.forget { AppKey.packageOf(it) == packageName && AppKey.userOf(it) == serial }
            refreshPackages(arrayOf(packageName), user)
        }

        override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) {
            listeners.toList().forEach { it() }
        }

        // "Unavailable" is temporary (paused profile, removable storage): keep user settings.
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            refreshPackages(packageNames, user)

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            refreshPackages(packageNames, user)
    }

    private companion object {
        const val TAG = "Still"
        val WHITESPACE = Regex("\\s+")
    }
}
