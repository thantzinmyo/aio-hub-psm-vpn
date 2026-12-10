package com.aiohub.psm.vpn.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiohub.psm.vpn.R
import com.aiohub.psm.vpn.data.CustomServer
import com.aiohub.psm.vpn.data.ServerInfo
import com.aiohub.psm.vpn.data.Subscription
import com.aiohub.psm.vpn.data.UsageHistory
import com.aiohub.psm.vpn.ui.theme.Accent
import com.aiohub.psm.vpn.ui.theme.AccentLight
import com.aiohub.psm.vpn.ui.theme.AccentPale
import com.aiohub.psm.vpn.ui.theme.AccentText
import com.aiohub.psm.vpn.ui.theme.DangerRed
import com.aiohub.psm.vpn.ui.theme.DangerText
import com.aiohub.psm.vpn.ui.theme.OnAccent
import com.aiohub.psm.vpn.ui.theme.SuccessGreen
import com.aiohub.psm.vpn.ui.theme.SuccessText
import com.aiohub.psm.vpn.vpn.VpnManager
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// =====================================================================
// Splash, Home, Servers
// =====================================================================

@Composable
fun SplashScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1400)
        onDone()
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The real AIO HUB PSM logo in a gold-ringed circle.
            Image(
                painter = painterResource(R.drawable.logo_aiohub),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .border(2.dp, Accent(), CircleShape),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = AccentText()
            )
            Text(
                stringResource(R.string.tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(32.dp))
            LinearProgressIndicator(
                modifier = Modifier.width(160.dp),
                color = AccentText(),
                trackColor = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onConnectRequest: (ServerInfo) -> Unit,
    onDisconnectRequest: () -> Unit,
    onNavigateToRedeem: () -> Unit,
    onNavigateToServers: () -> Unit
) {
    val vpnState by VpnManager.state.collectAsState()
    val premium by viewModel.premium.collectAsState()
    val selectedName by viewModel.selectedServerName.collectAsState()
    val servers by viewModel.servers.collectAsState()
    // Subscription the selected server came from (v1.3.1): collected
    // so Home recomposes when its usage/expiry refreshes.
    val subscriptions by viewModel.subscriptions.collectAsState()
    val customServers by viewModel.customServers.collectAsState()
    val subLoading by viewModel.subLoading.collectAsState()
    val ip by VpnManager.currentIp.collectAsState()
    // Free-server daily limit (v1.2.3): seconds used today.
    val freeUsed by viewModel.freeUsedSeconds.collectAsState()
    val freeRemaining = (com.aiohub.psm.vpn.data.ApiConfig.FREE_DAILY_LIMIT_SECONDS - freeUsed).coerceAtLeast(0L)
    val context = LocalContext.current
    // Data usage history (v1.4.0): month + today + last 7 days,
    // from the per-day history fed by the VPN service.
    val usageHistory by UsageHistory.observe(context).collectAsState()

    val connected = vpnState is VpnManager.VpnState.Connected
    val connecting = vpnState is VpnManager.VpnState.Connecting
    // (v1.4.9) Display: only a server the user actually picked —
    // null while disconnected with no selection, so Home shows no
    // server ("tap to select a server" card) instead of the
    // auto-picked first free server.
    val selected = viewModel.selectedServerForDisplay()
    // Connect-time server (keeps the free-server fallback): tapping
    // Connect with no selection still connects the first free server.
    val connectServer = viewModel.selectedServer()
    val upSpeed = (vpnState as? VpnManager.VpnState.Connected)?.upBytesPerSec ?: 0L
    val downSpeed = (vpnState as? VpnManager.VpnState.Connected)?.downBytesPerSec ?: 0L

    val statusText = when (vpnState) {
        is VpnManager.VpnState.Connected -> stringResource(R.string.connected)
        is VpnManager.VpnState.Connecting -> stringResource(R.string.connecting)
        is VpnManager.VpnState.Blocked -> stringResource(R.string.blocked)
        is VpnManager.VpnState.Error -> errorMessage((vpnState as VpnManager.VpnState.Error).code)
        else -> stringResource(R.string.disconnected)
    }
    val statusColor = when (vpnState) {
        is VpnManager.VpnState.Connected -> SuccessText()
        is VpnManager.VpnState.Blocked -> DangerText()
        is VpnManager.VpnState.Error -> DangerText()
        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Status (the app name now lives in the title bar above).
        Text(statusText, color = statusColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            selected?.let { formatServerName(it.name) } ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
        )

        Spacer(Modifier.height(28.dp))
        // Power zone (design): gold progress ring around a gradient
        // power button, with the label inside the button.
        // NOTE: Accent() is @Composable — read it OUTSIDE the Canvas
        // draw scope (a DrawScope lambda is not a @Composable context).
        val ringColor = Accent()
        val ringDimColor = ringColor.copy(alpha = 0.22f)
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            if (connecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(196.dp),
                    color = AccentText(),
                    strokeWidth = 5.dp
                )
            } else {
                Canvas(modifier = Modifier.size(196.dp)) {
                    val strokeWidth = 5.dp.toPx()
                    drawCircle(
                        color = ringDimColor,
                        radius = size.minDimension / 2f - strokeWidth / 2f,
                        style = Stroke(width = strokeWidth)
                    )
                    if (connected) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                            size = Size(size.width - strokeWidth, size.height - strokeWidth),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .clip(CircleShape)
                    .background(
                        if (connected) Brush.linearGradient(listOf(Color(0xFF5BE584), SuccessGreen))
                        else Brush.linearGradient(listOf(AccentPale(), AccentLight(), Accent()))
                    )
                    .clickable(enabled = !connecting) {
                        if (connected) onDisconnectRequest()
                        else connectServer?.let { onConnectRequest(it) } ?: onNavigateToServers()
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (connecting) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(40.dp)
                        )
                    } else {
                        Icon(
                            Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = Color.Black
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (connected) stringResource(R.string.disconnect) else stringResource(R.string.tap_connect),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
        // Duration timer (design) — ticks while connected.
        if (connected) {
            Spacer(Modifier.height(12.dp))
            val connectedSince by VpnManager.connectedSince.collectAsState()
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(connected) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(1000)
                }
            }
            Text(
                "${stringResource(R.string.duration)} · ${formatDuration(now - connectedSince)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
            )
            // Free-server daily limit (v1.2.3): while connected to
            // the free server, show how much of the day's 2 hours
            // is left (ticks down live, once a second).
            if (VpnManager.currentServer?.free == true && !premium.isPremium) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.free_time_left, formatFreeTimeLeft(freeRemaining)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (freeRemaining > 0) SuccessText() else DangerText()
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        // Selected server card
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onNavigateToServers() }
                .border(1.dp, Accent().copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = Accent().copy(alpha = 0.15f), contentColor = MaterialTheme.colorScheme.onSurface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.selected_server),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                if (selected != null) {
                    // Server name cleanup (v1.4.0): the formatted
                    // name already carries country + protocol
                    // ("SG 1 · Shadowsocks"), so the protocol line
                    // below only shows when the name could not be
                    // formatted (a custom name left as-is).
                    val displayName = formatServerName(selected.name)
                    val showProtocol = !displayName.contains(
                        protocolDisplayLabel(selected.protocol), ignoreCase = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(flagEmoji(selected.country), fontSize = 22.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(displayName, fontWeight = FontWeight.Bold)
                            if (showProtocol) {
                                Text(
                                    protocolDisplayLabel(selected.protocol),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Text(
                            if (selected.free) stringResource(R.string.free) else stringResource(R.string.premium),
                            color = if (selected.free) SuccessText() else AccentText(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    Text(stringResource(R.string.tap_to_select))
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // Speed + IP
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            SpeedBox(stringResource(R.string.speed_down), downSpeed)
            SpeedBox(stringResource(R.string.speed_up), upSpeed)
        }
        Spacer(Modifier.height(12.dp))
        // IP address (v1.2.1): masked by default for privacy — the
        // numbers show as ***.***.***.*** and only appear when the
        // star is tapped. The choice is in-memory only, so the IP is
        // hidden again every time the app opens.
        var ipVisible by remember { mutableStateOf(false) }
        val displayIp = when {
            ip.isBlank() -> "—"
            ipVisible -> ip
            else -> maskIp(ip)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${stringResource(R.string.ip_address)}: $displayIp",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
            )
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { ipVisible = !ipVisible },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    if (ipVisible) Icons.Filled.Star else Icons.Outlined.Star,
                    contentDescription = stringResource(if (ipVisible) R.string.hide_ip else R.string.show_ip),
                    tint = if (ipVisible) AccentText() else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        // Data usage (v1.4.0): this month + today (down / up) from
        // the per-day history, plus the last 7 days with usage.
        // No speed here — the live up/down speed stays in the Speed
        // row above, on Home. The old Session column is gone: the
        // session is already visible as the Duration timer + speeds.
        Card(
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, Accent().copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = Accent().copy(alpha = 0.15f), contentColor = MaterialTheme.colorScheme.onSurface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.data_usage),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                // (v1.4.5) each column takes exactly half the card
                // (weight) and down/up are on SEPARATE lines — the
                // old unweighted Row let the two "↓ … · ↑ …" strings
                // overflow into each other and render twice, jumbled.
                Row(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.usage_this_month), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text(
                            "↓ ${formatBytes(usageHistory.monthDown)}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                        Text(
                            "↑ ${formatBytes(usageHistory.monthUp)}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                    }
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        Text(
                            "↓ ${formatBytes(usageHistory.todayDown)}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                        Text(
                            "↑ ${formatBytes(usageHistory.todayUp)}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                    }
                }
                if (usageHistory.recentDays.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.usage_last_7_days),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(4.dp))
                    usageHistory.recentDays.forEach { day ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                formatUsageDay(day.date),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            )
                            Text(
                                formatBytes(day.totalBytes),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else if (usageHistory.monthTotal == 0L) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.usage_no_data),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // Subscription data (v1.3.1): when the selected server came
        // from a subscription, show its data used / remaining (from
        // the panel's Subscription-Userinfo header) and its expiry,
        // with a refresh. The panel sends this only for subscription
        // servers — feed servers and pasted keys show nothing here.
        val selectedSub = viewModel.selectedSubscription()
        if (selectedSub != null && selectedSub.usage.hasData) {
            val usage = selectedSub.usage
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, Accent().copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = Accent().copy(alpha = 0.15f), contentColor = MaterialTheme.colorScheme.onSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "🔗 ${selectedSub.name}",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (subLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = AccentText(),
                                strokeWidth = 2.dp
                            )
                        } else {
                            TextButton(onClick = { viewModel.refreshSubscription(selectedSub.id) }) {
                                Text(
                                    stringResource(R.string.refresh),
                                    color = AccentText(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.sub_data), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    if (usage.total > 0) {
                        LinearProgressIndicator(
                            progress = { usage.usedFraction },
                            modifier = Modifier.fillMaxWidth(),
                            color = AccentText()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.sub_used, formatBytes(usage.used), formatBytes(usage.total)),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.sub_remaining, formatBytes(usage.remaining)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (usage.expire > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.sub_expires, formatSubExpiry(usage.expire)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        Spacer(Modifier.height(20.dp))
        // Premium-expiry warning (v1.2.0): when 3 days or less are
        // left, warn on Home too (the notification fires once a day)
        // and offer a one-tap way to reach Admin to renew.
        if (premium.isPremium && premium.daysLeft in 0..3) {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, DangerRed.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (premium.daysLeft <= 0) stringResource(R.string.premium_expires_today)
                        else stringResource(R.string.premium_expiring, premium.daysLeft),
                        color = DangerText(),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.premium_renew_msg),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                    )
                    Spacer(Modifier.height(8.dp))
                    GoldButton(stringResource(R.string.renew), onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(TelegramLinks.ADMIN))
                        )
                    })
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        // Premium state
        if (premium.isPremium) {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, Accent().copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = Accent().copy(alpha = 0.28f), contentColor = MaterialTheme.colorScheme.onSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("★ ${stringResource(R.string.premium)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.days_left, premium.daysLeft),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    premium.expiresAt?.let {
                        Text(
                            stringResource(R.string.premium_until, formatExpiryDateTime(it)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.not_premium_yet), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    GoldButton(stringResource(R.string.redeem), onClick = onNavigateToRedeem)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "${stringResource(R.string.servers)}: ${servers.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
        )
        // Credits (v1.2.0) — the developer and the shop, as requested.
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.developer_by),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
        )
        Text(
            stringResource(R.string.products_by),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SpeedBox(label: String, bytesPerSec: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (label.contains("↓") || label.lowercase().contains("down")) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = AccentText()
            )
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
            )
        }
        Text(
            formatSpeed(bytesPerSec),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun errorMessage(code: String): String = when (code) {
    "device_not_secure" -> stringResource(R.string.device_not_secure)
    "core_start" -> stringResource(R.string.core_start_failed)
    "hev_missing" -> stringResource(R.string.hev_missing)
    "hev_start_failed" -> stringResource(R.string.hev_start_failed)
    "server_config" -> stringResource(R.string.server_config_error)
    "unsupported_protocol" -> stringResource(R.string.unsupported_protocol_error)
    "vpn_permission" -> stringResource(R.string.vpn_permission_error)
    "free_limit" -> stringResource(R.string.free_time_used_up)
    else -> stringResource(R.string.error_network)
}

/** Milliseconds -> "00:00:00" (HH:MM:SS) for the connection Duration timer. */
private fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0L)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return String.format("%02d:%02d:%02d", h, m, s)
}

/** Seconds -> "59 min" / "1 h 5 min" / "35 s" for the free-time countdown (v1.2.3). */
private fun formatFreeTimeLeft(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return when {
        h > 0 -> "$h h $m min"
        m > 0 -> "$m min"
        else -> "$sec s"
    }
}

/**
 * Unix seconds (the panel's Subscription-Userinfo `expire`) ->
 * "2026-12-10, 2:08 PM" in the device's local timezone, 12-hour
 * clock (v1.3.1). Empty string when the value is unusable.
 */
private fun formatSubExpiry(unixSeconds: Long): String {
    return try {
        val formatter = SimpleDateFormat("yyyy-MM-dd, h:mm a", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        formatter.format(Date(unixSeconds * 1000L))
    } catch (_: Exception) {
        ""
    }
}

/**
 * Format an ISO-8601 UTC expiry (e.g. "2027-11-09T04:15:02.823Z")
 * as "2027-11-09, 10:45 AM" in the device's local timezone, 12-hour
 * clock — the expiry time the user asked for on the Premium card
 * (v1.1.1, e.g. "364 days 1:00 PM"). Falls back to just the date
 * if parsing fails. Uses Locale.US so the AM/PM marker is always
 * the familiar "AM"/"PM".
 */
fun formatExpiryDateTime(iso: String): String {
    return try {
        val cleaned = iso.substringBefore(".").removeSuffix("Z")
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(cleaned) ?: return iso.take(10)
        val formatter = SimpleDateFormat("yyyy-MM-dd, h:mm a", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        formatter.format(date)
    } catch (_: Exception) {
        iso.take(10)
    }
}

@Composable
fun ServersScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val servers by viewModel.servers.collectAsState()
    val loading by viewModel.serversLoading.collectAsState()
    val error by viewModel.serversError.collectAsState()
    val premium by viewModel.premium.collectAsState()
    val selectedName by viewModel.selectedServerName.collectAsState()
    val pingMs by viewModel.pingMs.collectAsState()
    val pingTesting by viewModel.pingTesting.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    // Free-server daily limit (v1.2.3): seconds used today.
    val freeUsed by viewModel.freeUsedSeconds.collectAsState()
    val freeRemaining = (com.aiohub.psm.vpn.data.ApiConfig.FREE_DAILY_LIMIT_SECONDS - freeUsed).coerceAtLeast(0L)
    // Custom servers (v1.3.0): the user's own keys/subscriptions.
    val customServers by viewModel.customServers.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val subLoading by viewModel.subLoading.collectAsState()
    val customError by viewModel.customError.collectAsState()
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    // Category tabs (v1.4.2): which tab is showing. rememberSaveable
    // so the selection survives recomposition AND process death.
    var category by rememberSaveable { mutableStateOf(ServerCategory.ALL) }
    var lockedServer by remember { mutableStateOf<ServerInfo?>(null) }
    var showAddKey by remember { mutableStateOf(false) }
    var showAddSub by remember { mutableStateOf(false) }
    var deleteCustom by remember { mutableStateOf<CustomServer?>(null) }
    var deleteSub by remember { mutableStateOf<Subscription?>(null) }

    // Measure every server's latency once when the list first loads,
    // so the ping is already there when the user looks at it.
    LaunchedEffect(servers.size) {
        if (servers.isNotEmpty() && pingMs.isEmpty() && !pingTesting) {
            viewModel.testPing()
        }
    }
    // Show a subscription failure once, as a Toast (same pattern).
    LaunchedEffect(customError) {
        if (customError != null) {
            val msg = when (customError) {
                "invalid_sub_url" -> context.getString(R.string.invalid_sub_url)
                "sub_failed" -> context.getString(R.string.sub_failed)
                "sub_empty" -> context.getString(R.string.sub_empty)
                else -> customError
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearCustomError()
        }
    }

    val filtered = servers.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            formatServerName(it.name).contains(query, ignoreCase = true) ||
            it.country.contains(query, ignoreCase = true) ||
            it.protocol.contains(query, ignoreCase = true)
    }.filterByCategory(category)
    // Favourites first (v1.2.0), then the rest in server order.
    val sorted = filtered.sortedByDescending { favorites.contains(it.name) }
    // Custom servers (v1.3.0): same search, same category tab,
    // favourites first.
    val customFiltered = customServers.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            formatServerName(it.name).contains(query, ignoreCase = true) ||
            it.toServerInfo().protocol.contains(query, ignoreCase = true)
    }.filter { category.matches(it.toServerInfo()) }
        .sortedByDescending { favorites.contains(it.name) }
    val manualCustoms = customFiltered.filter { it.subId == null }

    // One scrolling list for everything (v1.3.0): the shop's feed
    // servers AND the user's own keys/subscriptions scroll together,
    // and My Servers stays visible even when the Backend feed fails
    // to load — custom keys never need the Backend.
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.server_list),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.testPing() }) {
                        if (pingTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = AccentText(), strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(Icons.Filled.Speed, contentDescription = stringResource(R.string.test_ping), tint = AccentText())
                        }
                    }
                    IconButton(onClick = { viewModel.refreshServers() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                }
            }
            item {
                // Category tabs (v1.4.2, trimmed v1.4.7): All / Free /
                // Premium. The ATOM / Starlink / All Sim tabs were
                // removed in v1.4.7 — those servers left the feed, so
                // the tabs showed 0. One horizontal scroll row, gold
                // pill when selected. The filter applies to every
                // server row below — feed servers AND custom keys /
                // subscription servers — after the search filter and
                // before the favourites-first sort.
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (tab in ServerCategory.entries) {
                        val selected = tab == category
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (selected) Accent() else MaterialTheme.colorScheme.surface)
                                .border(
                                    1.dp,
                                    if (selected) Accent() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable { category = tab }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(tab.labelRes),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) OnAccent() else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
            // ---- My Servers (v1.3.0): keys the user added ----
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.my_servers),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    if (subscriptions.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.refreshSubscriptions() },
                            enabled = !subLoading,
                            modifier = Modifier.size(36.dp)
                        ) {
                            if (subLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = AccentText(), strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh_subscriptions), tint = AccentText())
                            }
                        }
                    }
                    Button(
                        onClick = { showAddKey = true },
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent(),
                            contentColor = OnAccent()
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(stringResource(R.string.add_key), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { showAddSub = true },
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(stringResource(R.string.add_subscription), fontWeight = FontWeight.Bold)
                    }
                }
            }
            // One header row per subscription, then its servers.
            subscriptions.forEach { sub ->
                item(key = "sub:${sub.id}") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            sub.name,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.refreshSubscription(sub.id) },
                            enabled = !subLoading,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh_subscriptions), tint = AccentText())
                        }
                        IconButton(
                            onClick = { deleteSub = sub },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_subscription), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                        }
                    }
                }
                items(customFiltered.filter { it.subId == sub.id }, key = { "custom:${it.id}" }) { custom ->
                    CustomServerRow(
                        custom = custom,
                        subName = sub.name,
                        isSelected = custom.name == selectedName,
                        isFav = favorites.contains(custom.name),
                        ping = pingMs[custom.name],
                        pingTesting = pingTesting,
                        onClick = {
                            val info = custom.toServerInfo()
                            // Custom servers are never blocked by the
                            // free-server limit (that gate only
                            // blocks free servers) — trySwitchServer
                            // still applies it, so it stays in one
                            // place.
                            if (!viewModel.trySwitchServer(info)) {
                                viewModel.selectServer(custom.name)
                                onBack()
                            } else {
                                onBack()
                            }
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(custom.name) },
                        onDelete = { deleteCustom = custom }
                    )
                }
            }
            // Pasted keys (no subscription).
            items(manualCustoms, key = { "custom:${it.id}" }) { custom ->
                CustomServerRow(
                    custom = custom,
                    subName = null,
                    isSelected = custom.name == selectedName,
                    isFav = favorites.contains(custom.name),
                    ping = pingMs[custom.name],
                    pingTesting = pingTesting,
                    onClick = {
                        val info = custom.toServerInfo()
                        if (!viewModel.trySwitchServer(info)) {
                            viewModel.selectServer(custom.name)
                            onBack()
                        } else {
                            onBack()
                        }
                    },
                    onToggleFavorite = { viewModel.toggleFavorite(custom.name) },
                    onDelete = { deleteCustom = custom }
                )
            }
            item {
                Text(
                    stringResource(R.string.servers_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentText())
                    }
                }
            } else if (error.isNotBlank()) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.error_network))
                        Spacer(Modifier.height(8.dp))
                        GoldButton(stringResource(R.string.retry), onClick = { viewModel.refreshServers() })
                    }
                }
            } else if (sorted.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.no_servers))
                    }
                }
            } else {
                items(sorted, key = { it.name }) { server ->
                    // Locked when the Backend says so, or when this is a
                    // premium server and the device is not premium.
                    // Locked servers show a lock, cannot be selected and
                    // cannot be connected — tapping one offers Redeem.
                    val locked = server.locked || (!server.free && !premium.isPremium)
                    val isSelected = server.name == selectedName
                    val isFav = favorites.contains(server.name)
                    val ping = pingMs[server.name]
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (locked) lockedServer = server
                            else if (!viewModel.canConnect(server)) {
                                // Free daily limit used up — the
                                // Redeem dialog is shown; stay here.
                            }
                            else if (!viewModel.trySwitchServer(server)) {
                                // Not connected — the old behaviour:
                                // select it and go back to Home.
                                viewModel.selectServer(server.name)
                                onBack()
                            } else {
                                // Switching: the old connection is being
                                // stopped and the new one started — go
                                // back to Home and watch it happen.
                                onBack()
                            }
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) Accent().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(flagEmoji(server.country), fontSize = 24.sp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(formatServerName(server.name), fontWeight = FontWeight.Bold)
                                // Server name cleanup (v1.4.0): the
                                // country • protocol line only shows
                                // when the formatted name does not
                                // already say both.
                                feedServerSubtitle(server)?.let { subtitle ->
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                    )
                                }
                                // Ping (v1.2.0): green < 100ms, gold
                                // 100-300ms, red above that; "—" when
                                // it failed, "…" while testing.
                                if (!locked) {
                                    val pingText = when {
                                        pingTesting && ping == null -> "…"
                                        ping == null -> null
                                        ping < 0 -> "—"
                                        else -> "$ping ms"
                                    }
                                    if (pingText != null) {
                                        Text(
                                            "${stringResource(R.string.ping)}: $pingText",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                ping == null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                                ping < 0 -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                                ping < 100 -> SuccessText()
                                                ping < 300 -> AccentText()
                                                else -> DangerText()
                                            }
                                        )
                                    }
                                    // Free-server daily limit (v1.2.3):
                                    // how much of the day's 1 free hour
                                    // is left (or that it is used up).
                                    if (server.free && !premium.isPremium) {
                                        Text(
                                            if (freeRemaining > 0) stringResource(R.string.free_time_left_short, formatFreeTimeLeft(freeRemaining))
                                            else stringResource(R.string.free_time_used_up_today),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (freeRemaining > 0) SuccessText() else DangerText()
                                        )
                                    }
                                }
                            }
                            // Favourite star (v1.2.0) — tapping it only
                            // toggles the star, it does not select the
                            // server (the IconButton consumes the tap).
                            IconButton(
                                onClick = { viewModel.toggleFavorite(server.name) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (isFav) Icons.Filled.Star else Icons.Outlined.Star,
                                    contentDescription = stringResource(R.string.favorite),
                                    tint = if (isFav) AccentText() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (locked) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = AccentText())
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.premium), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            } else if (server.free) {
                                Text(stringResource(R.string.free), color = SuccessText(), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (isSelected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Filled.Check, contentDescription = null, tint = AccentText())
                            }
                        }
                    }
                }
            }
        }
    }

    lockedServer?.let { server ->
        AlertDialog(
            onDismissRequest = { lockedServer = null },
            title = { Text(formatServerName(server.name)) },
            text = { Text(stringResource(R.string.premium_locked)) },
            confirmButton = {
                TextButton(onClick = {
                    lockedServer = null
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(TelegramLinks.ADMIN))
                    )
                }) { Text(stringResource(R.string.contact_admin)) }
            },
            dismissButton = {
                TextButton(onClick = { lockedServer = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showAddKey) {
        AddKeyDialog(viewModel = viewModel, onDismiss = { showAddKey = false })
    }
    if (showAddSub) {
        AddSubscriptionDialog(viewModel = viewModel, onDismiss = { showAddSub = false })
    }
    deleteCustom?.let { custom ->
        AlertDialog(
            onDismissRequest = { deleteCustom = null },
            title = { Text(stringResource(R.string.delete_server_title)) },
            text = { Text(stringResource(R.string.delete_server_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeCustomServer(custom.id)
                    deleteCustom = null
                }) { Text(stringResource(R.string.delete_server)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCustom = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    deleteSub?.let { sub ->
        AlertDialog(
            onDismissRequest = { deleteSub = null },
            title = { Text(stringResource(R.string.delete_subscription_title)) },
            text = { Text(stringResource(R.string.delete_subscription_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeSubscription(sub.id)
                    deleteSub = null
                }) { Text(stringResource(R.string.delete_subscription)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteSub = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/**
 * One user-added server (v1.3.0). Same look as a feed row — the
 * name, the protocol and the ping — but the key icon instead of a
 * country flag (a custom key has no country) and a delete button
 * instead of a lock/free badge. The raw link is never shown.
 */
@Composable
private fun CustomServerRow(
    custom: CustomServer,
    subName: String?,
    isSelected: Boolean,
    isFav: Boolean,
    ping: Long?,
    pingTesting: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val info = custom.toServerInfo()
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Accent().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("\uD83D\uDD11", fontSize = 24.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // Server name cleanup (v1.4.0): custom names are
                // formatted the same way, but a name that does not
                // match a known pattern shows exactly as written.
                val displayName = formatServerName(custom.name)
                Text(displayName, fontWeight = FontWeight.Bold)
                // The protocol only shows when the formatted name
                // does not already carry it.
                val proto = protocolDisplayLabel(info.protocol)
                val subLine = if (proto.isNotEmpty() && displayName.contains(proto, ignoreCase = true)) {
                    subName ?: stringResource(R.string.custom_server)
                } else {
                    "$proto • ${subName ?: stringResource(R.string.custom_server)}"
                }
                Text(
                    subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
                val pingText = when {
                    pingTesting && ping == null -> "…"
                    ping == null -> null
                    ping < 0 -> "—"
                    else -> "$ping ms"
                }
                if (pingText != null) {
                    Text(
                        "${stringResource(R.string.ping)}: $pingText",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            ping == null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                            ping < 0 -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                            ping < 100 -> SuccessText()
                            ping < 300 -> AccentText()
                            else -> DangerText()
                        }
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    if (isFav) Icons.Filled.Star else Icons.Outlined.Star,
                    contentDescription = stringResource(R.string.favorite),
                    tint = if (isFav) AccentText() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.delete_server),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    modifier = Modifier.size(22.dp)
                )
            }
            if (isSelected) {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.Check, contentDescription = null, tint = AccentText())
            }
        }
    }
}

/** Paste-one-key dialog (v1.3.0): a vless/vmess/ss/trojan/socks/http link, added to My Servers. (hy2/tuic/wg links land on "unsupported".) */
@Composable
private fun AddKeyDialog(viewModel: MainViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var keyText by remember { mutableStateOf("") }
    var errorKey by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_key)) },
        text = {
            Column {
                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it; errorKey = null },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.paste_key_hint)) },
                    minLines = 3,
                    shape = RoundedCornerShape(12.dp)
                )
                Row {
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (clip.isNotBlank()) {
                            keyText = clip
                            errorKey = null
                        }
                    }) { Text(stringResource(R.string.paste)) }
                }
                if (errorKey != null) {
                    Text(
                        when (errorKey) {
                            "empty_key" -> stringResource(R.string.empty_key)
                            "invalid_key" -> stringResource(R.string.invalid_key)
                            "unsupported_key" -> stringResource(R.string.unsupported_key)
                            "key_already_added" -> stringResource(R.string.key_already_added)
                            else -> errorKey ?: ""
                        },
                        color = DangerText(),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val err = viewModel.addCustomKey(keyText)
                if (err == null) onDismiss() else errorKey = err
            }) { Text(stringResource(R.string.add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Add-a-subscription dialog (v1.3.0): fetches the list from the pasted URL. */
@Composable
private fun AddSubscriptionDialog(viewModel: MainViewModel, onDismiss: () -> Unit) {
    var nameText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }
    val subLoading by viewModel.subLoading.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_subscription)) },
        text = {
            Column {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it; urlError = false },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.sub_url_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.sub_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                if (urlError) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.invalid_sub_url),
                        color = DangerText(),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !subLoading,
                onClick = {
                    val clean = urlText.trim()
                    // https:// only: an http:// sub URL would send
                    // the panel token (in the URL) and the whole
                    // server list in cleartext.
                    if (!clean.startsWith("https://")) {
                        urlError = true
                        return@TextButton
                    }
                    viewModel.addSubscription(nameText, urlText)
                    onDismiss()
                }
            ) { Text(stringResource(R.string.add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Format a byte count for the data-usage display (v1.2.0). */
fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

/**
 * A usage-history day ("2026-12-09") -> "Dec 9" for the daily
 * breakdown rows (v1.4.0). Falls back to the raw date when parsing
 * fails. Locale.US, like the other date formats in this file.
 */
private fun formatUsageDay(date: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = parser.parse(date) ?: return date
        SimpleDateFormat("MMM d", Locale.US).format(parsed)
    } catch (_: Exception) {
        date
    }
}

/**
 * Mask an IP address for privacy (v1.2.1): every number becomes ***,
 * so 1.2.3.4 shows as ***.***.***.*** and an IPv6 address masks each
 * group the same way. Anything unrecognised just becomes *****.
 */
fun maskIp(ip: String): String {
    return when {
        ip.contains(".") -> ip.split(".").joinToString(".") { "***" }
        ip.contains(":") -> ip.split(":").joinToString(":") { "***" }
        else -> "*****"
    }
}
