package com.aiohub.psm.vpn.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.aiohub.psm.vpn.util.AppLog
import com.aiohub.psm.vpn.util.MemorySharedPreferences

/**
 * Hidden built-in bootstrap server (v1.4.0) — the free US VMess
 * server from the shop's server feed, used ONLY as a bootstrap
 * tunnel so a subscription reload can run over a working
 * connection when the direct network cannot reach the sub URL.
 *
 * INVISIBILITY RULES (do not weaken them):
 * - It is NEVER added to any server list: not to [ServerRepository]'s
 *   feed list, not to [CustomServerStore]'s custom servers, and never
 *   to the selected-server preference. The Servers screen builds its
 *   list only from those two sources, so it cannot leak into the UI.
 * - It is NEVER logged: no log call in this file ever prints the
 *   link, and callers must not log it either.
 * - The link NEVER lives in the APK: there is no embedded copy,
 *   no obfuscated blob, and no feed URL in the app at all. The
 *   ONLY source is the Backend's /v1/servers response (pinned
 *   HTTPS; free servers' links are sent to every device), via
 *   [syncFromServers]. Any secret shipped inside an APK is
 *   extractable — obfuscation of any strength cannot fix that —
 *   so the app simply ships no secret. At rest the link lives in
 *   EncryptedSharedPreferences; when the device Keystore cannot
 *   provide encryption it is held in memory only, never written
 *   to plaintext prefs.
 * - The [ServerInfo.name] is deliberately ordinary ("US"): the
 *   foreground notification shows the connected server's name
 *   (AioVpnService), so the name must look like any other server and
 *   must never say "bootstrap" or anything hidden.
 * - The [ServerInfo] is free=false / locked=false, like a custom
 *   server: the shop's free-server 2-hour/day limit does not apply
 *   to it, and it is never premium-gated, so VpnManager can always
 *   start it.
 *
 * SELF-HEAL: after a server-list refresh (or a successful reload),
 * the ViewModel syncs the stored copy from the fresh Backend list;
 * when the feed carries a newer free-US link, the stored copy is
 * refreshed — still encrypted, still hidden, still never logged.
 * On a first-ever launch the stored copy is empty until the first
 * /v1/servers fetch; until then the bootstrap is simply skipped
 * and the reload fetches directly (the existing fallback).
 */
class BootstrapServerStore(context: Context) {

    private val prefs: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            context,
            "aiohub_bootstrap",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        // Fail CLOSED: a broken Keystore must never downgrade the
        // bootstrap link to plaintext prefs. Memory-only — the link
        // is re-synced from the Backend on the next server refresh.
        AppLog.e("Bootstrap", "encrypted prefs unavailable, using memory-only storage", e)
        MemorySharedPreferences()
    }

    /**
     * The live bootstrap link: the encrypted stored copy, or null
     * when nothing has been synced from the Backend yet.
     */
    fun getLink(): String? =
        prefs.getString(KEY_LINK, null)?.takeIf { it.isNotBlank() }

    /** Persist a (newer) bootstrap link, encrypted. Never log it. */
    fun saveLink(link: String) {
        prefs.edit().putString(KEY_LINK, link).apply()
    }

    /**
     * Sync the stored bootstrap link from a Backend server list
     * (the /v1/servers response the app already fetches, pinned).
     * Takes the entry named [FEED_ENTRY_NAME], falling back to the
     * first free US vmess entry when the feed renames it. Returns
     * true when the stored copy changed. Never logs the link.
     */
    fun syncFromServers(servers: List<ServerInfo>): Boolean {
        var fallback: String? = null
        for (s in servers) {
            if (s.country != "US" || s.protocol != "vmess" || !s.free) continue
            val link = s.link.trim()
            if (link.isBlank()) continue
            if (s.name == FEED_ENTRY_NAME) return saveIfDifferent(link)
            if (fallback == null) fallback = link
        }
        return fallback?.let { saveIfDifferent(it) } ?: false
    }

    private fun saveIfDifferent(link: String): Boolean {
        if (prefs.getString(KEY_LINK, null) == link) return false
        saveLink(link)
        AppLog.d("Bootstrap", "stored bootstrap server refreshed from backend list")
        return true
    }

    /**
     * The [ServerInfo] the connect path uses. It is built fresh for
     * each connect and held in memory only — never saved to any
     * list, never selected.
     */
    fun toServerInfo(link: String): ServerInfo = ServerInfo(
        name = BOOTSTRAP_NAME,
        country = "US",
        protocol = "vmess",
        free = false,
        locked = false,
        link = link
    )

    companion object {
        private const val KEY_LINK = "bootstrap_link"

        /** Display name of the bootstrap tunnel (see the class doc — keep it ordinary). */
        const val BOOTSTRAP_NAME = "US"

        /** Name of the feed entry used as the bootstrap server. */
        private const val FEED_ENTRY_NAME = "US VMess Tempo"
    }
}
