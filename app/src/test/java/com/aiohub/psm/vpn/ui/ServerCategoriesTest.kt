package com.aiohub.psm.vpn.ui

import com.aiohub.psm.vpn.data.ServerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Category matcher tests (v1.4.2) — JVM unit tests, no Android runtime.
 *
 * Fixture: the live Backend server list fetched 2026-12-09 from
 * GET /v1/servers — NAMES + free/locked flags ONLY. No server link
 * appears in this file, in any log, or in any test output: links
 * are never needed to test a name/flag matcher, and must never be
 * stored. If the Backend renames servers or adds/removes some, the
 * counts below change with it — update the fixture from a fresh
 * fetch instead of forcing the old numbers.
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
        s("AIO HUB PSM — VIP-4 🇸🇬", false, true),
        s("AIO HUB PSM — Starlink-Ruijie Old Server 1", true, false),
        s("AIO HUB PSM — All Sim All Wifi Server 1", false, true),
        s("AIO HUB PSM — Atom 500mb Server 1", true, false),
        s("AIO HUB PSM — Atom 500mb Server 2", true, false),
        s("AIO HUB PSM — Starlink-Tplink 1 Server 1", true, false),
        s("AIO HUB PSM — All Sim All Wifi Server 2", false, true),
        s("AIO HUB PSM — All Sim All Wifi Server 3", false, true),
        s("AIO HUB PSM — All Sim All Wifi Server 4", false, true),
        s("AIO HUB PSM — All Sim All Wifi Server 5", false, true),
        s("AIO HUB PSM — All Sim All Wifi Server 6", false, true),
        s("AIO HUB PSM — Atom 500mb Server 3", true, false),
        s("AIO HUB PSM — Atom 500mb Server 4", true, false),
        s("AIO HUB PSM — Atom 500mb Server 5", true, false),
        s("AIO HUB PSM — All Sim All Wifi Server 7", false, true)
    )

    private fun count(category: ServerCategory) =
        feed.filterByCategory(category).size

    @Test fun allShowsEverything() {
        assertEquals(29, count(ServerCategory.ALL))
    }

    @Test fun freeShowsOnlyFreeServers() {
        assertEquals(10, count(ServerCategory.FREE))
        assertTrue(feed.filterByCategory(ServerCategory.FREE).all { it.free })
    }

    @Test fun premiumShowsLockedAndNonFreeServers() {
        assertEquals(19, count(ServerCategory.PREMIUM))
        assertTrue(
            feed.filterByCategory(ServerCategory.PREMIUM)
                .all { !it.free || it.locked }
        )
    }

    @Test fun atomMatchesCleanedName() {
        assertEquals(5, count(ServerCategory.ATOM))
        assertTrue(
            feed.filterByCategory(ServerCategory.ATOM)
                .all { cleanServerName(it.name).contains("atom", ignoreCase = true) }
        )
    }

    @Test fun starlinkMatchesCleanedName() {
        assertEquals(2, count(ServerCategory.STARLINK))
    }

    @Test fun allSimMatchesCleanedName() {
        assertEquals(7, count(ServerCategory.ALL_SIM))
    }

    @Test fun tabsOverlapByDesign() {
        // An Atom server is in both Free and ATOM; a locked All Sim
        // server is in both Premium and All Sim.
        val atom = s("AIO HUB PSM — Atom 500mb Server 1", true, false)
        assertTrue(ServerCategory.FREE.matches(atom))
        assertTrue(ServerCategory.ATOM.matches(atom))
        val allSim = s("AIO HUB PSM — All Sim All Wifi Server 1", false, true)
        assertTrue(ServerCategory.PREMIUM.matches(allSim))
        assertTrue(ServerCategory.ALL_SIM.matches(allSim))
    }

    @Test fun cleanedNameDropsBrandBeforeMatching() {
        assertEquals(
            "Atom 500mb Server 1",
            cleanServerName("AIO HUB PSM — Atom 500mb Server 1")
        )
        assertEquals(
            "Starlink-Ruijie Old Server 1",
            cleanServerName("AIO HUB PSM — Starlink-Ruijie Old Server 1")
        )
        assertEquals(
            "All Sim All Wifi Server 1",
            cleanServerName("AIO HUB PSM — All Sim All Wifi Server 1")
        )
    }

    @Test fun nameMatchingIsCaseInsensitive() {
        val mixed = s("aToM 500mb Server 9", true, false)
        assertTrue(ServerCategory.ATOM.matches(mixed))
        val upper = s("STARLINK Test", true, false)
        assertTrue(ServerCategory.STARLINK.matches(upper))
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
