package com.aiohub.psm.vpn.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aiohub.psm.vpn.ui.theme.Accent
import com.aiohub.psm.vpn.ui.theme.OnAccent

/** Official AIO HUB PSM Telegram contacts (public links). */
object TelegramLinks {
    const val CHANNEL = "https://t.me/aiohubpsmshop"
    const val GROUP = "https://t.me/aiohubsupport"
    const val ADMIN = "https://t.me/DoubleT2245"
}

@Composable
fun GoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Accent(),
            contentColor = OnAccent(),
            disabledContainerColor = Accent().copy(alpha = 0.4f)
        ),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

/** Country code ("US") -> flag emoji. Returns "" for unknown codes. */
fun flagEmoji(countryCode: String): String {
    val code = countryCode.trim().uppercase()
    if (code.length != 2 || !code.all { it in 'A'..'Z' }) return ""
    val base = 0x1F1E6
    val first = String(Character.toChars(base + (code[0] - 'A')))
    val second = String(Character.toChars(base + (code[1] - 'A')))
    return first + second
}

/** Bytes per second -> "12.4 KB/s" / "1.2 MB/s". */
fun formatSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec < 1024 -> "$bytesPerSec B/s"
        bytesPerSec < 1024 * 1024 -> String.format("%.1f KB/s", bytesPerSec / 1024.0)
        else -> String.format("%.2f MB/s", bytesPerSec / 1024.0 / 1024.0)
    }
}
