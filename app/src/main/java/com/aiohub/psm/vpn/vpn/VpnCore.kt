package com.aiohub.psm.vpn.vpn

import android.util.Base64
import com.aiohub.psm.vpn.data.ServerInfo
import com.aiohub.psm.vpn.util.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

// =====================================================================
// VPN core — sing-box only (v1.4.1 full migration).
//
// ONE core handles all seven protocols: sing-box speaks VLESS,
// VMess, Trojan and Shadowsocks as outbounds, Hysteria2 and TUIC
// as outbounds, and WireGuard as an endpoint, so no second core
// is needed. libv2ray is GONE — V2RayConfigBuilder, LibV2RayCore,
// CoreRouter and the go.Seq / libv2ray imports were deleted in
// the v1.4.1 migration; the SOCKS inbound is sing-box's, on the
// single unified port SingBoxConfigBuilder.SOCKS_PORT (10808).
//
// The core is libbox.aar v1.14.8, built from source
// (https://github.com/SagerNet/sing-box, tag v1.14.8) — see
// SingBoxCore.kt for the build, the Java API, and the bridge.
//
// Socket bypass: sing-box has no per-socket protect() here — the
// app's own package is excluded from the VPN
// (addDisallowedApplication in AioVpnService), so the core's
// outbound sockets bypass the tunnel instead of looping through
// it. If a method name differs in another libbox version, adjust
// ONLY SingBoxCore.kt (VpnCore is the single touch-point).
// =====================================================================


/** Parsed server config — never contains anything but one server's connection data. */
sealed class ParsedServer {
    data class Vmess(
        val address: String, val port: Int, val uuid: String, val alterId: Int,
        val network: String, val host: String, val path: String, val tls: String
    ) : ParsedServer()

    data class Shadowsocks(
        val address: String, val port: Int, val method: String, val password: String
    ) : ParsedServer()

    data class Trojan(
        val address: String, val port: Int, val password: String, val sni: String
    ) : ParsedServer()

    /**
     * VLESS (v1.3.0 — user-added keys / subscriptions). Transports:
     * "tcp" (plain or TLS), "ws", "httpupgrade" and "grpc". NOTE the
     * transport name "httpupgrade": v2ray-core (this AAR) calls the
     * HTTP-Upgrade transport that, and its streamSettings key is
     * "httpUpgradeSettings" — the "xhttp" name in VLESS links means
     * the SAME wire transport, so parseVless maps xhttp ->
     * httpupgrade (verified against libgojni.so strings: the core
     * has transport/internet/httpupgrade and NO "xhttp" config).
     * Reality ("security=reality") is NOT supported — those links
     * are refused at add time (parseVless returns null).
     */
    data class Vless(
        val address: String, val port: Int, val uuid: String,
        val network: String,
        val security: String,
        val sni: String, val fingerprint: String, val alpn: List<String>,
        val host: String, val path: String,
        val serviceName: String, val authority: String, val flow: String
    ) : ParsedServer()

    /**
     * Hysteria2 (v1.4.0 — sing-box core, NOT V2Ray). Link form:
     * `hysteria2://<password>@<host>:<port>/?sni=..&obfs=salamander
     * &obfs-password=..&insecure=1&pinSHA256=..&mport=20000-30000
     * &upmbps=100&downmbps=100&alpn=h3#name` (`hy2://` is the same).
     * The userinfo is the whole password: Hysteria2's userpass auth
     * (`user:password`) is NOT a separate mode in sing-box, the docs
     * say to fill the `user:password` combination in as the password,
     * so no split is done here.
     * `mport` (port hopping range) becomes sing-box `server_ports`.
     */
    data class Hysteria2(
        val address: String, val port: Int, val password: String,
        val sni: String, val insecure: Boolean,
        val obfsType: String, val obfsPassword: String,
        val pinSHA256: String, val serverPorts: List<String>,
        val upMbps: Int, val downMbps: Int, val alpn: List<String>
    ) : ParsedServer()

    /**
     * TUIC v5 (v1.4.0 — sing-box core). Link form:
     * `tuic://<uuid>:<password>@<host>:<port>/?congestion_control=bbr
     * &alpn=h3&sni=..&udp_relay_mode=native&allow_insecure=0#name`.
     * TLS is REQUIRED by the TUIC spec — the builder always emits a
     * tls block (alpn defaults to h3, the TUIC default).
     */
    data class Tuic(
        val address: String, val port: Int, val uuid: String, val password: String,
        val congestionControl: String, val udpRelayMode: String,
        val sni: String, val insecure: Boolean, val alpn: List<String>,
        val zeroRttHandshake: Boolean
    ) : ParsedServer()

    /**
     * WireGuard (v1.4.0 — sing-box core, as an ENDPOINT, not an
     * outbound: the `wireguard` outbound was deprecated in sing-box
     * 1.11.0 and REMOVED in 1.13.0, so v1.14.8 only has the
     * WireGuard endpoint — see SingBoxConfigBuilder).
     * Link form:
     * `wireguard://<privateKey>@<endpoint-host>:<endpoint-port>/
     * ?publickey=<peerPub>&address=10.0.0.2/32&allowedIPs=0.0.0.0/0
     * &mtu=1408&presharedkey=..&reserved=0,0,0
     * &persistentKeepalive=25#name` (`wg://` is the same).
     * The endpoint host:port IS the peer; `address` is the local
     * interface address (defaults to 10.0.0.2/32 when the link omits
     * it — the endpoint schema requires it).
     */
    data class WireGuard(
        val endpointAddress: String, val endpointPort: Int,
        val privateKey: String, val publicKey: String,
        val preSharedKey: String, val localAddress: List<String>,
        val allowedIps: List<String>, val mtu: Int,
        val reserved: List<Int>, val persistentKeepalive: Int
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
            raw.startsWith("hysteria2://") || raw.startsWith("hy2://") ->
                parseHysteria2(raw.substringAfter("://"))
            raw.startsWith("tuic://") -> parseTuic(raw.substringAfter("://"))
            raw.startsWith("wireguard://") || raw.startsWith("wg://") ->
                parseWireGuard(raw.substringAfter("://"))
            else -> null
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

    private fun paramBool(params: Map<String, String>, vararg names: String): Boolean =
        names.any { params[it]?.lowercase() in listOf("1", "true", "yes") }

    /**
     * Base64 fields (WireGuard keys) come URL-encoded in links; a raw
     * '+' that survived as a space after URL decoding can only have
     * been a '+' (base64 has no spaces), so repair it.
     */
    private fun fixBase64(s: String): String = s.replace(' ', '+')

    private fun parseHysteria2(rest: String): ParsedServer.Hysteria2? {
        return try {
            val uri = URI("hysteria2://" + rest)
            val password = uri.userInfo?.takeIf { it.isNotBlank() } ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val params = queryParams(uri)
            // Port hopping: mport=20000-30000 -> sing-box "20000:30000".
            val serverPorts = params["mport"]?.takeIf { it.isNotBlank() }?.let { range ->
                val parts = range.split("-").map { it.trim() }
                if (parts.size == 2 && parts[0].toIntOrNull() != null && parts[1].toIntOrNull() != null) {
                    listOf("${parts[0]}:${parts[1]}")
                } else emptyList()
            } ?: emptyList()
            ParsedServer.Hysteria2(
                address = host,
                port = port,
                password = password,
                sni = params["sni"]?.takeIf { it.isNotBlank() } ?: host,
                insecure = paramBool(params, "insecure", "allow_insecure", "allowInsecure"),
                obfsType = params["obfs"]?.lowercase().orEmpty().takeIf { it == "salamander" } ?: "",
                obfsPassword = params["obfs-password"] ?: params["obfsPassword"] ?: "",
                pinSHA256 = params["pinSHA256"] ?: "",
                serverPorts = serverPorts,
                upMbps = params["upmbps"]?.toIntOrNull() ?: 0,
                downMbps = params["downmbps"]?.toIntOrNull() ?: 0,
                alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            )
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad hysteria2 link")
            null
        }
    }

    private fun parseTuic(rest: String): ParsedServer.Tuic? {
        return try {
            val uri = URI("tuic://" + rest)
            val userinfo = uri.userInfo?.takeIf { it.isNotBlank() } ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val params = queryParams(uri)
            // userinfo is "uuid:password" (v2rayNG form); some links
            // carry the password as ?password= instead.
            val colon = userinfo.indexOf(":")
            val uuid = if (colon >= 0) userinfo.substring(0, colon) else userinfo
            val password = if (colon >= 0) userinfo.substring(colon + 1)
                else params["password"] ?: ""
            if (uuid.isBlank() || password.isBlank()) return null
            val cc = params["congestion_control"]?.lowercase().orEmpty()
            val ccOk = if (cc in listOf("cubic", "bbr", "new_reno")) cc else "cubic"
            val relay = params["udp_relay_mode"]?.lowercase().orEmpty()
            ParsedServer.Tuic(
                address = host,
                port = port,
                uuid = uuid,
                password = password,
                congestionControl = ccOk,
                udpRelayMode = if (relay in listOf("native", "quic")) relay else "native",
                sni = params["sni"]?.takeIf { it.isNotBlank() } ?: host,
                insecure = paramBool(params, "insecure", "allow_insecure", "allowInsecure"),
                alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                    ?: listOf("h3"),
                zeroRttHandshake = paramBool(params, "zero_rtt_handshake", "zeroRTTHandshake")
            )
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad tuic link")
            null
        }
    }

    private fun parseWireGuard(rest: String): ParsedServer.WireGuard? {
        return try {
            val uri = URI("wireguard://" + rest)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 51820
            val params = queryParams(uri)
            // Private key is the userinfo; some links put it in
            // ?privatekey= instead.
            val privateKey = fixBase64(
                uri.userInfo?.takeIf { it.isNotBlank() }
                    ?: params["privatekey"] ?: params["privateKey"] ?: ""
            )
            val publicKey = fixBase64(params["publickey"] ?: params["publicKey"] ?: "")
            if (privateKey.isBlank() || publicKey.isBlank()) return null
            val reserved = params["reserved"]?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.isNotEmpty() }
                ?: emptyList()
            ParsedServer.WireGuard(
                endpointAddress = host,
                endpointPort = port,
                privateKey = privateKey,
                publicKey = publicKey,
                preSharedKey = fixBase64(params["presharedkey"] ?: params["pre_shared_key"] ?: ""),
                localAddress = params["address"]?.split(",")?.map { it.trim() }
                    ?.filter { it.isNotEmpty() } ?: listOf("10.0.0.2/32"),
                allowedIps = params["allowedIPs"]?.split(",")?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?: params["allowed_ips"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                    ?: listOf("0.0.0.0/0", "::/0"),
                mtu = params["mtu"]?.toIntOrNull()?.takeIf { it > 0 } ?: 1408,
                reserved = reserved,
                persistentKeepalive = params["persistentKeepalive"]?.toIntOrNull()
                    ?: params["persistent_keepalive_interval"]?.toIntOrNull() ?: 25
            )
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad wireguard link")
            null
        }
    }

    private fun parseVmess(b64: String): ParsedServer.Vmess? {
        return try {
            val json = JSONObject(decodeBase64Text(b64) ?: return null)
            ParsedServer.Vmess(
                address = json.optString("add"),
                port = json.optInt("port", 443),
                uuid = json.optString("id"),
                alterId = json.optInt("aid", 0),
                network = json.optString("net", "tcp").ifBlank { "tcp" },
                host = json.optString("host"),
                path = json.optString("path"),
                tls = json.optString("tls", "none").ifBlank { "none" }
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
            // Reality needs a public key + short id and a different
            // handshake — not supported; refuse the link so the user
            // gets a clear "not supported" error instead of a broken
            // tunnel.
            val security = params["security"]?.lowercase().orEmpty()
            if (security == "reality") return null
            // "xhttp" (the name panels use) is v2ray-core's
            // "httpupgrade" transport — same wire protocol.
            val network = when (params["type"]?.lowercase().orEmpty()) {
                "ws" -> "ws"
                "xhttp", "httpupgrade" -> "httpupgrade"
                "grpc" -> "grpc"
                else -> "tcp"
            }
            ParsedServer.Vless(
                address = host,
                port = port,
                uuid = uuid,
                network = network,
                security = if (security == "none") "none" else "tls",
                sni = params["sni"]?.takeIf { it.isNotBlank() } ?: host,
                fingerprint = params["fp"] ?: "",
                alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
                host = params["host"] ?: "",
                path = params["path"] ?: "",
                serviceName = params["serviceName"] ?: "",
                authority = params["authority"] ?: "",
                flow = params["flow"] ?: ""
            )
        } catch (e: Exception) {
            AppLog.e("LinkParser", "bad vless link")
            null
        }
    }
}

// ---- Core bridge ----------------------------------------------------

interface VpnCore {
    /** Start the core with a sing-box JSON config. Returns false on failure. */
    fun start(configJson: String): Boolean
    fun stop()
    val isRunning: Boolean
    fun uplinkBytes(): Long
    fun downlinkBytes(): Long
}
