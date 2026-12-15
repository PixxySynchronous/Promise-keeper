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

    /** Every installed app that can pay a UPI link, plus known UPI and bank apps and the ones the user marked. */
    fun packages(context: Context): Set<String> =
        (installedUpiApps(context).map { it.first } + KNOWN - NOT_PAYMENT_FIRST + marked(context)).toSet() - unmarked(context)

    /** Apps the user added ("my bank app wasn't found") or removed ("this one works fine next to Promise Keeper"). */
    private const val KEY_MARKED = "payment_apps_marked"
    private const val KEY_UNMARKED = "payment_apps_unmarked"
    private fun marked(context: Context): Set<String> = prefs(context).getStringSet(KEY_MARKED, emptySet())!!
    private fun unmarked(context: Context): Set<String> = prefs(context).getStringSet(KEY_UNMARKED, emptySet())!!

    fun setPayment(context: Context, packageName: String, payment: Boolean) {
        val add = if (payment) KEY_MARKED else KEY_UNMARKED
        val remove = if (payment) KEY_UNMARKED else KEY_MARKED
        prefs(context).edit()
            .putStringSet(add, prefs(context).getStringSet(add, emptySet())!! + packageName)
            .putStringSet(remove, prefs(context).getStringSet(remove, emptySet())!! - packageName)
            .apply()
        WhatsappAccessibilityService.refreshWatchedApps()
    }

    data class App(val packageName: String, val name: String, val payment: Boolean)

    /** Every app with a launcher icon, payment apps first, for the "Payment apps" list in Settings. */
    fun launchableApps(context: Context): List<App> {
        val manager = context.packageManager
        val payments = packages(context)
        return manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(manager).toString() }
            .filter { it.first != context.packageName && it.first !in WHATSAPP }
            .distinctBy { it.first }
            .map { App(it.first, it.second, it.first in payments) }
            .sortedWith(compareBy({ !it.payment }, { it.name.lowercase() }))
    }

    /** Names of the installed apps Promise Keeper switches off for, for Settings. */
    fun installedPaymentNames(context: Context): List<String> = launchableApps(context).filter { it.payment }.map { it.name }

    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")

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
