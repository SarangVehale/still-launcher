package app.still.launcher.ui

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import app.still.launcher.R
import app.still.launcher.core.Friction
import app.still.launcher.str

/**
 * The only menu and dialog in the app: a full layer with options near the thumb.
 * It replaces system dialogs, which would bring their own colours and shapes.
 */
class Sheet(private val style: Style, private val host: FrameLayout, private val behind: View) {
    class Option(
        val title: String,
        val selected: Boolean = false,
        /** Null means the ordinary text colour. */
        val color: Int? = null,
        val small: Boolean = false,
        val action: () -> Unit,
    )

    private var view: View? = null
    /** Told when the sheet is closed without its action, however that happens. */
    private var onClose: (() -> Unit)? = null
    private var hidden: List<View> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val colors get() = style.colors

    val isShowing get() = view != null

    fun show(title: String, options: List<Option>, message: String? = null, searchable: Boolean = false) {
        dismiss()
        build(title, message) { column ->
            val buttons = ArrayList<Pair<View, String>>()
            // A long list of apps can be searched.
            if (searchable && options.size > SEARCHABLE) {
                column.addView(searchField(str(R.string.search)) { query ->
                    for ((button, words) in buttons) button.isVisible(words.contains(query, ignoreCase = true))
                }, spaced())
            }
            // An app's own actions and the launcher's smaller ones sit on separate tiles.
            var group: LinearLayout? = null
            for ((index, option) in options.withIndex()) {
                if (group == null || option.small != options[index - 1].small) {
                    group = style.column().also {
                        style.tile(it, vertical = 8)
                        column.addView(it, spaced())
                    }
                }
                val text = if (option.selected) style.withPoint(option.title) else option.title
                val button = style.button(text, if (option.small) Type.BODY else Type.APP, option.color ?: colors.text) {
                    dismiss()
                    option.action()
                }.apply { isSelected = option.selected }
                buttons.add(button to option.title)
                group.addView(button, MATCH, WRAP)
            }
            column.addView(style.pill(if (options.isEmpty()) str(R.string.close) else str(R.string.cancel)) { dismiss() }, spaced())
        }
    }

    /** A sheet with its own content, closed by [fill]'s controls or by the [close] pill. */
    fun custom(title: String, message: String?, close: String = str(R.string.cancel), fill: (LinearLayout) -> Unit) {
        dismiss()
        build(title, message) { column ->
            fill(column)
            column.addView(style.pill(close) { dismiss() }, spaced())
        }
    }

    /** A yes/no step. With [delaySeconds] above zero, "yes" unlocks only after a pause. */
    fun confirm(title: String, message: String, yes: String, no: String, delaySeconds: Int = 0, onYes: () -> Unit) {
        dismiss()
        build(title, message) { column ->
            var remaining = delaySeconds
            val confirm = style.pill(yes, filled = true) {
                dismiss()
                onYes()
            }
            val tick = object : Runnable {
                override fun run() {
                    val waiting = remaining > 0
                    confirm.isEnabled = !waiting
                    confirm.alpha = if (waiting) 0.45f else 1f
                    confirm.text = if (waiting) str(R.string.yes_in_seconds, yes, remaining) else yes
                    if (waiting) {
                        remaining--
                        handler.postDelayed(this, 1000)
                    }
                }
            }
            tick.run()
            column.addView(style.pill(no) { dismiss() }, spaced())
            column.addView(confirm, spaced())
        }
    }

    /**
     * The step before an app that leads you astray: a wait, and optionally a line on what
     * you are opening it for. "Open" unlocks when both are done.
     */
    fun gate(
        title: String,
        message: String,
        delaySeconds: Int,
        askWhy: Boolean,
        onLeave: (() -> Unit)? = null,
        onOpen: (reason: String) -> Unit,
    ) {
        dismiss()
        onClose = onLeave
        build(title, message) { column ->
            var remaining = delaySeconds
            val open = style.pill(str(R.string.open), filled = true) {}
            var field: android.widget.EditText? = null
            fun reason() = field?.text?.toString().orEmpty()
            val ready = { remaining <= 0 && (field == null || Friction.valid(reason())) }
            val refresh = {
                val ok = ready()
                open.isEnabled = ok
                open.alpha = if (ok) 1f else 0.45f
                open.text = when {
                    remaining > 0 -> str(R.string.open_in_seconds, remaining)
                    else -> str(R.string.open)
                }
            }
            if (askWhy) {
                field = android.widget.EditText(style.context).apply {
                    style.apply(this, Type.APP, colors.text)
                    hint = str(R.string.what_for)
                    setHintTextColor(colors.muted)
                    isSingleLine = true
                    filters = arrayOf(android.text.InputFilter.LengthFilter(Friction.MAX_REASON))
                    // What you came for is your business: the keyboard is asked not to learn from it.
                    imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE or
                        android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    background = style.card(colors.surface)
                    setPadding(style.inner, style.context.dp(16), style.inner, style.context.dp(16))
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun afterTextChanged(s: android.text.Editable?) = refresh()
                        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    })
                }
                column.addView(field, MATCH, WRAP)
            }
            open.setOnClickListener {
                if (!ready()) return@setOnClickListener
                val text = Friction.clean(reason())
                field?.let { f ->
                    style.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        .hideSoftInputFromWindow(f.windowToken, 0)
                }
                onClose = null
                dismiss()
                onOpen(text)
            }
            val tick = object : Runnable {
                override fun run() {
                    refresh()
                    if (remaining > 0) {
                        remaining--
                        handler.postDelayed(this, 1000)
                    }
                }
            }
            tick.run()
            column.addView(style.pill(str(R.string.not_now)) {
                field?.let { f ->
                    style.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        .hideSoftInputFromWindow(f.windowToken, 0)
                }
                dismiss()
            }, spaced())
            column.addView(open, spaced())
            field?.requestFocus()
            field?.post {
                style.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    .showSoftInput(field, 0)
            }
        }
    }

    /** A field that reports what is typed into it, to narrow a list. */
    fun searchField(hint: String, onQuery: (String) -> Unit) = searchField(style, hint, onQuery)

    private fun spaced() = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = style.context.dp(10) }

    private fun build(title: String, message: String?, fill: (LinearLayout) -> Unit) {
        val column = style.column().apply {
            gravity = Gravity.BOTTOM
            setPadding(style.edge, style.margin, style.edge, style.edge)
        }
        column.addView(style.label(title).apply { setPadding(style.inner, 0, style.inner, 0) })
        if (message != null) {
            column.addView(style.text(message, Type.BODY, colors.muted).apply {
                setLineSpacing(0f, 1.25f)
                setPadding(style.inner, style.context.dp(14), style.inner, style.context.dp(6))
            })
        }
        column.addView(style.gap(6))
        fill(column)

        val layer = ScrollView(style.context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(colors.background)
            isClickable = true
            addView(column, MATCH, MATCH)
            setOnClickListener { dismiss() }
            accessibilityPaneTitle(this, title)
        }
        column.setOnClickListener { dismiss() }
        column.isFocusable = false
        // Nothing is drawn or readable underneath an opaque sheet.
        hidden = (0 until host.childCount).map(host::getChildAt).filter { it.visibility == View.VISIBLE }
        hidden.forEach { it.visibility = View.INVISIBLE }
        host.addView(layer, MATCH, MATCH)
        view = layer
    }

    private fun accessibilityPaneTitle(layer: View, title: String) {
        if (android.os.Build.VERSION.SDK_INT >= 28) layer.accessibilityPaneTitle = title
    }

    fun dismiss(): Boolean {
        val showing = view ?: return false
        handler.removeCallbacksAndMessages(null)
        showing.findFocus()?.let {
            style.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(it.windowToken, 0)
        }
        host.removeView(showing)
        hidden.forEach { it.visibility = View.VISIBLE }
        hidden = emptyList()
        view = null
        behind.requestLayout()
        onClose?.also { onClose = null }?.invoke()
        return true
    }
}

private const val SEARCHABLE = 8

fun View.isVisible(visible: Boolean) {
    visibility = if (visible) View.VISIBLE else View.GONE
}

fun searchField(style: Style, hint: String, onQuery: (String) -> Unit): android.widget.EditText =
    android.widget.EditText(style.context).apply {
        style.apply(this, Type.APP, style.colors.text)
        this.hint = hint
        setHintTextColor(style.colors.muted)
        isSingleLine = true
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        background = style.card(style.colors.surface)
        setPadding(style.inner, style.context.dp(14), style.inner, style.context.dp(14))
        addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = onQuery(s?.toString().orEmpty().trim())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }
