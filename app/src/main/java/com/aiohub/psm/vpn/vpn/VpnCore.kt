package com.aiohub.psm.vpn.vpn

import android.content.Context
import android.util.Base64
import java.io.File
import com.aiohub.psm.vpn.util.AppLog
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

// =====================================================================
// VPN core — Xray (v1.5.0-xray-test; V2Ray core replaced 2026-12-10).
//
// The core is libv2ray.aar v26.12.2, downloaded from
// https://github.com/2dust/AndroidLibXrayLite/releases/tag/v26.12.2
// (upstream SHA-256
// dbee918663f4f84d647de39858a0432af0d0f06de8df52145fe4c60e5fd2d9c2,
// 62,046,820 bytes — the file is stored SPLIT as
// app/libs/libv2ray.aar.part00/01/02, same as the old V2Ray AAR,
// because GitHub's Git Data API rejects a single 62 MB blob).
// Same AAR filename (libv2ray.aar) and same Java package (libv2ray)
// as before, so only this file changes. go.mod pins
// xtls/xray-core v1.260327.1-0.20261109052709-676eaf66f8f0, Go 1.27.
// Verified: its libgojni.so carries Xray-core module strings and
// the arm64 .so has realitySettings / xtls-rprx-vision / splithttp /
// xhttp / wireguard hits and ZERO hysteria2 / tuic hits.
//
// Java API (verified with javap against the AAR + the sources jar):
//   Libv2ray.initCoreEnv(String envPath, String xudpKey)
//   Libv2ray.newCoreController(CoreCallbackHandler)
//   Libv2ray.checkVersionX()
//   CoreController.startLoop(String configContent, int tunFd)
//   CoreController.stopLoop() / getIsRunning()
//   CoreController.queryAllOutboundTrafficStats() -> String
//   CoreCallbackHandler { long startup(); long shutdown();
//                         long onEmitStatus(long, String); }
// startLoop's int is a TUN file descriptor (Go sets env xray.tun.fd;
// Xray only reads it when a TUN inbound is configured). This app
// keeps the hev-socks5-tunnel and NEVER configures a TUN inbound,
// so -1 (clearly-invalid fd = no TUN) is passed. Do NOT wire
// Xray's TUN mode.
// queryStats(tag, name) does NOT exist in this AAR. Its
// replacement queryAllOutboundTrafficStats() returns one line
// "tag,direction,value;tag,direction,value;" AND RESETS the
// counters on read ("" when stats are not initialized). The
// uplinkBytes()/downlinkBytes() below therefore parse the
// "proxy,uplink,N" / "proxy,downlink,N" entries and ACCUMULATE the
// deltas into running totals (AtomicLong) — a naive "return the
// latest value" would under-report after every read. Totals reset
// on start()/stop() (usage is per session, as before).
//
// initCoreEnv(envPath, "") sets the asset/cert paths to envPath
// (the app's files dir); the core's file reader falls back to the
// APK's assets/ for geoip.dat / geosite.dat when they are not on
// disk — BUT that fallback needs a registered JVM, and this app
// never registered one, so on a fresh install (empty filesDir)
// the fallback hit Go log.Fatalf("asset: no current JVM") and the
// process exited(1) on every Connect (bugreport 2026-12-09, proven
// on the V2Ray core; the Xray core is built on the same gomobile
// bridge, so the same rule applies).
// FIX (v1.4.9, kept): GeoAssets.ensure() copies both .dat files
// from assets/ into filesDir at startup, BEFORE initCoreEnv, so the
// disk read always succeeds and the broken fallback is never
// reached. go.Seq.setContext() is also called once at startup
// (AioHubApp) as belt-and-braces, so the fallback would work even
// if a file were ever missing again. The .dat files in
// app/src/main/assets/ are the ones from THIS AAR (geoip.dat
// 16,676,025 B, geosite.dat 11,682,985 B — newer than the V2Ray
// AAR's), copied at swap time.
//
// The core runs a local SOCKS inbound on 127.0.0.1:10808 — the ONE
// unified SOCKS port (hev-socks5-tunnel, refreshIp and the API proxy
// selector all point here). Socket bypass: libv2ray has no
// per-socket protect() in this API — the app's own package is
// excluded from the VPN (addDisallowedApplication in AioVpnService),
// so the core's outbound sockets bypass the tunnel instead of
// looping through it. If a method name differs in another libv2ray
// version, adjust ONLY this file (VpnCore is the single touch-point).
//
// Config format: the v4 JSON format (serial.LoadJSONConfig) — the
// loader startLoop uses. Every outbound below was verified against
// the Xray-core source at the pinned commit 676eaf66f8f0
// (infra/conf/transport_internet.go, transport_security.go,
// transport_method.go, vless.go, xray.go, tls.go).
//
// SUPPORTED outbounds (this build):
//   VMess (tcp/ws/grpc/xhttp/httpupgrade, TLS + uTLS fingerprint),
//   VLESS (tcp/ws/grpc/xhttp/httpupgrade, TLS + alpn + xtls-rprx-vision
//   flow + REALITY security + uTLS fingerprint),
//   Trojan (TLS), Shadowsocks (any method),
//   SOCKS (v5, user/pass or none), HTTP (user/pass or none).
//
// NOT supported — the core genuinely cannot do these through its
// v4 JSON loader, so the links are refused at import (parse
// returns null, isUnsupportedProtocol() tells the UI why) and an
// already-saved server of one of these shows "unsupported" instead
// of crashing:
//   * Hysteria2 — REGRESSION vs v1.5.0: Xray-core has NO hysteria2
//     outbound at all ("hysteria2" appears only in one test file).
//     Only Hysteria v1 exists (proxy/hysteria + transport salamander
//     obfs — a different protocol, not Hy2). Every hy2:// /
//     hysteria2:// link is refused now.
//   * TUIC — zero hits in the whole Xray-core tree.
//   * WireGuard — the outbound EXISTS and, unlike V2Fly, the v4
//     loader HAS a wireguard builder (infra/conf/xray.go) — so it
//     is technically addable. NOT implemented: there is no standard
//     share-link format (wg:// is ad-hoc) and no feed server uses
//     it. Refused, do not invent a format.
//   * VLESS security=none — Xray's validateOutboundTransportSecurity
//     (infra/conf/xray.go) prohibits a VLESS outbound without TLS
//     or other encryption to any public host, so the whole config
//     build fails. Refused at import (a private-IP host would pass
//     the check, but no feed server is one).
//   * VLESS Reality on a non-tcp/xhttp/grpc transport (e.g. ws) —
//     REALITY only supports RAW, XHTTP and gRPC (transport_security.go
//     Build errors otherwise). Refused at import. Reality without a
//     public key (?pbk=) is likewise refused.
//   * Hysteria2 obfs=salamander — moot: all Hy2 is refused (above).
//   * uTLS fingerprint (?fp=) values the core does not know — the
//     v4 TLS config errors on an unknown "fingerprint", so only
//     values in the verified whitelist (see validFingerprint) are
//     emitted; anything else is dropped and the connection still
//     works (core default = Chrome).
//   * flow + security=none — covered by the VLESS security=none
//     refusal above (xtls-rprx-vision without TLS/Reality is a
//     contradictory config).
// =====================================================================


/** Parsed server config — never contains anything but one server's connection data. */
sealed class ParsedServer {
    data class Vmess(
        val address: String, val port: Int, val uuid: String, val alterId: Int,
        val network: String, val host: String, val path: String, val tls: String,
        /** uTLS fingerprint ("fp" in the VMess JSON, if present) — only
         * whitelisted values are emitted (see validFingerprint). */
        val fingerprint: String
    ) : ParsedServer()

    data class Shadowsocks(
        val address: String, val port: Int, val method: String, val password: String
    ) : ParsedServer()

    data class Trojan(
        val address: String, val port: Int, val password: String, val sni: String
    ) : ParsedServer()

    /**
     * VLESS (v1.3.0 — user-added keys / subscriptions; Xray core
     * v1.5.0-xray-test). Transports: "tcp" (plain or TLS), "ws",
     * "grpc", "xhttp" and "httpupgrade". security is "tls",
     * "reality" or "none" — but "none" is refused at import (Xray
     * prohibits a VLESS outbound without TLS/Reality to a public
     * host, so parseVless returns null for it).
     * Reality (?security=reality) carries publicKey (?pbk=),
     * shortId (?sid=) and spiderX (always "/" — the core default).
     * ?fp= (uTLS fingerprint) is emitted only when whitelisted
     * (see validFingerprint); an unknown value is dropped, never
     * invented.
     */
    data class Vless(
        val address: String, val port: Int, val uuid: String,
        val network: String,
        val security: String,
        val sni: String, val fingerprint: String, val alpn: List<String>,
        val host: String, val path: String,
        val serviceName: String, val authority: String, val flow: String,
        val publicKey: String, val shortId: String, val spiderX: String
    ) : ParsedServer()

    /**
     * SOCKS (v1.4.4 — V2Ray core). Link form:
     * `socks://<user>:<pass>@<host>:<port>#name` or
     * `socks5://<host>:<port>#name` (no auth). The core's SOCKS
     * outbound defaults to version 5; the builder emits "5"
     * explicitly.
     */
    data class Socks(
        val address: String, val port: Int,
        val username: String, val password: String
    ) : ParsedServer()

    /**
     * HTTP proxy (v1.4.4 — V2Ray core). Link form:
     * `http://<user>:<pass>@<host>:<port>#name` (or no auth).
     */
    data class Http(
        val address: String, val port: Int,
        val username: String, val password: String
    ) : ParsedServer()
}

// ---- Server link parser ---------------------------------------------

object ServerLinkParser {

    private fun decodeBase64Lenient(input: String): ByteArray? {
        var s = input.trim().replace(" ", "").replace("\n", "")
        // URL-safe alphabet -> standard alphabet, then pad.
        s = s.replace('-', '+').replace('_', '/')
        while (s.length % 4 != 0) s += "="
        return try {
            Base64.decode(s, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            AppLog.e("LinkParser", "bad base64")
            null
        }
    }

    private fun decodeBase64Text(input: String): String? =
        decodeBase64Lenient(input)?.let { String(it, Charsets.UTF_8) }

    fun parse(link: String): ParsedServer? {
        val raw = link.trim()
        return when {
            raw.startsWith("vless://") -> parseVless(raw.removePrefix("vless://"))
            raw.startsWith("vmess://") -> parseVmess(raw.removePrefix("vmess://"))
            raw.startsWith("ss://") -> parseSs(raw.removePrefix("ss://"))
            raw.startsWith("trojan://") || raw.startsWith("vtrojan://") ->
                parseTrojan(raw.substringAfter("://"))
            // hysteria2://, hy2:// — Xray-core has NO hysteria2
            // outbound (regression vs v1.5.0); refused, see
            // isUnsupportedProtocol.
            raw.startsWith("socks://") || raw.startsWith("socks5://") ->
                parseSocks(raw.substringAfter("://"))
            raw.startsWith("http://") -> parseHttp(raw.removePrefix("http://"))
            // tuic://, wireguard://, wg:// — refused (see
            // isUnsupportedProtocol).
            else -> null
        }
    }

    /**
     * True when the link names a protocol the Xray core genuinely
     * cannot do (as opposed to a malformed link): Hysteria2 (no hy2
     * outbound in Xray-core at all), TUIC, WireGuard, VLESS
     * security=none (Xray prohibits it to public hosts), VLESS
     * Reality on a non-tcp/xhttp/grpc transport or without a public
     * key. The UI uses this to show "unsupported" instead of
     * "invalid key".
     */
    fun isUnsupportedProtocol(link: String): Boolean {
        val raw = link.trim()
        return when {
            raw.startsWith("tuic://") ||
                raw.startsWith("wireguard://") || raw.startsWith("wg://") ||
                raw.startsWith("hysteria2://") || raw.startsWith("hy2://") -> true
            raw.startsWith("vless://") -> {
                try {
                    val uri = URI(raw)
                    val params = queryParams(uri)
                    val security = params["security"]?.lowercase().orEmpty()
                    when {
                        // Xray validateOutboundTransportSecurity:
                        // VLESS without TLS/Reality to a public host
                        // fails the whole config build.
                        security == "none" -> true
                        security == "reality" -> {
                            val type = params["type"]?.lowercase().orEmpty()
                            val networkOk = type.isBlank() || type == "tcp" ||
                                type == "xhttp" || type == "splithttp" || type == "grpc"
                            // Reality needs a public key, and only
                            // tcp/xhttp/grpc transports (REALITY only
                            // supports RAW, XHTTP and gRPC).
                            params["pbk"].isNullOrBlank() || !networkOk
                        }
                        else -> false
                    }
                } catch (_: Exception) { false }
            }
            else -> false
        }
    }

    /** Shared query parser for the URI-shaped links (trojan/vless-style). */
    private fun queryParams(uri: URI): Map<String, String> {
        val query = uri.rawQuery ?: return emptyMap()
        return query.split("&").mapNotNull {
            val kv = it.split("=", limit = 2)
            if (kv.size == 2) URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv[1], "UTF-8") else null
        }.toMap()
    }

    private fun parseSocks(rest: String): ParsedServer.Socks? {
        return try {
            val uri = URI("socks://" + rest)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 1080
            val userinfo = uri.userInfo ?: ""
            val colon = userinfo.indexOf(":")
            val username = if (colon >= 0) URLDecoder.decode(userinfo.substring(0, colon), "UTF-8") else userinfo
            val password = if (colon >= 0) URLDecoder.decode(userinfo.substring(colon + 1), "UTF-8") else ""
            ParsedServer.Socks(host, port, username, password)
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad socks link")
            null
        }
    }

    private fun parseHttp(rest: String): ParsedServer.Http? {
        return try {
            val uri = URI("http://" + rest)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 8080
            val userinfo = uri.userInfo ?: ""
            val colon = userinfo.indexOf(":")
            val username = if (colon >= 0) URLDecoder.decode(userinfo.substring(0, colon), "UTF-8") else userinfo
            val password = if (colon >= 0) URLDecoder.decode(userinfo.substring(colon + 1), "UTF-8") else ""
            ParsedServer.Http(host, port, username, password)
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad http link")
            null
        }
    }

    private fun parseVmess(b64: String): ParsedServer.Vmess? {
        return try {
            val json = JSONObject(decodeBase64Text(b64) ?: return null)
            // xhttp / httpupgrade ARE supported by the Xray core
            // (network "xhttp" -> splithttp, "httpupgrade") — the
            // v4 loader accepts both; the network clamp in
            // vmessOutbound passes them through.
            val net = json.optString("net", "tcp").ifBlank { "tcp" }.lowercase()
            ParsedServer.Vmess(
                address = json.optString("add"),
                port = json.optInt("port", 443),
                uuid = json.optString("id"),
                alterId = json.optInt("aid", 0),
                network = net,
                host = json.optString("host"),
                path = json.optString("path"),
                tls = json.optString("tls", "none").ifBlank { "none" },
                fingerprint = json.optString("fp")
            )
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad vmess link")
            null
        }
    }

    private fun parseSs(rest: String): ParsedServer.Shadowsocks? {
        return try {
            val noFragment = rest.substringBefore("#")
            val (userinfo, hostport) = if ("@" in noFragment) {
                val idx = noFragment.lastIndexOf("@")
                noFragment.substring(0, idx) to noFragment.substring(idx + 1)
            } else {
                // Whole thing is base64("method:password@host:port").
                val decoded = decodeBase64Text(noFragment) ?: return null
                val at = decoded.lastIndexOf("@")
                if (at < 0) return null
                decoded.substring(0, at) to decoded.substring(at + 1)
            }
            // userinfo may itself be base64("method:password").
            val clearUserinfo = decodeBase64Text(userinfo) ?: userinfo
            val colon = clearUserinfo.indexOf(":")
            if (colon < 0) return null
            val method = clearUserinfo.substring(0, colon)
            val password = clearUserinfo.substring(colon + 1)
            val host = hostport.substringBefore(":")
            // Some links carry a query string after the port
            // (e.g. "?plugin=..." on JP/SG servers). Strip it (and any
            // path) before parsing the port, otherwise toIntOrNull
            // fails and the whole server becomes unconnectable.
            // (FIXED in v1.0.9 — was the JP/SG SS connect bug.)
            val port = hostport.substringAfter(":", "0")
                .substringBefore("/").substringBefore("?").substringBefore("#")
                .toIntOrNull() ?: return null
            if (host.isBlank() || port == 0) return null
            ParsedServer.Shadowsocks(host, port, method, password)
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad ss link")
            null
        }
    }

    private fun parseTrojan(rest: String): ParsedServer.Trojan? {
        return try {
            val uri = URI("trojan://" + rest)
            val password = uri.userInfo ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val query = uri.rawQuery ?: ""
            val params = query.split("&").mapNotNull {
                val kv = it.split("=", limit = 2)
                if (kv.size == 2) URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv[1], "UTF-8") else null
            }.toMap()
            val sni = params["sni"]?.takeIf { it.isNotBlank() } ?: host
            ParsedServer.Trojan(host, port, password, sni)
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad trojan link")
            null
        }
    }

    private fun parseVless(rest: String): ParsedServer.Vless? {
        return try {
            val uri = URI("vless://" + rest)
            val uuid = uri.userInfo ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val query = uri.rawQuery ?: ""
            val params = query.split("&").mapNotNull {
                val kv = it.split("=", limit = 2)
                if (kv.size == 2) URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv[1], "UTF-8") else null
            }.toMap()
            // Reality (security=reality) IS supported by the Xray
            // core — but it needs a public key (?pbk=) and only runs
            // on tcp / xhttp / grpc (REALITY only supports RAW, XHTTP
            // and gRPC). Refuse the link when either is missing so
            // the user gets "unsupported" instead of a broken tunnel.
            val security = params["security"]?.lowercase().orEmpty()
            val type = params["type"]?.lowercase().orEmpty()
            if (security == "reality") {
                val networkOk = type.isBlank() || type == "tcp" ||
                    type == "xhttp" || type == "splithttp" || type == "grpc"
                if (params["pbk"].isNullOrBlank() || !networkOk) return null
            }
            // VLESS without TLS/Reality is prohibited by Xray to any
            // public host (validateOutboundTransportSecurity fails
            // the whole config build) — refuse at import.
            if (security == "none") return null
            val network = when (type) {
                "ws" -> "ws"
                "grpc" -> "grpc"
                "xhttp", "splithttp" -> "xhttp"
                "httpupgrade" -> "httpupgrade"
                else -> "tcp"
            }
            ParsedServer.Vless(
                address = host,
                port = port,
                uuid = uuid,
                network = network,
                security = if (security == "reality") "reality" else "tls",
                sni = params["sni"]?.takeIf { it.isNotBlank() } ?: host,
                fingerprint = params["fp"] ?: "",
                alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
                host = params["host"] ?: "",
                path = params["path"] ?: "",
                serviceName = params["serviceName"] ?: "",
                authority = params["authority"] ?: "",
                flow = params["flow"] ?: "",
                publicKey = params["pbk"] ?: "",
                shortId = params["sid"] ?: "",
                spiderX = "/"
            )
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad vless link")
            null
        }
    }
}

// ---- Geo data files (v1.4.9 crash fix, kept for Xray) --------
// The Xray config's geoip:private / geosite:private routing rules
// make core.New load geoip.dat + geosite.dat on EVERY Connect. The
// files ship in the APK's assets/ but the core reads them from the
// files dir (initCoreEnv envPath). Before v1.4.9 the app never copied
// them there, so a fresh install / clear-data left filesDir empty and
// the core's APK-asset fallback died with "asset: no current JVM"
// (no JVM was ever registered) — the app exited(1) 158 ms after the
// Connect tap, every time (bugreport 2026-12-09, proven).
// This copies both files from assets/ into filesDir (via a temp file
// + rename, so a crash mid-copy can never leave a partial .dat).
// A file already on disk with a non-zero size is trusted and left
// alone — the copy only runs for missing / empty files, so it costs
// nothing on normal launches. Called from AioHubApp.onCreate AND
// from ensureEnv (below), so no core path can run before the files
// exist.
object GeoAssets {
    private val FILES = listOf("geoip.dat", "geosite.dat")

    /** True when both files are present in filesDir afterwards. */
    fun ensure(context: Context): Boolean {
        var ok = true
        for (name in FILES) {
            val dest = File(context.filesDir, name)
            try {
                if (dest.exists() && dest.length() > 0L) continue
                val tmp = File(context.filesDir, "$name.tmp")
                context.assets.open(name).use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmp.length() <= 0L || !tmp.renameTo(dest)) {
                    try { tmp.delete() } catch (_: Exception) { }
                    AppLog.e("GeoAssets", "copy $name failed (empty/rename)")
                    ok = false
                } else {
                    AppLog.d("GeoAssets", "copied $name (${dest.length()} bytes)")
                }
            } catch (t: Throwable) {
                AppLog.e("GeoAssets", "copy $name failed", t)
                ok = false
            }
        }
        return ok
    }
}

// ---- V2Ray config builder -------------------------------------------

object V2RayConfigBuilder {
    const val SOCKS_PORT = 10808

    /** Build the Xray (v4 JSON) config for one parsed server. */
    fun build(server: ParsedServer, dnsServers: List<String>): String {
        val outbound = when (server) {
            is ParsedServer.Vmess -> vmessOutbound(server)
            is ParsedServer.Shadowsocks -> ssOutbound(server)
            is ParsedServer.Trojan -> trojanOutbound(server)
            is ParsedServer.Vless -> vlessOutbound(server)
            is ParsedServer.Socks -> socksOutbound(server)
            is ParsedServer.Http -> httpOutbound(server)
        }
        val config = JSONObject().apply {
            put("log", JSONObject().put("loglevel", "warning"))
            put("inbounds", JSONArray().apply {
                put(JSONObject().apply {
                    put("port", SOCKS_PORT)
                    put("protocol", "socks")
                    put("settings", JSONObject().put("auth", "noauth").put("udp", true))
                    put("tag", "socks-in")
                })
            })
            put("outbounds", JSONArray().apply {
                put(outbound)
                put(JSONObject().put("protocol", "freedom").put("tag", "direct"))
                put(JSONObject().put("protocol", "blackhole").put("tag", "block"))
            })
            put("routing", JSONObject().apply {
                put("rules", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "field")
                        put("ip", JSONArray().put("geoip:private"))
                        put("outboundTag", "direct")
                    })
                    put(JSONObject().apply {
                        put("type", "field")
                        put("domain", JSONArray().put("geosite:private"))
                        put("outboundTag", "direct")
                    })
                    put(JSONObject().apply {
                        put("type", "field")
                        put("port", "0-65535")
                        put("outboundTag", "proxy")
                    })
                })
            })
            put("dns", JSONObject().apply {
                put("servers", JSONArray().apply {
                    (dnsServers.ifEmpty { listOf("8.8.8.8", "1.1.1.1") }).forEach { put(it) }
                })
            })
        }
        return config.toString()
    }

    /** v4 mux block — multiplexes many streams over one connection
     * (v1.3.6 sing-box lesson: without it, heavy pages with dozens
     * of connections stalled on repeated handshakes). */
    private fun muxBlock(): JSONObject = JSONObject().apply {
        put("enabled", true)
        put("concurrency", 8)
    }

    /**
     * uTLS fingerprints the Xray v4 TLS/REALITY configs accept,
     * verified against transport/internet/tls/tls.go at the pinned
     * commit (PresetFingerprints + ModernFingerprints +
     * OtherFingerprints). The loader ERRORS on an unknown
     * "fingerprint" and fails the whole config, so anything not in
     * this set is dropped (never emitted, never invented) and the
     * connection still works on the core default (Chrome).
     * "random" and "unsafe" are nil in the preset map (unknown to
     * GetFingerprint) and are NOT in this set. "hellogolang" is a
     * known TLS fingerprint but REALITYConfig.Build rejects it
     * outright, so forReality=true excludes it too.
     */
    private val KNOWN_FINGERPRINTS = setOf(
        "chrome", "firefox", "safari", "ios", "android", "edge",
        "360", "qq", "randomized", "randomizednoalpn",
        "hellofirefox_120", "hellofirefox_148",
        "hellochrome_120", "hellochrome_131", "hellochrome_133",
        "hellochrome_155", "helloios_13", "helloios_14",
        "helloedge_106", "hellosafari_26_3", "hello360_11_0",
        "helloqq_11_1",
        "hellogolang", "hellorandomized", "hellorandomizedalpn",
        "hellorandomizednoalpn", "hellofirefox_auto",
        "hellofirefox_55", "hellofirefox_56", "hellofirefox_63",
        "hellofirefox_65", "hellofirefox_99", "hellofirefox_102",
        "hellofirefox_105", "hellochrome_auto", "hellochrome_58",
        "hellochrome_62", "hellochrome_70", "hellochrome_72",
        "hellochrome_83", "hellochrome_87", "hellochrome_96",
        "hellochrome_100", "hellochrome_102",
        "hellochrome_106_shuffle", "helloios_auto", "helloios_11_1",
        "helloios_12_1", "helloandroid_11_okhttp", "helloedge_85",
        "helloedge_auto", "hellosafari_16_0", "hellosafari_auto",
        "hello360_auto", "hello360_7_5", "helloqq_auto",
        "hellochrome_100_psk", "hellochrome_112_psk_shuf",
        "hellochrome_114_padding_psk_shuf", "hellochrome_115_pq",
        "hellochrome_115_pq_psk", "hellochrome_120_pq"
    )

    /** Lowercased fingerprint if the core knows it, else null (drop). */
    fun validFingerprint(fp: String, forReality: Boolean = false): String? {
        val v = fp.trim().lowercase()
        if (v.isEmpty() || v !in KNOWN_FINGERPRINTS) return null
        if (forReality && v == "hellogolang") return null
        return v
    }

    private fun tlsSettings(
        serverName: String,
        alpn: List<String> = emptyList(),
        fingerprint: String = ""
    ): JSONObject =
        JSONObject().apply {
            put("serverName", serverName)
            if (alpn.isNotEmpty()) {
                put("alpn", JSONArray().apply { alpn.forEach { put(it) } })
            }
            // uTLS fingerprint — emitted ONLY when the core knows
            // the value (an unknown one fails the whole config).
            // NOTE: Xray REMOVED "allowInsecure" (Build errors when
            // true), so it is never emitted; pinning uses
            // "pinnedPeerCertSha256" instead, but no remaining
            // outbound needs it (it was Hysteria2-only).
            validFingerprint(fingerprint)?.let { put("fingerprint", it) }
        }

    private fun streamSettings(
        network: String,
        security: String,
        tls: JSONObject?,
        wsHost: String = "", wsPath: String = "",
        grpcServiceName: String = "",
        reality: JSONObject? = null
    ): JSONObject = JSONObject().apply {
        put("network", network)
        put("security", security)
        if (tls != null) put("tlsSettings", tls)
        if (reality != null) put("realitySettings", reality)
        if (network == "ws") {
            put("wsSettings", JSONObject().apply {
                put("path", wsPath.ifBlank { "/" })
                put("headers", JSONObject().put("Host", wsHost))
            })
        }
        if (network == "grpc") {
            put("grpcSettings", JSONObject().apply {
                put("serviceName", grpcServiceName)
            })
        }
        if (network == "xhttp") {
            // SplitHTTPConfig (infra/conf/transport_method.go):
            // host/path/mode; mode "" defaults to "auto" in the
            // core, "auto" is emitted explicitly.
            put("xhttpSettings", JSONObject().apply {
                put("host", wsHost)
                put("path", wsPath.ifBlank { "/" })
                put("mode", "auto")
            })
        }
        if (network == "httpupgrade") {
            // HttpUpgradeConfig: host/path (+ optional headers).
            put("httpupgradeSettings", JSONObject().apply {
                put("host", wsHost)
                put("path", wsPath.ifBlank { "/" })
            })
        }
    }

    private fun vmessOutbound(s: ParsedServer.Vmess): JSONObject {
        val network = if (s.network in listOf("tcp", "ws", "grpc", "xhttp", "httpupgrade")) s.network else "tcp"
        val tls = s.tls.equals("tls", ignoreCase = true)
        return JSONObject().apply {
            put("protocol", "vmess")
            put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject().apply {
                put("address", s.address)
                put("port", s.port)
                put("users", JSONArray().put(JSONObject().apply {
                    put("id", s.uuid)
                    put("alterId", s.alterId)
                    put("security", "auto")
                }))
            })))
            put("streamSettings", streamSettings(
                network = network,
                security = if (tls) "tls" else "none",
                tls = if (tls) tlsSettings(s.host.ifBlank { s.address }, fingerprint = s.fingerprint) else null,
                wsHost = s.host.ifBlank { s.address },
                wsPath = s.path
            ))
            put("mux", muxBlock())
            put("tag", "proxy")
        }
    }

    private fun ssOutbound(s: ParsedServer.Shadowsocks): JSONObject {
        return JSONObject().apply {
            put("protocol", "shadowsocks")
            put("settings", JSONObject().put("servers", JSONArray().put(JSONObject().apply {
                put("address", s.address)
                put("port", s.port)
                put("method", s.method)
                put("password", s.password)
            })))
            put("streamSettings", JSONObject().put("network", "tcp"))
            put("mux", muxBlock())
            put("tag", "proxy")
        }
    }

    private fun trojanOutbound(s: ParsedServer.Trojan): JSONObject {
        return JSONObject().apply {
            put("protocol", "trojan")
            put("settings", JSONObject().put("servers", JSONArray().put(JSONObject().apply {
                put("address", s.address)
                put("port", s.port)
                put("password", s.password)
            })))
            put("streamSettings", streamSettings(
                network = "tcp",
                security = "tls",
                tls = tlsSettings(s.sni)
            ))
            put("mux", muxBlock())
            put("tag", "proxy")
        }
    }

    private fun vlessOutbound(s: ParsedServer.Vless): JSONObject {
        val tls = s.security.equals("tls", ignoreCase = true)
        val reality = s.security.equals("reality", ignoreCase = true)
        val user = JSONObject().apply {
            put("id", s.uuid)
            // The v4 VLESS account REQUIRES encryption "none".
            put("encryption", "none")
            if (s.flow.isNotBlank()) put("flow", s.flow)
        }
        // (v1.4.5, kept) xtls-rprx-vision does NOT support mux — the
        // core rejects a vision outbound carrying a mux block, so the
        // connect fails with "core_start". Omit mux for vision.
        val useMux = !s.flow.equals("xtls-rprx-vision", ignoreCase = true)
        // REALITYConfig client fields (infra/conf/transport_security.go):
        // show, fingerprint (known value only — an unknown one fails
        // the config build), serverName, publicKey, shortId, spiderX.
        // The parser guarantees a non-blank publicKey for reality.
        val realitySettings = if (reality) JSONObject().apply {
            put("show", false)
            validFingerprint(s.fingerprint, forReality = true)?.let { put("fingerprint", it) }
            put("serverName", s.sni.ifBlank { s.address })
            put("publicKey", s.publicKey)
            put("shortId", s.shortId)
            put("spiderX", s.spiderX.ifBlank { "/" })
        } else null
        return JSONObject().apply {
            put("protocol", "vless")
            put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject().apply {
                put("address", s.address)
                put("port", s.port)
                put("users", JSONArray().put(user))
            })))
            put("streamSettings", streamSettings(
                network = s.network,
                security = when {
                    tls -> "tls"
                    reality -> "reality"
                    else -> "none"
                },
                tls = if (tls) tlsSettings(s.sni.ifBlank { s.address }, s.alpn, fingerprint = s.fingerprint) else null,
                wsHost = s.host.ifBlank { s.address },
                wsPath = s.path,
                grpcServiceName = s.serviceName,
                reality = realitySettings
            ))
            if (useMux) put("mux", muxBlock())
            put("tag", "proxy")
        }
    }

    private fun socksOutbound(s: ParsedServer.Socks): JSONObject {
        val server = JSONObject().apply {
            put("address", s.address)
            put("port", s.port)
            if (s.username.isNotBlank()) {
                put("users", JSONArray().put(JSONObject().apply {
                    put("user", s.username)
                    put("pass", s.password)
                }))
            }
        }
        return JSONObject().apply {
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().put(server))
                put("version", "5")
            })
            put("streamSettings", JSONObject().put("network", "tcp"))
            put("tag", "proxy")
        }
    }

    private fun httpOutbound(s: ParsedServer.Http): JSONObject {
        val server = JSONObject().apply {
            put("address", s.address)
            put("port", s.port)
            if (s.username.isNotBlank()) {
                put("users", JSONArray().put(JSONObject().apply {
                    put("user", s.username)
                    put("pass", s.password)
                }))
            }
        }
        return JSONObject().apply {
            put("protocol", "http")
            put("settings", JSONObject().put("servers", JSONArray().put(server)))
            put("streamSettings", JSONObject().put("network", "tcp"))
            put("tag", "proxy")
        }
    }
}

// ---- Core bridge ----------------------------------------------------

interface VpnCore {
    /** Start the core with an Xray JSON config. Returns false on failure. */
    fun start(configJson: String): Boolean
    fun stop()
    val isRunning: Boolean
    fun uplinkBytes(): Long
    fun downlinkBytes(): Long
}

/** Core status callback — the core calls these on start/stop and
 * for status lines. This app logs the status lines and does
 * nothing else; the core needs no protect() here (the app package
 * is excluded from the VPN in AioVpnService). */
private class V2RayCallbackHandler : CoreCallbackHandler {
    override fun startup(): Long {
        AppLog.d("VpnCore", "core startup callback")
        return 0L
    }

    override fun shutdown(): Long {
        AppLog.d("VpnCore", "core shutdown callback")
        return 0L
    }

    override fun onEmitStatus(code: Long, message: String): Long {
        AppLog.d("VpnCore", "core status [$code]: $message")
        return 0L
    }
}

/**
 * libv2ray bridge on the CoreController API (Xray core v26.12.2).
 * startLoop throws on a bad config, so a broken config fails here
 * instead of starting a broken tunnel.
 *
 * Traffic stats: queryAllOutboundTrafficStats() returns one line
 * "tag,direction,value;..." AND RESETS the core counters on read,
 * so the deltas are accumulated into running totals here. The
 * totals reset on start()/stop() (per-session usage, as before).
 * AioVpnService uses tunnel-level stats as its source of truth;
 * these core counters back the same VpnCore interface.
 */
class LibV2RayCore(context: Context) : VpnCore {

    private var controller: CoreController? = null
    private val uplinkTotal = AtomicLong(0L)
    private val downlinkTotal = AtomicLong(0L)

    init {
        ensureEnv(context.applicationContext)
    }

    override fun start(configJson: String): Boolean {
        return try {
            val c = Libv2ray.newCoreController(V2RayCallbackHandler())
            // Second arg is a TUN fd: this app never configures a
            // TUN inbound (hev-socks5-tunnel instead), so -1
            // (clearly-invalid fd = no TUN). Do NOT wire Xray TUN.
            c.startLoop(configJson, -1)
            controller = c
            uplinkTotal.set(0L)
            downlinkTotal.set(0L)
            AppLog.d("VpnCore", "core started")
            true
        } catch (t: Throwable) {
            // (v1.4.5) catch Throwable, not just Exception: a
            // native-bridge failure surfaces as an Error (LinkageError,
            // UnsatisfiedLinkError, ...) and must fail here instead
            // of escaping to the service coroutine.
            AppLog.e("VpnCore", "core start failed", t)
            try { controller?.stopLoop() } catch (_: Throwable) { }
            controller = null
            false
        }
    }

    override fun stop() {
        try {
            controller?.stopLoop()
        } catch (t: Throwable) {
            AppLog.e("VpnCore", "core stop failed", t)
        } finally {
            controller = null
            uplinkTotal.set(0L)
            downlinkTotal.set(0L)
        }
    }

    override val isRunning: Boolean
        get() = try { controller?.isRunning == true } catch (_: Throwable) { false }

    /**
     * Parse one queryAllOutboundTrafficStats() line and accumulate
     * the "proxy" tag deltas. Format: "tag,direction,value;..." —
     * e.g. "proxy,uplink,12345;proxy,downlink,67890;". Entries with
     * value <= 0 are omitted by the core; "" means stats are not
     * initialized (nothing to accumulate). Malformed entries are
     * skipped, never thrown. The line parse is a pure function
     * (parseStatsLine) so unit tests can cover it without a Context.
     */
    internal fun accumulateStatsLine(line: String?) {
        val (up, down) = parseStatsLine(line)
        if (up > 0L) uplinkTotal.addAndGet(up)
        if (down > 0L) downlinkTotal.addAndGet(down)
    }

    override fun uplinkBytes(): Long {
        try {
            accumulateStatsLine(controller?.queryAllOutboundTrafficStats())
        } catch (_: Throwable) { }
        return uplinkTotal.get()
    }

    override fun downlinkBytes(): Long {
        try {
            accumulateStatsLine(controller?.queryAllOutboundTrafficStats())
        } catch (_: Throwable) { }
        return downlinkTotal.get()
    }

    companion object {
        private val envDone = AtomicBoolean(false)

        /**
         * Pure parse of one queryAllOutboundTrafficStats() line into
         * (uplinkDelta, downlinkDelta) for the "proxy" tag only.
         * Format: "tag,direction,value;tag,direction,value;" — the
         * core omits entries with value <= 0 and returns "" when
         * stats are not initialized. Other tags (e.g. "direct",
         * "block") and malformed entries are ignored.
         */
        internal fun parseStatsLine(line: String?): Pair<Long, Long> {
            var up = 0L
            var down = 0L
            if (line.isNullOrBlank()) return up to down
            for (entry in line.split(";")) {
                if (entry.isBlank()) continue
                val parts = entry.split(",")
                if (parts.size != 3) continue
                if (parts[0] != "proxy") continue
                val value = parts[2].toLongOrNull() ?: continue
                if (value <= 0L) continue
                when (parts[1]) {
                    "uplink" -> up += value
                    "downlink" -> down += value
                }
            }
            return up to down
        }

        /**
         * initCoreEnv is process-global (asset/cert paths + the
         * Android-asset fallback file reader) — run it once.
         * envPath is the app's files dir; the second arg is the
         * XUDP base key, unused here (empty).
         */
        fun ensureEnv(context: Context) {
            if (envDone.getAndSet(true)) return
            // (v1.4.9) Geo .dat files MUST be on disk before
            // initCoreEnv: the core reads them from filesDir on every
            // Connect, and a missing file used to kill the process
            // (Go "asset: no current JVM"). Copy first (no-op when
            // already present), then init the env.
            GeoAssets.ensure(context)
            try {
                Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
                AppLog.d("VpnCore", "libv2ray version: ${Libv2ray.checkVersionX()}")
            } catch (t: Throwable) {
                // Let the next start() attempt surface the failure;
                // allow a retry by clearing the flag.
                envDone.set(false)
                AppLog.e("VpnCore", "initCoreEnv failed", t)
            }
        }
    }
}
