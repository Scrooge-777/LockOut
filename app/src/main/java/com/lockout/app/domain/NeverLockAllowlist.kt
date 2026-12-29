package com.lockout.app.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

/**
 * Immutable allowlist of apps that LockOut must NEVER lock across ALL Android phones:
 * phone/dialer, emergency dialer, SMS/messages, WhatsApp, payment/UPI apps,
 * default launcher, Settings app, and LockOut itself.
 */
object NeverLockAllowlist {
    private val staticPackages = setOf(
        // LockOut itself
        "com.lockout.app",
        "com.lockout.app.debug",
        // Phone / Dialer, In-Call & Emergency across AOSP, Google, Samsung, ColorOS/OnePlus, Xiaomi, Vivo, Huawei
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.oplus.dialer",
        "com.coloros.dialer",
        "com.oneplus.dialer",
        "com.android.contacts",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        // System Settings (never lock the whole Settings app across any OEM)
        "com.android.settings",
        "com.samsung.android.settings",
        "com.coloros.settings",
        "com.oplus.settings",
        "com.miui.settings",
        // Launchers across OEMs (alongside dynamic HOME resolver)
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.miui.home",
        "com.mi.android.globallauncher",
        "com.oppo.launcher",
        "com.realme.launcher",
        "net.oneplus.launcher",
        "com.oneplus.launcher",
        "com.bbk.launcher2",
        "com.vivo.launcher",
        "com.huawei.android.launcher",
        "com.hihonor.android.launcher",
        "com.motorola.launcher3",
        "com.nothing.launcher",
        "com.asus.launcher",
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

    @Volatile
    private var cachedDynamicAllowlist: Set<String> = emptySet()
    @Volatile
    private var cachedAtMs: Long = 0L

    fun isNeverLock(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName) return true
        if (packageName in staticPackages || packageName in strictPaymentPackages) return true

        val now = android.os.SystemClock.elapsedRealtime()
        if (now - cachedAtMs > 5 * 60_000L || cachedDynamicAllowlist.isEmpty()) {
            val dynamic = mutableSetOf<String>()
            runCatching { Telephony.Sms.getDefaultSmsPackage(context)?.let { dynamic.add(it) } }
            runCatching {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                tm?.defaultDialerPackage?.let { dynamic.add(it) }
            }
            val pm = context.packageManager
            listOf(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                Intent(Intent.ACTION_DIAL),
                Intent("com.android.phone.EmergencyDialer.DIAL"),
                Intent(Settings.ACTION_SETTINGS)
            ).forEach { intent ->
                runCatching {
                    pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                        ?.activityInfo?.packageName?.let { dynamic.add(it) }
                }
            }
            cachedDynamicAllowlist = dynamic
            cachedAtMs = now
        }
        return packageName in cachedDynamicAllowlist
    }
}
