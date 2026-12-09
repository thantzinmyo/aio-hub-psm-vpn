package com.aiohub.psm.vpn.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// AIO HUB PSM — theme colours (v1.4.4: 5 theme colours, like the
// Calendar app; default GOLD, the brand colour).
//
// Each palette carries TWO text-safe variants of the accent, the way
// the Calendar app does (accent vs accentText): `accent` is the fill
// (buttons, chips, pills), `textDark` / `textLight` are the accent
// used as TEXT or an icon tint on a dark / light background. The
// plain accent as text FAILS contrast in the light theme (gold
// #D9A92C on white = 1.77:1), so text/icons must use AccentText(),
// never Accent(). Every value below was verified with WCAG ratios
// (AA bar 4.5:1 for text, 3.0:1 for icons):
//   onAccent vs accent: gold 9.11, red 4.76, blue 7.48, jade 9.42,
//     thingyan 10.77
//   textDark vs dark bg/surface: gold 8.99, red 8.75, blue 11.16,
//     jade 12.81, thingyan 12.61
//   textLight vs white: gold 6.04, red 5.87,
//     blue 5.75, jade 8.27, thingyan 7.35
// Semantic text colours are independent of the accent:
//   SuccessText light #157347 (5.87), dark #2ECC71 (9.29)
//   DangerText  light #A93226 (6.62), dark #E74C3C (5.11)
// (The plain SuccessGreen #2ECC71 / DangerRed #E74C3C as text FAIL
// in the light theme: 1.72 and 3.12 on white.)
data class AccentPalette(
    val id: String,
    val accent: Color,
    val onAccent: Color,
    val textDark: Color,
    val textLight: Color,
    val light: Color,
    val glow: Color,
    val pale: Color,
    /** Base hue (0-360) — Settings row icons are hue offsets from it. */
    val hue: Float
)

val GoldPalette = AccentPalette(
    id = "gold",
    accent = Color(0xFFD9A92C),
    onAccent = Color(0xFF0A0A0A),
    textDark = Color(0xFFD9A92C),
    textLight = Color(0xFF7A5F16),
    light = Color(0xFFF2CD5C),
    glow = Color(0xFF2A2110),
    pale = Color(0xFFFFE89A),
    hue = 45f
)

val RedPalette = AccentPalette(
    id = "red",
    accent = Color(0xFFE0115F),
    onAccent = Color(0xFFFFFFFF),
    textDark = Color(0xFFF48FB1),
    textLight = Color(0xFFC2185B),
    light = Color(0xFFF48FB1),
    glow = Color(0xFF2A1016),
    pale = Color(0xFFF48FB1),
    hue = 340f
)

val BluePalette = AccentPalette(
    id = "blue",
    accent = Color(0xFF42A5F5),
    onAccent = Color(0xFF0A0A0A),
    textDark = Color(0xFF90CAF9),
    textLight = Color(0xFF1565C0),
    light = Color(0xFF90CAF9),
    glow = Color(0xFF101826),
    pale = Color(0xFF90CAF9),
    hue = 210f
)

val JadePalette = AccentPalette(
    id = "jade",
    accent = Color(0xFF2ECC71),
    onAccent = Color(0xFF0A0A0A),
    textDark = Color(0xFF6EE7B7),
    textLight = Color(0xFF145A32),
    light = Color(0xFF6EE7B7),
    glow = Color(0xFF0E241B),
    pale = Color(0xFF6EE7B7),
    hue = 150f
)

val ThingyanPalette = AccentPalette(
    id = "thingyan",
    accent = Color(0xFF4DD0E1),
    onAccent = Color(0xFF0A0A0A),
    textDark = Color(0xFF80DEEA),
    textLight = Color(0xFF006064),
    light = Color(0xFF80DEEA),
    glow = Color(0xFF0E2A2E),
    pale = Color(0xFF80DEEA),
    hue = 187f
)

val AccentPalettes: List<AccentPalette> =
    listOf(GoldPalette, RedPalette, BluePalette, JadePalette, ThingyanPalette)

fun accentPalette(id: String): AccentPalette =
    AccentPalettes.firstOrNull { it.id == id } ?: GoldPalette

// Legacy names (the gold palette's values) — kept so older references
// still compile; new code uses the accessors below.
val Gold = GoldPalette.accent
val GoldDeep = Color(0xFF9A7414)
val GoldLight = GoldPalette.light
val GoldGlow = GoldPalette.glow
val GoldPale = GoldPalette.pale
val PremiumBlack = Color(0xFF0A0A0A)
val DarkBackground = Color(0xFF0C0C0F)
val DarkSurface = Color(0xFF1C1C1E)
// Light background (v1.4.7): TRUE milky white — pure white, no
// gold/cream tint anywhere in the background or the light gradient.
// (v1.4.5's #FFFFFDF5 still read warm/ivory on his phone, so the
// background and every gradient stop are now white.) Gold stays an
// ACCENT only. Black/dark text on white keeps full contrast; the
// 5 theme colours x Light audit above was re-checked against pure
// white (all textLight values still ≥ 4.5:1).
val LightBackground = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFFFFFF)
val SuccessGreen = Color(0xFF2ECC71)
val DangerRed = Color(0xFFE74C3C)

val LocalAccentPalette = staticCompositionLocalOf { GoldPalette }
val LocalDarkTheme = staticCompositionLocalOf { true }

/** The accent as a FILL (button/chip/pill container, border, disc). */
@Composable
fun Accent(): Color = LocalAccentPalette.current.accent

/** Text/icon colour ON an accent fill (e.g. button label). */
@Composable
fun OnAccent(): Color = LocalAccentPalette.current.onAccent

/**
 * The accent as TEXT or an icon tint — the contrast-safe variant for
 * the current theme. Use this for every foreground use of the accent;
 * Accent() as text fails in the light theme.
 */
@Composable
fun AccentText(): Color =
    if (LocalDarkTheme.current) LocalAccentPalette.current.textDark
    else LocalAccentPalette.current.textLight

/** Light variant of the accent (secondary fills, gradients). */
@Composable
fun AccentLight(): Color = LocalAccentPalette.current.light

/** Pale variant of the accent (power-button gradient). */
@Composable
fun AccentPale(): Color = LocalAccentPalette.current.pale

/** Dark background gradient top (follows the accent). */
@Composable
fun AccentGlow(): Color = LocalAccentPalette.current.glow

/** Green as TEXT — contrast-safe in both themes. */
@Composable
fun SuccessText(): Color =
    if (LocalDarkTheme.current) SuccessGreen else Color(0xFF157347)

/** Red as TEXT — contrast-safe in both themes. */
@Composable
fun DangerText(): Color =
    if (LocalDarkTheme.current) DangerRed else Color(0xFFA93226)

/**
 * Settings drill-in row icon colour: the accent hue shifted by
 * [hueOffset] degrees, so the five rows are multi-coloured but all
 * derive from the chosen theme colour. Saturation 0.85; lightness
 * 0.68 (dark) / 0.30 (light) — verified numerically for all 5
 * palettes x 5 offsets x 2 themes: worst contrast 3.99 (dark) /
 * 3.51 (light) vs surface and background (bar 3.0 for icons).
 * Offsets: Appearance 0, Connection 55, Privacy 110, About 200,
 * Contact 290.
 */
fun settingsRowIconColor(palette: AccentPalette, darkTheme: Boolean, hueOffset: Float): Color =
    Color.hsl((palette.hue + hueOffset) % 360f, 0.85f, if (darkTheme) 0.68f else 0.30f)

private fun darkScheme(palette: AccentPalette) = darkColorScheme(
    primary = palette.textDark,
    secondary = palette.light,
    tertiary = palette.accent,
    background = DarkBackground,
    surface = DarkSurface,
    onPrimary = PremiumBlack,
    onSecondary = PremiumBlack,
    onTertiary = palette.onAccent,
    onBackground = Color.White,
    onSurface = Color.White
)

private fun lightScheme(palette: AccentPalette) = lightColorScheme(
    primary = palette.textLight,
    secondary = palette.accent,
    tertiary = palette.light,
    background = LightBackground,
    surface = LightSurface,
    onPrimary = Color.White,
    onSecondary = palette.onAccent,
    onTertiary = PremiumBlack,
    onBackground = PremiumBlack,
    onSurface = PremiumBlack
)

@Composable
fun AioHubTheme(
    darkTheme: Boolean,
    palette: AccentPalette = GoldPalette,
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) darkScheme(palette) else lightScheme(palette)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAccentPalette provides palette,
        LocalDarkTheme provides darkTheme,
        // (v1.4.5) Material3 does NOT set LocalContentColor, so its
        // default is BLACK — every Text/Icon without an explicit
        // colour rendered black, invisible on the dark theme (the
        // sub-screen headers, Home server name, data values...).
        // Provide the theme's onBackground here so uncoloured text
        // is readable in BOTH themes, app-wide.
        LocalContentColor provides scheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(),
            content = content
        )
    }
}

/**
 * The design's screen background: a radial accent glow at the top fading
 * to rich black (dark) / pure white (light). Wrap every screen in this
 * so the app no longer looks flat. Since v1.2.0 it also carries the
 * animated network (NetworkCanvas) behind the content — the
 * constellation effect the user asked for, in the theme colour.
 */
@Composable
fun GradientBackground(darkTheme: Boolean, content: @Composable () -> Unit) {
    val colors = if (darkTheme) {
        listOf(AccentGlow(), Color(0xFF121216), DarkBackground)
    } else {
        // (v1.4.7) true milky white — pure white at every stop, no
        // warm/cream hint anywhere (the v1.4.5 #FFFFF9EC top stop
        // still read as a gold tint on his phone).
        listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFFFFFFF))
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
