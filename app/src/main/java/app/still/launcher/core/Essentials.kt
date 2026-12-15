package app.still.launcher.core

/** The everyday apps that nobody wastes time in, so they are allowed from the start. */
object Essentials {
    val CALCULATORS = listOf(
        "com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator",
        "com.miui.calculator", "com.oneplus.calculator", "com.motorola.calculator", "com.coloros.calculator",
        "com.huawei.calculator", "com.nothing.calculator",
    )
    val MAIL = listOf("com.google.android.gm", "com.microsoft.office.outlook", "com.google.android.gm.lite")
    val MAPS = listOf("com.google.android.apps.maps")

    /**
     * The packages to allow: [clock] and the [calculator] or [mail] app that Android names for
     * its own category, then every known calculator, both mail apps and maps that are [installed].
     */
    fun names(clock: String?, calculator: String?, mail: String?, installed: Set<String>): List<String> {
        val wanted = buildList {
            add(clock)
            add(calculator)
            addAll(CALCULATORS.filter { it in installed }.take(1))
            addAll(MAIL.filter { it in installed })
            add(mail)
            addAll(MAPS)
        }
        // "android" is the chooser, which names no app of its own.
        return wanted.filterNotNull().filter { it in installed }.distinct()
    }
}
