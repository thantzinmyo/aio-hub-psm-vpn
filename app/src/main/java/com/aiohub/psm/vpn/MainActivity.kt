package com.aiohub.psm.vpn

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aiohub.psm.vpn.data.PreferencesStore
import com.aiohub.psm.vpn.data.ServerInfo
import com.aiohub.psm.vpn.data.UpdateDownloadReceiver
import com.aiohub.psm.vpn.ui.ContactScreen
import com.aiohub.psm.vpn.ui.DownloadUiState
import com.aiohub.psm.vpn.ui.AboutSettingsScreen
import com.aiohub.psm.vpn.ui.AppearanceSettingsScreen
import com.aiohub.psm.vpn.ui.ConnectionSettingsScreen
import com.aiohub.psm.vpn.ui.ContactScreen
import com.aiohub.psm.vpn.ui.HomeScreen
import com.aiohub.psm.vpn.ui.MainViewModel
import com.aiohub.psm.vpn.ui.PrivacySettingsScreen
import com.aiohub.psm.vpn.ui.RedeemScreen
import com.aiohub.psm.vpn.ui.Screen
import com.aiohub.psm.vpn.ui.ServersScreen
import com.aiohub.psm.vpn.ui.SettingsScreen
import com.aiohub.psm.vpn.ui.SplashScreen
import com.aiohub.psm.vpn.ui.UpdateUiState
import com.aiohub.psm.vpn.ui.theme.Accent
import com.aiohub.psm.vpn.ui.theme.AccentLight
import com.aiohub.psm.vpn.ui.theme.AccentText
import com.aiohub.psm.vpn.ui.theme.AioHubTheme
import com.aiohub.psm.vpn.ui.theme.GradientBackground
import com.aiohub.psm.vpn.ui.theme.OnAccent
import com.aiohub.psm.vpn.ui.theme.accentPalette
import com.aiohub.psm.vpn.vpn.VpnManager
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Applies the saved language (Myanmar / English) to a Context. */
object LocaleHelper {
    fun applyLanguage(context: Context, lang: String): Context {
        val locale = Locale(lang)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var pendingServer: ServerInfo? = null

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            // (v1.4.5) never let a start failure escape to the UI
            // thread — VpnManager.start is already guarded, this is
            // belt and braces.
            pendingServer?.let { runCatching { VpnManager.start(this, it, viewModel.prefs, viewModel.repository) } }
        }
        pendingServer = null
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Proceed regardless — notification is informational only. */ }

    // ---- First-launch permissions (v1.4.0) ---------------------------
    // On the very first open, ask for everything the app needs in one
    // go: VPN permission, notification permission (API 33+) and the
    // "Install unknown apps" allowance for the in-app updater. Asked
    // ONCE — the flag below is set the moment the user taps Continue
    // (or Skip), so the flow never re-appears, even if the app is
    // killed mid-chain. Denying any step never blocks the Home
    // screen; the connect-time flow in connectToServer() stays as the
    // fallback for VPN + notifications, and the updater still asks
    // for "Install unknown apps" when an update is actually
    // downloaded (launchApkInstaller).
    // Own tiny prefs file — deliberately NOT PreferencesStore, so no
    // data/ file is touched.
    private val firstLaunchPrefs by lazy {
        getSharedPreferences("aio_hub_first_launch", Context.MODE_PRIVATE)
    }
    private val firstLaunchDone: Boolean
        get() = firstLaunchPrefs.getBoolean("permissions_asked", false)
    private fun markFirstLaunchDone() {
        firstLaunchPrefs.edit().putBoolean("permissions_asked", true).apply()
    }

    // Intro dialog state (shown on Home on first launch only).
    private var showFirstLaunchDialog by mutableStateOf(false)
    // "Install unknown apps" step dialog state.
    private var showInstallAppsDialog by mutableStateOf(false)
    // True while the first-launch chain is between its prompts, so
    // auto-connect (below) waits instead of prompting for the same
    // VPN permission a second time.
    private var firstLaunchChainActive by mutableStateOf(false)
    // True if the user denied VPN in the first-launch chain — auto-
    // connect skips this session rather than re-prompting at once.
    private var firstLaunchVpnDenied = false

    // First-launch chain. Each step advances to the next regardless
    // of grant/deny — the user is never stuck, and Home is never
    // blocked.
    private val firstLaunchVpnLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) firstLaunchVpnDenied = true
        requestNotificationPermissionFirstLaunch()
    }

    private val firstLaunchNotificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { maybeAskInstallAppsFirstLaunch() }

    /** Entry point: user tapped Continue on the intro dialog. */
    private fun startFirstLaunchPermissions() {
        // Ask once: set the flag now, before any prompt, so the flow
        // never re-appears even if the app is killed mid-chain.
        markFirstLaunchDone()
        showFirstLaunchDialog = false
        firstLaunchChainActive = true
        requestVpnPermissionFirstLaunch()
    }

    /** Entry point: user tapped Skip (or dismissed) the intro dialog. */
    private fun skipFirstLaunchPermissions() {
        markFirstLaunchDone()
        showFirstLaunchDialog = false
    }

    /** Step 1: VPN permission (VpnService.prepare). */
    private fun requestVpnPermissionFirstLaunch() {
        val prep = VpnManager.prepareIntent(this)
        if (prep != null) {
            firstLaunchVpnLauncher.launch(prep)
        } else {
            // Already granted — skip straight to notifications.
            requestNotificationPermissionFirstLaunch()
        }
    }

    /** Step 2: notification permission (API 33+ only). */
    private fun requestNotificationPermissionFirstLaunch() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            firstLaunchNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            maybeAskInstallAppsFirstLaunch()
        }
    }

    /** Step 3: "Install unknown apps" for the in-app updater. */
    private fun maybeAskInstallAppsFirstLaunch() {
        // Steps 1–2 are settled now, so auto-connect may proceed.
        firstLaunchChainActive = false
        val canInstall = try {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                packageManager.canRequestPackageInstalls()
        } catch (_: Exception) {
            true
        }
        // Already allowed (or pre-O, where no such setting exists):
        // nothing left to ask.
        if (canInstall) return
        // REQUEST_INSTALL_PACKAGES is not a runtime permission — it
        // is granted in system Settings, so offer the setting instead
        // of opening it unannounced.
        showInstallAppsDialog = true
    }

    override fun attachBaseContext(newBase: Context) {
        val lang = PreferencesStore(newBase).language
        super.attachBaseContext(LocaleHelper.applyLanguage(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // NOTE: screenshots are ALLOWED (no FLAG_SECURE) — the user
        // asked to remove the screenshot block.
        // (v1.1.2) The update-download receiver is now manifest
        // registered (UpdateDownloadReceiver) — the old dynamic
        // receiver died with this Activity, so a download that
        // finished while the app was in the background never opened
        // the installer.
        setContent { AioHubAppContent() }
        // First-launch permissions (v1.4.0): ask once, on first open.
        // The dialog itself renders only on the Home route (see
        // AioHubAppContent), so it never covers the splash screen.
        if (!firstLaunchDone) showFirstLaunchDialog = true
    }

    override fun onResume() {
        super.onResume()
        // Update check when the app comes back to the foreground
        // (v1.3.5): an update published while the app was in the
        // background pops the dialog without an app restart.
        // checkForUpdate() is throttled to 30 min in the ViewModel.
        viewModel.checkForUpdate()
    }

    override fun onDestroy() {
        downloadScope.cancel()
        super.onDestroy()
    }

    // ---- In-app update (GitHub) ---------------------------------------
    // The update APK is downloaded with DownloadManager.
    //
    // v1.1.2 fixes the two things the user reported about the v1.1.0
    // updater: (1) there was NO progress bar — the download ran
    // silently behind a Toast; now a progress dialog polls
    // DownloadManager every 500 ms and shows % + MB. (2) After the
    // download finished the installer often never appeared — the old
    // code relied on a dynamic BroadcastReceiver that was unregistered
    // in onDestroy, so a download finishing while the app was in the
    // background was lost, and a startActivity from a background
    // receiver is blocked on Android 10+ anyway. Now the foreground
    // path is the poll itself (the Activity is open while the progress
    // dialog shows, so startActivity is allowed), and the fallback is
    // the manifest-registered UpdateDownloadReceiver, which posts a
    // "Tap to install" notification the user can tap any time.
    //
    // The user still has to confirm the install (and, once, allow
    // "Install unknown apps" for this app) — Android does not allow a
    // fully silent install for a normal app.
    private var updateDownloadId: Long = -1L
    // Kept so a failed download can be retried from the dialog.
    private var lastUpdateApkUrl: String = ""
    private var lastUpdateVersionName: String = ""
    private var lastUpdateSha256: String = ""
    private val downloadScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private fun startUpdateDownload(apkUrl: String, versionName: String, sha256: String = "") {
        lastUpdateApkUrl = apkUrl
        lastUpdateVersionName = versionName
        lastUpdateSha256 = sha256
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("AIO HUB PSM $versionName")
            .setDescription(getString(R.string.downloading_update))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            // App-private storage (not public Downloads): no other
            // app can read or replace the APK between download and
            // install. DownloadManager still hands the installer a
            // readable content URI for its own download.
            .setDestinationInExternalFilesDir(
                this,
                Environment.DIRECTORY_DOWNLOADS,
                "aio-hub-psm-$versionName.apk"
            )
            .setMimeType("application/vnd.android.package-archive")
        updateDownloadId = dm.enqueue(request)
        // Remember the id for the manifest receiver (it runs even when
        // this Activity is gone) and for the progress poll below.
        viewModel.prefs.updateDownloadId = updateDownloadId
        viewModel.prefs.updateDownloadVersion = versionName
        viewModel.prefs.updateDownloadSha256 = sha256
        viewModel.setDownloadState(DownloadUiState.Downloading(0f, 0L, 0L))
        pollUpdateDownload(updateDownloadId)
    }

    /** Poll DownloadManager for progress until the download finishes. */
    private fun pollUpdateDownload(downloadId: Long) {
        downloadScope.launch {
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            while (isActive) {
                val (status, downloaded, total) = withContext(Dispatchers.IO) {
                    runCatching {
                        dm.query(DownloadManager.Query().setFilterById(downloadId))
                            ?.use { cursor ->
                                if (!cursor.moveToFirst()) return@runCatching Triple(-1, 0L, 0L)
                                Triple(
                                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                                )
                            } ?: Triple(-1, 0L, 0L)
                    }.getOrDefault(Triple(-1, 0L, 0L))
                }
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val uri = dm.getUriForDownloadedFile(downloadId)
                        if (uri != null && UpdateDownloadReceiver.verifyApkHash(
                                this@MainActivity, uri, lastUpdateSha256
                            )
                        ) {
                            viewModel.setDownloadState(DownloadUiState.Completed)
                            launchApkInstaller(uri)
                            viewModel.setDownloadState(DownloadUiState.Idle)
                        } else {
                            // Hash mismatch (or the file is unreadable):
                            // delete the download and refuse to install.
                            runCatching { dm.remove(downloadId) }
                            viewModel.prefs.updateDownloadId = -1L
                            viewModel.prefs.updateDownloadSha256 = ""
                            viewModel.setDownloadState(DownloadUiState.Failed)
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.update_hash_mismatch),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        return@launch
                    }
                    DownloadManager.STATUS_FAILED -> {
                        viewModel.setDownloadState(DownloadUiState.Failed)
                        return@launch
                    }
                    DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> {
                        val progress = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                        viewModel.setDownloadState(
                            DownloadUiState.Downloading(progress, downloaded, total)
                        )
                    }
                    else -> {
                        // Download not found (e.g. user cancelled it in
                        // the system Downloads UI) — stop polling.
                        if (status == -1) {
                            viewModel.setDownloadState(DownloadUiState.Idle)
                            return@launch
                        }
                    }
                }
                delay(500)
            }
        }
    }

    /** Open the system package installer for a downloaded APK. */
    private fun launchApkInstaller(uri: Uri) {
        // Dismiss the receiver's fallback notification — we are
        // launching the installer directly from the foreground.
        UpdateDownloadReceiver.cancelReadyNotification(this)
        // canRequestPackageInstalls() throws SecurityException if the
        // REQUEST_INSTALL_PACKAGES permission is not declared in the
        // manifest — that crashed the app in v1.2.0 (the permission was
        // in the project manifest but missing from the hand-maintained
        // merged manifest the manual build uses). It is declared now,
        // but never crash on this check again: if it throws, just try
        // the installer directly and let the system handle it.
        val canInstall = try {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                packageManager.canRequestPackageInstalls()
        } catch (_: Exception) {
            true
        }
        if (!canInstall) {
            // First install from this app: Android requires the user
            // to allow "Install unknown apps" once. Send them to the
            // setting; when they come back they can tap "Update now"
            // again (the APK is already downloaded).
            Toast.makeText(this, getString(R.string.install_blocked), Toast.LENGTH_LONG).show()
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            return
        }
        runCatching {
            startActivity(UpdateDownloadReceiver.installIntent(this, uri))
        }.onFailure {
            Toast.makeText(this, getString(R.string.install_blocked), Toast.LENGTH_LONG).show()
        }
    }

    /** Bytes -> "12.3 MB" (or "456 KB") for the download progress text. */
    private fun formatBytes(bytes: Long): String {
        val mb = bytes / 1_048_576.0
        return if (mb >= 1) String.format(Locale.US, "%.1f MB", mb)
        else String.format(Locale.US, "%d KB", bytes / 1024)
    }

    /** Connect flow: notification permission (API 33+) -> VPN permission -> start. */
    fun connectToServer(server: ServerInfo) {
        // Free-server daily limit (v1.2.3): refuse a free connect
        // once the day's 2 hours is used up (the Redeem dialog is
        // shown by the ViewModel) — before any permission prompt.
        if (!viewModel.canConnect(server)) return
        // (v1.4.6) If the hidden bootstrap tunnel is up, stop it
        // FIRST and wait until it is down, then connect the user's
        // chosen server — the two must never fight over the single
        // TUN (that is what killed v1.4.4 on Connect).
        viewModel.viewModelScope.launch {
            viewModel.stopBootstrapBeforeUserConnect()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val prep = VpnManager.prepareIntent(this@MainActivity)
            if (prep != null) {
                pendingServer = server
                vpnPermissionLauncher.launch(prep)
            } else {
                // (v1.4.5) never let a start failure escape to the UI
                // thread — VpnManager.start is already guarded, this is
                // belt and braces.
                runCatching { VpnManager.start(this@MainActivity, server, viewModel.prefs, viewModel.repository) }
            }
        }
    }

    /**
     * The design's app header (title bar): the real logo in a
     * gold-ringed circle, "AIO HUB PSM" (PSM in gold),
     * "PREMIUM SERVICE MYANMAR", and the plan pill on the right
     * (FREE PLAN, or gold PREMIUM when premium).
     */
    @Composable
    private fun AppHeader(isPremium: Boolean) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.logo_aiohub),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Accent(), CircleShape),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "AIO HUB ",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        letterSpacing = 0.3.sp
                    )
                    Text(
                        "PSM",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        letterSpacing = 0.3.sp
                    )
                }
                Text(
                    stringResource(R.string.brand_subtitle),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.8.sp
                )
            }
            Spacer(Modifier.weight(1f))
            // Plan pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .then(
                        if (isPremium) {
                            Modifier.background(
                                Brush.linearGradient(listOf(AccentLight(), Accent()))
                            )
                        } else {
                            Modifier
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
                        }
                    )
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isPremium) OnAccent() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isPremium) stringResource(R.string.plan_premium) else stringResource(R.string.free_plan),
                        color = if (isPremium) OnAccent() else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    @Composable
    private fun AioHubAppContent() {
        val themePref by viewModel.theme.collectAsState()
        val darkTheme = when (themePref) {
            "light" -> false
            "dark" -> true
            else -> isSystemInDarkTheme()
        }
        // Theme colour (v1.4.4): the whole accent follows this palette.
        val themeColorId by viewModel.themeColor.collectAsState()
        val palette = accentPalette(themeColorId)
        val needsRecreate by viewModel.needsRecreate.collectAsState()
        LaunchedEffect(needsRecreate) {
            if (needsRecreate) {
                viewModel.recreateDone()
                recreate()
            }
        }

        AioHubTheme(darkTheme = darkTheme, palette = palette) {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route
            val vpnState by VpnManager.state.collectAsState()
            val premium by viewModel.premium.collectAsState()

            // Auto Connect once, when the app opens and the device is premium.
            // (v1.4.0) Waits out the first-launch permission flow: the
            // intro dialog, the in-flight VPN/notification prompts,
            // and a VPN denial in that chain. Without this, an
            // upgrading premium user with auto-connect on would get
            // the same VPN prompt twice on first open — once from the
            // chain, once from here. A manual tap on Connect still
            // prompts as before (connectToServer fallback).
            var autoConnectDone by remember { mutableStateOf(false) }
            LaunchedEffect(premium.isPremium, showFirstLaunchDialog, firstLaunchChainActive) {
                if (!autoConnectDone && premium.isPremium && viewModel.prefs.autoConnect &&
                    firstLaunchDone && !showFirstLaunchDialog && !firstLaunchChainActive &&
                    !firstLaunchVpnDenied
                ) {
                    autoConnectDone = true
                    viewModel.selectedServer()?.let { server ->
                        if (vpnState is VpnManager.VpnState.Disconnected) connectToServer(server)
                    }
                }
            }

            // Back on Home -> exit confirmation. VPN keeps running in background.
            var showExitDialog by remember { mutableStateOf(false) }
            BackHandler(enabled = currentRoute == Screen.Home.route) {
                showExitDialog = true
            }
            if (showExitDialog) {
                val connected = vpnState is VpnManager.VpnState.Connected
                AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    title = { Text(stringResource(R.string.exit_title)) },
                    text = {
                        Column {
                            Text(stringResource(R.string.exit_message))
                            if (connected) {
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.exit_keep_vpn))
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showExitDialog = false
                            finish()
                        }) { Text(stringResource(R.string.exit)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitDialog = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }

            // First-launch permissions (v1.4.0): one intro dialog on
            // the Home screen, then the chain VPN -> notifications ->
            // "Install unknown apps". Shown once ever (flag in the
            // aio_hub_first_launch prefs); Skip, dismiss, or any
            // denial just proceeds without that capability — Home is
            // never blocked. The connect-time flow in
            // connectToServer() stays as the fallback.
            if (showFirstLaunchDialog && currentRoute == Screen.Home.route) {
                AlertDialog(
                    onDismissRequest = { skipFirstLaunchPermissions() },
                    title = {
                        Text(
                            stringResource(R.string.perm_first_launch_title),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = { Text(stringResource(R.string.perm_first_launch_msg)) },
                    confirmButton = {
                        TextButton(onClick = { startFirstLaunchPermissions() }) {
                            Text(stringResource(R.string.perm_continue), fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { skipFirstLaunchPermissions() }) {
                            Text(stringResource(R.string.perm_skip))
                        }
                    }
                )
            }
            if (showInstallAppsDialog) {
                AlertDialog(
                    onDismissRequest = { showInstallAppsDialog = false },
                    title = {
                        Text(
                            stringResource(R.string.perm_install_title),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = { Text(stringResource(R.string.perm_install_msg)) },
                    confirmButton = {
                        TextButton(onClick = {
                            showInstallAppsDialog = false
                            runCatching {
                                startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:$packageName")
                                    )
                                )
                            }
                        }) {
                            Text(stringResource(R.string.open_settings), fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showInstallAppsDialog = false }) {
                            Text(stringResource(R.string.perm_skip))
                        }
                    }
                )
            }

            // Free-server daily limit (v1.2.3): when the day's 1 free
            // hour runs out — either by trying to connect to the free
            // server or by being auto-disconnected mid-connection —
            // offer the Redeem screen (unlimited Premium).
            val freeLimitDialog by viewModel.freeLimitDialog.collectAsState()
            if (freeLimitDialog) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissFreeLimitDialog() },
                    title = { Text(stringResource(R.string.free_time_used_up)) },
                    text = { Text(stringResource(R.string.free_time_used_up_msg)) },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.dismissFreeLimitDialog()
                            navController.navigate(Screen.Redeem.route)
                        }) { Text(stringResource(R.string.redeem)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissFreeLimitDialog() }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }

            // In-app update (GitHub): when a newer version is found the
            // dialog appears. A forced update cannot be dismissed — the
            // app cannot be used until it is updated. An optional
            // update can be put off with "Later".
            val updateState by viewModel.updateState.collectAsState()
            val updateInfo = (updateState as? UpdateUiState.Available)?.info
            if (updateInfo != null) {
                AlertDialog(
                    onDismissRequest = {
                        if (!updateInfo.forceUpdate) viewModel.dismissUpdate()
                    },
                    title = {
                        Text(
                            stringResource(
                                if (updateInfo.forceUpdate) R.string.update_required
                                else R.string.update_available
                            ),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column {
                            Text(
                                stringResource(
                                    if (updateInfo.forceUpdate) R.string.update_required_msg
                                    else R.string.update_available_msg,
                                    updateInfo.versionName
                                )
                            )
                            // What's new (v1.3.1): the release notes
                            // from update.json, when the release ships
                            // any.
                            if (updateInfo.notes.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.update_whats_new),
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                updateInfo.notes.forEach { note ->
                                    Text("• $note")
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            // Close the "available" dialog — the download
                            // progress dialog takes its place (v1.1.2).
                            viewModel.dismissUpdate()
                            startUpdateDownload(updateInfo.apkUrl, updateInfo.versionName, updateInfo.sha256)
                        }) {
                            Text(stringResource(R.string.update_now), fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        if (!updateInfo.forceUpdate) {
                            TextButton(onClick = { viewModel.dismissUpdate() }) {
                                Text(stringResource(R.string.update_later))
                            }
                        }
                    }
                )
            }

            // Download progress (v1.1.2): a visible progress bar while
            // the update APK downloads, and a retry when it fails.
            // The dialog cannot be dismissed while downloading — the
            // download is short, and a forced update must complete.
            val downloadState by viewModel.downloadState.collectAsState()
            when (val dl = downloadState) {
                is DownloadUiState.Downloading -> {
                    AlertDialog(
                        onDismissRequest = {},
                        title = {
                            Text(
                                stringResource(R.string.downloading_update),
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column {
                                LinearProgressIndicator(
                                    progress = { dl.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = AccentText()
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(
                                        R.string.download_progress,
                                        (dl.progress * 100).toInt(),
                                        formatBytes(dl.downloadedBytes),
                                        if (dl.totalBytes > 0) formatBytes(dl.totalBytes) else "—"
                                    )
                                )
                            }
                        },
                        confirmButton = {}
                    )
                }
                is DownloadUiState.Failed -> {
                    AlertDialog(
                        onDismissRequest = { viewModel.setDownloadState(DownloadUiState.Idle) },
                        title = {
                            Text(
                                stringResource(R.string.downloading_update),
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = { Text(stringResource(R.string.download_failed)) },
                        confirmButton = {
                            TextButton(onClick = {
                                viewModel.setDownloadState(DownloadUiState.Idle)
                                if (lastUpdateApkUrl.isNotBlank()) {
                                    startUpdateDownload(lastUpdateApkUrl, lastUpdateVersionName, lastUpdateSha256)
                                }
                            }) {
                                Text(stringResource(R.string.retry), fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                viewModel.setDownloadState(DownloadUiState.Idle)
                            }) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    )
                }
                else -> {}
            }

            GradientBackground(darkTheme = darkTheme) {
                Scaffold(
                    containerColor = Color.Transparent,
                    topBar = {
                        if (currentRoute != null && currentRoute != Screen.Splash.route) {
                            AppHeader(isPremium = premium.isPremium)
                        }
                    },
                    bottomBar = {
                        if (currentRoute != null && currentRoute != Screen.Splash.route) {
                            NavigationBar {
                                Screen.bottomNavItems.forEach { item ->
                                    NavigationBarItem(
                                        // Settings stays selected on its
                                        // drill-in sub-screens too
                                        // (routes "settings/...").
                                        selected = currentRoute == item.route ||
                                            (item == Screen.Settings && currentRoute?.startsWith("settings/") == true),
                                        onClick = {
                                            navController.navigate(item.route) {
                                                popUpTo(Screen.Home.route) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { item.icon?.let { Icon(it, contentDescription = null) } },
                                        label = { Text(stringResource(item.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentText())
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    NavHost(
                        navController = navController,
                        startDestination = Screen.Splash.route,
                        modifier = Modifier.padding(padding)
                    ) {
                        composable(Screen.Splash.route) {
                            SplashScreen {
                                navController.navigate(Screen.Home.route) {
                                    popUpTo(Screen.Splash.route) { inclusive = true }
                                }
                            }
                        }
                        composable(Screen.Home.route) {
                            HomeScreen(
                                viewModel = viewModel,
                                onConnectRequest = { server -> connectToServer(server) },
                                onDisconnectRequest = { VpnManager.stop(this@MainActivity) },
                                onNavigateToRedeem = { navController.navigate(Screen.Redeem.route) },
                                onNavigateToServers = { navController.navigate(Screen.Servers.route) }
                            )
                        }
                        composable(Screen.Servers.route) {
                            ServersScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.Redeem.route) {
                            RedeemScreen(viewModel = viewModel)
                        }
                        composable(Screen.Settings.route) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onNavigate = { navController.navigate(it) }
                            )
                        }
                        composable(Screen.SettingsAppearance.route) {
                            AppearanceSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.SettingsConnection.route) {
                            ConnectionSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.SettingsPrivacy.route) {
                            PrivacySettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.SettingsAbout.route) {
                            AboutSettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.Contact.route) {
                            ContactScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
