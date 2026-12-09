package com.aiohub.psm.vpn

import android.app.Application
import android.content.Intent
import android.util.Log
import com.aiohub.psm.vpn.util.AppLog
import java.io.File

/**
 * AIO HUB PSM — Application entry point.
 *
 * Nothing sensitive is initialised here: no server list, no token,
 * no redeem code. The app only ever talks to the AIO HUB PSM Backend
 * (see ApiConfig.BASE_URL) and fetches the server list from it.
 *
 * A crash handler is installed first thing: if the app dies at startup
 * the user gets a readable crash screen (CrashActivity, own process)
 * instead of a silent close, and the trace is saved to a file.
 */
class AioHubApp : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        AppLog.init(this)
        // (v1.4.9) Connect-crash fix — MUST run before any core use:
        // copy geoip.dat + geosite.dat from APK assets into filesDir
        // (the V2Ray core reads them from there on every Connect; a
        // fresh install has an empty filesDir and the missing files
        // used to kill the process — bugreport 2026-12-09, proven).
        com.aiohub.psm.vpn.vpn.GeoAssets.ensure(this)
        // (v1.4.9) Belt-and-braces: register the JVM with gomobile so
        // the APK-asset fallback would work even if a geo file were
        // ever missing again. go.Seq.setContext is the registration
        // the library expects; nobody ever called it before.
        try {
            go.Seq.setContext(this)
        } catch (t: Throwable) {
            AppLog.e("AioHubApp", "go.Seq.setContext failed", t)
        }
        // Notification channel for the in-app update "tap to install"
        // fallback (v1.1.2). Created here so it exists before any
        // download completes; the receiver creates it lazily too.
        com.aiohub.psm.vpn.data.UpdateDownloadReceiver.createChannel(this)
        // Premium-expiry reminder channel (v1.2.0).
        com.aiohub.psm.vpn.data.PremiumReminder.createChannel(this)
        // Data-usage counters (v1.2.0): load today's persisted totals.
        com.aiohub.psm.vpn.vpn.VpnManager.initUsage(this)
        AppLog.d("AioHubApp", "AIO HUB PSM started")
    }

    private fun installCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val trace = try {
                Log.getStackTraceString(throwable)
            } catch (_: Exception) {
                throwable.toString()
            }
            // Save the trace where the user can find and share it —
            // app-private storage only. It used to ALSO go to public
            // Downloads, where any app with storage access could
            // read it (and stack traces can carry hostnames/URLs).
            try {
                val dir = getExternalFilesDir(null) ?: filesDir
                File(dir, "aiohub-crash.txt").writeText(trace)
            } catch (_: Exception) {
            }
            // Show the crash on screen (separate process — survives).
            try {
                val intent = Intent(this, CrashActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                    putExtra(CrashActivity.EXTRA_CRASH, trace)
                }
                startActivity(intent)
            } catch (_: Exception) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
