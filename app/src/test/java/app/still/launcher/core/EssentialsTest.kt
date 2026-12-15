package app.still.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class EssentialsTest {
    @Test fun bothMailAppsAreKeptWhenBothAreInstalled() {
        val installed = setOf("com.google.android.gm", "com.microsoft.office.outlook", "com.google.android.calculator", "clock")
        val names = Essentials.names("clock", null, null, installed)
        assertEquals(listOf("clock", "com.google.android.calculator", "com.google.android.gm", "com.microsoft.office.outlook"), names)
    }

    @Test fun onlyWhatIsInstalledIsAllowed() {
        val names = Essentials.names("clock", "com.vendor.calc", "com.vendor.mail", setOf("clock", "com.vendor.calc"))
        assertEquals(listOf("clock", "com.vendor.calc"), names)
    }

    @Test fun nothingInstalledMeansNothingAllowed() {
        assertEquals(emptyList<String>(), Essentials.names(null, null, null, emptySet()))
    }

    @Test fun theSystemsOwnMailChoiceIsUsedWhenNoKnownAppIsThere() {
        val names = Essentials.names(null, null, "org.fastmail", setOf("org.fastmail"))
        assertEquals(listOf("org.fastmail"), names)
    }
}
