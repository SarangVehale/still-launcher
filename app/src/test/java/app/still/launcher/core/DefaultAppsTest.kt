package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultAppsTest {
    @Test fun theScreensThatChangeTheHomeAppAreShut() {
        for (screen in listOf("DefaultAppActivity", "DefaultAppListActivity")) {
            val activity = "com.android.permissioncontroller.role.ui.$screen"
            assertTrue(DefaultApps.matches("com.android.permissioncontroller", activity))
            assertTrue(DefaultApps.matches("com.google.android.permissioncontroller", activity))
        }
    }

    @Test fun andTheirNamesOnAndroid10() {
        val activity = "com.android.packageinstaller.role.ui.DefaultAppActivity"
        assertTrue(DefaultApps.matches("com.google.android.permissioncontroller", activity))
    }

    @Test fun permissionQuestionsStayOpen() {
        val ask = "com.android.permissioncontroller.permission.ui.GrantPermissionsActivity"
        assertFalse(DefaultApps.matches("com.android.permissioncontroller", ask))
        assertFalse(DefaultApps.matches("com.example", "com.android.permissioncontroller.role.ui.DefaultAppActivity"))
    }
}
