package com.satyam.whatsappbot

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Payment and bank apps that may refuse to run next to an accessibility service. When one opens, Promise Keeper
 * switches itself off. Only the fact that the app opened is used; nothing on its screen is read.
 */
object PaymentApps {
    private const val KEY_ON = "off_for_payment_apps"
    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun isOn(context: Context) = prefs(context).getBoolean(KEY_ON, true)

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply()
        WhatsappAccessibilityService.refreshWatchedApps()
    }

    /** Every installed app that can pay a UPI link, plus known UPI and bank apps. */
    fun packages(context: Context): Set<String> = (installedUpiApps(context).map { it.first } + KNOWN).toSet() - NOT_PAYMENT_FIRST

    /** Names of the installed UPI apps, for Settings. */
    fun installedNames(context: Context): List<String> =
        installedUpiApps(context).filter { it.first !in NOT_PAYMENT_FIRST }.map { it.second }.distinct().sorted()

    private fun installedUpiApps(context: Context): List<Pair<String, String>> {
        val manager = context.packageManager
        return manager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")), 0)
            .map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(manager).toString() }
    }

    // They can pay by UPI, but people mostly open them for something else.
    private val NOT_PAYMENT_FIRST = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "in.amazon.mShop.android.shopping", "com.flipkart.android", "com.myntra.android",
        "in.swiggy.android", "com.application.zomato", "com.jio.myjio", "com.myairtelapp", "com.truecaller"
    )

    private val KNOWN = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.dreamplug.androidapp", // CRED
        "com.mobikwik_new",
        "com.freecharge.android",
        "com.sbi.upi", "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.axis.mobile",
        "com.msf.kbank.mobile",
        "com.bankofbaroda.mconnect",
        "com.idfcfirstbank.optimus"
    )
}
