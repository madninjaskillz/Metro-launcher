package dev.metro.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.R

/** Open Sans is an open-licensed humanist sans with the same designer lineage as the classic Metro face. */
val OpenSans = FontFamily(
    Font(R.font.open_sans, FontWeight.Light),
    Font(R.font.open_sans, FontWeight.Normal),
    Font(R.font.open_sans, FontWeight.SemiBold),
    Font(R.font.open_sans, FontWeight.Bold),
)

/** Flat accent colours in the spirit of the Metro palette. */
val MetroAccents: List<Pair<String, Color>> = listOf(
    "lime" to Color(0xFFA4C400),
    "green" to Color(0xFF60A917),
    "emerald" to Color(0xFF008A00),
    "teal" to Color(0xFF00ABA9),
    "cyan" to Color(0xFF1BA1E2),
    "cobalt" to Color(0xFF0050EF),
    "indigo" to Color(0xFF6A00FF),
    "violet" to Color(0xFFAA00FF),
    "pink" to Color(0xFFF472D0),
    "magenta" to Color(0xFFD80073),
    "crimson" to Color(0xFFA20025),
    "red" to Color(0xFFE51400),
    "orange" to Color(0xFFFA6800),
    "amber" to Color(0xFFF0A30A),
    "yellow" to Color(0xFFE3C800),
    "brown" to Color(0xFF825A2C),
    "olive" to Color(0xFF6D8764),
    "steel" to Color(0xFF647687),
    "mauve" to Color(0xFF76608A),
    "taupe" to Color(0xFF87794E),
)

fun accentAt(index: Int): Color = MetroAccents[index.coerceIn(0, MetroAccents.lastIndex)].second

@Immutable
data class MetroPalette(
    val accent: Color,
    val background: Color,
    val foreground: Color,
    val subtle: Color,
    val chrome: Color,
    val showWallpaper: Boolean,
    val tileOpacity: Float = 1f,
) {
    /** Default tile colour, made see-through by the tile opacity setting. */
    val tile: Color get() = tileColor(accent)

    fun tileColor(base: Color): Color = base.copy(alpha = base.alpha * tileOpacity)
}

/** Layout and behaviour choices from settings that many composables need. */
@Immutable
data class MetroLook(
    val tileGap: Dp = 6.dp,
    val tileCorner: Dp = 0.dp,
    val showTileLabels: Boolean = true,
    val coloredIcons: Boolean = false,
    val fluentIcons: Boolean = false,
    /** Multiplies how long a live tile waits between flips. */
    val flipPace: Float = 1f,
    val appListIcons: Boolean = true,
    val appListTextScale: Float = 1f,
    /** Glass tiles, and how strongly they're tinted with their colour. */
    val glass: Boolean = false,
    val glassTint: Float = 0.35f,
    val photoTile: Boolean = true,
    val liquidGlass: Boolean = true,
    val colorsFromIcons: Boolean = false,
    val tileIconScale: Float = 1f,
    val tiltGlow: Boolean = true,
    val parallax: Boolean = true,
    val haptics: Boolean = true,
    val musicTile: Boolean = true,
    val calendarTile: Boolean = true,
    val peopleTile: Boolean = true,
    val weatherTile: Boolean = true,
    val fahrenheit: Boolean = false,
    val widgetOwnBackground: Boolean = false,
)

val LocalLook = staticCompositionLocalOf { MetroLook() }

fun lookFrom(s: LauncherSettings) = MetroLook(
    tileGap = s.tileGapDp.dp,
    tileCorner = s.tileCornerDp.dp,
    showTileLabels = s.showTileLabels,
    coloredIcons = s.coloredIcons,
    fluentIcons = s.fluentIcons,
    flipPace = when (s.flipSpeed) { 0 -> 1.8f; 2 -> 0.55f; else -> 1f },
    appListIcons = s.appListIcons,
    appListTextScale = s.appListTextScale,
    glass = s.tileGlass,
    glassTint = s.glassTint,
    photoTile = s.photoTile,
    liquidGlass = s.glassStyle == 1,
    colorsFromIcons = s.tileColorsFromIcons,
    tileIconScale = s.tileIconScale,
    tiltGlow = s.tiltGlow,
    parallax = s.parallax,
    haptics = s.haptics,
    musicTile = s.musicTile,
    calendarTile = s.calendarTile,
    peopleTile = s.peopleTile,
    weatherTile = s.weatherTile,
    widgetOwnBackground = s.widgetOwnBackground,
    fahrenheit = when (s.weatherUnits) {
        1 -> false
        2 -> true
        else -> java.util.Locale.getDefault().country in setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW")
    },
)

fun accentFor(s: LauncherSettings): Color = s.customAccent?.let { Color(it.toInt()) } ?: accentAt(s.accentIndex)

/** Theme driven entirely by the user's settings. */
@Composable
fun MetroTheme(settings: LauncherSettings, content: @Composable () -> Unit) {
    val fromWallpaper by dev.metro.launcher.data.WallpaperAccent.color.collectAsState()
    val accent = fromWallpaper?.takeIf { settings.accentFromWallpaper && settings.customAccent == null }?.let { Color(it) } ?: accentFor(settings)
    MetroTheme(accent, settings.lightTheme, settings.showWallpaper, settings.tileOpacity) {
        CompositionLocalProvider(LocalLook provides lookFrom(settings)) { content() }
    }
}

val LocalMetro = staticCompositionLocalOf {
    MetroPalette(accentAt(4), Color.Black, Color.White, Color(0xFF8A8A8A), Color(0xFF1F1F1F), false)
}

object MetroType {
    val pivot = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Light, fontSize = 52.sp, letterSpacing = (-1.5).sp)
    val header = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Light, fontSize = 30.sp)
    val item = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Light, fontSize = 21.sp)
    val body = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Normal, fontSize = 15.sp)
    val tileLabel = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Normal, fontSize = 13.sp)
    val tileTitle = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val tileText = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 17.sp)
    val count = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Light, fontSize = 34.sp)
    val caption = TextStyle(fontFamily = OpenSans, fontWeight = FontWeight.Normal, fontSize = 12.sp)
}

private fun metroTypography(): Typography {
    val t = Typography()
    fun TextStyle.os() = copy(fontFamily = OpenSans)
    return Typography(
        displayLarge = t.displayLarge.os(), displayMedium = t.displayMedium.os(), displaySmall = t.displaySmall.os(),
        headlineLarge = t.headlineLarge.os(), headlineMedium = t.headlineMedium.os(), headlineSmall = t.headlineSmall.os(),
        titleLarge = t.titleLarge.os(), titleMedium = t.titleMedium.os(), titleSmall = t.titleSmall.os(),
        bodyLarge = t.bodyLarge.os(), bodyMedium = t.bodyMedium.os(), bodySmall = t.bodySmall.os(),
        labelLarge = t.labelLarge.os(), labelMedium = t.labelMedium.os(), labelSmall = t.labelSmall.os(),
    )
}

@Composable
fun MetroTheme(
    accent: Color,
    light: Boolean = false,
    showWallpaper: Boolean = false,
    tileOpacity: Float = 1f,
    content: @Composable () -> Unit,
) {
    val palette = if (light) {
        MetroPalette(accent, Color.White, Color.Black, Color(0xFF6E6E6E), Color(0xFFE5E5E5), showWallpaper, tileOpacity)
    } else {
        MetroPalette(accent, Color.Black, Color.White, Color(0xFF8A8A8A), Color(0xFF1F1F1F), showWallpaper, tileOpacity)
    }
    val scheme = if (light) {
        lightColorScheme(primary = accent, background = Color.White, surface = Color.White, onSurface = Color.Black)
    } else {
        darkColorScheme(primary = accent, background = Color.Black, surface = Color(0xFF1F1F1F), onSurface = Color.White)
    }
    MaterialTheme(colorScheme = scheme, typography = metroTypography()) {
        CompositionLocalProvider(
            LocalMetro provides palette,
            LocalTextStyle provides TextStyle(fontFamily = OpenSans, color = palette.foreground),
        ) { content() }
    }
}
