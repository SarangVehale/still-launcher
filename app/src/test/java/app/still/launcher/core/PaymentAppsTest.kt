package app.still.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentAppsTest {
    private fun check(name: String, label: String, links: Boolean = false, card: Boolean = false, game: Boolean = false) =
        PaymentApps.matches(name, label, links, card, game)

    @Test fun listedAndDeclaredAppsCount() {
        assertTrue(check("com.google.android.apps.nbu.paisa.user", "GPay"))
        assertTrue(check("com.snapwork.hdfc", "HDFC Mobile"))
        assertTrue(check("org.example.cards", "Cards", card = true))
    }

    @Test fun namesCount() {
        assertTrue(check("com.example.mobile", "Union Bank"))
        assertTrue(check("com.examplebank.app", "Example"))
        assertTrue(check("com.acme.pay", "Acme Pay", links = true))
        assertTrue(check("com.acme.wallet", "Acme", links = true))
    }

    @Test fun shopsChatsAndLookalikesDoNot() {
        assertFalse(check("com.whatsapp", "WhatsApp", links = true))
        assertFalse(check("in.amazon.mShop.android.shopping", "Amazon", links = true))
        assertFalse(check("com.application.zomato", "Zomato", links = true))
        assertFalse(check("com.google.android.youtube", "YouTube"))
        assertFalse(check("com.example.study", "Question Bank"))
        assertFalse(check("com.example.game", "Bank Heist", game = true))
        assertFalse(check("com.example.player", "Player"))
    }
}
