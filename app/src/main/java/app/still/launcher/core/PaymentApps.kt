package app.still.launcher.core

/**
 * Banking and payment apps, which stay open during a block: money does not wait for a timer.
 * Android has no category for them, so they are told by a list, by what they declare and by
 * their name.
 */
object PaymentApps {
    private val KNOWN = setOf(
        // India: payment apps and banks.
        "com.google.android.apps.nbu.paisa.user", "net.one97.paytm", "com.phonepe.app", "in.org.npci.upiapp",
        "com.dreamplug.androidapp", "com.mobikwik_new", "com.freecharge.android", "money.jupiter", "com.epifi.paisa",
        "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus", "com.sbi.upi", "com.snapwork.hdfc",
        "com.csam.icici.bank.imobile", "com.axis.mobile", "com.msf.kbank.mobile", "com.bankofbaroda.mconnect",
        "com.canarabank.mobility", "com.idfcfirstbank.optimus", "com.rblbank.mobank", "com.Version1",
        // Elsewhere.
        "com.google.android.apps.walletnfcrel", "com.samsung.android.spay", "com.paypal.android.p2pmobile",
        "com.venmo", "com.squareup.cash", "com.transferwise.android", "com.revolut.revolut",
    )

    /** Shops and chat apps also take payment links; that does not make them banking apps. */
    private val NAME = Regex("bank|upi|wallet|paisa|money|(?<![a-z])pay|pay(?![a-z])")

    /** "Bank" of something other than money. */
    private val NOT_MONEY = Regex("power ?bank|question ?bank|blood ?bank|food ?bank|piggy|bank(?:ing)? ?exam")

    /**
     * @param paymentLinks the app opens `upi://pay` links
     * @param cardService the app can stand in for a payment card over NFC
     */
    fun matches(
        packageName: String,
        label: String,
        paymentLinks: Boolean,
        cardService: Boolean,
        game: Boolean,
    ): Boolean {
        if (packageName in KNOWN || cardService) return true
        if (game) return false
        val text = "$packageName $label".lowercase()
        if (NOT_MONEY.containsMatchIn(text)) return false
        return "bank" in text || (paymentLinks && NAME.containsMatchIn(text))
    }
}
