package com.aiohub.psm.vpn.ui

import com.aiohub.psm.vpn.data.ServerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Country-code normalization (TH flag fix, 2026-12-10) — JVM unit
 * tests, no Android runtime.
 *
 * The backend sends country "THAI" for the Thailand free server.
 * flagEmoji() only renders exactly-2-letter codes, so the row flag
 * was blank, and feedServerSubtitle() showed the stray
 * "THAI • SHADOWSOCKS" line (it only hides when the display name
 * already contains the country). Normalizing the code in getServers()
 * fixes both.
 */
class CountryCodeTest {

    @Test
    fun `THAI normalizes to TH`() {
        assertEquals("TH", normalizeCountryCode("THAI"))
    }

    @Test
    fun `SG stays SG`() {
        assertEquals("SG", normalizeCountryCode("SG"))
    }

    @Test
    fun `lowercase thai normalizes to TH`() {
        assertEquals("TH", normalizeCountryCode("thai"))
    }

    @Test
    fun `unknown country is left untouched`() {
        assertEquals("XX", normalizeCountryCode("XX"))
        assertEquals("", normalizeCountryCode(""))
    }

    @Test
    fun `THAI flag renders after normalization`() {
        assertEquals("", flagEmoji("THAI"))
        assertTrue(flagEmoji(normalizeCountryCode("THAI")).isNotEmpty())
    }

    @Test
    fun `no subtitle once normalized`() {
        val raw = ServerInfo(name = "Thailand SS Tempo", country = "THAI", protocol = "ss")
        // The bug, documented: raw "THAI" shows the stray subtitle.
        assertEquals("THAI • SHADOWSOCKS", feedServerSubtitle(raw))
        // After normalization the display already says TH + Shadowsocks.
        val fixed = raw.copy(country = normalizeCountryCode(raw.country))
        assertNull(feedServerSubtitle(fixed))
    }
}
