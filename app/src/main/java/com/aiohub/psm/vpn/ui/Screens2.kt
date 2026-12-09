package com.aiohub.psm.vpn.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aiohub.psm.vpn.BuildConfig
import com.aiohub.psm.vpn.R
import com.aiohub.psm.vpn.ui.theme.DangerRed
import com.aiohub.psm.vpn.ui.theme.Gold
import com.aiohub.psm.vpn.ui.theme.SuccessGreen

// =====================================================================
// Redeem, Settings, Contact
// =====================================================================

private fun openLink(context: Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

@Composable
fun RedeemScreen(viewModel: MainViewModel) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    val redeemState by viewModel.redeemState.collectAsState()
    // The last code this device redeemed (already consumed — it cannot
    // be used again, so showing it is safe). Saved in prefs on a
    // successful redeem; shown below so the user can see which code
    // they used. (Added in v1.1.0 at the user's request.)
    val lastCode = viewModel.prefs.lastRedeemedCode
    // Premium status, shown here too (v1.1.1, at the user's request)
    // so the plan is visible on the Redeem screen itself.
    val premium by viewModel.premium.collectAsState()

    // Clear the input field after a successful redeem.
    LaunchedEffect(redeemState) {
        if (redeemState is RedeemUiState.Success) code = ""
    }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            stringResource(R.string.redeem_code),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))

        // Premium status on this screen too (v1.1.1).
        if (premium.isPremium) {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = Gold.copy(alpha = 0.28f)),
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
                    Text(stringResource(R.string.free_plan), fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.not_premium_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        // Device ID — the admin generates codes for THIS id.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.device_id), style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        viewModel.deviceId,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(viewModel.deviceId))
                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy))
                    }
                }
                Text(
                    stringResource(R.string.one_device_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = code,
            onValueChange = {
                code = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '-' }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.redeem_code)) },
            placeholder = { Text(stringResource(R.string.redeem_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii
            ),
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(12.dp))
        GoldButton(
            stringResource(R.string.redeem_button),
            onClick = { viewModel.redeem(code) },
            enabled = redeemState !is RedeemUiState.Loading
        )
        Spacer(Modifier.height(12.dp))
        when (val state = redeemState) {
            is RedeemUiState.Loading -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Gold, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.redeeming))
                }
            }
            is RedeemUiState.Success -> {
                Text(
                    stringResource(R.string.redeem_success, state.daysLeft),
                    color = SuccessGreen,
                    fontWeight = FontWeight.Bold
                )
            }
            is RedeemUiState.Error -> {
                Text(
                    when (state.message) {
                        "network" -> stringResource(R.string.error_network)
                        "empty_code" -> stringResource(R.string.empty_code)
                        else -> state.message // backend message (already in Myanmar)
                    },
                    color = DangerRed,
                    fontWeight = FontWeight.Bold
                )
            }
            else -> {}
        }

        Spacer(Modifier.height(20.dp))

        // The code this device redeemed (already used).
        if (lastCode.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Gold.copy(alpha = 0.12f)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.your_code),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            lastCode,
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(lastCode))
                            Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy))
                        }
                    }
                    Text(
                        stringResource(R.string.code_used_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        OutlinedButton(
            onClick = { openLink(context, TelegramLinks.ADMIN) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(R.string.buy_code), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Gold)
        )
    }
}

@Composable
private fun SettingsItemLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
    )
}

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val language by viewModel.language.collectAsState()
    val theme by viewModel.theme.collectAsState()
    val prefs = viewModel.prefs

    var autoConnect by remember { mutableStateOf(prefs.autoConnect) }
    var killSwitch by remember { mutableStateOf(prefs.killSwitch) }
    var dns by remember { mutableStateOf(prefs.customDns) }
    var splitTunnel by remember { mutableStateOf(prefs.splitTunnelApps) }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        Text(
            stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        // Appearance (v1.4.0): language + theme.
        SectionLabel(stringResource(R.string.settings_section_appearance))
        SettingsItemLabel(stringResource(R.string.language))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = language == "my",
                onClick = { viewModel.setLanguage("my") },
                label = { Text(stringResource(R.string.language_myanmar)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold)
            )
            FilterChip(
                selected = language == "en",
                onClick = { viewModel.setLanguage("en") },
                label = { Text(stringResource(R.string.language_english)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold)
            )
        }

        SettingsItemLabel(stringResource(R.string.theme))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("dark" to R.string.theme_dark, "light" to R.string.theme_light, "system" to R.string.theme_system)
                .forEach { (value, labelRes) ->
                    FilterChip(
                        selected = theme == value,
                        onClick = { viewModel.setTheme(value) },
                        label = { Text(stringResource(labelRes)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold)
                    )
                }
        }

        // Connection (v1.4.0): auto-connect, kill switch, custom DNS.
        SectionLabel(stringResource(R.string.settings_section_connection))
        SwitchRow(stringResource(R.string.auto_connect), autoConnect) {
            autoConnect = it
            viewModel.setAutoConnect(it)
        }
        SwitchRow(stringResource(R.string.kill_switch), killSwitch) {
            killSwitch = it
            viewModel.setKillSwitch(it)
        }

        SettingsItemLabel(stringResource(R.string.custom_dns))
        OutlinedTextField(
            value = dns,
            onValueChange = { dns = it; viewModel.setCustomDns(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.custom_dns_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        // Privacy & Apps (v1.4.0): split tunnel.
        SectionLabel(stringResource(R.string.settings_section_privacy))
        SettingsItemLabel(stringResource(R.string.split_tunnel))
        OutlinedTextField(
            value = splitTunnel,
            onValueChange = { splitTunnel = it; viewModel.setSplitTunnelApps(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.split_tunnel_hint)) },
            singleLine = false,
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(8.dp))
        // Pick the excluded apps from the phone's app list instead of
        // typing package names by hand. (v1.1.0)
        var showAppPicker by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = { showAppPicker = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(stringResource(R.string.choose_apps), fontWeight = FontWeight.Bold)
        }
        if (showAppPicker) {
            AppPickerDialog(
                initiallySelected = splitTunnel.split(",")
                    .map { it.trim() }.filter { it.isNotBlank() }.toSet(),
                onSave = { chosen ->
                    val joined = chosen.joinToString(", ")
                    splitTunnel = joined
                    viewModel.setSplitTunnelApps(joined)
                    showAppPicker = false
                },
                onDismiss = { showAppPicker = false }
            )
        }

        // About (v1.4.0): refresh + version.
        SectionLabel(stringResource(R.string.settings_section_about))
        GoldButton(stringResource(R.string.refresh), onClick = {
            viewModel.refreshStatus()
            viewModel.refreshServers()
        })
        Spacer(Modifier.height(16.dp))
        Text(
            "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun ContactCard(
    title: String,
    url: String,
    icon: ImageVector
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Gold.copy(alpha = 0.35f)),
        onClick = { openLink(context, url) }
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // Gold-tinted icon disc, so the row reads as a tappable card.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Gold.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
fun ContactScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    // Result of a manual update check (v1.3.3): show once as a Toast.
    val updateCheckMessage by viewModel.updateCheckMessage.collectAsState()
    LaunchedEffect(updateCheckMessage) {
        when (updateCheckMessage) {
            "up_to_date" -> {
                Toast.makeText(context, context.getString(R.string.update_up_to_date), Toast.LENGTH_LONG).show()
                viewModel.clearUpdateCheckMessage()
            }
            "check_failed" -> {
                Toast.makeText(context, context.getString(R.string.update_check_failed), Toast.LENGTH_LONG).show()
                viewModel.clearUpdateCheckMessage()
            }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        Text(
            stringResource(R.string.contact),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.about_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
        )
        Spacer(Modifier.height(16.dp))
        ContactCard(stringResource(R.string.channel), TelegramLinks.CHANNEL, Icons.Filled.Send)
        ContactCard(stringResource(R.string.group), TelegramLinks.GROUP, Icons.Filled.Group)
        ContactCard(stringResource(R.string.admin), TelegramLinks.ADMIN, Icons.Filled.Person)
        Spacer(Modifier.height(20.dp))
        // Check for Updates (v1.3.3) — manual update check; when an
        // update is available the usual update dialog appears, and
        // when already up to date a Toast says so. The current
        // version is shown under it, so it is easy to see at a
        // glance which version is installed.
        Button(
            onClick = { viewModel.checkForUpdate(manual = true) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            Icon(Icons.Filled.SystemUpdate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.check_update), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        // Services as gold chips instead of a dim one-line footer.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            listOf("VPN", "Streaming", "Software", "Subscription", "Support").forEach { service ->
                Text(
                    service,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .background(Gold.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        // Credits (v1.2.0) — the developer and the shop, as requested.
        Spacer(Modifier.height(28.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.developer_by),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            Text(
                stringResource(R.string.products_by),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
    }
}
