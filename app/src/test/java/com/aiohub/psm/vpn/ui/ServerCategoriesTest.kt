package com.aiohub.psm.vpn.ui

import com.aiohub.psm.vpn.data.ServerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Category matcher tests (v1.4.2, trimmed v1.4.7) — JVM unit tests,
 * no Android runtime.
 *
 * Fixture: the live Backend server list fetched 2026-12-09 from
 * GET /v1/servers AFTER the KP servers were removed (Atom 5 +
 * Starlink 2 + All Sim 7 gone) — NAMES + free/locked flags ONLY.
 * No server link appears in this file, in any log, or in any test
 * output: links are never needed to test a name/flag matcher, and
 * must never be stored. If the Backend renames servers or
 * adds/removes some, the counts below change with it — update the
 * fixture from a fresh fetch instead of forcing the old numbers.
 * The ATOM / Starlink / All Sim matcher tests were removed in
 * v1.4.7 with those tabs.
 */
class ServerCategoriesTest {

    // ---- Fixture: live feed names, 2026-12-09 ----------------------
    // (name, free, locked) — nothing else.
    private fun s(name: String, free: Boolean, locked: Boolean) =
        ServerInfo(name = name, free = free, locked = locked)

    private val feed = listOf(
        s("AIO HUB PSM — US VMess Tempo", true, false),
        s("AIO HUB PSM — Singapore SS Tempo **", true, false),
        s("AIO HUB PSM — Thailand SS Tempo", true, false),
        s("AIO HUB PSM — SG 1 Shadowsocks", false, true),
        s("AIO HUB PSM — SG 1 VMess WS", false, true),
        s("AIO HUB PSM — SG 2 Vless", false, true),
        s("AIO HUB PSM — TH Shadowsocks 1", false, true),
        s("AIO HUB PSM — TH VMess WS 1", false, true),
        s("AIO HUB PSM — US Shadowsocks 1", false, true),
        s("AIO HUB PSM — US Trojan 1", false, true),
        s("AIO HUB PSM — SG 2 Trojan", false, true),
        s("AIO HUB PSM — VIP1-🇸🇬-AIO_HUB_PSM", false, true),
        s("AIO HUB PSM — VIP2-🇸🇬", false, true),
        s("AIO HUB PSM — VIP-3 🇸🇬", false, true),
        s("AIO HUB PSM — VIP-4 🇸🇬", false, true)
    )

    private fun count(category: ServerCategory) =
        feed.filterByCategory(category).size

    @Test fun allShowsEverything() {
        assertEquals(15, count(ServerCategory.ALL))
    }

    @Test fun freeShowsOnlyFreeServers() {
        assertEquals(3, count(ServerCategory.FREE))
        assertTrue(feed.filterByCategory(ServerCategory.FREE).all { it.free })
    }

    @Test fun premiumShowsLockedAndNonFreeServers() {
        assertEquals(12, count(ServerCategory.PREMIUM))
        assertTrue(
            feed.filterByCategory(ServerCategory.PREMIUM)
                .all { !it.free || it.locked }
        )
    }

    @Test fun cleanedNameDropsBrandBeforeMatching() {
        assertEquals(
            "SG 1 Shadowsocks",
            cleanServerName("AIO HUB PSM — SG 1 Shadowsocks")
        )
        assertEquals(
            "US VMess Tempo",
            cleanServerName("AIO HUB PSM — US VMess Tempo")
        )
        assertEquals(
            "Singapore SS Tempo",
            cleanServerName("AIO HUB PSM — Singapore SS Tempo **")
        )
    }

    @Test fun premiumIncludesLockedEvenWhenFree() {
        // The OR in the Premium rule: a locked server is premium
        // even if it is also flagged free.
        val lockedFree = s("Locked Free Server", true, true)
        assertTrue(ServerCategory.PREMIUM.matches(lockedFree))
    }

    @Test fun freeExcludesLockedPremiumServers() {
        val premium = s("AIO HUB PSM — SG 1 Shadowsocks", false, true)
        assertTrue(!ServerCategory.FREE.matches(premium))
        assertTrue(ServerCategory.PREMIUM.matches(premium))
    }
}
