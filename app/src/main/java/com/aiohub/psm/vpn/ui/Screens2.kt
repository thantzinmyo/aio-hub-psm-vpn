package com.aiohub.psm.vpn.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aiohub.psm.vpn.BuildConfig
import com.aiohub.psm.vpn.R
import com.aiohub.psm.vpn.ui.theme.Accent
import com.aiohub.psm.vpn.ui.theme.AccentPalettes
import com.aiohub.psm.vpn.ui.theme.AccentText
import com.aiohub.psm.vpn.ui.theme.DangerText
import com.aiohub.psm.vpn.ui.theme.LocalAccentPalette
import com.aiohub.psm.vpn.ui.theme.LocalDarkTheme
import com.aiohub.psm.vpn.ui.theme.OnAccent
import com.aiohub.psm.vpn.ui.theme.SuccessText
import com.aiohub.psm.vpn.ui.theme.settingsRowIconColor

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
                    Text(stringResource(R.string.free_plan), fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.not_premium_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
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
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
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
                    CircularProgressIndicator(color = AccentText(), modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.redeeming))
                }
            }
            is RedeemUiState.Success -> {
                Text(
                    stringResource(R.string.redeem_success, state.daysLeft),
                    color = SuccessText(),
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
                    color = DangerText(),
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
                    containerColor = Accent().copy(alpha = 0.12f), contentColor = MaterialTheme.colorScheme.onSurface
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
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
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
            colors = SwitchDefaults.colors(checkedThumbColor = Accent())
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

/**
 * Sub-screen header (v1.4.4): back arrow + title. Every Settings
 * drill-in sub-screen (including Contact) starts with this; the
 * system back button pops the sub-screen the same way.
 */
@Composable
private fun SubScreenHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            // (v1.4.5) explicit theme colour: the default Icon tint
            // is LocalContentColor (black), so the arrow was
            // black-on-black in the dark theme.
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

/**
 * One Settings menu row (v1.4.4): a multi-colour icon in a tinted
 * disc (the icon colour derives from the chosen theme colour — see
 * settingsRowIconColor), a bold title, and a chevron. Tapping opens
 * the row's own sub-screen.
 */
@Composable
private fun SettingsMenuRow(
    title: String,
    icon: ImageVector,
    hueOffset: Float,
    onClick: () -> Unit
) {
    val palette = LocalAccentPalette.current
    val darkTheme = LocalDarkTheme.current
    val iconColor = settingsRowIconColor(palette, darkTheme, hueOffset)
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Accent().copy(alpha = 0.35f)),
        onClick = onClick
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(iconColor.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

/**
 * Settings (v1.4.4): a clean drill-in menu — five rows, each opening
 * its own sub-screen. The content of the four v1.4.0 sections is
 * preserved, just reorganised; no setting was removed. Contact moved
 * here from the removed bottom tab.
 *
 * Row icons (hue offset from the theme colour — verified contrast
 * ≥ 3.5 in both themes): Appearance 0 (Palette), Connection 55
 * (Wifi), Split Tunnel 110 (Shield), About 200 (Info),
 * Contact 290 (Contacts).
 */
@Composable
fun SettingsScreen(viewModel: MainViewModel, onNavigate: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        Text(
            stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        SettingsMenuRow(
            stringResource(R.string.settings_section_appearance),
            Icons.Filled.Palette, 0f
        ) { onNavigate(Screen.SettingsAppearance.route) }
        SettingsMenuRow(
            stringResource(R.string.settings_section_connection),
            Icons.Filled.Wifi, 55f
        ) { onNavigate(Screen.SettingsConnection.route) }
        SettingsMenuRow(
            stringResource(R.string.settings_section_privacy),
            Icons.Filled.Shield, 110f
        ) { onNavigate(Screen.SettingsPrivacy.route) }
        SettingsMenuRow(
            stringResource(R.string.settings_section_about),
            Icons.Filled.Info, 200f
        ) { onNavigate(Screen.SettingsAbout.route) }
        SettingsMenuRow(
            stringResource(R.string.contact),
            Icons.Filled.Contacts, 290f
        ) { onNavigate(Screen.Contact.route) }
    }
}

/** Appearance sub-screen: language + theme + theme colour (v1.4.4). */
@Composable
fun AppearanceSettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val language by viewModel.language.collectAsState()
    val theme by viewModel.theme.collectAsState()
    val themeColor by viewModel.themeColor.collectAsState()

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        SubScreenHeader(stringResource(R.string.settings_section_appearance), onBack)

        SettingsItemLabel(stringResource(R.string.language))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = language == "my",
                onClick = { viewModel.setLanguage("my") },
                label = { Text(stringResource(R.string.language_myanmar)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Accent(),
                    selectedLabelColor = OnAccent()
                )
            )
            FilterChip(
                selected = language == "en",
                onClick = { viewModel.setLanguage("en") },
                label = { Text(stringResource(R.string.language_english)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Accent(),
                    selectedLabelColor = OnAccent()
                )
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
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Accent(),
                            selectedLabelColor = OnAccent()
                        )
                    )
                }
        }

        // Theme Colour (v1.4.4): the same 5 colours as the Calendar
        // app. Choosing one changes the accent AND the icon colours
        // app-wide (buttons, tabs, highlights, Settings icons) in
        // both themes. Persisted in prefs (themeColor) and applied
        // everywhere on launch; default GOLD.
        SettingsItemLabel(stringResource(R.string.theme_color))
        AccentPalettes.forEach { palette ->
            val selected = themeColor == palette.id
            val nameRes = when (palette.id) {
                "red" -> R.string.theme_red
                "blue" -> R.string.theme_blue
                "jade" -> R.string.theme_jade
                "thingyan" -> R.string.theme_thingyan
                else -> R.string.theme_gold
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (selected) Accent() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                ),
                onClick = { viewModel.setThemeColor(palette.id) }
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(palette.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = palette.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        stringResource(nameRes),
                        modifier = Modifier.weight(1f),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/** Connection sub-screen: auto-connect, kill switch, custom DNS. */
@Composable
fun ConnectionSettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val prefs = viewModel.prefs
    var autoConnect by remember { mutableStateOf(prefs.autoConnect) }
    var killSwitch by remember { mutableStateOf(prefs.killSwitch) }
    var dns by remember { mutableStateOf(prefs.customDns) }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        SubScreenHeader(stringResource(R.string.settings_section_connection), onBack)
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
    }
}

/** Split Tunnel sub-screen: split tunnel + app picker. */
@Composable
fun PrivacySettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val prefs = viewModel.prefs
    var splitTunnel by remember { mutableStateOf(prefs.splitTunnelApps) }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        SubScreenHeader(stringResource(R.string.settings_section_privacy), onBack)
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
    }
}

/** One About body Card — same surface + 14dp shape as the server rows. */
@Composable
private fun AboutCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) { content() }
    }
}

/** About sub-screen: app identity + version + refresh.
 * (v1.4.6) A proper About screen — logo, app name, version, package —
 * instead of just a Refresh button and a version line: in v1.4.4 the
 * screen looked almost empty (and its title was invisible in the dark
 * theme), so tapping About seemed to open nothing.
 * (v1.4.7) Content added — what AIO HUB PSM does (premium VPN,
 * app sharing, web, subscriptions) + "Since 2020": the shop has
 * been selling subscriptions since 2020.
 * (v1.4.8) Rewritten from Alexander's own site text
 * (aiohubpsm.tech/contact/ "About AIO Hub PSM", year 2020 per his
 * word — the site still says 2021, website untouched) + the
 * site's tagline, what-we-do list, three promises and footer,
 * plus tappable links to aiohubpsm.tech and aiohubpsm.app. The
 * big "Refresh" button is REMOVED from About entirely. */
@Composable
fun AboutSettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())
    ) {
        SubScreenHeader(stringResource(R.string.settings_section_about), onBack)
        Spacer(Modifier.height(24.dp))
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.logo_aiohub),
                contentDescription = null,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .border(2.dp, Accent(), CircleShape),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                stringResource(R.string.brand_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(8.dp))
            // (v1.4.7) The shop has sold subscriptions since 2020.
            Text(
                stringResource(R.string.about_since_2020),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = AccentText()
            )
            Spacer(Modifier.height(8.dp))
            // (v1.4.8) Fast • Secure • High Quality — aiohubpsm.tech.
            Text(
                stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = AccentText(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
            )
            Text(
                BuildConfig.APPLICATION_ID,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(16.dp))
        }
        Spacer(Modifier.height(20.dp))
        // (v1.5.0-xray-test) About body as one Card per text, no
        // emojis: each about_body paragraph is its own Card; the
        // mission paragraph becomes a title + one check row per item
        // (real vector Check icons, gold); each about_services line
        // and each promise is its own Card. Text content unchanged
        // (aiohubpsm.tech/contact/, year 2020 per his word).
        for (paragraph in splitAboutParagraphs(stringResource(R.string.about_body))) {
            val mission = if (isMissionParagraph(paragraph)) parseMissionParagraph(paragraph) else null
            if (mission != null) {
                AboutCard {
                    Text(
                        mission.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(10.dp))
                    mission.items.forEachIndexed { index, item ->
                        if (index > 0) Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = Accent(),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                item,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                            )
                        }
                    }
                    mission.footer?.let { footer ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            footer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                        )
                    }
                }
            } else {
                AboutCard {
                    Text(
                        paragraph,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(8.dp))
        // (v1.4.8) What we do — from the site: VPN accounts
        // (ExpressVPN / Norton / Hiddify), Streaming (Netflix,
        // Spotify), Designer (Canva), Education, app sharing, and
        // this app's Premium VPN service. No prices anywhere.
        Text(
            stringResource(R.string.about_what_we_do),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        for (line in splitAboutServiceLines(stringResource(R.string.about_services))) {
            AboutCard {
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        // (v1.4.8) The three service promises, with the site's own
        // wording: Instant Delivery, Full Warranty, 24/7 Support.
        for (promise in listOf(
            stringResource(R.string.about_promise_delivery),
            stringResource(R.string.about_promise_warranty),
            stringResource(R.string.about_promise_support)
        )) {
            AboutCard {
                Text(
                    promise,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(12.dp))
        // (v1.4.8) Tappable website links — the shop and app sharing.
        // The big "Refresh" button is REMOVED from About entirely:
        // it was the server-refresh action and its Burmese label
        // ("ပြန်ဖွင့်မည်") reads as "will reopen/relaunch".
        ContactCard(
            stringResource(R.string.about_link_shop),
            "https://aiohubpsm.tech",
            Icons.Filled.Link
        )
        ContactCard(
            stringResource(R.string.about_link_app),
            "https://aiohubpsm.app",
            Icons.Filled.Link
        )
        Spacer(Modifier.height(16.dp))
        // (v1.4.8) Footer line from aiohubpsm.tech.
        Text(
            stringResource(R.string.about_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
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
        border = BorderStroke(1.dp, Accent().copy(alpha = 0.35f)),
        onClick = { openLink(context, url) }
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // Accent-tinted icon disc, so the row reads as a tappable card.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Accent().copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = AccentText(), modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
fun ContactScreen(viewModel: MainViewModel, onBack: () -> Unit) {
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
        SubScreenHeader(stringResource(R.string.contact), onBack)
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
            colors = ButtonDefaults.buttonColors(containerColor = Accent(), contentColor = OnAccent()),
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
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        // Services as accent chips instead of a dim one-line footer.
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
                        .background(Accent().copy(alpha = 0.14f), RoundedCornerShape(20.dp))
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
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
            )
            Text(
                stringResource(R.string.products_by),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
            )
        }
    }
}
