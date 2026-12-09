package com.aiohub.psm.vpn.ui

import com.aiohub.psm.vpn.R
import com.aiohub.psm.vpn.data.ServerInfo

// =====================================================================
// Server-screen category tabs (v1.4.2) — PURE matcher, no Android
// runtime needed, so it is unit-testable on the JVM.
//
// The tabs overlap by design: an Atom server is in both Free and
// ATOM, a locked All Sim server is in both Premium and All Sim.
// Name matching always runs on the CLEANED display name
// (cleanServerName: brand / flag emoji / "**" junk stripped), never
// on the raw feed name — so "AIO HUB PSM — Atom 500mb Server 1"
// matches ATOM as "Atom 500mb Server 1".
//
// The matcher works on the app-side model only: ServerInfo for the
// Backend feed, CustomServer.toServerInfo() for the user's own keys
// and subscription servers (free=false / locked=false there, so a
// custom server shows under Premium and under a name tab, never
// under Free — the same rule as every other server).
//
// The hidden bootstrap server (BootstrapServerStore) is NEVER in
// any list this matcher sees: it is built fresh for the hidden
// connect path only and is never added to the feed list or the
// custom-server store, so no tab can ever show it.
// =====================================================================

/** One tab of the Servers screen. The order is the on-screen order. */
enum class ServerCategory(val labelRes: Int) {
    ALL(R.string.tab_all),
    FREE(R.string.tab_free),
    PREMIUM(R.string.tab_premium),
    ATOM(R.string.tab_atom),
    STARLINK(R.string.tab_starlink),
    ALL_SIM(R.string.tab_allsim);

    /**
     * True when [server] belongs under this tab.
     *
     * - ALL: everything.
     * - FREE: free == true.
     * - PREMIUM: free == false OR locked == true (a locked free
     *   server is premium too — the lock is what the user sees).
     * - ATOM / STARLINK / ALL_SIM: the cleaned display name
     *   contains the word, case-insensitive.
     */
    fun matches(server: ServerInfo): Boolean {
        return when (this) {
            ALL -> true
            FREE -> server.free
            PREMIUM -> !server.free || server.locked
            ATOM -> cleanServerName(server.name).contains("atom", ignoreCase = true)
            STARLINK -> cleanServerName(server.name).contains("starlink", ignoreCase = true)
            ALL_SIM -> cleanServerName(server.name).contains("all sim", ignoreCase = true)
        }
    }
}

/** Keep only the servers that belong under [category]. */
fun List<ServerInfo>.filterByCategory(category: ServerCategory): List<ServerInfo> =
    filter { category.matches(it) }
