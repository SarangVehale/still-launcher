package app.still.launcher.core

/** Which apps play music or audiobooks, and so stay open during a block when music is on. */
object MusicApps {
    /** Players that do not declare themselves as audio apps. */
    private val KNOWN = setOf(
        "com.google.android.apps.youtube.music", "com.spotify.music", "com.apple.android.music",
        "com.amazon.mp3", "com.audible.application", "com.audiobookshelf.app", "com.jio.media.jiobeats",
        "com.bsbportal.music", "com.gaana",
    )

    /** YouTube is a video app first, whatever it calls itself. */
    private val NEVER = setOf("com.google.android.youtube")

    fun matches(packageName: String, declaredAudio: Boolean) =
        packageName !in NEVER && (declaredAudio || packageName in KNOWN)
}
