package app.still.launcher.core

/**
 * Social and video apps, which are left out of recent apps unless you say otherwise: going back
 * to one should take a decision, not a swipe. Messaging apps are not here.
 */
object DistractingApps {
    private val KNOWN = setOf(
        "com.google.android.youtube", "com.instagram.android", "com.instagram.barcelona",
        "com.facebook.katana", "com.facebook.lite", "com.twitter.android", "com.snapchat.android",
        "com.reddit.frontpage", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.pinterest",
        "com.tumblr", "com.linkedin.android", "tv.twitch.android.app", "org.joinmastodon.android",
        "xyz.blueskyweb.app", "in.mohalla.sharechat", "in.mohalla.video", "com.eterno.shortvideos",
    )

    /**
     * @param added keys you chose to leave out
     * @param kept keys of listed apps you chose to keep
     */
    fun leftOut(key: String, added: List<String>, kept: List<String>): Boolean =
        key !in kept && (key in added || AppKey.packageOf(key) in KNOWN)
}
