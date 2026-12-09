package app.still.launcher.ui

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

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
    private var hidden: List<View> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val colors get() = style.colors

    val isShowing get() = view != null

    fun show(title: String, options: List<Option>, message: String? = null) {
        dismiss()
        build(title, message) { column ->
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
                group.addView(style.button(text, if (option.small) Type.BODY else Type.APP, option.color ?: colors.text) {
                    dismiss()
                    option.action()
                }.apply { isSelected = option.selected }, MATCH, WRAP)
            }
            column.addView(style.pill(if (options.isEmpty()) "Close" else "Cancel") { dismiss() }, spaced())
        }
    }

    /** A sheet with its own content, closed by [fill]'s controls or by the [close] pill. */
    fun custom(title: String, message: String?, close: String = "Cancel", fill: (LinearLayout) -> Unit) {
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
                    confirm.text = if (waiting) "$yes in $remaining" else yes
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
        layer.alpha = 0f
        layer.animate().alpha(1f).setDuration(120).start()
    }

    private fun accessibilityPaneTitle(layer: View, title: String) {
        if (android.os.Build.VERSION.SDK_INT >= 28) layer.accessibilityPaneTitle = title
    }

    fun dismiss(): Boolean {
        val showing = view ?: return false
        handler.removeCallbacksAndMessages(null)
        host.removeView(showing)
        hidden.forEach { it.visibility = View.VISIBLE }
        hidden = emptyList()
        view = null
        behind.requestLayout()
        return true
    }
}
