package app.still.launcher.core

/**
 * Android's "Default apps" screens, where another home app can be chosen. They belong to the
 * permission controller, whose other screens stay open during a block so that an allowed app can
 * ask for a permission.
 */
object DefaultApps {
    fun matches(packageName: String, activity: String) =
        packageName.endsWith(".permissioncontroller") &&
            // Android 10 kept the same screens under the package installer's class names.
            activity.substringAfter(".role.ui.", "").startsWith("DefaultApp")
}
