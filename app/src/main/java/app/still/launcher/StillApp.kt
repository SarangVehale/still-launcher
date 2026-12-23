package app.still.launcher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import app.still.launcher.block.Blocks
import app.still.launcher.block.Watch
import app.still.launcher.data.AppRepository
import app.still.launcher.data.IconCache
import app.still.launcher.data.Prefs
import app.still.launcher.data.ScreenTimeStore

/** Owns the process-wide objects. The one service is the optional phone lock. */
class StillApp : Application() {
    val screenTime by lazy { ScreenTimeStore(this) }

    lateinit var prefs: Prefs
        private set
    lateinit var icons: IconCache
        private set
    lateinit var apps: AppRepository
        private set

    lateinit var blocks: Blocks
        private set

    lateinit var watch: Watch
        private set

    private var locales = ""

    override fun onCreate() {
        super.onCreate()
        instance = this
        Packs.load(this)
        prefs = Prefs(this)
        icons = IconCache(this)
        apps = AppRepository(this, prefs, icons)
        blocks = Blocks(this)
        prefs.onBlockChange = blocks::changed
        // The allowed set needs the app list, which arrives a moment after start.
        apps.addListener(blocks::changed)
        apps.start()
        locales = resources.configuration.locales.toLanguageTags()
        watchProfiles()
        watch = Watch(this)
        watch.start()
    }

    companion object {
        lateinit var instance: StillApp
            private set
    }

    /** Work profiles being added or removed are not reported by the package callback. */
    private fun watchProfiles() {
        val filter = IntentFilter(Intent.ACTION_MANAGED_PROFILE_ADDED)
        filter.addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                apps.reload()
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val now = newConfig.locales.toLanguageTags()
        if (now != locales) {
            locales = now
            apps.reload()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) icons.clear()
    }
}
