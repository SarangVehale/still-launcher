package app.still.launcher.core

/** Which apps the music switch can keep open during a block, and which it does before any are picked. */
object MusicApps {
    /** Music players. These are ticked to start with. */
    private val PLAYERS = setOf(
        "com.google.android.apps.youtube.music", "com.spotify.music", "com.apple.android.music",
        "com.aspiro.tidal", "com.qobuz.music", "deezer.android.app", "com.amazon.mp3",
        "com.soundcloud.android", "com.jio.media.jiobeats", "com.bsbportal.music", "com.gaana",
        "com.pandora.android", "com.maxmpz.audioplayer", "in.krosbits.musicolet",
    )

    /** Audio apps that do not declare themselves as such; offered, but not ticked. */
    private val OTHER = setOf("com.audible.application", "com.audiobookshelf.app")

    /** YouTube is a video app first, whatever it calls itself. */
    private val NEVER = setOf("com.google.android.youtube")

    fun offered(packageName: String, declaredAudio: Boolean) =
        packageName !in NEVER && (declaredAudio || packageName in PLAYERS || packageName in OTHER)

    fun player(packageName: String) = packageName in PLAYERS
}
