package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicAppsTest {
    @Test
    fun musicPlayersAreTickedAndAudiobooksOnlyOffered() {
        for (player in listOf("com.spotify.music", "com.aspiro.tidal", "com.qobuz.music")) {
            assertTrue(MusicApps.player(player))
        }
        assertTrue(MusicApps.offered("com.audible.application", declaredAudio = false))
        assertFalse(MusicApps.player("com.audible.application"))
    }

    @Test
    fun youTubeIsNeverOffered() {
        assertFalse(MusicApps.offered("com.google.android.youtube", declaredAudio = true))
        assertFalse(MusicApps.offered("org.example.notes", declaredAudio = false))
    }
}
