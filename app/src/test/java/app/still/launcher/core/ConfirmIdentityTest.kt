package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmIdentityTest {
    @Test
    fun onlyTheConfirmationScreensOfSettings() {
        val settings = "com.android.settings"
        assertTrue(ConfirmIdentity.matches(settings, "$settings.password.ConfirmDeviceCredentialActivity"))
        assertTrue(ConfirmIdentity.matches(settings, "$settings.password.ConfirmLockPin\$InternalActivity"))
        assertFalse(ConfirmIdentity.matches(settings, "$settings.password.ChooseLockGeneric"))
        assertFalse(ConfirmIdentity.matches(settings, "$settings.Settings"))
        assertFalse(ConfirmIdentity.matches("com.example", "$settings.password.ConfirmDeviceCredentialActivity"))
    }
}
