package app.still.launcher.core

/**
 * "Confirm it's you": the fingerprint or PIN screen that authenticator, payment and banking apps
 * borrow from Android Settings. It stays open during a block; the rest of Settings does not.
 */
object ConfirmIdentity {
    fun matches(packageName: String, activity: String) =
        packageName == "com.android.settings" && activity.startsWith("com.android.settings.password.Confirm")
}
