package com.aiohub.psm.vpn.vpn

import android.content.Context
import com.aiohub.psm.vpn.util.AppLog
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborEntryIterator
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

// =====================================================================
// sing-box core — Hysteria2 / TUIC / WireGuard (v1.4.0)
//
// The core is libbox.aar v1.14.8, built from source
// (https://github.com/SagerNet/sing-box, tag v1.14.8) with the
// project's own gomobile bind — see
// ~/workspace/android/sing-box-build/ for the build (Go 1.27.5 +
// gomobile v0.1.13, `gomobile bind -target android -androidapi 24
// -javapkg=io.nekohasekai -libname=box ./experimental/libbox`).
// libbox is NOT on Maven Central, so it is vendored as a local AAR:
// app/libs/libbox.aar.
//
// The core runs a local SOCKS inbound on 127.0.0.1:10808 — the ONE
// unified SOCKS port for all seven protocols (v1.4.1: libv2ray is
// gone, so the old split 10808 V2Ray / 10809 sing-box is gone too;
// hev-socks5-tunnel, refreshIp and the API proxy selector all point
// here). The existing hev-socks5-tunnel bridge points at it with no
// TUN changes — same pattern as V2Ray had.
//
// Java API used here (VERIFIED against the built AAR with javap and
// against the Go source, experimental/libbox, tag v1.14.8):
//   Libbox.setup(SetupOptions)                       // once per process
//   Libbox.newCommandServer(CommandServerHandler, PlatformInterface)
//   Libbox.version() / Libbox.checkConfig(String)
//   CommandServer.start()                            // gRPC on a unix socket
//   CommandServer.startOrReloadService(String config, OverrideOptions)
//   CommandServer.closeService() / close()
// NOTE v1.14.x has NO `Libbox.newService(config, platform)` /
// `Service.start()` API any more (that was removed in the 1.12 cycle):
// the service lifecycle goes through the CommandServer. Do NOT copy
// `newService` snippets from old blog posts — they do not compile
// against this AAR.
//
//
// Socket bypass: sing-box has no per-socket protect() here — the
// app's own package is excluded from the VPN
// (addDisallowedApplication in AioVpnService), so the core's
// outbound sockets bypass the tunnel. That is why
// SingBoxPlatformInterface.usePlatformAutoDetectInterfaceControl()
// returns false: there is nothing for it to protect.
//
// v1.4.1: sing-box is now the ONLY core (libv2ray deleted — see
// VpnCore.kt). The old go.Seq coexistence problem (two gomobile
// AARs in one process) is gone with it: libbox is the single
// gomobile AAR left in the app.
// =====================================================================

/** sing-box JSON config builder — all seven protocols (v1.4.1). */
object SingBoxConfigBuilder {
    const val SOCKS_PORT = 10808
    const val PROXY_TAG = "proxy"

    /** Build the sing-box JSON config for one parsed server. */
    fun build(server: ParsedServer, dnsServers: List<String>): String {
        val isWireGuard = server is ParsedServer.WireGuard
        val config = JSONObject().apply {
            put("log", JSONObject().put("level", "warning"))
            put("inbounds", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "socks")
                    put("tag", "socks-in")
                    put("listen", "127.0.0.1")
                    put("listen_port", SOCKS_PORT)
                })
            })
            if (isWireGuard) {
                // WireGuard is an ENDPOINT in sing-box >= 1.11 (the
                // wireguard outbound was removed in 1.13.0) — it lives
                // in "endpoints", not "outbounds", and route rules /
                // detours resolve its tag through the outbound manager
                // (OutboundManager.Outbound falls back to endpoints).
                put("endpoints", JSONArray().put(wireGuardEndpoint(server as ParsedServer.WireGuard)))
                put("outbounds", JSONArray().apply {
                    put(JSONObject().put("type", "direct").put("tag", "direct"))
                    put(JSONObject().put("type", "block").put("tag", "block"))
                })
            } else {
                put("outbounds", JSONArray().apply {
                    put(when (server) {
                        is ParsedServer.Hysteria2 -> hysteria2Outbound(server)
                        is ParsedServer.Tuic -> tuicOutbound(server)
                        is ParsedServer.Vless -> vlessOutbound(server)
                        is ParsedServer.Vmess -> vmessOutbound(server)
                        is ParsedServer.Shadowsocks -> ssOutbound(server)
                        is ParsedServer.Trojan -> trojanOutbound(server)
                        // WireGuard never reaches here — it is handled
                        // by the endpoints branch above.
                        is ParsedServer.WireGuard -> throw IllegalArgumentException(
                            "wireguard is an endpoint, not an outbound"
                        )
                    })
                    put(JSONObject().put("type", "direct").put("tag", "direct"))
                    put(JSONObject().put("type", "block").put("tag", "block"))
                })
            }
            put("route", JSONObject().apply {
                put("rules", JSONArray().apply {
                    // Private / loopback ranges go direct (same
                    // ranges the old V2Ray geoip:private rules covered,
                    // without geo data).
                    put(JSONObject().apply {
                        put("action", "route")
                        put("ip_cidr", JSONArray().apply {
                            listOf(
                                "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16",
                                "127.0.0.0/8", "::1/128", "fc00::/7", "fe80::/10"
                            ).forEach { put(it) }
                        })
                        put("outbound", "direct")
                    })
                    put(JSONObject().apply {
                        put("action", "route")
                        put("outbound", PROXY_TAG)
                    })
                })
                put("final", PROXY_TAG)
            })
            // DNS through the proxy (detour resolves the endpoint tag
            // for WireGuard, same as route rules). NOTE the 1.12+ DNS
            // server format: {"type": "udp", "server": ...} — the
            // legacy {"address": ...} form was REMOVED in 1.14.0
            // (verified: `sing-box check` rejects it).
            put("dns", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "udp")
                        put("tag", "dns-proxy")
                        put("server", dnsServers.firstOrNull()?.takeIf { it.isNotBlank() } ?: "8.8.8.8")
                        put("server_port", 53)
                        put("detour", PROXY_TAG)
                    })
                })
                put("final", "dns-proxy")
            })
        }
        return config.toString()
    }

    private fun tlsBlock(
        serverName: String, insecure: Boolean, alpn: List<String>, pinSHA256: String = "",
        fingerprint: String = ""
    ): JSONObject = JSONObject().apply {
        put("enabled", true)
        put("server_name", serverName)
        if (insecure) put("insecure", true)
        if (alpn.isNotEmpty()) {
            put("alpn", JSONArray().apply { alpn.forEach { put(it) } })
        }
        if (pinSHA256.isNotBlank()) {
            put("certificate_public_key_sha256", JSONArray().put(pinSHA256))
        }
        // uTLS fingerprint (VLESS links carry ?fp=). Only values in
        // sing-box's enum are passed through — an unknown value would
        // fail config validation and break the whole connect, so it
        // is dropped instead (the connection still works, just
        // without a uTLS fingerprint).
        if (fingerprint.lowercase() in UTLS_FINGERPRINTS) {
            put("utls", JSONObject().apply {
                put("enabled", true)
                put("fingerprint", fingerprint.lowercase())
            })
        }
    }

    private val UTLS_FINGERPRINTS = setOf(
        "chrome", "firefox", "edge", "safari", "360", "qq", "ios",
        "android", "random", "randomized", "chrome_psk",
        "chrome_psk_shuffle", "chrome_padding_psk_shuffle",
        "chrome_pq", "chrome_pq_psk"
    )

    // v1.3.6: mux multiplexes many streams over ONE connection.
    // Without it, every browser connection opened its own
    // WebSocket+TLS handshake through Cloudflare, so heavy pages
    // (dozens of connections, e.g. speedtest.net) stalled and timed
    // out while light pages loaded. The server (Xray) supports mux;
    // max_connections 8 is the usual default. Kept on all four
    // stream-based outbounds (VLESS / VMess / Trojan / Shadowsocks).
    private fun multiplexBlock(): JSONObject = JSONObject().apply {
        put("enabled", true)
        put("max_connections", 8)
    }

    /**
     * Transport block for VLESS / VMess. The parser stores the
     * network as "tcp" | "ws" | "httpupgrade" | "grpc".
     *
     * NOTE on the names (verified against the v1.14.8 source this
     * AAR was built from, option/v2ray_transport.go): the transport
     * enum is "http, ws, quic, grpc, httpupgrade" — there is NO
     * "xhttp" type in v1.14.8, and NO "tcp" type either. Plain TCP
     * is the ABSENCE of a transport object, so "tcp" returns null
     * (no transport field emitted). "httpupgrade" is emitted as-is.
     */
    private fun transportBlock(
        network: String, host: String, path: String, serviceName: String = ""
    ): JSONObject? = when (network) {
        "ws" -> JSONObject().apply {
            put("type", "ws")
            put("path", path.ifBlank { "/" })
            put("headers", JSONObject().put("Host", host))
        }
        "httpupgrade" -> JSONObject().apply {
            put("type", "httpupgrade")
            put("path", path.ifBlank { "/" })
            put("host", host)
        }
        "grpc" -> JSONObject().apply {
            put("type", "grpc")
            if (serviceName.isNotBlank()) put("service_name", serviceName)
        }
        // "tcp" and anything unknown: plain TCP — no transport object.
        else -> null
    }

    /**
     * VLESS outbound (v1.4.1 — migrated from V2Ray, verified against
     * option/vless.go, v1.14.8). `flow` (e.g. xtls-rprx-vision) is
     * passed through when present. "extra" / "xPaddingBytes" from
     * xhttp links are xray-only padding options sing-box has no
     * field for, so they are ignored — the connection itself works
     * without them.
     */
    private fun vlessOutbound(s: ParsedServer.Vless): JSONObject =
        JSONObject().apply {
            put("type", "vless")
            put("tag", PROXY_TAG)
            put("server", s.address)
            put("server_port", s.port)
            put("uuid", s.uuid)
            if (s.flow.isNotBlank()) put("flow", s.flow)
            if (s.security.equals("tls", ignoreCase = true)) {
                put("tls", tlsBlock(
                    serverName = s.sni.ifBlank { s.address },
                    insecure = false,
                    alpn = s.alpn,
                    fingerprint = s.fingerprint
                ))
            }
            transportBlock(s.network, s.host.ifBlank { s.address }, s.path, s.serviceName)
                ?.let { put("transport", it) }
            put("multiplex", multiplexBlock())
        }

    /**
     * VMess outbound (v1.4.1 — migrated from V2Ray, verified against
     * option/vmess.go, v1.14.8). Security is always "auto" (the
     * parser stores no security field); alterId is passed through.
     * TLS uses the link's host as the SNI (same as the old builder).
     */
    private fun vmessOutbound(s: ParsedServer.Vmess): JSONObject =
        JSONObject().apply {
            put("type", "vmess")
            put("tag", PROXY_TAG)
            put("server", s.address)
            put("server_port", s.port)
            put("uuid", s.uuid)
            put("alter_id", s.alterId)
            put("security", "auto")
            if (s.tls.equals("tls", ignoreCase = true)) {
                put("tls", tlsBlock(
                    serverName = s.host.ifBlank { s.address },
                    insecure = false,
                    alpn = emptyList()
                ))
            }
            transportBlock(s.network, s.host.ifBlank { s.address }, s.path)
                ?.let { put("transport", it) }
            put("multiplex", multiplexBlock())
        }

    /**
     * Shadowsocks outbound (v1.4.1 — migrated from V2Ray, verified
     * against option/shadowsocks.go, v1.14.8). Method/password are
     * passed through as the link gives them.
     */
    private fun ssOutbound(s: ParsedServer.Shadowsocks): JSONObject =
        JSONObject().apply {
            put("type", "shadowsocks")
            put("tag", PROXY_TAG)
            put("server", s.address)
            put("server_port", s.port)
            put("method", s.method)
            put("password", s.password)
            put("multiplex", multiplexBlock())
        }

    /**
     * Trojan outbound (v1.4.1 — migrated from V2Ray, verified
     * against option/trojan.go, v1.14.8). TLS is always on (the
     * Trojan spec requires it); SNI comes from the link (?sni=,
     * else the host).
     */
    private fun trojanOutbound(s: ParsedServer.Trojan): JSONObject =
        JSONObject().apply {
            put("type", "trojan")
            put("tag", PROXY_TAG)
            put("server", s.address)
            put("server_port", s.port)
            put("password", s.password)
            put("tls", tlsBlock(
                serverName = s.sni.ifBlank { s.address },
                insecure = false,
                alpn = emptyList()
            ))
            put("multiplex", multiplexBlock())
        }

    /**
     * Hysteria2 outbound (verified against option/hysteria2.go and
     * docs/configuration/outbound/hysteria2.md, v1.14.8). `network`
     * is left unset (both TCP+UDP). `obfs` is salamander-only in the
     * outbound schema. Hysteria2's userpass form is NOT split — the
     * whole userinfo is the password (see ParsedServer.Hysteria2).
     */
    private fun hysteria2Outbound(s: ParsedServer.Hysteria2): JSONObject =
        JSONObject().apply {
            put("type", "hysteria2")
            put("tag", PROXY_TAG)
            put("server", s.address)
            put("server_port", s.port)
            put("password", s.password)
            put("tls", tlsBlock(s.sni, s.insecure, s.alpn, s.pinSHA256))
            if (s.obfsType == "salamander" && s.obfsPassword.isNotBlank()) {
                put("obfs", JSONObject().apply {
                    put("type", "salamander")
                    put("password", s.obfsPassword)
                })
            }
            if (s.serverPorts.isNotEmpty()) {
                put("server_ports", JSONArray().apply { s.serverPorts.forEach { put(it) } })
            }
            if (s.upMbps > 0) put("up_mbps", s.upMbps)
            if (s.downMbps > 0) put("down_mbps", s.downMbps)
        }

    /**
     * TUIC outbound (verified against option/tuic.go and
     * docs/configuration/outbound/tuic.md, v1.14.8). TLS is REQUIRED
     * by TUIC — the block is always emitted, alpn defaults to h3.
     */
    private fun tuicOutbound(s: ParsedServer.Tuic): JSONObject =
        JSONObject().apply {
            put("type", "tuic")
            put("tag", PROXY_TAG)
            put("server", s.address)
            put("server_port", s.port)
            put("uuid", s.uuid)
            put("password", s.password)
            put("congestion_control", s.congestionControl)
            put("udp_relay_mode", s.udpRelayMode)
            put("tls", tlsBlock(s.sni, s.insecure, s.alpn))
            if (s.zeroRttHandshake) put("zero_rtt_handshake", true)
        }

    /**
     * WireGuard endpoint (verified against option/wireguard.go and
     * docs/configuration/endpoint/wireguard.md, v1.14.8).
     * `system: false` uses the in-process gVisor device — a normal
     * app has no privilege for a system interface, and the AAR is
     * built with the with_gvisor tag. The peer's allowed_ips decide
     * what goes into the tunnel (0.0.0.0/0 + ::/0 = everything);
     * routing to the endpoint tag is done by the route table above.
     */
    private fun wireGuardEndpoint(s: ParsedServer.WireGuard): JSONObject =
        JSONObject().apply {
            put("type", "wireguard")
            put("tag", PROXY_TAG)
            put("system", false)
            put("mtu", s.mtu)
            put("address", JSONArray().apply { s.localAddress.forEach { put(it) } })
            put("private_key", s.privateKey)
            put("peers", JSONArray().put(JSONObject().apply {
                put("address", s.endpointAddress)
                put("port", s.endpointPort)
                put("public_key", s.publicKey)
                if (s.preSharedKey.isNotBlank()) put("pre_shared_key", s.preSharedKey)
                put("allowed_ips", JSONArray().apply { s.allowedIps.forEach { put(it) } })
                if (s.reserved.isNotEmpty()) {
                    put("reserved", JSONArray().apply { s.reserved.forEach { put(it) } })
                }
                put("persistent_keepalive_interval", s.persistentKeepalive)
            }))
        }
}

// ---- sing-box platform interface (minimal, SOCKS-only) --------------

/**
 * Empty iterator (used for GetInterfaces — the core tolerates zero
 * interfaces; returning null would risk a nil dereference in Go).
 */
private class EmptyNetworkInterfaceIterator : NetworkInterfaceIterator {
    override fun next(): io.nekohasekai.libbox.NetworkInterface? = null
    override fun hasNext(): Boolean = false
}

/**
 * Minimal [PlatformInterface] for a SOCKS-only config: no TUN
 * inbound, no interface-control, no notifications, no shell/SSH/
 * Tailscale/bridge features. Methods the core never calls for our
 * config throw [UnsupportedOperationException] so a surprise call
 * fails loudly instead of silently misbehaving; methods the core
 * DOES call at startup (default-interface monitor) succeed as
 * no-ops — the monitor simply never reports changes, so a network
 * change needs a reconnect.
 */
class SingBoxPlatformInterface : PlatformInterface {
    @Volatile private var interfaceListener: InterfaceUpdateListener? = null

    override fun localDNSTransport(): LocalDNSTransport? = null

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = false

    override fun autoDetectInterfaceControl(fd: Int) {
        throw UnsupportedOperationException("auto-detect interface control is disabled (app package is excluded from the VPN)")
    }

    override fun openTun(options: TunOptions): Int {
        throw UnsupportedOperationException("no TUN inbound in the sing-box config")
    }

    override fun findConnectionOwner(
        ipProtocol: Int, sourceAddress: String, sourcePort: Int,
        destinationAddress: String, destinationPort: Int
    ): ConnectionOwner? {
        throw UnsupportedOperationException("connection-owner lookup is not used")
    }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        interfaceListener = listener
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        if (interfaceListener === listener) interfaceListener = null
    }

    override fun getInterfaces(): NetworkInterfaceIterator = EmptyNetworkInterfaceIterator()

    override fun underNetworkExtension(): Boolean = false

    override fun includeAllNetworks(): Boolean = false

    override fun readWIFIState(): WIFIState? = null

    override fun clearDNSCache() {}

    override fun sendNotification(notification: Notification) {}

    override fun cancelNotification(identifier: String, typeID: Int) {}

    override fun startNeighborMonitor(listener: NeighborUpdateListener) {}

    override fun closeNeighborMonitor(listener: NeighborUpdateListener) {}

    override fun registerMyInterface(name: String) {}

    override fun usePlatformShell(): Boolean = false

    override fun checkPlatformShell() {
        throw UnsupportedOperationException("platform shell is not used")
    }

    override fun openShellSession(
        user: PlatformUser, command: String, environ: StringIterator,
        term: String, rows: Int, cols: Int
    ): ShellSession? {
        throw UnsupportedOperationException("platform shell is not used")
    }

    override fun lookupUser(username: String): PlatformUser? {
        throw UnsupportedOperationException("user lookup is not used")
    }

    override fun lookupSFTPServer(): String {
        throw UnsupportedOperationException("SFTP is not used")
    }

    override fun readSystemSSHHostKey(): String {
        throw UnsupportedOperationException("SSH is not used")
    }

    override fun tailscaleHostname(): String = ""

    override fun usePlatformBridge(): Boolean = false

    override fun createBridge(options: BridgeOptions): BridgeSession? {
        throw UnsupportedOperationException("bridge is not used")
    }
}

/** Minimal [CommandServerHandler]: the app never uses the system proxy / SSH agent. */
class SingBoxCommandHandler : CommandServerHandler {
    override fun serviceStop() {}

    override fun serviceReload() {}

    override fun getSystemProxyStatus(): SystemProxyStatus? = null

    override fun setSystemProxyEnabled(enabled: Boolean) {}

    override fun triggerNativeCrash() {
        throw UnsupportedOperationException("native crash trigger is not used")
    }

    override fun writeDebugMessage(message: String) {
        AppLog.d("SingBox", message)
    }

    override fun connectSSHAgent(): Int {
        throw UnsupportedOperationException("SSH agent is not used")
    }
}

// ---- Core bridge ----------------------------------------------------

/**
 * libbox bridge (v1.14.8 CommandServer API) implementing the shared
 * [VpnCore] interface. sing-box is the ONLY core since v1.4.1, so
 * the connect path holds a [SingBoxCore] directly as a [VpnCore].
 *
 * Traffic stats: this libbox API exposes NO per-outbound byte
 * counters (stats live behind the gRPC clash API, not in the Java
 * binding), so [uplinkBytes]/[downlinkBytes] return 0. The connect
 * path should use the hev tunnel counters instead for sing-box
 * sessions: `HevTunnel.TProxyGetStats()` returns
 * [tx_packets, tx_bytes, rx_packets, rx_bytes] as CUMULATIVE totals
 * — diff them per second exactly like the existing poll diffs
 * queryStats() (which resets per call).
 */
class SingBoxCore(context: Context) : VpnCore {

    private val appContext = context.applicationContext
    private var commandServer: CommandServer? = null

    @Volatile private var running: Boolean = false

    init {
        ensureSetup(appContext)
    }

    override fun start(configJson: String): Boolean {
        return try {
            // checkConfig parses + validates the config against the
            // v1.14.8 schema, so a bad config fails here instead of
            // inside startOrReloadService.
            Libbox.checkConfig(configJson)
            val server = Libbox.newCommandServer(
                SingBoxCommandHandler(), SingBoxPlatformInterface()
            )
            server.start()
            server.startOrReloadService(configJson, OverrideOptions())
            commandServer = server
            running = true
            AppLog.d("SingBox", "core started, sing-box ${Libbox.version()}")
            true
        } catch (e: Exception) {
            AppLog.e("SingBox", "core start failed", e)
            try { commandServer?.closeService() } catch (_: Exception) { }
            try { commandServer?.close() } catch (_: Exception) { }
            commandServer = null
            running = false
            false
        }
    }

    override fun stop() {
        try { commandServer?.closeService() } catch (e: Exception) {
            AppLog.e("SingBox", "closeService failed", e)
        }
        try { commandServer?.close() } catch (e: Exception) {
            AppLog.e("SingBox", "command server close failed", e)
        } finally {
            commandServer = null
            running = false
        }
    }

    override val isRunning: Boolean
        get() = running && commandServer != null

    // No byte counters in this libbox API — see the class doc: use
    // HevTunnel.TProxyGetStats() for sing-box sessions.
    override fun uplinkBytes(): Long = 0L
    override fun downlinkBytes(): Long = 0L

    companion object {
        private val setupDone = AtomicBoolean(false)

        /**
         * Libbox.setup is process-global (base/working/temp paths +
         * the command-socket directory) — run it once. FixAndroidStack
         * is the documented Android workaround (golang/go#68760).
         * The command server listens on a unix socket inside basePath
         * (port 0), so nothing is reachable from other apps.
         */
        fun ensureSetup(context: Context) {
            if (setupDone.getAndSet(true)) return
            try {
                // The libbox .so must be loaded explicitly, or the
                // first Libbox call dies with UnsatisfiedLinkError.
                System.loadLibrary("box")
                val baseDir = File(context.filesDir, "sing-box").apply { mkdirs() }
                val tempDir = File(context.cacheDir, "sing-box-tmp").apply { mkdirs() }
                Libbox.setup(SetupOptions().apply {
                    basePath = baseDir.absolutePath
                    workingPath = baseDir.absolutePath
                    tempPath = tempDir.absolutePath
                    fixAndroidStack = true
                    commandServerListenPort = 0
                    commandServerSecret = ""
                    logMaxLines = 0
                    debug = false
                    oomKillerEnabled = false
                })
                AppLog.d("SingBox", "libbox version: ${Libbox.version()}")
            } catch (e: Exception) {
                // Let the next start() attempt surface the failure;
                // allow a retry by clearing the flag.
                setupDone.set(false)
                AppLog.e("SingBox", "libbox setup failed", e)
            }
        }
    }
}

// =====================================================================
// CONNECT PATH (v1.4.1 — migration DONE, this note replaces the old
// integration checklist):
//
//  * AioVpnService holds a SingBoxCore as a VpnCore and builds every
//    config with SingBoxConfigBuilder (all seven protocols).
//  * hev points at SingBoxConfigBuilder.SOCKS_PORT (10808, the one
//    unified SOCKS port); VpnManager.refreshIp() and Api.kt's
//    vpnAwareProxySelector() use the same constant.
//  * Stats come from HevTunnel.TProxyGetStats() (cumulative
//    [tx_packets, tx_bytes, rx_packets, rx_bytes]) — diffed per
//    second in AioVpnService — NOT from SingBoxCore.uplinkBytes()/
//    downlinkBytes(), which return 0 (no counters in this API).
//  * package-apk.py must add the libbox .so per ABI next to the
//    hev .so block:
//      with zipfile.ZipFile(libbox_aar) as aar:
//          for abi in ABIS:
//              data = aar.read(f"jni/{abi}/libbox.so")  # <-- libbox.so
//              ... ZIP_STORED as lib/{abi}/libbox.so ...
//    (libbox.aar has no assets/geoip.dat — nothing else to copy.)
//    And the manual build needs libbox's classes.jar on the kotlinc
//    classpath: classes-jars/libbox-1.14.8.jar (extracted from the AAR).
// =====================================================================