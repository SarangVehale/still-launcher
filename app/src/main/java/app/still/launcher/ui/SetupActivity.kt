package app.still.launcher.ui

import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import app.still.launcher.R
import app.still.launcher.str

/** Shown on first run, and from Settings: each thing Still can use, and a button to allow it. */
class SetupActivity : BaseActivity() {
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = style.column().apply { setPadding(style.edge, style.margin, style.edge, style.margin) }
        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            addView(column, MATCH, WRAP)
        }, 0, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        build()
    }

    override fun onBack() = done()

    private fun done() {
        prefs.setupDone = true
        prefs.setupResume = false
        finish()
    }

    private fun build() {
        column.removeAllViews()
        column.addView(style.text(str(R.string.set_up_still), Type.TITLE).apply {
            typeface = style.strong
            setPadding(style.inner, dp(24), style.inner, 0)
        })
        column.addView(style.text(
            str(R.string.still_lists_your_installed_apps_so),
            Type.BODY, style.colors.muted,
        ).apply {
            setPadding(style.inner, dp(8), style.inner, dp(8))
        })
        group(str(R.string.to_begin), Access.HOME, Access.USAGE)
        group(str(R.string.if_you_like), Access.CALENDAR, Access.NOTIFICATIONS, Access.DO_NOT_DISTURB, Access.ALARMS)

        // Android 13 is where restricted settings began.
        if (Build.VERSION.SDK_INT >= 33) {
            column.addView(style.text(
                str(R.string.if_android_says_a_setting_is),
                Type.LABEL, style.colors.muted,
            ).apply {
                setLineSpacing(0f, 1.35f)
                setPadding(style.inner, dp(14), style.inner, dp(14))
                isFocusable = true
                setOnClickListener { open(Access.appInfo(this@SetupActivity)) }
            })
        }
        column.addView(style.text(str(R.string.privacy_policy), Type.LABEL, style.colors.accent).apply {
            setPadding(style.inner, 0, style.inner, dp(14))
            isFocusable = true
            setOnClickListener { openPrivacyPolicy() }
        })
        // Pushes the button to the foot of a tall screen.
        column.addView(style.gap(0), LinearLayout.LayoutParams(MATCH, 0, 1f))
        val ready = Access.HOME.granted(this)
        column.addView(style.pill(if (ready) str(R.string.done) else str(R.string.skip_for_now), filled = ready) { done() }, MATCH, WRAP)
    }

    private fun group(title: String, vararg steps: Access) {
        column.addView(style.label(title).apply { setPadding(style.inner, dp(18), style.inner, dp(8)) })
        for (step in steps.filter { it.offered }) {
            column.addView(tile(step), LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(6) })
        }
    }

    private fun tile(step: Access) = LinearLayout(this).apply {
        val granted = step.granted(this@SetupActivity)
        gravity = Gravity.CENTER_VERTICAL
        background = style.pressable(style.colors.surface)
        setPadding(style.inner, dp(14), dp(14), dp(14))
        addView(style.column().apply {
            addView(style.text(step.title, Type.BODY).apply { typeface = style.strong })
            addView(style.text(step.why, Type.LABEL, style.colors.muted).apply {
                setLineSpacing(0f, 1.25f)
                setPadding(0, dp(4), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(12) })
        addView(style.text(if (granted) "✓" else str(R.string.allow), Type.BODY,
            if (granted) style.colors.accent else style.colors.onAccent,
        ).apply {
            gravity = Gravity.CENTER
            typeface = style.strong
            if (!granted) background = style.card(style.colors.accent, dp(18).toFloat())
        }, dp(72), dp(36))
        contentDescription = str(if (granted) R.string.step_allowed else R.string.step_allow, step.title)
        isFocusable = true
        setOnClickListener {
            if (step == Access.HOME && !granted) prefs.setupResume = true
            step.request(this@SetupActivity)
        }
    }
}
