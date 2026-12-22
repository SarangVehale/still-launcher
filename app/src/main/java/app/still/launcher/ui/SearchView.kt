package app.still.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ShortcutInfo
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Rect
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import app.still.launcher.R
import app.still.launcher.core.AppEntry
import app.still.launcher.core.AppKey
import app.still.launcher.core.Calculator
import app.still.launcher.core.LetterIndex
import app.still.launcher.core.SearchEngine
import app.still.launcher.core.Visibility
import app.still.launcher.str

/** Icons here are drawn without colour so that a long list stays calm. */
private val MONOCHROME = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

/**
 * The only place apps are discovered. One field and one list with three states:
 * recent apps (idle), results (typing) and all apps A to Z.
 *
 * The field sits at the bottom, by the thumb and the keyboard. Recent apps and results
 * stack upwards from it, best first; all apps reads A to Z from the top.
 * Created when opened and discarded when closed.
 */
@SuppressLint("ViewConstructor")
class SearchView(
    private val activity: HomeActivity,
    private var allApps: Boolean,
    /** Set when choosing an app for a bag: a tap hands the app over instead of opening it. */
    private val pick: ((AppEntry) -> Unit)? = null,
    private val pickHint: String? = null,
) : LinearLayout(activity) {
    /** Opened straight into All apps (from the letter rail): back then goes home. */
    private val openedOnAll = allApps
    private val style = activity.style
    private val colors = style.colors
    private val flat = style.colors.surface == style.colors.background
    private val prefs = activity.prefs
    private val keyboard = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private val field: EditText
    private val actions: LinearLayout
    private val empty: TextView
    private val list: ListView
    private val adapter = Adapter()

    private var visible: List<AppEntry> = emptyList()
    private var results: List<AppEntry> = emptyList()
    /** [results] in the order drawn from top to bottom. */
    private var rows: List<AppEntry> = emptyList()
    private var showingRecent = false
    private var icons = false
    /** Labels carried by more than one app: those rows also name the maker. */
    private var shared: Set<String> = emptySet()
    /** Shortcuts of recent best matches, so that typing does not ask Android on every key. */
    private val shortcuts = HashMap<String, List<ShortcutInfo>>()
    private var wantsKeyboard = false

    private val query get() = field.text.toString()

    init {
        orientation = VERTICAL
        setBackgroundColor(colors.background)
        isClickable = true
        if (Build.VERSION.SDK_INT >= 28) accessibilityPaneTitle = str(R.string.search)

        field = EditText(activity).apply {
            style.apply(this, Type.APP * 1.15f, colors.text)
            hint = if (pick == null) str(R.string.search) else pickHint ?: str(R.string.choose_an_app)
            setHintTextColor(colors.muted)
            highlightColor = colors.raised
            background = null
            setPadding(0, activity.dp(16), 0, activity.dp(16))
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            if (Build.VERSION.SDK_INT >= 29) {
                setTextCursorDrawable(R.drawable.cursor)
                textCursorDrawable?.mutate()?.setTint(colors.accent)
            }
            setOnEditorActionListener { _, action, event ->
                val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
                if (action == EditorInfo.IME_ACTION_GO || enter) {
                    if (query.isNotBlank()) {
                        val best = results.firstOrNull()
                        val sum = Calculator.solve(query)
                        if (sum != null && pick == null) activity.copy(sum)
                        else if (best != null) open(best, null) else if (pick == null && !activity.isLocked()) searchWeb()
                    }
                    true
                } else {
                    false
                }
            }
        }
        val close = style.button("✕", Type.BODY, colors.text) { activity.closeSearch() }.apply {
            gravity = Gravity.CENTER
            if (!flat) background = style.pressable(colors.raised, activity.dp(24).toFloat())
            contentDescription = str(R.string.close_search_and_return_home)
        }
        val bar = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            if (!flat) background = style.shape(colors.surface, activity.dp(34).toFloat())
            setPadding(activity.dp(22), 0, activity.dp(10), 0)
            addView(field, LayoutParams(0, WRAP, 1f))
            addView(close, LayoutParams(activity.dp(48), activity.dp(48)))
        }

        actions = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
        val actionScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(style.edge, activity.dp(6), style.edge, activity.dp(10))
            addView(actions, WRAP, WRAP)
        }

        empty = style.text("", Type.BODY, colors.muted).apply {
            setPadding(style.margin, activity.dp(16), style.margin, activity.dp(16))
            visibility = View.GONE
        }

        list = ListView(activity).apply {
            divider = null
            selector = android.graphics.drawable.ColorDrawable(0)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, activity.dp(24), 0, activity.dp(8))
            adapter = this@SearchView.adapter
            setOnItemClickListener { _, view, position, _ ->
                rows.getOrNull(position)?.let {
                    val bounds = Rect()
                    view.getGlobalVisibleRect(bounds)
                    open(it, bounds)
                }
            }
            setOnItemLongClickListener { _, _, position, _ ->
                rows.getOrNull(position)?.let {
                    hideKeyboard()
                    if (pick == null) activity.showAppMenu(it)
                }
                true
            }
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(view: AbsListView, state: Int) {
                    if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
                }

                override fun onScroll(view: AbsListView, first: Int, count: Int, total: Int) {}
            })
        }
        addView(list, LayoutParams(MATCH, 0, 1f))
        addView(empty, MATCH, WRAP)
        addView(actionScroll, MATCH, WRAP)
        if (flat) {
            addView(View(activity).apply { setBackgroundColor(colors.muted) }, LayoutParams(MATCH, 1).apply {
                marginStart = style.margin
                marginEnd = style.margin
            })
        }
        addView(bar, LayoutParams(MATCH, WRAP).apply {
            marginStart = style.edge
            marginEnd = style.edge
            bottomMargin = style.edge
        })

        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                update()
                val only = results.singleOrNull()
                if (pick == null && prefs.autoOpenSingle && query.isNotBlank() && only != null && activity.apps.loaded) {
                    open(only, null)
                }
            }
        })
        refresh()
    }

    fun onOpened() {
        if (!allApps && prefs.autoKeyboard) {
            field.requestFocus()
            wantsKeyboard = true
            // Works at once if the window already has focus; otherwise on focus gain.
            post { if (hasWindowFocus()) onWindowFocused() }
        }
    }

    fun onWindowFocused() {
        if (!wantsKeyboard) return
        wantsKeyboard = false
        field.requestFocus()
        keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
    }

    fun onClosing() {
        wantsKeyboard = false
        hideKeyboard()
    }

    private fun hideKeyboard() {
        keyboard.hideSoftInputFromWindow(windowToken, 0)
        field.clearFocus()
    }

    /** Back steps from a query or All Apps to idle search. False means: close search. */
    fun back(): Boolean {
        if (query.isNotEmpty()) {
            field.text.clear()
            return true
        }
        if (allApps && !openedOnAll) {
            allApps = false
            update()
            return true
        }
        return false
    }

    private fun toggleAllApps() {
        // While typing the button always means "show me all apps".
        allApps = query.isNotEmpty() || !allApps
        if (allApps) hideKeyboard()
        if (query.isNotEmpty()) field.text.clear() else update()
    }

    /** Called by the letter rail: show all apps with this letter in easy reach. */
    fun jumpTo(letter: Char) {
        if (!allApps || query.isNotEmpty()) {
            allApps = true
            if (query.isNotEmpty()) field.text.clear() else update()
        }
        hideKeyboard()
        val index = rows.indexOfFirst { LetterIndex.letterOf(it) == letter }
        if (index >= 0) list.setSelectionFromTop(index, list.height / 4)
    }

    /** The letters for the rail, or none when the list is not alphabetical. */
    fun railLetters(): List<Char> =
        if (allApps && query.isBlank()) LetterIndex.letters(visible) else emptyList()

    private fun searchWeb() {
        hideKeyboard()
        activity.searchWeb(query.trim())
    }

    private fun open(app: AppEntry, bounds: Rect?) {
        hideKeyboard()
        if (pick != null) pick.invoke(app) else activity.launch(app, bounds)
    }

    /** Re-reads apps, settings and focus state. */
    fun refresh() {
        val focus = activity.isLocked()
        val shown = Visibility.visible(activity.apps.apps, focus, activity.allowedKeys())
        // Hidden apps stay out of the lists, but can still be chosen for home or a bag.
        val hidden = if (pick == null) prefs.hidden.toHashSet() else emptySet<String>()
        visible = if (hidden.isEmpty()) shown else shown.filterNot { it.key in hidden }
        icons = prefs.searchIcons && !focus
        shortcuts.clear()
        shared = visible.groupingBy { it.label }.eachCount().filterValues { it > 1 }.keys
        update()
    }

    private fun update() {
        val typing = query.isNotBlank()
        showingRecent = false
        results = when {
            typing -> SearchEngine.search(visible, query, prefs.matchMode, prefs.resultOrder)
            allApps -> visible
            pick == null && prefs.recentsEnabled && !activity.isLocked() ->
                AppKey.resolveAll(prefs.recents, visible).filterNot { app -> prefs.leftOutOfRecents(app.key) }.also { showingRecent = it.isNotEmpty() }
            else -> emptyList()
        }
        val alphabetical = allApps && !typing
        rows = if (alphabetical) results else results.asReversed()
        list.isStackFromBottom = !alphabetical
        adapter.notifyDataSetChanged()
        list.setSelection(if (alphabetical) 0 else rows.lastIndex)

        val focus = activity.isLocked()
        val message = when {
            !activity.apps.loaded -> str(R.string.loading_apps)
            results.isNotEmpty() -> null
            typing && Calculator.solve(query) != null -> null
            (typing || allApps) && focus -> str(R.string.nothing_to_show_only_allowed_apps)
            typing -> if (pick == null) str(R.string.no_apps_match_the_go_key) else str(R.string.no_apps_match)
            allApps -> str(R.string.no_apps_found)
            else -> null
        }
        empty.text = message ?: ""
        empty.visibility = if (message == null) View.GONE else View.VISIBLE
        showActions(typing, focus)
        activity.syncRail()
    }

    /** The line above the field: quick actions for the best match, web search, all apps. */
    private fun showActions(typing: Boolean, focus: Boolean) {
        actions.removeAllViews()
        fun add(view: TextView) {
            view.gravity = Gravity.CENTER
            view.setPadding(activity.dp(16), 0, activity.dp(16), 0)
            if (!flat && view.isFocusable) view.background = style.pressable(colors.surface, activity.dp(22).toFloat())
            actions.addView(view, LayoutParams(WRAP, activity.dp(44)).apply { marginEnd = activity.dp(8) })
        }

        if (focus) add(style.label(str(R.string.locked)).apply { text = style.withPoint(str(R.string.allowed_only)) })
        if (typing && pick == null) {
            Calculator.solve(query)?.let { sum ->
                add(style.button("=  $sum", Type.APP) { activity.copy(sum) }.apply { contentDescription = str(R.string.copy_sum, sum) })
            }
            results.firstOrNull()?.let { best ->
                val found = shortcuts.getOrPut(best.key) { activity.shortcuts(best, SEARCH_SHORTCUTS) }
                for (shortcut in found) {
                    val title = shortcut.shortLabel?.toString() ?: continue
                    add(style.button(title, Type.BODY) {
                        hideKeyboard()
                        activity.launchShortcut(best, shortcut)
                    }.apply { contentDescription = "$title, ${best.label}" })
                }
            }
            // Leaving for a browser is not something Focus should offer.
            if (!focus) add(style.action(str(R.string.web)) { searchWeb() }.apply { contentDescription = str(R.string.search_the_web) })
        } else if (showingRecent) {
            add(style.label(str(R.string.recent)))
        }
        val allActive = allApps && !typing
        add(style.action(if (allActive) str(R.string.all_apps_count, visible.size) else str(R.string.all_apps), if (allActive) colors.text else colors.muted) {
            toggleAllApps()
        }.apply {
            if (allActive) text = style.withPoint(str(R.string.all_apps_count, visible.size).uppercase())
            isSelected = allActive
            contentDescription =
                if (allActive) str(R.string.all_apps_shown, visible.size) else str(R.string.show_all_apps)
        })
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = rows[position].key.hashCode().toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView as? Row ?: Row(activity)
            val app = rows[position]
            val letter = if (allApps && query.isBlank()) LetterIndex.letterOf(app) else null
            val first = letter != null && (position == 0 || LetterIndex.letterOf(rows[position - 1]) != letter)
            row.bind(app, enterTarget = query.isNotBlank() && app === results.firstOrNull(), letter.takeIf { first })
            return row
        }
    }

    private inner class Row(context: Context) : LinearLayout(context) {
        private val icon = ImageView(context).apply {
            colorFilter = MONOCHROME
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        private val name = style.text("", Type.APP).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        private val maker = style.text("", Type.LABEL, colors.muted)

        /** Marks the result that the keyboard's Go key will open. */
        private val mark = style.text("●", Type.LABEL, colors.accent).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        /** The group letter, in the left margin beside the first app of each group. */
        private val gutter = style.text("", Type.LABEL, colors.accent).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        init {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dp(56)
            // The right side leaves room for the letter rail.
            setPadding(0, activity.dp(6), style.margin + activity.dp(12), activity.dp(6))
            addView(gutter, LayoutParams(style.margin, WRAP))
            gutter.typeface = style.strong
            gutter.gravity = Gravity.CENTER_HORIZONTAL
            val size = activity.dp(26)
            addView(icon, LayoutParams(size, size).apply { marginEnd = activity.dp(16) })
            addView(name, LayoutParams(0, WRAP, 1f))
            addView(maker, LayoutParams(WRAP, WRAP).apply { marginStart = activity.dp(12) })
            addView(mark, LayoutParams(WRAP, WRAP).apply { marginStart = activity.dp(16) })
            name.isDuplicateParentStateEnabled = true
            name.setTextColor(style.pressColors(colors.text))
        }

        /** Setting a background resets padding, so it is remembered and put back. */
        private fun paddingValues() = intArrayOf(paddingLeft, paddingTop, paddingRight, paddingBottom)

        fun bind(app: AppEntry, enterTarget: Boolean, letter: Char?) {
            gutter.text = letter?.toString() ?: ""
            name.text = app.label
            maker.text = app.maker
            maker.visibility = if (app.label in shared) View.VISIBLE else View.GONE
            mark.visibility = if (enterTarget) View.VISIBLE else View.GONE
            // The result the Go key will open sits on its own tile.
            val plain = paddingValues()
            background = InsetDrawable(
                style.pressable(if (enterTarget) colors.surface else colors.background, activity.dp(20).toFloat()),
                style.edge, activity.dp(2), style.edge, activity.dp(2),
            )
            setPadding(plain[0], plain[1], plain[2], plain[3])
            icon.visibility = if (icons) View.VISIBLE else View.GONE
            if (icons) {
                activity.bindIcon(icon, app, activity.dp(26))
            } else {
                icon.tag = null
                icon.setImageDrawable(null)
            }
        }
    }

    private companion object {
        const val SEARCH_SHORTCUTS = 3
    }
}
