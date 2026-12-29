package app.still.launcher.data

import android.media.AudioManager
import android.content.Context
import android.content.SharedPreferences
import app.still.launcher.core.Accent
import app.still.launcher.core.BackupCodec
import app.still.launcher.core.ClockStyle
import app.still.launcher.core.DistractingApps
import app.still.launcher.core.Field
import app.still.launcher.core.ExitRule
import app.still.launcher.core.FocusSession
import app.still.launcher.core.Friction
import app.still.launcher.core.History
import app.still.launcher.core.Labels
import app.still.launcher.core.Lists
import app.still.launcher.core.Parachutes
import app.still.launcher.core.Routine
import app.still.launcher.core.ChimeTone
import app.still.launcher.core.Sound
import app.still.launcher.core.Tally
import app.still.launcher.core.ThemeClock
import app.still.launcher.core.GestureAction
import app.still.launcher.core.MatchMode
import app.still.launcher.core.ResultOrder
import app.still.launcher.core.TextSize
import app.still.launcher.core.Theme
import app.still.launcher.core.Typeface
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** All persistent state. SharedPreferences keeps it in memory after the first read. */
class Prefs(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("still", Context.MODE_PRIVATE)

    /** Told whenever something that the lock depends on has changed. */
    var onBlockChange: () -> Unit = {}

    // Appearance
    var showDate by Flag("show_date", true)
    var showBattery by Flag("show_battery", true)
    var textSize by Choice("text_size", TextSize.NORMAL, TextSize.entries)
    var typeface by Choice("typeface", Typeface.OUTFIT, Typeface.entries)
    var clockStyle by Choice("clock_style", ClockStyle.BLOCKS, ClockStyle.entries)
    var theme by Choice("theme", Theme.PAPER, Theme.entries)
    var accent by Choice("accent", Accent.EMBER, Accent.entries)
    /** When the automatic theme turns dark and light, in minutes after midnight. */
    var darkFrom by Count("dark_from", 20 * 60, HALF_HOURS)
    var lightFrom by Count("light_from", 7 * 60, HALF_HOURS)

    /** The theme to draw now. */
    fun look(systemDark: Boolean): Theme {
        val time = LocalTime.now()
        return ThemeClock.resolve(theme, time.hour * 60 + time.minute, darkFrom, lightFrom, systemDark)
    }
    var letterRail by Flag("letter_rail", true)

    // Search
    var recentsEnabled by Flag("recents_enabled", true)
    var searchIcons by Flag("search_icons", false)
    var resultOrder by Choice("result_order", ResultOrder.BEST_MATCH, ResultOrder.entries)
    var matchMode by Choice("match_mode", MatchMode.ANYWHERE, MatchMode.entries)
    var autoKeyboard by Flag("auto_keyboard", true)
    var autoOpenSingle by Flag("auto_open_single", false)
    var recents by Keys("recents")

    // Gestures
    var swipeUp by Action("gesture_swipe_up", GestureAction.ALL_APPS)
    var swipeLeft by Action("gesture_swipe_left")
    var swipeRight by Action("gesture_swipe_right")
    var doubleTap by Action("gesture_double_tap")

    // Home and the app list
    var favorites by Keys("favorites")
    /** Widget ids belong to this phone, so they are not part of a backup. */
    var widgets by Keys("widgets")
    var askedCalendar by Flag("asked_calendar", false)
    val hasFavorites get() = store.contains("favorites")
    var hidden by Keys("hidden")
    /** Apps that wait a few seconds before opening. */
    var paused by Keys("paused")
    private var nameLines by Keys("names")

    // Friction: what happens before an app that leads you astray opens.
    /** The apps kept out of recent apps also wait before opening. */
    var frictionOnDistracting by Flag("friction_distracting", true)
    /** Each open of the day adds to the wait. */
    var risingPause by Flag("rising_pause", true)
    /** Say what for before the app opens. */
    var askWhy by Flag("ask_why", true)
    /** Minutes a day, zero for no limit. Needs usage access to be measured. */
    var dailyLimit by Count("daily_limit", 0, Friction.LIMIT_CHOICES)
    /** Dim the screen to grey while a block runs. */
    var grayBlocks by Flag("gray_blocks", false)
    /** Whether Still has switched the grey on, and the Do Not Disturb rule that does it. */
    var grayOn by Flag("gray_on", false)
    var grayRule by Action("gray_rule", "")
    /** Keep a record of screen time for Stats. Needs usage access. */
    var screenTime by Flag("screen_time", true)
    /** Today's opens and the reasons given stay on this phone and are not part of a backup. */
    private var openLines by Keys("opens")
    private var reasonLines by Keys("reasons")

    fun hasFriction(key: String) = key in paused || (frictionOnDistracting && leftOutOfRecents(key))

    fun opensToday(key: String, day: String = LocalDate.now().toString()) = Friction.opensOn(openLines, key, day)

    fun countOpen(key: String, day: String = LocalDate.now().toString()) {
        openLines = Friction.withOpen(openLines, key, day)
    }

    fun reasons(): List<Friction.Reason> = Friction.reasons(reasonLines)

    fun addReason(key: String, text: String, now: Long = System.currentTimeMillis()) {
        reasonLines = Friction.withReason(reasonLines, Friction.Reason(now, key, text))
    }

    // Recent apps: the known social and video apps are left out, plus or minus your choices.
    private var addedOffRecents by Keys("off_recents")
    private var keptInRecents by Keys("kept_recents")

    fun leftOutOfRecents(key: String) = DistractingApps.leftOut(key, addedOffRecents, keptInRecents)

    fun setLeftOutOfRecents(key: String, leftOut: Boolean) {
        addedOffRecents = if (leftOut) (addedOffRecents - key) + key else addedOffRecents - key
        keptInRecents = if (leftOut) keptInRecents - key else (keptInRecents - key) + key
    }

    /** Your own names for apps, by key. */
    fun names(): Map<String, String> = nameLines.mapNotNull { line ->
        val parts = line.split('\t', limit = 2)
        if (parts.size == 2) parts[0] to parts[1] else null
    }.toMap()

    fun setName(key: String, name: String) {
        val kept = nameLines.filterNot { it.substringBefore('\t') == key }
        val clean = name.replace(Regex("\\s+"), " ").trim().take(60)
        nameLines = if (clean.isEmpty()) kept else kept + "$key\t$clean"
    }

    // The apps that stay usable during a block. The key is from the days of three bags.
    /** The default list, which every phone has and the first start-up fills in. */
    var defaultAllowed: List<String>
        get() = allowedLines
        set(value) {
            allowedLines = value.distinct().take(ALLOWED)
            onBlockChange()
        }
    private var allowedLines by Keys("bag_0")

    /** The apps of the list in use: the running block's, or else the one chosen for the next block. */
    var allowed: List<String>
        get() = keysOf(currentList)
        set(value) {
            setKeysOf(currentList, value.distinct().take(ALLOWED))
            onBlockChange()
        }

    private fun keysOf(slot: Int): List<String> =
        if (slot == 0) allowedLines
        else store.getString("list_keys_$slot", "")!!.split('\n').filter { it.isNotEmpty() }

    private fun setKeysOf(slot: Int, keys: List<String>) {
        if (slot == 0) allowedLines = keys else store.edit().putString("list_keys_$slot", keys.joinToString("\n")).apply()
    }

    /** The lists that exist, the default (0) first. */
    val lists: List<Int> get() = Lists.slots(::listName)

    /** What the person called an extra list; empty for the default, which the screen names itself. */
    fun listName(slot: Int): String = if (slot == 0) "" else store.getString("list_name_$slot", "")!!

    /** True while a block is on: the lists cannot be switched, added or removed, which would be a way out. */
    val listsLocked get() = sessionOn

    /** The list in use. A running block keeps the one it began with, whatever is chosen after. */
    val currentList: Int
        get() = Lists.resolve(
            if (listsLocked) store.getInt("focus_list", 0) else store.getInt("list_selected", 0), lists,
        )

    /** The list the next block will use. */
    fun selectList(slot: Int): Boolean {
        if (listsLocked || slot !in lists) return false
        store.edit().putInt("list_selected", slot).apply()
        onBlockChange()
        return true
    }

    /** Adds a list that starts as a copy of the default, and selects it. Null when there is no room or a block is on. */
    fun addList(name: String): Int? {
        val clean = Lists.cleanName(name)
        if (listsLocked || clean.isEmpty()) return null
        val slot = Lists.freeSlot(lists) ?: return null
        store.edit()
            .putString("list_name_$slot", clean)
            .putString("list_keys_$slot", allowedLines.joinToString("\n"))
            .putInt("list_selected", slot)
            .apply()
        onBlockChange()
        return slot
    }

    fun deleteList(slot: Int): Boolean {
        if (listsLocked || slot == 0 || slot !in lists) return false
        val editor = store.edit().remove("list_name_$slot").remove("list_keys_$slot")
        if (store.getInt("list_selected", 0) == slot) editor.putInt("list_selected", 0)
        // A routine that used it goes back to the default, so that a new list in its place is not picked up by accident.
        for (i in 0 until ROUTINES) if (store.getInt("routine_list_$i", 0) == slot) editor.remove("routine_list_$i")
        editor.apply()
        onBlockChange()
        return true
    }

    /** The list a routine starts its block with. */
    fun routineList(index: Int): Int = Lists.resolve(store.getInt("routine_list_$index", 0), lists)

    fun setRoutineList(index: Int, slot: Int) {
        if (slot in lists) store.edit().putInt("routine_list_$index", slot).apply()
    }
    val hasAllowed get() = store.contains("bag_0")
    /** Music and audiobook apps stay open without being listed. */
    var music by Flag("music", true)

    /**
     * Pausing a block opens the whole phone, so that an important app can be used and the block
     * picked up again after; otherwise only the clock stops.
     */
    var pauseOpens by Flag("pause_opens", true)

    /** After a break the next focus time waits, paused, until play is tapped. */
    /** Whether the next break or focus time starts by itself rather than waiting for play. */
    var autoStart by Flag("auto_start", false)

    var chime by Flag("chime", true)
    var chimeTone by Choice("chime_tone", ChimeTone.NOTES, ChimeTone.entries)
    /** The signal repeats until Still is looked at, for about a minute. */
    var chimeRepeat by Flag("chime_repeat", false)

    /**
     * An app that has a wait before it opens, but is reached from the list of recent apps, sends
     * you back to Still and its wait. Android lets a launcher hide an app from that list only
     * for apps it opens itself; it cannot remove one that is already there.
     */
    var recentsGate by Flag("recents_gate", true)

    /** A short buzz when a round or a break ends. */
    var vibrate by Flag("vibrate", true)

    /** A light tap under the finger on buttons and switches, and a click when a block changes. */
    var haptics by Flag("haptics", true)

    /** The apps the music switch keeps open; until some are picked, the known music players. */
    var musicApps: List<String>
        get() = musicLines
        set(value) {
            musicLines = value.distinct()
            onBlockChange()
        }
    private var musicLines by Keys("music_apps")
    val hasMusicApps get() = store.contains("music_apps")
    var banking by Flag("banking", true)

    /** Detected banking apps that are not to stay open. */
    var bankingOff: List<String>
        get() = bankingOffLines
        set(value) {
            bankingOffLines = value.distinct()
            onBlockChange()
        }
    private var bankingOffLines by Keys("banking_off")

    /** The everyday apps (calculator, mail, maps) were added once to the allowed apps. */
    var essentialsAdded by Flag("essentials_added", false)
    /** The first-run screen has been seen. It belongs to this phone, so backups leave it out. */
    var setupDone by Flag("setup_done", false)
    /** Setup asked to be the home app, which makes Android jump to Home: it has to come back. */
    var setupResume by Flag("setup_resume", false)
    /** Dock icons as one-colour shapes, all the same size, without their round backgrounds. */
    var plainIcons by Flag("plain_icons", true)
    /** The Routines tab, and routines starting by themselves. */
    var routinesShown by Flag("routines_shown", false)
    var allowedShown by Flag("allowed_shown", true)
    /** On a charger during a block: turn with the phone, and stay on as a desk clock. */
    var deskCharging by Flag("desk_charging", true)

    /** While the timer runs and is on show, the screen does not go to sleep. */
    var timerAwake by Flag("timer_awake", false)

    /** The bunny moves. Off, it is a still picture, which costs the phone far less to keep on show. */
    var bunnyMoves by Flag("bunny_moves", true)

    /** Brings settings saved by an earlier version, or restored from its backup, up to date. */
    private fun upgrade() {
        if (store.getInt("schema", 1) >= SCHEMA_VERSION) return
        val editor = store.edit().putInt("schema", SCHEMA_VERSION)
        if (store.contains("bag_0") || store.contains("bag_1") || store.contains("bag_2")) {
            val bags = listOf("bag_0", "bag_1", "bag_2")
                .flatMap { store.getString(it, "")!!.split('\n') }
                .filter { it.isNotEmpty() }.distinct()
            editor.putString("bag_0", bags.take(ALLOWED).joinToString("\n"))
        }
        editor.remove("bag_1").remove("bag_2").remove("active_bag")
        // "Silence notifications" became "only allowed apps may notify", which is on by default.
        editor.remove("silence")
        if (anyRoutineEnabled) editor.putBoolean("routines_shown", true)
        editor.apply()
    }

    /** Pinned and essential apps from versions before bags, or from their backups. */
    val legacyApps: List<String> by Keys("pinned")
    val legacyEssentials: List<String> by Keys("essentials")

    // Session set-up
    var minutes: Int
        get() = store.getInt("minutes", 15).coerceIn(1, FocusSession.MAX_MINUTES)
        set(value) = store.edit().putInt("minutes", value.coerceIn(1, FocusSession.MAX_MINUTES)).apply()
    var customEnd: Int
        get() = store.getInt("custom_end", 12 * 60).coerceIn(0, 1439)
        set(value) = store.edit().putInt("custom_end", value).apply()
    var pomodoro by Flag("pomodoro", false)
    /** The block ends at [customEnd] rather than lasting [minutes]. */
    var until by Flag("until", false)
    var exitRule by Choice("exit_rule", ExitRule.PARACHUTE, ExitRule.entries)
    var pomodoroWork by Count("pomo_work", FocusSession.POMODORO_WORK, WORK_CHOICES)
    var pomodoroRest by Count("pomo_rest", FocusSession.POMODORO_REST, REST_CHOICES)
    /** The break after every fourth round; 0 for none. */
    var pomodoroLong by Count("pomo_long", FocusSession.POMODORO_LONG_REST, LONG_CHOICES)
    var pomodoroCycles by Count("pomo_cycles", FocusSession.POMODORO_CYCLES, CYCLE_CHOICES)
    /** The rounds a block will really have: the chosen number, or as many as fit. */
    val pomodoroRounds get() = minOf(pomodoroCycles, FocusSession.maxCycles(pomodoroWork, pomodoroRest, pomodoroLong))
    var silence by Flag("silence", true)
    var sound by Choice("sound", Sound.OFF, Sound.entries)
    var breakSound by Choice("break_sound", Sound.OFF, Sound.entries)
    var soundVolume by Count("sound_volume", 100, VOLUME_CHOICES)
    var breakVolume by Count("break_volume", 100, VOLUME_CHOICES)
    /** True while Do Not Disturb is on because Still turned it on. Not part of backups. */
    var silencing by Flag("silencing", false)
    /** Whether the phone was on silent or vibrate when Still turned Do Not Disturb on. */
    /** The ringer mode when Still turned Do Not Disturb on, which hides the real one meanwhile. */
    var ringerAtStart: Int
        get() = store.getInt("ringer_at_start", AudioManager.RINGER_MODE_NORMAL)
        set(value) = store.edit().putInt("ringer_at_start", value).apply()
    private var policyLines by Keys("saved_policy")
    /** The phone's Do Not Disturb policy from before a block, on Android 14 and earlier. */
    var savedPolicy: List<Int>
        get() = policyLines.mapNotNull { it.toIntOrNull() }
        set(value) {
            policyLines = value.map { it.toString() }
        }

    fun routine(index: Int): Routine =
        store.getString("routine_$index", null)?.let(Routine::decode) ?: Routine.DEFAULT

    /** A change applies from the next start: editing a routine never locks the screen there and then. */
    fun setRoutine(index: Int, routine: Routine) = store.edit()
        .putString("routine_$index", routine.encode())
        .putLong("routine_armed_$index", System.currentTimeMillis())
        .apply()
        .also { onBlockChange() }

    /** When the next routine starts, or null. */
    fun nextRoutine(now: Long): Long? {
        if (!routinesShown) return null
        val zone = ZoneId.systemDefault()
        val local = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        return (0 until ROUTINES).mapNotNull { routine(it).nextStart(local) }
            .minOrNull()?.atZone(zone)?.toInstant()?.toEpochMilli()
    }

    private val anyRoutineEnabled get() = (0 until ROUTINES).any { routine(it).enabled }
    val anyRoutine get() = routinesShown && anyRoutineEnabled

    // What blocks were for
    private var labelLines by Keys("labels")

    /** The labels the person has used, newest first, for choosing again. */
    var savedLabels by Keys("label_names")

    /** The label the next block will carry; empty for none. It stays until changed. */
    var nextLabel: String
        get() = store.getString("label_next", "")!!.takeIf(Labels::validName).orEmpty()
        set(value) {
            val clean = Labels.clean(value)
            val editor = store.edit().putString("label_next", clean)
            if (clean.isNotEmpty()) {
                editor.putString("label_names", (listOf(clean) + savedLabels.filterNot { it == clean })
                    .take(Labels.MAX_SAVED).joinToString("\n"))
            }
            editor.apply()
        }

    /** True while a block is on, labelled or not. */
    val sessionOn get() = store.getBoolean("focus_active", false)

    fun labelled(): Map<Pair<LocalDate, String>, Int> = Labels.decode(labelLines)

    /** Gives focus just recorded to the label the running block carries. */
    private fun labelFocus(hours: Map<LocalDateTime, Int>) {
        val label = store.getString("focus_label", "")!!
        if (label.isEmpty()) return
        labelLines = Labels.encode(Labels.add(labelled(), label, hours))
    }

    // History and parachutes
    private var historyLines by Keys("history")

    // Decoding grows with use, and the home screen asks on every build.
    private var decodedFrom: String? = null
    private var decoded: Map<LocalDateTime, Int> = emptyMap()

    fun history(): Map<LocalDateTime, Int> {
        val raw = store.getString("history", "")!!
        if (raw != decodedFrom) {
            decoded = History.decode(historyLines)
            decodedFrom = raw
        }
        return decoded
    }

    fun adjustParachutes(by: Int) = saveParachutes(parachutes().adjusted(by))

    private var tallyLines by Keys("tally")
    fun tally() = Tally.decode(tallyLines)
    fun count(what: String) {
        tallyLines = Tally.add(tallyLines, LocalDate.now(), what)
    }

    fun parachutes() = Parachutes(
        store.getInt("parachutes", Parachutes.START).coerceIn(0, Parachutes.MAX),
        store.getInt("parachute_weeks", 0).coerceAtLeast(0),
    )

    private fun saveParachutes(value: Parachutes) =
        store.edit().putInt("parachutes", value.count).putInt("parachute_weeks", value.weeksRewarded).apply()

    // Internal: not part of backups.
    /** Set when a timed session ran out, until the home screen has said so. */
    var completedNotice by Flag("completed_notice", false)

    /** The running session, or null. Reading it ends a session whose time is up and starts a due routine. */
    fun session(now: Long = System.currentTimeMillis()): FocusSession? {
        if (store.getBoolean("focus_active", false)) {
            val start = store.getLong("focus_start", now)
            val session = FocusSession(
                start, store.getLong("focus_end", 0),
                store.getInt("focus_work", 0), store.getInt("focus_rest", 0),
                store.getLong("focus_paused", 0), store.getLong("focus_counted", start),
                openWhenPaused = pauseOpens, longRest = store.getInt("focus_long", 0),
            )
            if (session.paused && now - session.pausedAt > FocusSession.MAX_PAUSE) {
                finish(session, session.pausedAt)
                return dueRoutine(now)
            }
            val due = if (autoStart) null else session.periodDue(now)
            if (due != null) {
                record(session.focused(due))
                val waiting = session.pause(due)
                keep(waiting)
                return waiting
            }
            if (!session.isExpired(now)) return session
            finish(session, session.endAt)
            // An unlimited session left over from an older version is dropped without a word.
            completedNotice = session.endAt > session.startAt
        }
        return dueRoutine(now)
    }

    private fun dueRoutine(now: Long): FocusSession? {
        // As with a long block, a routine that cannot be left for free needs a parachute.
        if (exitRule == ExitRule.PARACHUTE && parachutes().count == 0) return null
        if (!routinesShown) return null
        // A routine ended early stays ended until its window has passed.
        if (now < store.getLong("routine_dismissed", 0)) return null
        val zone = ZoneId.systemDefault()
        val local = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        fun millis(time: LocalDateTime) = time.atZone(zone).toInstant().toEpochMilli()
        // The routine that runs longest sets the end, and its list is the one used.
        val (end, index) = (0 until ROUTINES).mapNotNull { index ->
            val window = routine(index).window(local) ?: return@mapNotNull null
            millis(window.second).takeIf { millis(window.first) >= store.getLong("routine_armed_$index", 0) }
                ?.let { it to index }
        }.maxByOrNull { it.first } ?: return null
        val session = FocusSession(now, end)
        if (session.isExpired(now)) return null
        begin(session, routine = true, list = routineList(index))
        return session
    }

    fun begin(
        session: FocusSession,
        routine: Boolean = false,
        list: Int = Lists.resolve(store.getInt("list_selected", 0), lists),
        label: String = if (routine) "" else nextLabel,
    ) {
        store.edit()
            .putBoolean("focus_active", true)
            .putInt("focus_list", list)
            .putString("focus_label", label)
            .putLong("focus_start", session.startAt)
            .putLong("focus_end", session.endAt)
            .putInt("focus_work", session.work)
            .putInt("focus_rest", session.rest)
            .putInt("focus_long", session.longRest)
            .putBoolean("focus_routine", routine)
            .remove("focus_paused")
            .remove("focus_counted")
            .remove("extensions")
            .putBoolean("completed_notice", false)
            .apply()
        onBlockChange()
    }

    /** Stops the clock. The focus so far goes on record at once. */
    fun pause(now: Long = System.currentTimeMillis()) {
        val session = session(now)?.takeIf { !it.paused } ?: return
        record(session.focused(now))
        keep(session.pause(now))
    }

    fun resume(now: Long = System.currentTimeMillis()) {
        val session = session(now)?.takeIf { it.paused } ?: return
        keep(session.resume(now))
    }

    fun skip(now: Long = System.currentTimeMillis()) {
        val session = session(now) ?: return
        record(session.focused(now))
        keep(session.skip(now))
    }

    fun restartPeriod(now: Long = System.currentTimeMillis()) {
        val session = session(now) ?: return
        record(session.focused(now))
        keep(session.restartPeriod(now))
    }

    /** Saves where a running session has got to. */
    private fun keep(session: FocusSession) {
        store.edit()
            .putLong("focus_start", session.startAt)
            .putLong("focus_end", session.endAt)
            .putLong("focus_paused", session.pausedAt)
            .putLong("focus_counted", session.countedFrom)
            .apply()
        onBlockChange()
    }

    private fun record(spans: List<LongRange>) {
        val zone = ZoneId.systemDefault()
        historyLines = History.encode(History.add(history(), spans, zone))
        labelFocus(History.add(emptyMap(), spans, zone))
    }

    /** Ends the session before its time, spending a parachute if [spend]. */
    fun leave(spend: Boolean, now: Long = System.currentTimeMillis()) {
        val session = session(now) ?: return
        if (spend) parachutes().let { saveParachutes(it.copy(count = (it.count - 1).coerceAtLeast(0))) }
        if (store.getBoolean("focus_routine", false)) {
            store.edit().putLong("routine_dismissed", session.endAt).apply()
        }
        finish(session, now)
    }

    private fun finish(session: FocusSession, until: Long) {
        val zone = ZoneId.systemDefault()
        val hours = History.add(history(), session.focused(until), zone)
        historyLines = History.encode(hours)
        labelFocus(History.add(emptyMap(), session.focused(until), zone))
        count(if (until < session.endAt) Tally.LEFT else Tally.DONE)
        val today = Instant.ofEpochMilli(until).atZone(zone).toLocalDate()
        saveParachutes(parachutes().earn(History.streak(History.byDay(hours), today)))
        store.edit()
            .remove("focus_active").remove("focus_start").remove("focus_end")
            .remove("focus_work").remove("focus_rest").remove("focus_long").remove("focus_routine").remove("focus_list").remove("focus_label").remove("extensions")
            .remove("focus_paused").remove("focus_counted")
            .apply()
        onBlockChange()
    }

    /** Clearing keeps note of a Do Not Disturb that is still Still's to switch off. */
    private fun cleared() = store.edit().clear().apply { if (silencing) putBoolean("silencing", true) }

    fun reset() {
        cleared().apply()
        upgrade()
    }

    fun exportBackup(): String = BackupCodec.encode(
        SCHEMA,
        buildMap {
            put("show_date", showDate)
            put("show_battery", showBattery)
            put("text_size", textSize.name)
            put("typeface", typeface.name)
            put("theme", theme.name)
            put("dark_from", darkFrom)
            put("light_from", lightFrom)
            put("schema", SCHEMA_VERSION)
            put("music", music)
            put("pause_opens", pauseOpens)
            put("auto_start", autoStart)
            put("chime_tone", chimeTone.name)
            put("chime_repeat", chimeRepeat)
            put("break_sound", breakSound.name)
            put("sound_volume", soundVolume)
            put("break_volume", breakVolume)
            put("chime", chime)
            put("vibrate", vibrate)
            put("haptics", haptics)
            put("recents_gate", recentsGate)
            if (bankingOff.isNotEmpty()) put("banking_off", bankingOff)
            if (hasMusicApps) put("music_apps", musicApps)
            put("banking", banking)
            put("plain_icons", plainIcons)
            put("routines_shown", routinesShown)
            put("allowed_shown", allowedShown)
            put("desk_charging", deskCharging)
            put("timer_awake", timerAwake)
            put("bunny_moves", bunnyMoves)
            put("tally", tallyLines)
            put("accent", accent.name)
            put("clock_style", clockStyle.name)
            put("letter_rail", letterRail)
            put("recents_enabled", recentsEnabled)
            put("search_icons", searchIcons)
            put("result_order", resultOrder.name)
            put("match_mode", matchMode.name)
            put("auto_keyboard", autoKeyboard)
            put("auto_open_single", autoOpenSingle)
            put("gesture_swipe_up", swipeUp)
            put("gesture_swipe_left", swipeLeft)
            put("gesture_swipe_right", swipeRight)
            put("gesture_double_tap", doubleTap)
            put("bag_0", allowedLines)
            for (slot in lists.drop(1)) {
                put("list_name_$slot", listName(slot))
                put("list_keys_$slot", keysOf(slot))
            }
            put("list_selected", store.getInt("list_selected", 0))
            for (i in 0 until ROUTINES) put("routine_list_$i", store.getInt("routine_list_$i", 0))
            if (hasFavorites) put("favorites", favorites)
            put("hidden", hidden)
            put("paused", paused)
            put("names", nameLines)
            put("off_recents", addedOffRecents)
            put("kept_recents", keptInRecents)
            put("friction_distracting", frictionOnDistracting)
            put("rising_pause", risingPause)
            put("ask_why", askWhy)
            put("gray_blocks", grayBlocks)
            put("screen_time", screenTime)
            put("daily_limit", dailyLimit)
            put("minutes", minutes)
            put("until", until)
            put("custom_end", customEnd)
            put("pomodoro", pomodoro)
            put("exit_rule", exitRule.name)
            put("pomo_work", pomodoroWork)
            put("pomo_rest", pomodoroRest)
            put("pomo_long", pomodoroLong)
            put("pomo_cycles", pomodoroCycles)
            put("silence", silence)
            put("sound", sound.name)
            for (i in 0 until ROUTINES) put("routine_$i", routine(i).encode())
            put("history", historyLines)
            put("labels", labelLines)
            put("label_names", savedLabels)
            put("label_next", nextLabel)
            put("parachutes", parachutes().count)
            put("parachute_weeks", parachutes().weeksRewarded)
        },
    )

    /** Replaces all settings with the backup. Throws BackupException and changes nothing if invalid. */
    fun importBackup(json: String) {
        val values = BackupCodec.decode(SCHEMA, json)
        val kept = widgets
        val editor = cleared().putString("widgets", kept.joinToString("\n"))
        // Restored routines, like edited ones, wait for their next start.
        for (i in 0 until ROUTINES) editor.putLong("routine_armed_$i", System.currentTimeMillis())
        for ((name, value) in values) {
            when (value) {
                is Boolean -> editor.putBoolean(name, value)
                is Int -> editor.putInt(name, value)
                is String -> editor.putString(name, value)
                is List<*> -> editor.putString(name, value.joinToString("\n"))
            }
        }
        editor.apply()
        upgrade()
    }

    /** Drops stored references to an app that was uninstalled. */
    fun forget(matches: (String) -> Boolean) {
        for (slot in lists) if (keysOf(slot).any(matches)) setKeysOf(slot, keysOf(slot).filterNot(matches))
        recents = recents.filterNot(matches)
        if (favorites.any(matches)) favorites = favorites.filterNot(matches)
        if (hidden.any(matches)) hidden = hidden.filterNot(matches)
        if (paused.any(matches)) paused = paused.filterNot(matches)
        openLines = openLines.filterNot { matches(it.substringBefore('\t')) }
        reasonLines = reasonLines.filterNot { matches(it.split('\t').getOrElse(1) { "" }) }
        addedOffRecents = addedOffRecents.filterNot(matches)
        keptInRecents = keptInRecents.filterNot(matches)
        if (names().keys.any(matches)) nameLines = nameLines.filterNot { matches(it.substringBefore('\t')) }
        fun clean(action: String) =
            if (GestureAction.appKey(action)?.let(matches) == true) GestureAction.NONE else action
        swipeUp = clean(swipeUp)
        swipeLeft = clean(swipeLeft)
        swipeRight = clean(swipeRight)
        doubleTap = clean(doubleTap)
    }

    private inner class Flag(val name: String, val default: Boolean) : ReadWriteProperty<Any, Boolean> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = store.getBoolean(name, default)
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Boolean) =
            store.edit().putBoolean(name, value).apply()
    }

    private inner class Count(val name: String, val default: Int, val values: List<Int>) :
        ReadWriteProperty<Any, Int> {
        override fun getValue(thisRef: Any, property: KProperty<*>) =
            store.getInt(name, default).takeIf { it in values } ?: default

        override fun setValue(thisRef: Any, property: KProperty<*>, value: Int) =
            store.edit().putInt(name, value).apply()
    }

    private inner class Choice<E : Enum<E>>(val name: String, val default: E, val values: List<E>) :
        ReadWriteProperty<Any, E> {
        override fun getValue(thisRef: Any, property: KProperty<*>): E {
            val stored = store.getString(name, null)
            return values.firstOrNull { it.name == stored } ?: default
        }

        override fun setValue(thisRef: Any, property: KProperty<*>, value: E) =
            store.edit().putString(name, value.name).apply()
    }

    private inner class Keys(val name: String) : ReadWriteProperty<Any, List<String>> {
        override fun getValue(thisRef: Any, property: KProperty<*>): List<String> =
            store.getString(name, "")!!.split('\n').filter { it.isNotEmpty() }

        override fun setValue(thisRef: Any, property: KProperty<*>, value: List<String>) =
            store.edit().putString(name, value.joinToString("\n")).apply()
    }

    private inner class Action(val name: String, val default: String = GestureAction.NONE) :
        ReadWriteProperty<Any, String> {
        override fun getValue(thisRef: Any, property: KProperty<*>) =
            store.getString(name, default)!!.let { if (it == GestureAction.LOCK) GestureAction.NONE else it }

        override fun setValue(thisRef: Any, property: KProperty<*>, value: String) =
            store.edit().putString(name, value).apply()
    }

    // After every property above, which [upgrade] may read.
    init {
        upgrade()
    }

    companion object {
        const val MAX_RECENTS = 5
        const val FAVORITES = 8
        /** Apps in the dock itself; the phone's button is one more. */
        const val DOCK = FAVORITES - 1
        const val ALLOWED = 40
        private const val SCHEMA_VERSION = 2
        val HALF_HOURS = (0 until 24 * 60 step 30).toList()
        const val ROUTINES = 3
        private const val MAX_KEYS = 2000
        val WORK_CHOICES = listOf(10, 15, 20, 25, 30, 40, 45, 50, 60, 75, 90)
        val REST_CHOICES = listOf(3, 5, 10, 15, 20, 30, 35, 40, 45, 50, 55)
        val VOLUME_CHOICES = (10..100 step 10).toList()
        val LONG_CHOICES = listOf(0, 10, 15, 20, 25, 30)
        val CYCLE_CHOICES = (1..FocusSession.MAX_CYCLES).toList()

        val SCHEMA: List<Field> = listOf(
            Field.Flag("show_date"), Field.Flag("show_battery"),
            Field.choice<TextSize>("text_size"), Field.choice<Typeface>("typeface"),
            Field.choice<Theme>("theme"), Field.choice<Accent>("accent"),
            Field.choice<ClockStyle>("clock_style"), Field.Flag("letter_rail"),
            Field.Flag("recents_enabled"), Field.Flag("search_icons"),
            Field.choice<ResultOrder>("result_order"), Field.choice<MatchMode>("match_mode"),
            Field.Flag("auto_keyboard"), Field.Flag("auto_open_single"),
            Field.Text("gesture_swipe_up", GestureAction::isValid),
            Field.Text("gesture_swipe_left", GestureAction::isValid),
            Field.Text("gesture_swipe_right", GestureAction::isValid),
            Field.Text("gesture_double_tap", GestureAction::isValid),
            // Only read, from backups made before bags.
            Field.Keys("pinned", MAX_KEYS), Field.Keys("essentials", MAX_KEYS),
            // A backup from before one list of allowed apps has three bags, merged on restore.
            Field.Keys("bag_0", ALLOWED), Field.Keys("bag_1", ALLOWED), Field.Keys("bag_2", ALLOWED),
            // Extra lists of allowed apps, and which a routine or the next block uses.
            *(1..Lists.EXTRA).flatMap { listOf(Field.Text("list_name_$it", Lists::validName), Field.Keys("list_keys_$it", ALLOWED)) }.toTypedArray(),
            Field.Number("list_selected", (0..Lists.EXTRA).toList()),
            *(0 until ROUTINES).map { Field.Number("routine_list_$it", (0..Lists.EXTRA).toList()) }.toTypedArray(),
            Field.Number("schema", (1..SCHEMA_VERSION).toList()),
            Field.Number("dark_from", HALF_HOURS), Field.Number("light_from", HALF_HOURS),
            Field.Flag("music"), Field.Flag("pause_opens"), Field.Flag("wait_after_break"), Field.Flag("auto_start"), Field.Flag("chime_repeat"), Field.choice<ChimeTone>("chime_tone"), Field.choice<Sound>("break_sound"), Field.Number("sound_volume", VOLUME_CHOICES), Field.Number("break_volume", VOLUME_CHOICES), Field.Flag("chime"), Field.Flag("vibrate"), Field.Flag("haptics"), Field.Flag("recents_gate"), Field.Keys("banking_off", 100), Field.Keys("music_apps", 100), Field.Flag("banking"), Field.Flag("plain_icons"), Field.Flag("routines_shown"), Field.Flag("allowed_shown"), Field.Flag("desk_charging"), Field.Flag("timer_awake"), Field.Flag("bunny_moves"), Field.Keys("tally", Tally.MAX_ENTRIES),
            Field.Number("minutes", (1..FocusSession.MAX_MINUTES).toList()),
            Field.Number("custom_end", (0..1439).toList()),
            Field.Flag("pomodoro"), Field.Flag("until"), Field.choice<ExitRule>("exit_rule"),
            Field.Number("pomo_work", WORK_CHOICES), Field.Number("pomo_rest", REST_CHOICES), Field.Number("pomo_long", LONG_CHOICES),
            Field.Number("pomo_cycles", CYCLE_CHOICES),
            Field.Flag("silence"), Field.choice<Sound>("sound"),
            Field.Text("routine_0") { Routine.decode(it) != null },
            Field.Text("routine_1") { Routine.decode(it) != null },
            Field.Text("routine_2") { Routine.decode(it) != null },
            Field.Keys("history", History.MAX_ENTRIES),
            Field.Keys("labels", Labels.MAX_ENTRIES), Field.Keys("label_names", Labels.MAX_SAVED),
            Field.Text("label_next", Labels::validName),
            Field.Keys("favorites", FAVORITES), Field.Keys("hidden", MAX_KEYS),
            Field.Keys("paused", MAX_KEYS), Field.Keys("names", MAX_KEYS),
            Field.Keys("off_recents", MAX_KEYS), Field.Keys("kept_recents", MAX_KEYS),
            Field.Flag("friction_distracting"), Field.Flag("rising_pause"), Field.Flag("ask_why"),
            Field.Flag("gray_blocks"), Field.Flag("screen_time"), Field.Number("daily_limit", Friction.LIMIT_CHOICES),
            Field.Number("parachutes", (0..Parachutes.MAX).toList()),
            Field.Number("parachute_weeks", (0..10_000).toList()),
        )
    }
}
