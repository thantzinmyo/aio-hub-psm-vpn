package com.aiohub.psm.vpn.ui

import com.aiohub.psm.vpn.R
import com.aiohub.psm.vpn.data.ServerInfo

// =====================================================================
// Server-screen category tabs (v1.4.2) — PURE matcher, no Android
// runtime needed, so it is unit-testable on the JVM.
//
// The tabs are All / Free / Premium only (v1.4.7): the ATOM /
// Starlink / All Sim tabs were removed when those servers left the
// feed (they showed 0). Name matching always runs on the CLEANED
// display name (cleanServerName: brand / flag emoji / "**" junk
// stripped), never on the raw feed name.
//
// The matcher works on the app-side model only: ServerInfo for the
// Backend feed, CustomServer.toServerInfo() for the user's own keys
// and subscription servers (free=false / locked=false there, so a
// custom server shows under Premium, never under Free — the same
// rule as every other server).
// =====================================================================

/** One tab of the Servers screen. The order is the on-screen order. */
enum class ServerCategory(val labelRes: Int) {
    ALL(R.string.tab_all),
    FREE(R.string.tab_free),
    PREMIUM(R.string.tab_premium);

    /**
     * True when [server] belongs under this tab.
     *
     * - ALL: everything.
     * - FREE: free == true.
     * - PREMIUM: free == false OR locked == true (a locked free
     *   server is premium too — the lock is what the user sees).
     */
    fun matches(server: ServerInfo): Boolean {
        return when (this) {
            ALL -> true
            FREE -> server.free
            PREMIUM -> !server.free || server.locked
        }
    }
}

/** Keep only the servers that belong under [category]. */
fun List<ServerInfo>.filterByCategory(category: ServerCategory): List<ServerInfo> =
    filter { category.matches(it) }
