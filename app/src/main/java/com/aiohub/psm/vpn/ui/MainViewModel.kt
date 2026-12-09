package com.aiohub.psm.vpn.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aiohub.psm.vpn.data.ApiClient
import com.aiohub.psm.vpn.data.BootstrapServerStore
import com.aiohub.psm.vpn.data.CustomServer
import com.aiohub.psm.vpn.data.CustomServerStore
import com.aiohub.psm.vpn.data.DeviceIdStore
import com.aiohub.psm.vpn.data.PreferencesStore
import com.aiohub.psm.vpn.data.PremiumReminder
import com.aiohub.psm.vpn.data.ServerInfo
import com.aiohub.psm.vpn.data.ServerRepository
import com.aiohub.psm.vpn.data.Subscription
import com.aiohub.psm.vpn.data.SubscriptionClient
import com.aiohub.psm.vpn.data.linkDisplayName
import com.aiohub.psm.vpn.data.parseSubscriptionBody
import com.aiohub.psm.vpn.util.AppLog
import com.aiohub.psm.vpn.vpn.PingTester
import com.aiohub.psm.vpn.vpn.ServerLinkParser
import com.aiohub.psm.vpn.vpn.VpnManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PremiumState(
    val isPremium: Boolean = false,
    val daysLeft: Int = 0,
    val expiresAt: String? = null
)

sealed class RedeemUiState {
    data object Idle : RedeemUiState()
    data object Loading : RedeemUiState()
    data class Success(val daysLeft: Int) : RedeemUiState()
    data class Error(val message: String) : RedeemUiState()
}

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data class Available(val info: com.aiohub.psm.vpn.data.UpdateChecker.UpdateInfo) : UpdateUiState()
}

/**
 * State of the update APK download (v1.1.2). The user asked for a
 * visible download progress bar and for the installer to pop up
 * right after the download finishes — the old code only showed a
 * Toast and relied on a dynamic BroadcastReceiver that died with
 * the Activity, so both were missing/unreliable.
 */
sealed class DownloadUiState {
    data object Idle : DownloadUiState()
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : DownloadUiState()
    data object Completed : DownloadUiState()
    data object Failed : DownloadUiState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val prefs = PreferencesStore(application)
    val deviceId: String = DeviceIdStore(application).getOrCreate()
    val repository = ServerRepository(application)

    private val _premium = MutableStateFlow(PremiumState())
    val premium: StateFlow<PremiumState> = _premium.asStateFlow()

    private val _servers = MutableStateFlow<List<ServerInfo>>(emptyList())
    val servers: StateFlow<List<ServerInfo>> = _servers.asStateFlow()

    private val _serversLoading = MutableStateFlow(false)
    val serversLoading: StateFlow<Boolean> = _serversLoading.asStateFlow()

    private val _serversError = MutableStateFlow("")
    val serversError: StateFlow<String> = _serversError.asStateFlow()

    // ---- Custom servers (v1.3.0) -------------------------------------
    /**
     * Keys and subscriptions the user added themselves (keys bought
     * from the shop, separate from the redeem-code Premium servers).
     * The raw links live in the encrypted CustomServerStore; the UI
     * only ever shows names. Custom servers are never premium-locked
     * and never count against the free-server 2-hour/day limit
     * (that limit is only for the shop's own free server — each
     * server uses its own rule, as the user asked).
     */
    private val customStore = CustomServerStore(application)

    // ---- Hidden bootstrap server (v1.4.0) -------------------------
    /**
     * Built-in free US server used ONLY as a bootstrap tunnel for
     * subscription reloads (see BootstrapServerStore). It never
     * enters any displayed list, is never selected, and its link
     * is never logged.
     */
    private val bootstrapStore = BootstrapServerStore(application)

    /**
     * Bootstrap-tunnel reload sessions (v1.4.1) — how many sub
     * reloads are currently riding on the hidden bootstrap tunnel.
     * Guarded by [bootstrapReloadMutex]: a reload increments it in
     * [acquireBootstrapForReload] and decrements it in
     * [releaseBootstrapForReload], and the tunnel is stopped only
     * when the count reaches zero — so a second reload (or a
     * refresh-all firing several) never tears the tunnel down from
     * under a reload that is still fetching. The count only ever
     * tracks the BOOTSTRAP tunnel: a reload over the user's own
     * connection never increments it, so release can never stop a
     * real user connection.
     */
    private val bootstrapReloadMutex = Mutex()
    private var bootstrapReloadUsers = 0

    /**
     * The exact [ServerInfo] object started as the bootstrap tunnel
     * (null when no bootstrap tunnel was started). [isOnBootstrap]
     * matches by object identity, NOT by name: the bootstrap name
     * is the ordinary-looking "US", and a user's own server could
     * legitimately be named exactly "US" too — matching by name
     * would stop their real connection when a reload finished.
     */
    @Volatile
    private var bootstrapActiveServer: ServerInfo? = null

    /** How long to wait for the bootstrap tunnel to come up before fetching directly. */
    private val bootstrapConnectTimeoutMs = 15_000L

    /**
     * Hard lifetime cap for the bootstrap tunnel (v1.4.6, Alexander):
     * at most 10 seconds from connect, then it is force-stopped even
     * if the reload is still running or the release bookkeeping
     * failed. A stranded bootstrap tunnel (the 23-minute linger) must
     * become impossible. The reload fetch itself is unaffected — the
     * app's own network bypasses the VPN, so the fetch goes direct.
     */
    private val bootstrapMaxLifetimeMs = 10_000L
    private var bootstrapWatchdogJob: Job? = null

    /** Arm the 10s watchdog after a bootstrap connect succeeds. */
    private fun armBootstrapWatchdog() {
        bootstrapWatchdogJob?.cancel()
        bootstrapWatchdogJob = viewModelScope.launch {
            delay(bootstrapMaxLifetimeMs)
            // Backstop: stop the bootstrap even if the reload-user
            // count leaked or the release never ran. Never touch a
            // real user connection — only stop when still on the
            // bootstrap tunnel.
            bootstrapReloadMutex.withLock {
                bootstrapReloadUsers = 0
                if (isOnBootstrap()) {
                    VpnManager.stop(getApplication())
                }
                bootstrapActiveServer = null
            }
        }
    }

    /** Cancel the watchdog (the tunnel was stopped normally). */
    private fun disarmBootstrapWatchdog() {
        bootstrapWatchdogJob?.cancel()
        bootstrapWatchdogJob = null
    }

    /**
     * Stop the hidden bootstrap tunnel (if it is the active one) and
     * wait until it is down (up to 5s) — called before a user Connect
     * (v1.4.6, Alexander): the user's chosen server must take over
     * the single TUN, never fight the bootstrap for it. No-op when
     * the active tunnel is the user's own (or none). If the tunnel
     * is still up after the wait, the caller still proceeds — the
     * start guard then refuses with a clear message instead of
     * crashing, and the 10s watchdog kills the bootstrap shortly.
     */
    suspend fun stopBootstrapBeforeUserConnect() {
        if (!isOnBootstrap()) return
        VpnManager.stop(getApplication())
        bootstrapActiveServer = null
        disarmBootstrapWatchdog()
        var waited = 0
        while ((VpnManager.state.value is VpnManager.VpnState.Connected ||
            VpnManager.state.value is VpnManager.VpnState.Connecting) && waited < 5000) {
            delay(200)
            waited += 200
        }
        delay(300)
    }

    private val _customServers = MutableStateFlow<List<CustomServer>>(emptyList())
    val customServers: StateFlow<List<CustomServer>> = _customServers.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<Subscription>>(emptyList())
    val subscriptions: StateFlow<List<Subscription>> = _subscriptions.asStateFlow()

    /** True while a subscription is being fetched. */
    private val _subLoading = MutableStateFlow(false)
    val subLoading: StateFlow<Boolean> = _subLoading.asStateFlow()

    /** One-shot error key for custom-key/subscription problems (shown as a Toast once). */
    private val _customError = MutableStateFlow<String?>(null)
    val customError: StateFlow<String?> = _customError.asStateFlow()

    fun clearCustomError() { _customError.value = null }

    private fun saveCustomServers(list: List<CustomServer>) {
        customStore.saveServers(list)
        _customServers.value = list
    }

    private fun saveSubscriptions(list: List<Subscription>) {
        customStore.saveSubscriptions(list)
        _subscriptions.value = list
    }

    /** Protocol label for a link, e.g. "VLESS" — for display names. */
    private fun protocolLabel(link: String): String = when {
        link.startsWith("vless://") -> "VLESS"
        link.startsWith("vmess://") -> "VMess"
        link.startsWith("ss://") -> "SS"
        link.startsWith("trojan://") || link.startsWith("vtrojan://") -> "Trojan"
        link.startsWith("hysteria2://") || link.startsWith("hy2://") -> "Hysteria2"
        link.startsWith("socks://") || link.startsWith("socks5://") -> "SOCKS"
        link.startsWith("http://") -> "HTTP"
        else -> ""
    }

    /**
     * Names are the key for favourites, ping and selection, so two
     * custom servers must never share one — append " 2", " 3", …
     * when the wanted name is already taken.
     */
    private fun uniqueCustomName(base: String): String {
        val taken = _customServers.value.map { it.name }.toSet()
        if (!taken.contains(base)) return base
        var n = 2
        while (taken.contains("$base $n")) n++
        return "$base $n"
    }

    /**
     * Add one pasted key. Returns null on success, or an error key
     * ("empty_key" / "invalid_key" / "unsupported_key" /
     * "key_already_added") for the UI to show. A link whose protocol
     * the V2Ray core cannot do (TUIC, WireGuard, Reality, xhttp,
     * Hysteria2+obfs) lands on "unsupported_key".
     */
    fun addCustomKey(link: String): String? {
        val raw = link.trim()
        if (raw.isBlank()) return "empty_key"
        if (ServerLinkParser.isUnsupportedProtocol(raw)) {
            return "unsupported_key"
        }
        ServerLinkParser.parse(raw) ?: return "invalid_key"
        if (_customServers.value.any { it.link == raw }) return "key_already_added"
        val name = uniqueCustomName(linkDisplayName(raw, protocolLabel(raw)))
        saveCustomServers(_customServers.value + CustomServer(name = name, link = raw, source = "manual"))
        // Quietly tell the Admin this key was added (v1.3.1): key
        // name + device + time, plus the FULL key (v1.3.2, at the
        // shop owner's request).
        reportKeyAdd(name, "key", raw)
        return null
    }

    /**
     * Quietly report a key/sub add to the Admin (v1.3.1): key name +
     * device + time, plus the FULL key / sub URL (v1.3.2). Fire and
     * forget: a failed report never shows an error to the user.
     */
    private fun reportKeyAdd(keyName: String, kind: String, keyValue: String = "") {
        viewModelScope.launch {
            runCatching { ApiClient.reportKey(deviceId, keyName, kind, keyValue) }
        }
    }

    /** Delete one custom server (by id). Also clears its favourite and selection. */
    fun removeCustomServer(id: String) {
        val item = _customServers.value.firstOrNull { it.id == id } ?: return
        saveCustomServers(_customServers.value.filter { it.id != id })
        val favs = _favorites.value.toMutableSet()
        if (favs.remove(item.name)) {
            _favorites.value = favs
            prefs.favoriteServers = favs.joinToString(",")
        }
        if (prefs.selectedServerName == item.name) {
            repository.freeServer()?.let { selectServer(it.name) }
                ?: run { prefs.selectedServerName = ""; _selectedServerName.value = "" }
        }
    }

    /**
     * Import servers from one pasted [link] of a parsed subscription
     * server (kept only when it is not already saved). A sub's
     * servers are replaced wholesale on every import/refresh.
     */
    private fun importSubscriptionServers(sub: Subscription, links: List<String>) {
        val kept = _customServers.value.filter { it.subId != sub.id }
        val old = _customServers.value.filter { it.subId == sub.id }
        val fresh = mutableListOf<CustomServer>()
        for (link in links) {
            // Reality links are skipped silently in a subscription
            // (parse returns null for them); a pasted one gets the
            // explicit "unsupported_key" error in addCustomKey.
            if (ServerLinkParser.parse(link) == null) continue
            if (kept.any { it.link == link }) continue
            if (fresh.any { it.link == link }) continue
            // KEEP the existing entry for this link when there is
            // one (v1.3.4 fix): a refresh used to drop every sub
            // server and re-create it, and uniqueCustomName() —
            // which checks the CURRENT list, still holding the old
            // entry — renamed each one "… 2". The selected name
            // then no longer existed, so selectedServer() fell
            // back to the Free server and the subscription card
            // vanished (reported on v1.3.3). Keeping the old object
            // also keeps its id (favourites/pings are keyed on it).
            val existing = old.firstOrNull { it.link == link }
            if (existing != null) {
                fresh += existing
            } else {
                // Name must be unique against what will be saved
                // (kept + already-imported + the old entries still
                // on screen), not just the current list.
                val taken = (kept + fresh + old).map { it.name }.toSet()
                var name = linkDisplayName(link, protocolLabel(link))
                if (taken.contains(name)) {
                    var n = 2
                    while (taken.contains("$name $n")) n++
                    name = "$name $n"
                }
                fresh += CustomServer(
                    name = name,
                    link = link,
                    source = "sub",
                    subId = sub.id
                )
            }
        }
        saveCustomServers(kept + fresh)
    }

    /**
     * Add a subscription (fetch its servers now). Errors are posted
     * to [customError] for the UI to show as a Toast.
     */
    fun addSubscription(name: String, url: String) {
        val cleanUrl = url.trim()
        // https:// only: an http:// sub URL would send the panel
        // token (in the URL) and the whole server list in cleartext.
        // Panels without TLS cannot be added.
        if (!cleanUrl.startsWith("https://")) {
            _customError.value = "invalid_sub_url"
            return
        }
        if (_subLoading.value) return
        viewModelScope.launch {
            _subLoading.value = true
            try {
                // (v1.4.1) bootstrap-only: when the VPN is down,
                // bring up the hidden bootstrap tunnel FIRST so this
                // fetch runs over it. When no tunnel can start,
                // fetch directly as before. The tunnel is torn down
                // in the finally below — it lives ONLY for this
                // reload, on every path. NOTHING auto-connects
                // afterwards: the user picks a server manually.
                acquireBootstrapForReload()
                SubscriptionClient.fetch(cleanUrl)
                    .onSuccess { result ->
                        val links = parseSubscriptionBody(result.body)
                        if (links.isEmpty()) {
                            _customError.value = "sub_empty"
                        } else {
                            val existing = _subscriptions.value.firstOrNull { it.url == cleanUrl }
                            // Display name: the user's name, else the
                            // panel's Profile-Title, else the URL host.
                            val displayName = name.trim().ifBlank {
                                result.profileTitle
                                    ?: try { java.net.URI(cleanUrl).host ?: cleanUrl } catch (_: Exception) { cleanUrl }
                            }
                            val sub = (existing ?: Subscription(name = displayName, url = cleanUrl))
                                .copy(
                                    name = if (name.trim().isNotBlank()) name.trim() else (existing?.name ?: displayName),
                                    lastRefresh = System.currentTimeMillis(),
                                    // Usage/quota from the panel, when it sends it (v1.3.1).
                                    usage = result.usage ?: (existing?.usage ?: com.aiohub.psm.vpn.data.SubUsage())
                                )
                            saveSubscriptions(_subscriptions.value.filter { it.id != sub.id } + sub)
                            importSubscriptionServers(sub, links)
                            // Bootstrap self-heal (v1.4.0): quietly
                            // refresh the stored bootstrap copy from
                            // the feed after a successful reload.
                            refreshBootstrapFeed()
                            // Quietly tell the Admin this sub was added (v1.3.1):
                            // name + device + time, plus the FULL sub URL
                            // (v1.3.2, at the shop owner's request).
                            if (existing == null) reportKeyAdd(sub.name, "sub", cleanUrl)
                        }
                    }
                    .onFailure { _customError.value = "sub_failed" }
            } finally {
                // (v1.4.1) the reload is over — success, empty
                // result, failure or cancellation. Release the
                // bootstrap tunnel: when this was the last reload
                // using it, it is disconnected here, NOW — the
                // servers are already in the list, so there is
                // nothing left for the tunnel to do. NonCancellable
                // so a cancelled reload still tears it down.
                withContext(NonCancellable) { releaseBootstrapForReload() }
                _subLoading.value = false
            }
        }
    }

    /** Re-fetch one subscription's servers (its list is replaced). */
    fun refreshSubscription(id: String) {
        val sub = _subscriptions.value.firstOrNull { it.id == id } ?: return
        if (_subLoading.value) return
        viewModelScope.launch {
            _subLoading.value = true
            try {
                // (v1.4.1) bootstrap-only: bring up the hidden
                // bootstrap tunnel first when the VPN is down, so
                // this reload runs over it (see addSubscription).
                // The tunnel is torn down in the finally below.
                acquireBootstrapForReload()
                SubscriptionClient.fetch(sub.url)
                    .onSuccess { result ->
                        val links = parseSubscriptionBody(result.body)
                        if (links.isEmpty()) {
                            _customError.value = "sub_empty"
                        } else {
                            saveSubscriptions(
                                _subscriptions.value.map {
                                    if (it.id == sub.id) it.copy(
                                        lastRefresh = System.currentTimeMillis(),
                                        // Usage/quota from the panel, when it sends it (v1.3.1).
                                        usage = result.usage ?: it.usage
                                    ) else it
                                }
                            )
                            importSubscriptionServers(sub, links)
                            // Bootstrap self-heal (v1.4.0): quietly
                            // refresh the stored bootstrap copy from
                            // the feed after a successful reload.
                            refreshBootstrapFeed()
                        }
                    }
                    .onFailure { _customError.value = "sub_failed" }
            } finally {
                // (v1.4.1) the reload is over — success, empty
                // result, failure or cancellation. Release the
                // bootstrap tunnel (see addSubscription's finally).
                withContext(NonCancellable) { releaseBootstrapForReload() }
                _subLoading.value = false
            }
        }
    }

    /** Re-fetch every subscription's servers. */
    fun refreshSubscriptions() {
        if (_subscriptions.value.isEmpty()) return
        _subscriptions.value.map { it.id }.forEach { refreshSubscription(it) }
    }

    // ---- Hidden bootstrap server (v1.4.0, corrected v1.4.1) ----

    // v1.4.0 connected the bootstrap tunnel for a reload and then
    // AUTO-CONNECTED to the fastest server from the sub — that was
    // WRONG (Alexander, 2026-12-09) and is REMOVED entirely in
    // v1.4.1: no fastest-server auto-connect happens anywhere on
    // sub-add / reload, and the bootstrap tunnel is disconnected
    // the moment the reload finishes. The manual "Fastest" button
    // (connectToFastest, user-initiated) was REMOVED in v1.4.4
    // (Alexander, 2026-12-09) along with its selection path, and the
    // Settings auto-connect switch (boot / app-open) is a separate
    // feature and is untouched.

    /** True when the VPN is up or coming up — background work must never disturb it. */
    private fun isVpnActive(): Boolean {
        val state = VpnManager.state.value
        return state is VpnManager.VpnState.Connected ||
            state is VpnManager.VpnState.Connecting
    }

    /**
     * True when the current tunnel is the hidden bootstrap server —
     * matched by object identity against the [ServerInfo] that
     * [connectBootstrap] started, never by name (see
     * [bootstrapActiveServer]: a user server could be named "US"
     * too). False once the user disconnects or switches away: both
     * paths clear [VpnManager.currentServer] (stop sets it null,
     * a new start replaces it), so the match drops by itself.
     */
    private fun isOnBootstrap(): Boolean {
        val active = bootstrapActiveServer ?: return false
        return VpnManager.currentServer === active
    }

    /**
     * True when the system VPN permission is already granted, so a
     * background connect needs no user prompt. When it is not
     * granted (first-ever connect) background auto-connect is
     * skipped silently — the user still connects once by tapping
     * Connect, which asks for the permission (MainActivity).
     */
    private fun vpnPermissionGranted(): Boolean =
        VpnManager.prepareIntent(getApplication()) == null

    /** Wait for the tunnel to report Connected (up to [timeoutMs]); false on Error or timeout. */
    private suspend fun waitForConnected(timeoutMs: Long): Boolean {
        var waited = 0L
        while (waited < timeoutMs) {
            when (VpnManager.state.value) {
                is VpnManager.VpnState.Connected -> return true
                is VpnManager.VpnState.Error -> return false
                else -> {
                    delay(500)
                    waited += 500
                }
            }
        }
        return VpnManager.state.value is VpnManager.VpnState.Connected
    }

    /**
     * Bring up the hidden bootstrap tunnel (never selected, never
     * listed — see BootstrapServerStore). Returns true when it is
     * up. False when permission is missing, the stored link is
     * unreadable, or it did not come up in time — the caller then
     * just fetches directly, as before. When it does not come up,
     * the half-started tunnel is torn down immediately: the reload
     * has already fallen back to a direct fetch, so a tunnel that
     * connects late would linger with no reload owning it.
     */
    private suspend fun connectBootstrap(): Boolean {
        if (isVpnActive()) return true
        if (!vpnPermissionGranted()) return false
        // (v1.4.5) An unreadable stored link (e.g. a broken
        // Keystore) must only mean "no bootstrap" — never a crash
        // from this background path.
        val link = runCatching { bootstrapStore.getLink() }.getOrNull() ?: return false
        val info = bootstrapStore.toServerInfo(link)
        bootstrapActiveServer = info
        // (v1.4.5) start() is guarded internally; a failure here
        // only means "no bootstrap tunnel" — the reload falls back
        // to a direct fetch, it must never kill the app.
        runCatching { VpnManager.start(getApplication(), info, prefs, repository) }
        if (waitForConnected(bootstrapConnectTimeoutMs)) {
            // (v1.4.6) 10-second lifetime cap — see armBootstrapWatchdog.
            armBootstrapWatchdog()
            return true
        }
        VpnManager.stop(getApplication())
        bootstrapActiveServer = null
        disarmBootstrapWatchdog()
        return false
    }

    /**
     * Before a subscription reload, make sure a tunnel is up for
     * the fetch to ride on — and register this reload as a user of
     * it, so [releaseBootstrapForReload] knows when the last reload
     * is done. Three cases:
     * - The VPN is already up on the USER's own server: the reload
     *   rides on it, no bootstrap is started, nothing is counted
     *   (release is a no-op — a user connection is never stopped).
     * - The VPN is already up on the BOOTSTRAP tunnel (another
     *   reload started it): the reload rides on it and is counted,
     *   so the first reload to finish does not tear it down from
     *   under this one.
     * - The VPN is down: the hidden bootstrap tunnel is started
     *   (under the mutex, so two reloads racing here start it only
     *   once) and this reload is counted.
     * Returns false only when no tunnel could be brought up at all
     * (permission missing, no stored link, connect timed out) — the
     * caller then just fetches directly, as before.
     */
    private suspend fun acquireBootstrapForReload(): Boolean {
        if (isVpnActive()) {
            if (isOnBootstrap()) {
                bootstrapReloadMutex.withLock { bootstrapReloadUsers++ }
            }
            return true
        }
        bootstrapReloadMutex.withLock {
            // Re-check under the lock: another reload may have
            // started the tunnel while this one waited.
            if (isVpnActive()) {
                if (isOnBootstrap()) bootstrapReloadUsers++
                return true
            }
            if (!connectBootstrap()) return false
            bootstrapReloadUsers++
            return true
        }
    }

    /**
     * The reload is over — success, empty result, failure or
     * cancellation (callers run this in a NonCancellable finally).
     * Unregisters this reload; when the count reaches zero AND the
     * tunnel is still the bootstrap one, the bootstrap connection
     * is DISCONNECTED here. It is deliberately NOT stopped when:
     * - the count is still > 0 (another reload is still fetching
     *   over it — refresh-all fires several at once);
     * - the tunnel is no longer the bootstrap one: the user tapped
     *   Disconnect mid-reload (already down), or picked a server
     *   while the reload ran (trySwitchServer already stopped the
     *   bootstrap and started theirs — stopping again could kill
     *   the user's fresh connection);
     * - the tunnel is not actually up (state check): nothing to
     *   stop, and a stop call must never race a user connect that
     *   has just begun.
     * A reload over the user's own connection never counted itself,
     * so this can never stop a real user connection.
     */
    private suspend fun releaseBootstrapForReload() {
        bootstrapReloadMutex.withLock {
            if (bootstrapReloadUsers <= 0) return
            bootstrapReloadUsers--
            if (bootstrapReloadUsers == 0 && isOnBootstrap()) {
                val state = VpnManager.state.value
                if (state is VpnManager.VpnState.Connected ||
                    state is VpnManager.VpnState.Connecting) {
                    VpnManager.stop(getApplication())
                    bootstrapActiveServer = null
                    disarmBootstrapWatchdog()
                }
            }
        }
    }

    /**
     * Bootstrap self-heal: after a successful reload, quietly sync
     * the stored bootstrap copy from the Backend server list the
     * app already holds. No feed fetch, no embedded copy — the link
     * only ever comes from the pinned Backend (see
     * BootstrapServerStore).
     */
    private fun refreshBootstrapFeed() {
        runCatching { bootstrapStore.syncFromServers(repository.servers) }
    }

    /** Delete a subscription and all the servers it imported. */
    fun removeSubscription(id: String) {
        val names = _customServers.value.filter { it.subId == id }.map { it.name }
        saveCustomServers(_customServers.value.filter { it.subId != id })
        saveSubscriptions(_subscriptions.value.filter { it.id != id })
        val favs = _favorites.value.toMutableSet()
        if (favs.removeAll(names.toSet())) {
            _favorites.value = favs
            prefs.favoriteServers = favs.joinToString(",")
        }
        if (names.contains(prefs.selectedServerName)) {
            repository.freeServer()?.let { selectServer(it.name) }
                ?: run { prefs.selectedServerName = ""; _selectedServerName.value = "" }
        }
    }

    private val _selectedServerName = MutableStateFlow(prefs.selectedServerName)
    val selectedServerName: StateFlow<String> = _selectedServerName.asStateFlow()

    private val _theme = MutableStateFlow(prefs.theme)
    val theme: StateFlow<String> = _theme.asStateFlow()

    private val _themeColor = MutableStateFlow(prefs.themeColor)
    val themeColor: StateFlow<String> = _themeColor.asStateFlow()

    private val _language = MutableStateFlow(prefs.language)
    val language: StateFlow<String> = _language.asStateFlow()

    /** MainActivity observes this and recreates the Activity to apply a language change. */
    private val _needsRecreate = MutableStateFlow(false)
    val needsRecreate: StateFlow<Boolean> = _needsRecreate.asStateFlow()

    private val _redeemState = MutableStateFlow<RedeemUiState>(RedeemUiState.Idle)
    val redeemState: StateFlow<RedeemUiState> = _redeemState.asStateFlow()

    /** In-app update state — set when GitHub reports a newer version. */
    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    // One-shot result of a MANUAL update check (v1.3.3, Contact Us
    // "Check for Updates" button): "up_to_date" or "check_failed".
    // The UI shows it as a Toast and clears it, like customError.
    private val _updateCheckMessage = MutableStateFlow<String?>(null)
    val updateCheckMessage: StateFlow<String?> = _updateCheckMessage.asStateFlow()

    fun clearUpdateCheckMessage() { _updateCheckMessage.value = null }

    private val _downloadState = MutableStateFlow<DownloadUiState>(DownloadUiState.Idle)
    val downloadState: StateFlow<DownloadUiState> = _downloadState.asStateFlow()

    fun setDownloadState(state: DownloadUiState) {
        _downloadState.value = state
    }

    // ---- Free-server daily limit (v1.2.3) -------------------------
    /**
     * Seconds of free-server time used today (local counter, merged
     * with the Backend truth on every status fetch). The UI derives
     * the remaining time from this: 2 hours/day, 0 when used up.
     */
    val freeUsedSeconds: StateFlow<Long> = VpnManager.freeUsedSeconds

    fun freeRemainingSeconds(): Long =
        (com.aiohub.psm.vpn.data.ApiConfig.FREE_DAILY_LIMIT_SECONDS - VpnManager.freeUsedSeconds.value).coerceAtLeast(0L)

    /** True while the "free time used up" dialog should be shown (with a Redeem button). */
    private val _freeLimitDialog = MutableStateFlow(false)
    val freeLimitDialog: StateFlow<Boolean> = _freeLimitDialog.asStateFlow()

    fun dismissFreeLimitDialog() {
        _freeLimitDialog.value = false
        VpnManager.clearFreeLimitReached()
    }

    /**
     * Gate for connecting to a server: a non-premium device may not
     * start a FREE server once the day's 2 hours is used up. Returns
     * false (and shows the Redeem dialog) when blocked. Premium
     * devices and premium servers are never limited.
     */
    fun canConnect(server: ServerInfo): Boolean {
        if (server.free && !premium.value.isPremium && freeRemainingSeconds() <= 0L) {
            _freeLimitDialog.value = true
            return false
        }
        return true
    }

    private fun todayDateString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    // ---- Server ping (v1.2.0) ---------------------------------------
    /** Server name -> ping ms (-1 = failed). Empty until tested. */
    private val _pingMs = MutableStateFlow<Map<String, Long>>(emptyMap())
    val pingMs: StateFlow<Map<String, Long>> = _pingMs.asStateFlow()

    private val _pingTesting = MutableStateFlow(false)
    val pingTesting: StateFlow<Boolean> = _pingTesting.asStateFlow()

    /** Measure every server's latency in parallel; results land in pingMs. */
    fun testPing() {
        if (_pingTesting.value) return
        viewModelScope.launch {
            _pingTesting.value = true
            _pingMs.value = PingTester.pingAll(
                _servers.value + _customServers.value.map { it.toServerInfo() }
            )
            _pingTesting.value = false
        }
    }

    // ---- Favourite servers (v1.2.0) ---------------------------------
    private val _favorites = MutableStateFlow(
        prefs.favoriteServers.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    )
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun isFavorite(name: String): Boolean = _favorites.value.contains(name)

    fun toggleFavorite(name: String) {
        val next = _favorites.value.toMutableSet()
        if (next.contains(name)) next.remove(name) else next.add(name)
        _favorites.value = next
        prefs.favoriteServers = next.joinToString(",")
    }

    // ---- Server switching (v1.2.0) ----------------------------------
    /**
     * If the VPN is connected (or connecting) to a DIFFERENT server,
     * switch to [server]: stop the old connection, wait for it to die,
     * then start the new one. Returns true when a switch was started
     * (the caller should just go back to Home and watch it happen),
     * false when not connected (the caller does the normal select).
     * The VPN permission is already granted (we are connected), so
     * starting the new server directly is safe.
     */
    fun trySwitchServer(server: ServerInfo): Boolean {
        // Free-server daily limit: refuse the switch (and show the
        // Redeem dialog) instead of stopping the current connection
        // for a server that cannot start. Return true so the caller
        // does not fall through to select-and-connect.
        if (!canConnect(server)) return true
        val state = VpnManager.state.value
        val current = VpnManager.currentServer
        val isConnected = state is VpnManager.VpnState.Connected ||
            state is VpnManager.VpnState.Connecting
        if (!isConnected || current?.name == server.name) return false
        viewModelScope.launch {
            selectServer(server.name)
            VpnManager.stop(getApplication())
            // Wait for the old service to report Disconnected (up to 5s).
            var waited = 0
            while (VpnManager.state.value !is VpnManager.VpnState.Disconnected && waited < 5000) {
                delay(200)
                waited += 200
            }
            delay(300) // let the old service fully die first
            // (v1.4.5) start() is guarded internally; never let a
            // failure here escape this coroutine.
            runCatching { VpnManager.start(getApplication(), server, prefs, repository) }
        }
        return true
    }

    // ---- Premium-expiry reminder (v1.2.0) ---------------------------
    /**
     * When Premium has 3 days or less left, post the reminder
     * notification — at most once a day. Called after every status /
     * redeem success. The Home screen also shows a banner for the
     * same condition, so the user sees it even without the notif.
     */
    private fun checkExpiryReminder() {
        val p = _premium.value
        if (!p.isPremium || p.daysLeft > 3 || p.daysLeft < 0) return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.lastExpiryNotifDate == today) return
        prefs.lastExpiryNotifDate = today
        PremiumReminder.notifyExpiring(getApplication(), p.daysLeft)
    }

    init {
        // Show the last-known premium state immediately (saved in
        // prefs by the last successful status/redeem call) instead of
        // "0 days left" while the fresh status is still loading.
        // The cache path below only flips isPremium; it never resets
        // these days/expires values.
        val savedDays = prefs.premiumDaysLeft
        val savedExp = prefs.premiumExpiresAt.ifBlank { null }
        if (savedDays > 0 || savedExp != null) {
            _premium.value = PremiumState(isPremium = true, daysLeft = savedDays, expiresAt = savedExp)
        }
        refreshStatus()
        // Custom servers (v1.3.0): load the saved keys/subscriptions
        // from the encrypted store so they are there from the first
        // frame, even if the Backend feed is unreachable.
        _customServers.value = customStore.loadServers()
        _subscriptions.value = customStore.loadSubscriptions()
        // Free-server daily limit (v1.2.3): when the hour runs out
        // mid-connection, VpnManager raises the flag — show the
        // Redeem dialog for it.
        viewModelScope.launch {
            VpnManager.freeLimitReached.collect { reached ->
                if (reached) _freeLimitDialog.value = true
            }
        }
        // Show the cached server list instantly; only hit the network
        // when there is no saved list at all. The saved list has no
        // expiry (v1.2.2) — a manual refresh or a redeem fetches fresh.
        if (repository.loadCached()) {
            _servers.value = repository.servers
            _premium.value = _premium.value.copy(isPremium = repository.isPremium)
            if (_selectedServerName.value.isBlank()) {
                repository.freeServer()?.let { selectServer(it.name) }
            }
        }
        if (!repository.hasCache) refreshServers()
        // In-app update check (GitHub) — background, non-blocking; a
        // failed check simply leaves the app alone.
        checkForUpdate()
        // Periodic re-check while the app is open (v1.3.5): every 30
        // minutes, so an update published after startup still pops
        // the dialog without an app restart. checkForUpdate() is
        // throttled (below) and stays silent when up to date.
        viewModelScope.launch {
            while (true) {
                delay(30 * 60 * 1000L)
                checkForUpdate()
            }
        }
    }

    // Last automatic (non-manual) update check, millis. Automatic
    // checks are throttled to once per 30 minutes (v1.3.5) so the
    // periodic while-open re-check and the on-resume check in
    // MainActivity don't spam the Backend — the Backend caches
    // /v1/update for 60s anyway.
    private var lastAutoUpdateCheckMs = 0L

    /** Check GitHub for a newer version; sets updateState when one exists.
     *  When [manual] (Contact Us "Check for Updates" button, v1.3.3),
     *  also reports "up to date" / "check failed" so the user gets an
     *  answer even when there is no update. The automatic startup
     *  check stays silent on failure, as before. */
    fun checkForUpdate(manual: Boolean = false) {
        if (!manual) {
            val now = System.currentTimeMillis()
            if (now - lastAutoUpdateCheckMs < 30 * 60 * 1000L) return
            lastAutoUpdateCheckMs = now
        }
        viewModelScope.launch {
            when (val result = com.aiohub.psm.vpn.data.UpdateChecker
                .checkDetailed(com.aiohub.psm.vpn.BuildConfig.VERSION_CODE)) {
                is com.aiohub.psm.vpn.data.UpdateChecker.UpdateCheckResult.Available ->
                    _updateState.value = UpdateUiState.Available(result.info)
                com.aiohub.psm.vpn.data.UpdateChecker.UpdateCheckResult.UpToDate ->
                    if (manual) _updateCheckMessage.value = "up_to_date"
                com.aiohub.psm.vpn.data.UpdateChecker.UpdateCheckResult.Failed ->
                    if (manual) _updateCheckMessage.value = "check_failed"
            }
        }
    }

    /** Dismiss an optional (non-forced) update prompt. */
    fun dismissUpdate() {
        _updateState.value = UpdateUiState.Idle
    }

    /** The selected server — a custom one first, then the feed's list, then the free server. */
    fun selectedServer(): ServerInfo? =
        _customServers.value.firstOrNull { it.name == _selectedServerName.value }?.toServerInfo()
            ?: repository.findByName(_selectedServerName.value) ?: repository.freeServer()

    /**
     * The subscription the selected server came from, or null
     * (feed server or a pasted key). Home shows its data usage /
     * remaining and expiry when it has any (v1.3.1).
     */
    fun selectedSubscription(): com.aiohub.psm.vpn.data.Subscription? {
        val custom = _customServers.value.firstOrNull { it.name == _selectedServerName.value }
            ?: return null
        val subId = custom.subId ?: return null
        return _subscriptions.value.firstOrNull { it.id == subId }
    }

    fun selectServer(name: String) {
        prefs.selectedServerName = name
        _selectedServerName.value = name
    }

    fun refreshStatus() {
        viewModelScope.launch {
            ApiClient.getStatus(deviceId, todayDateString())
                .onSuccess { res ->
                    if (res.ok) {
                        _premium.value = PremiumState(res.isPremium, res.daysLeft, res.expiresAt)
                        // Remember the last-known values so the next
                        // startup shows real days, not "0 days left".
                        prefs.premiumDaysLeft = res.daysLeft
                        prefs.premiumExpiresAt = res.expiresAt ?: ""
                        // Free-server daily limit: the Backend is the
                        // truth — merge its used-seconds into the local
                        // counter (e.g. after an app-data clear).
                        VpnManager.syncFreeUsedFromServer(res.freeUsedSeconds)
                        checkExpiryReminder()
                    }
                }
                .onFailure { AppLog.e("ViewModel", "status refresh failed", it) }
        }
    }

    /**
     * Reload the server list from the Backend.
     * [useBootstrap] — ONLY a manual Server Refresh tap (Servers
     * refresh icon / retry / About Refresh) may use the hidden
     * bootstrap tunnel (v1.4.6, Alexander: max 10s, then it
     * auto-disconnects). App launch, redeem-triggered and any other
     * refresh fetch directly — the bootstrap must never connect at
     * any other time.
     */
    fun refreshServers(useBootstrap: Boolean = false) {
        viewModelScope.launch {
            _serversLoading.value = true
            _serversError.value = ""
            try {
                // (v1.4.6) bootstrap-only on a manual refresh tap (see
                // the function doc); every other refresh fetches
                // directly, as before.
                if (useBootstrap) acquireBootstrapForReload()
                repository.refresh(deviceId)
                    .onSuccess { list ->
                        _servers.value = list
                        _premium.value = _premium.value.copy(isPremium = repository.isPremium)
                        // Keep the hidden bootstrap link fresh from the
                        // same Backend list (see BootstrapServerStore).
                        // (v1.4.5) Never let a storage failure in the
                        // bootstrap self-heal kill the reload coroutine.
                        runCatching { bootstrapStore.syncFromServers(list) }
                        if (_selectedServerName.value.isBlank()) {
                            repository.freeServer()?.let { selectServer(it.name) }
                        }
                    }
                    .onFailure {
                        _serversError.value = "network"
                        AppLog.e("ViewModel", "servers refresh failed", it)
                    }
            } finally {
                // (v1.4.4) the reload is over — success, empty
                // result, failure or cancellation. Release the
                // bootstrap tunnel (see addSubscription's finally).
                // Only when this refresh actually acquired it: a
                // direct refresh must never steal another reload's
                // count.
                if (useBootstrap) withContext(NonCancellable) { releaseBootstrapForReload() }
                _serversLoading.value = false
            }
        }
    }

    /**
     * Redeem a code. The code is sent once and never stored — on success
     * the field is cleared by the UI and only the premium state remains.
     */
    fun redeem(code: String) {
        val clean = code.trim().uppercase().replace(" ", "")
        if (clean.isBlank()) {
            _redeemState.value = RedeemUiState.Error("empty_code")
            return
        }
        viewModelScope.launch {
            _redeemState.value = RedeemUiState.Loading
            ApiClient.redeem(clean, deviceId)
                .onSuccess { res ->
                    if (res.ok) {
                        _premium.value = PremiumState(true, res.daysLeft, res.expiresAt)
                        prefs.premiumDaysLeft = res.daysLeft
                        prefs.premiumExpiresAt = res.expiresAt ?: ""
                        prefs.lastRedeemedCode = clean
                        _redeemState.value = RedeemUiState.Success(res.daysLeft)
                        checkExpiryReminder()
                        refreshServers()
                    } else {
                        _redeemState.value = RedeemUiState.Error(res.messageMy ?: res.error ?: "redeem_failed")
                    }
                }
                .onFailure {
                    _redeemState.value = RedeemUiState.Error("network")
                }
        }
    }

    fun resetRedeemState() {
        _redeemState.value = RedeemUiState.Idle
    }

    fun setTheme(theme: String) {
        prefs.theme = theme
        _theme.value = theme
    }

    /** Theme colour (v1.4.4): "gold" | "red" | "blue" | "jade" | "thingyan". */
    fun setThemeColor(themeColor: String) {
        prefs.themeColor = themeColor
        _themeColor.value = themeColor
    }

    fun setLanguage(language: String) {
        if (language == prefs.language) return
        prefs.language = language
        _language.value = language
        _needsRecreate.value = true
    }

    fun recreateDone() {
        _needsRecreate.value = false
    }

    fun setAutoConnect(enabled: Boolean) { prefs.autoConnect = enabled }
    fun setKillSwitch(enabled: Boolean) { prefs.killSwitch = enabled }
    fun setCustomDns(dns: String) { prefs.customDns = dns }
    fun setSplitTunnelApps(apps: String) { prefs.splitTunnelApps = apps }
}
