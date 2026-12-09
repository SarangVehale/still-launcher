package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DistractingAppsTest {
    private val youtube = AppKey.of("com.google.android.youtube", "Home", 0)
    private val whatsapp = AppKey.of("com.whatsapp", "Home", 0)

    @Test
    fun socialAppsAreLeftOutAndMessagingIsNot() {
        assertTrue(DistractingApps.leftOut(youtube, emptyList(), emptyList()))
        assertFalse(DistractingApps.leftOut(whatsapp, emptyList(), emptyList()))
    }

    @Test
    fun yourChoiceWins() {
        assertTrue(DistractingApps.leftOut(whatsapp, listOf(whatsapp), emptyList()))
        assertFalse(DistractingApps.leftOut(youtube, emptyList(), listOf(youtube)))
    }
}
