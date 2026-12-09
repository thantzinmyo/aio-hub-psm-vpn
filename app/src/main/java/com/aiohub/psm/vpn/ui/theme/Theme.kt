package com.aiohub.psm.vpn.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// AIO HUB PSM — Gold / Black premium theme (matches the approved design).
// Design tokens: gold #d9a92c, gold-2 #f2cd5c, gold-deep #9a7414,
// dark bg radial gradient #2a2110 -> #121216 -> #0c0c0f,
// light bg #f3efe4 (gradient #fdf3d3 -> #f6efdc -> #efe8d2).
val Gold = Color(0xFFD9A92C)
val GoldDeep = Color(0xFF9A7414)
val GoldLight = Color(0xFFF2CD5C)
val GoldGlow = Color(0xFF2A2110)
val GoldPale = Color(0xFFFFE89A)
val PremiumBlack = Color(0xFF0A0A0A)
val DarkBackground = Color(0xFF0C0C0F)
val DarkSurface = Color(0xFF1C1C1E)
val LightBackground = Color(0xFFF3EFE4)
val LightSurface = Color(0xFFFFFFFF)
val SuccessGreen = Color(0xFF2ECC71)
val DangerRed = Color(0xFFE74C3C)

private val DarkColors = darkColorScheme(
    primary = Gold,
    secondary = GoldLight,
    tertiary = GoldDeep,
    background = DarkBackground,
    surface = DarkSurface,
    onPrimary = PremiumBlack,
    onSecondary = PremiumBlack,
    onBackground = Color.White,
    onSurface = Color.White
)

private val LightColors = lightColorScheme(
    primary = GoldDeep,
    secondary = Gold,
    tertiary = GoldLight,
    background = LightBackground,
    surface = LightSurface,
    onPrimary = Color.White,
    onSecondary = PremiumBlack,
    onBackground = PremiumBlack,
    onSurface = PremiumBlack
)

@Composable
fun AioHubTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}

/**
 * The design's screen background: a radial gold glow at the top fading
 * to rich black (dark) / warm cream (light). Wrap every screen in this
 * so the app no longer looks flat. Since v1.2.0 it also carries the
 * animated gold network (NetworkCanvas) behind the content — the
 * constellation effect the user asked for, in the brand's gold.
 */
@Composable
fun GradientBackground(darkTheme: Boolean, content: @Composable () -> Unit) {
    val colors = if (darkTheme) {
        listOf(GoldGlow, Color(0xFF121216), DarkBackground)
    } else {
        listOf(Color(0xFFFDF3D3), Color(0xFFF6EFDC), Color(0xFFEFE8D2))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val radius = size.height * 1.15f
                drawRect(
                    brush = Brush.radialGradient(
                        colors = colors,
                        center = Offset(size.width / 2f, -size.height * 0.08f),
                        radius = radius
                    )
                )
            }
    ) {
        NetworkCanvas(darkTheme, Modifier.fillMaxSize())
        content()
    }
}
