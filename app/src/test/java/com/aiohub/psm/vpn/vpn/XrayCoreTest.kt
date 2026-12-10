package com.aiohub.psm.vpn.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64 as JavaBase64

/**
 * Xray-core swap tests (v1.5.0-xray-test, 2026-12-10) — JVM unit
 * tests, no Android runtime. All links below are SYNTHETIC
 * (example.com + made-up UUID/keys); no real feed link is used.
 *
 * Covers: VLESS Reality parse + config, xhttp/httpupgrade parse +
 * config (VLESS + VMess), uTLS fingerprint emission + whitelist
 * drop, xtls-rprx-vision mux omission, stats-line parsing incl.
 * the reset semantics of queryAllOutboundTrafficStats(), and the
 * refusal locks (Hysteria2, TUIC, WireGuard, VLESS security=none,
 * Reality without a public key / on a wrong transport).
 */
class XrayCoreTest {

    // 43 base64url chars = a 32-byte key, the shape a real ?pbk= has.
    private val fakePbk = "A".repeat(43)
    private val fakeUuid = "11111111-2222-3333-4444-555555555555"

    private fun realityLink(
        extra: String = "",
        type: String = "tcp",
        pbk: String? = fakePbk
    ): String {
        val pbkParam = if (pbk == null) "" else "&pbk=$pbk"
        return "vless://$fakeUuid@example.com:443" +
            "?security=reality$pbkParam&sid=abcdef01&sni=example.com&fp=chrome&type=$type$extra" +
            "#SG%202%20Vless"
    }

    private fun vmessLink(json: String): String {
        val b64 = JavaBase64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
        return "vmess://$b64"
    }

    // ---- Reality ----------------------------------------------------

    @Test
    fun `reality link parses with pbk sid sni fp`() {
        val parsed = ServerLinkParser.parse(realityLink())
        assertNotNull(parsed)
        val vless = parsed as ParsedServer.Vless
        assertEquals("reality", vless.security)
        assertEquals("tcp", vless.network)
        assertEquals(fakePbk, vless.publicKey)
        assertEquals("abcdef01", vless.shortId)
        assertEquals("example.com", vless.sni)
        assertEquals("chrome", vless.fingerprint)
        assertEquals("/", vless.spiderX)
    }

    @Test
    fun `reality config carries realitySettings`() {
        val parsed = ServerLinkParser.parse(realityLink()) as ParsedServer.Vless
        val config = V2RayConfigBuilder.build(parsed, emptyList())
        assertTrue(config.contains("\"security\":\"reality\""))
        assertTrue(config.contains("\"realitySettings\""))
        assertTrue(config.contains("\"show\":false"))
        assertTrue(config.contains("\"fingerprint\":\"chrome\""))
        assertTrue(config.contains("\"serverName\":\"example.com\""))
        assertTrue(config.contains("\"publicKey\":\"$fakePbk\""))
        assertTrue(config.contains("\"shortId\":\"abcdef01\""))
        assertTrue(config.contains("\"spiderX\":\"/\""))
        // Reality replaces TLS — no tlsSettings block at all.
        assertFalse(config.contains("\"tlsSettings\""))
    }

    @Test
    fun `reality without public key is refused`() {
        val link = realityLink(pbk = null)
        assertNull(ServerLinkParser.parse(link))
        assertTrue(ServerLinkParser.isUnsupportedProtocol(link))
    }

    @Test
    fun `reality over ws is refused`() {
        val link = realityLink(type = "ws")
        assertNull(ServerLinkParser.parse(link))
        assertTrue(ServerLinkParser.isUnsupportedProtocol(link))
    }

    @Test
    fun `reality over xhttp is accepted`() {
        val parsed = ServerLinkParser.parse(realityLink(type = "xhttp"))
        assertNotNull(parsed)
        assertEquals("xhttp", (parsed as ParsedServer.Vless).network)
    }

    @Test
    fun `reality with unknown fp drops fingerprint`() {
        val link = realityLink(extra = "").replace("fp=chrome", "fp=notareal")
        val parsed = ServerLinkParser.parse(link) as ParsedServer.Vless
        val config = V2RayConfigBuilder.build(parsed, emptyList())
        assertTrue(config.contains("\"realitySettings\""))
        assertFalse(config.contains("\"fingerprint\""))
    }

    @Test
    fun `reality with hellogolang fp drops fingerprint`() {
        // hellogolang is a known TLS fingerprint but REALITYConfig
        // rejects it outright — the builder must drop it.
        val link = realityLink().replace("fp=chrome", "fp=hellogolang")
        val parsed = ServerLinkParser.parse(link) as ParsedServer.Vless
        val config = V2RayConfigBuilder.build(parsed, emptyList())
        assertFalse(config.contains("\"fingerprint\""))
    }

    // ---- xhttp / httpupgrade ----------------------------------------

    @Test
    fun `vless xhttp parses and builds xhttpSettings`() {
        val link = "vless://$fakeUuid@example.com:443" +
            "?security=tls&sni=example.com&type=xhttp&host=example.com&path=%2Fx#Test"
        val parsed = ServerLinkParser.parse(link)
        assertNotNull(parsed)
        val vless = parsed as ParsedServer.Vless
        assertEquals("xhttp", vless.network)
        val config = V2RayConfigBuilder.build(vless, emptyList())
        assertTrue(config.contains("\"network\":\"xhttp\""))
        assertTrue(config.contains("\"xhttpSettings\""))
        assertTrue(config.contains("\"mode\":\"auto\""))
        assertTrue(config.contains("\"path\":\"/x\""))
        assertTrue(config.contains("\"host\":\"example.com\""))
    }

    @Test
    fun `vless httpupgrade parses and builds httpupgradeSettings`() {
        val link = "vless://$fakeUuid@example.com:443" +
            "?security=tls&sni=example.com&type=httpupgrade&host=example.com&path=%2Fup#Test"
        val parsed = ServerLinkParser.parse(link)
        assertNotNull(parsed)
        assertEquals("httpupgrade", (parsed as ParsedServer.Vless).network)
        val config = V2RayConfigBuilder.build(parsed as ParsedServer.Vless, emptyList())
        assertTrue(config.contains("\"network\":\"httpupgrade\""))
        assertTrue(config.contains("\"httpupgradeSettings\""))
        assertTrue(config.contains("\"path\":\"/up\""))
    }

    @Test
    fun `vmess xhttp parses and builds xhttpSettings`() {
        val json = """{"v":"2","ps":"Test","add":"example.com","port":443,"id":"$fakeUuid","aid":0,"net":"xhttp","type":"none","host":"example.com","path":"/x","tls":"tls","fp":"firefox"}"""
        val parsed = ServerLinkParser.parse(vmessLink(json))
        assertNotNull(parsed)
        val vmess = parsed as ParsedServer.Vmess
        assertEquals("xhttp", vmess.network)
        assertEquals("firefox", vmess.fingerprint)
        val config = V2RayConfigBuilder.build(vmess, emptyList())
        assertTrue(config.contains("\"network\":\"xhttp\""))
        assertTrue(config.contains("\"xhttpSettings\""))
    }

    @Test
    fun `vmess httpupgrade parses`() {
        val json = """{"v":"2","ps":"Test","add":"example.com","port":443,"id":"$fakeUuid","aid":0,"net":"httpupgrade","type":"none","host":"example.com","path":"/up","tls":"tls"}"""
        val parsed = ServerLinkParser.parse(vmessLink(json))
        assertNotNull(parsed)
        assertEquals("httpupgrade", (parsed as ParsedServer.Vmess).network)
        val config = V2RayConfigBuilder.build(parsed as ParsedServer.Vmess, emptyList())
        assertTrue(config.contains("\"httpupgradeSettings\""))
    }

    // ---- uTLS fingerprint -------------------------------------------

    @Test
    fun `known tls fingerprint is emitted`() {
        val link = "vless://$fakeUuid@example.com:443?security=tls&sni=example.com&fp=chrome&type=tcp#Test"
        val parsed = ServerLinkParser.parse(link) as ParsedServer.Vless
        val config = V2RayConfigBuilder.build(parsed, emptyList())
        assertTrue(config.contains("\"fingerprint\":\"chrome\""))
    }

    @Test
    fun `unknown tls fingerprint is dropped`() {
        val link = "vless://$fakeUuid@example.com:443?security=tls&sni=example.com&fp=bogus&type=tcp#Test"
        val parsed = ServerLinkParser.parse(link) as ParsedServer.Vless
        val config = V2RayConfigBuilder.build(parsed, emptyList())
        assertFalse(config.contains("\"fingerprint\""))
    }

    @Test
    fun `hellogolang tls fingerprint is emitted`() {
        // Valid for TLS (OtherFingerprints), only Reality rejects it.
        val link = "vless://$fakeUuid@example.com:443?security=tls&sni=example.com&fp=hellogolang&type=tcp#Test"
        val parsed = ServerLinkParser.parse(link) as ParsedServer.Vless
        val config = V2RayConfigBuilder.build(parsed, emptyList())
        assertTrue(config.contains("\"fingerprint\":\"hellogolang\""))
    }

    @Test
    fun `validFingerprint whitelist`() {
        assertEquals("chrome", V2RayConfigBuilder.validFingerprint("chrome"))
        assertEquals("chrome", V2RayConfigBuilder.validFingerprint("Chrome"))
        assertEquals("hellochrome_131", V2RayConfigBuilder.validFingerprint("hellochrome_131"))
        assertEquals("randomized", V2RayConfigBuilder.validFingerprint("randomized"))
        assertNull(V2RayConfigBuilder.validFingerprint("bogus"))
        assertNull(V2RayConfigBuilder.validFingerprint("random"))
        assertNull(V2RayConfigBuilder.validFingerprint("unsafe"))
        assertNull(V2RayConfigBuilder.validFingerprint(""))
        // hellogolang is fine for TLS but not for Reality.
        assertEquals("hellogolang", V2RayConfigBuilder.validFingerprint("hellogolang"))
        assertNull(V2RayConfigBuilder.validFingerprint("hellogolang", forReality = true))
    }

    // ---- vision / mux -----------------------------------------------

    @Test
    fun `vision flow omits mux, plain vless keeps mux`() {
        val vision = "vless://$fakeUuid@example.com:443?security=tls&sni=example.com&flow=xtls-rprx-vision&type=tcp#Test"
        val plain = "vless://$fakeUuid@example.com:443?security=tls&sni=example.com&type=tcp#Test"
        val visionConfig = V2RayConfigBuilder.build(
            ServerLinkParser.parse(vision) as ParsedServer.Vless, emptyList()
        )
        val plainConfig = V2RayConfigBuilder.build(
            ServerLinkParser.parse(plain) as ParsedServer.Vless, emptyList()
        )
        assertFalse(visionConfig.contains("\"mux\""))
        assertTrue(visionConfig.contains("\"flow\":\"xtls-rprx-vision\""))
        assertTrue(plainConfig.contains("\"mux\""))
    }

    @Test
    fun `plain vless tls ws still works`() {
        val link = "vless://$fakeUuid@example.com:443?security=tls&sni=example.com&type=ws&host=example.com&path=%2Fws#Test"
        val parsed = ServerLinkParser.parse(link)
        assertNotNull(parsed)
        val config = V2RayConfigBuilder.build(parsed as ParsedServer.Vless, emptyList())
        assertTrue(config.contains("\"network\":\"ws\""))
        assertTrue(config.contains("\"wsSettings\""))
        assertTrue(config.contains("\"tlsSettings\""))
    }

    // ---- refusal locks ----------------------------------------------

    @Test
    fun `hysteria2 is refused`() {
        val hy2 = "hysteria2://password@example.com:443/?sni=example.com&alpn=h3#Test"
        val hy2short = "hy2://password@example.com:443/?sni=example.com#Test"
        assertNull(ServerLinkParser.parse(hy2))
        assertTrue(ServerLinkParser.isUnsupportedProtocol(hy2))
        assertNull(ServerLinkParser.parse(hy2short))
        assertTrue(ServerLinkParser.isUnsupportedProtocol(hy2short))
    }

    @Test
    fun `tuic and wireguard are refused`() {
        assertTrue(ServerLinkParser.isUnsupportedProtocol("tuic://uuid@example.com:443"))
        assertTrue(ServerLinkParser.isUnsupportedProtocol("wireguard://key@example.com:51820"))
        assertTrue(ServerLinkParser.isUnsupportedProtocol("wg://key@example.com:51820"))
        assertNull(ServerLinkParser.parse("tuic://uuid@example.com:443"))
    }

    @Test
    fun `vless security none is refused`() {
        val link = "vless://$fakeUuid@example.com:443?security=none&type=tcp#Test"
        assertNull(ServerLinkParser.parse(link))
        assertTrue(ServerLinkParser.isUnsupportedProtocol(link))
    }

    // ---- stats (queryAllOutboundTrafficStats) -----------------------

    @Test
    fun `stats line parses proxy deltas`() {
        val (up, down) = LibV2RayCore.parseStatsLine("proxy,uplink,12345;proxy,downlink,67890;")
        assertEquals(12345L, up)
        assertEquals(67890L, down)
    }

    @Test
    fun `stats line ignores other tags and malformed entries`() {
        val line = "direct,uplink,999;proxy,uplink,100;garbage;proxy,downlink,abc;" +
            "proxy,uplink,0;proxy,downlink,50;"
        val (up, down) = LibV2RayCore.parseStatsLine(line)
        assertEquals(100L, up)
        assertEquals(50L, down)
    }

    @Test
    fun `empty stats line is zero`() {
        assertEquals(0L to 0L, LibV2RayCore.parseStatsLine(""))
        assertEquals(0L to 0L, LibV2RayCore.parseStatsLine(null))
    }

    @Test
    fun `stats deltas accumulate across reset reads`() {
        // The core RESETS its counters on every read, so each line
        // is a delta since the last read — the totals are the sum.
        val first = LibV2RayCore.parseStatsLine("proxy,uplink,100;proxy,downlink,200;")
        val second = LibV2RayCore.parseStatsLine("proxy,uplink,50;proxy,downlink,25;")
        assertEquals(150L, first.first + second.first)
        assertEquals(225L, first.second + second.second)
    }
}
