package com.lockout.app.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony

/**
 * Immutable allowlist of apps that LockOut must NEVER lock:
 * phone/dialer, SMS/messages, WhatsApp, payment apps, launcher, emergency dialer, and LockOut itself.
 */
object NeverLockAllowlist {
    private val staticPackages = setOf(
        // LockOut itself
        "com.lockout.app",
        "com.lockout.app.debug",
        // Phone / Dialer, In-Call & Emergency
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        // System Settings (never lock the whole Settings app)
        "com.android.settings",
        "com.samsung.android.settings",
        // Messages
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        // WhatsApp
        "com.whatsapp",
        "com.whatsapp.w4b",
        // Payment / UPI / Banking essentials
        "com.google.android.apps.nbu.paisa.user", // Google Pay (India)
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.samsung.android.spay",               // Samsung Wallet / Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",                     // BHIM
        "com.dreamplug.androidapp"                // CRED
    )

    private val strictPaymentPackages = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.google.android.apps.walletnfcrel",
        "com.samsung.android.spay",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.paypal.android.p2pmobile"
    )

    fun isNeverLock(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName) return true
        if (packageName in staticPackages || packageName in strictPaymentPackages) return true

        // Default SMS app
        val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        if (packageName == defaultSms) return true

        // Default home launcher
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeResolve = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        if (homeResolve?.activityInfo?.packageName == packageName) return true

        return false
    }
}
