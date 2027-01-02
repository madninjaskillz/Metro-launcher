package dev.metro.launcher.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Tile footprint in grid units, where one unit is a small tile. Any size from 1×1 to 8×8 works;
 * the named sizes are the usual ones.
 */
@Immutable
data class TileSize(val w: Int, val h: Int) {
    /** The preset's name, or "3x2" style for a custom size. Used when saving. */
    val name: String get() = presets.entries.firstOrNull { it.value == this }?.key ?: "${w}x$h"

    val isSmall: Boolean get() = w == 1 || h == 1
    val isWide: Boolean get() = w > h

    /** The resize button cycles through the presets. */
    fun next(): TileSize {
        val list = presets.values.toList()
        val i = list.indexOf(this)
        return if (i < 0) Medium else list[(i + 1) % list.size]
    }

    companion object {
        const val MAX = 8
        val Small = TileSize(1, 1)
        val Medium = TileSize(2, 2)
        val Wide = TileSize(4, 2)
        val Large = TileSize(4, 4)
        val Tall = TileSize(2, 4)

        val presets: Map<String, TileSize> = linkedMapOf(
            "Small" to Small, "Medium" to Medium, "Wide" to Wide, "Large" to Large, "Tall" to Tall,
        )

        fun of(w: Int, h: Int) = TileSize(w.coerceIn(1, MAX), h.coerceIn(1, MAX))

        /** Reads a preset name ("Wide") or a custom "WxH" size; throws on anything else. */
        fun valueOf(text: String): TileSize {
            presets[text]?.let { return it }
            presets.entries.firstOrNull { it.key.equals(text, ignoreCase = true) }?.let { return it.value }
            val m = Regex("(\\d+)\\s*[xX×]\\s*(\\d+)").matchEntire(text.trim()) ?: throw IllegalArgumentException(text)
            return of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
    }
}

/** A launchable app. [key] is the flattened component name of its launcher activity. */
@Immutable
data class AppEntry(
    val key: String,
    val packageName: String,
    val label: String,
    /** The app's normal, full-colour icon. */
    val icon: ImageBitmap? = null,
    val vector: ImageVector? = null,
    /** The app's themed (Android 13+) glyph drawn white, which suits flat tiles best. Null if the app has none. */
    val mono: ImageBitmap? = null,
    val tileColor: Color? = null,
    /** The main colour of the app's icon, made dark enough for white text. Null for grey icons. */
    val iconColor: Color? = null,
    /** The icon from the chosen icon pack, if it has one for this app. */
    val packIcon: ImageBitmap? = null,
    /** A Windows-style Fluent glyph, drawn white, for everyday apps (phone, mail, camera...). */
    val fluent: ImageBitmap? = null,
)

/** The colour a tile or icon square for [app] gets when it has no colour of its own. */
fun tileColorFor(app: AppEntry?, fromIcons: Boolean, accent: Color): Color =
    app?.tileColor ?: (if (fromIcons) app?.iconColor else null) ?: accent

/**
 * A pinned tile. [color] (ARGB) and [label] override the defaults when set.
 * A drawer is a tile with [children]: tapping it opens the tiles inside it in place.
 */
data class PinnedTile(
    val key: String,
    val size: TileSize,
    val color: Long? = null,
    val label: String? = null,
    val children: List<PinnedTile>? = null,
) {
    val isDrawer: Boolean get() = children != null

    companion object {
        const val DRAWER_PREFIX = "drawer:"
        fun newDrawerKey() = DRAWER_PREFIX + java.util.UUID.randomUUID().toString().take(8)
    }
}

/** One notification as shown on the back of a live tile. */
@Immutable
data class LiveItem(
    val title: String,
    val text: String,
    val postedAt: Long,
    val image: ImageBitmap? = null,
    /** The notification's own key, so a tap can open it (see LiveTileHub.open). */
    val notificationKey: String? = null,
    /** A bigger picture for behind the tile's text: the notification's photo, else its large icon. */
    val backdrop: ImageBitmap? = null,
)

/** Everything a live tile knows about one app's notifications. */
@Immutable
data class LiveTileData(
    val count: Int,
    val items: List<LiveItem>,
)

/** A tile ready to draw: what is pinned, plus the app and its live data. */
@Immutable
data class TileModel(
    val key: String,
    val app: AppEntry?,
    val size: TileSize,
    val live: LiveTileData?,
    val color: Color? = null,
    val customLabel: String? = null,
    /** Set for a drawer: the tiles inside it. */
    val children: List<TileModel>? = null,
    /** Set for a tile that hosts an Android widget. */
    val widgetId: Int? = null,
) {
    val isDrawer: Boolean get() = children != null
    val label: String get() = customLabel ?: app?.label ?: if (isDrawer) "drawer" else ""
}

data class LauncherSettings(
    // Colours and background
    val accentIndex: Int = 4,
    /** ARGB; overrides [accentIndex] when set. */
    val customAccent: Long? = null,
    val lightTheme: Boolean = false,
    val showWallpaper: Boolean = false,
    /** How much to darken the wallpaper behind the tiles, 0 to 0.8. */
    val wallpaperDim: Float = 0.3f,
    // Tiles
    val phoneColumns: Int = 6,
    /** 0 small, 1 normal, 2 large: how big tiles are on big screens. */
    val bigScreenTileScale: Int = 1,
    val tileGapDp: Int = 6,
    val tileCornerDp: Int = 0,
    val tileOpacity: Float = 1f,
    val showTileLabels: Boolean = true,
    /** Use apps' own colourful icons instead of white glyphs. */
    val coloredIcons: Boolean = false,
    /** Windows-style Fluent glyphs for everyday apps, in place of their own icons. */
    val fluentIcons: Boolean = true,
    val startMarginDp: Int = 12,
    /** The photos app's tile cycles through random photos from the past week. */
    val photoTile: Boolean = true,
    /** Glass tiles: a tint of the tile colour over the (frosted) wallpaper. */
    val tileGlass: Boolean = false,
    /** How strongly a glass tile is tinted with its colour, 0..1. */
    val glassTint: Float = 0.35f,
    /** How much the wallpaper behind glass tiles is blurred, 0..1. */
    val glassFrost: Float = 0.6f,
    /** 0 frosted glass, 1 liquid glass (bends the picture at the edges, with highlights). */
    val glassStyle: Int = 1,
    /** Tiles without their own colour take the main colour of the app's icon instead of the accent. */
    val tileColorsFromIcons: Boolean = false,
    /** Scales the icons on tiles; 1 fills the room each tile has comfortably. */
    val tileIconScale: Float = 1f,
    /** How much the wallpaper is darkened behind the app list on a phone (or cover screen). */
    val appListDim: Float = 0.75f,
    /** A soft glow on tiles that slides corner to corner as the phone tilts. */
    val tiltGlow: Boolean = true,
    /** The wallpaper shifts very slightly against the tiles as the phone tilts. */
    val parallax: Boolean = true,
    /** Take the accent colour from the wallpaper. */
    val accentFromWallpaper: Boolean = false,
    /** Light vibration ticks on long-press, drags and snaps. */
    val haptics: Boolean = true,
    /** Music apps' tiles show what's playing, with play/pause. */
    val musicTile: Boolean = true,
    /** The calendar app's tile shows your next event. */
    val calendarTile: Boolean = true,
    /** The contacts app's tile cycles through contact photos. */
    val peopleTile: Boolean = true,
    /** The weather tile shows the local weather. */
    val weatherTile: Boolean = true,
    /** 0 = by region, 1 = °C, 2 = °F. */
    val weatherUnits: Int = 0,
    /** Package of the icon pack used for tile icons, or null for the apps' own icons. */
    val iconPack: String? = null,
    /** On a foldable's cover screen, shrink the inner screen's tile layout instead of reflowing it. */
    val coverMirrorsInner: Boolean = true,
    /** Last tile grid seen on the big screen: its column count and width, used by [coverMirrorsInner]. */
    val innerGridColumns: Int = 0,
    val innerGridWidthDp: Int = 0,
    // Live tiles
    val liveTiles: Boolean = true,
    /** 0 slow, 1 normal, 2 fast. */
    val flipSpeed: Int = 1,
    // App list
    val appListIcons: Boolean = true,
    val appListTextScale: Float = 1f,
    val appsPaneCollapsed: Boolean = false,
    val collapsedGroups: Set<Char> = emptySet(),
    val hiddenApps: Set<String> = emptySet(),
    // Taskbar
    val taskbarEnabled: Boolean = true,
    val taskbarOnPhone: Boolean = false,
    /** Fold the bar into a small corner button so it doesn't cover apps; tap the button to bring it out. */
    val taskbarAutoHide: Boolean = false,
    /** Folded by holding start: only the start button shows until start is held again. */
    val taskbarCollapsed: Boolean = false,
    /** The pop-up start menu shows the app list (true) or the tiles (false). */
    val startMenuShowsList: Boolean = false,
    /** The taskbar's start menu fills the screen above the bar. */
    val startMenuFullScreen: Boolean = false,
    /** A home button first on the taskbar, opening Metro's full home screen. */
    val taskbarHomeButton: Boolean = true,
    /** Swipe up from just above the bottom edge (or off the taskbar) to open the task switcher. */
    val swipeUpSwitcher: Boolean = true,
    /** Where to swipe from for Metro's task switcher: 0 off, 1 just above the bottom edge, 2 left edge, 3 right edge. */
    val switcherGesture: Int = 3,
    /** Reserve the taskbar's strip so apps end above it (needs Shizuku). */
    val reserveTaskbarSpace: Boolean = false,
    val hideInFullScreen: Boolean = true,
    /** The first-run walk-through has been finished or skipped. */
    val onboarded: Boolean = false,
    /** Keep widgets' own card backgrounds instead of showing the tile colour or glass. */
    val widgetOwnBackground: Boolean = false,
    /** How apps open from home: 0 Windows Phone turnstile, 1 grow from the tile, 2 shrink into start, 3 the system's own. */
    val launchAnimation: Int = 0,
    val taskbarGlass: Boolean = true,
    val taskbarBlurDp: Int = 24,
    val taskbarOpacity: Float = 0.45f,
    val taskbarIconDp: Int = 36,
    val taskbarShowRecents: Boolean = true,
    val taskbarRecentCount: Int = 4,
    val taskbarCentered: Boolean = true,
)

data class PermissionState(
    val notificationAccess: Boolean = false,
    val accessibility: Boolean = false,
    val usageAccess: Boolean = false,
    val isDefaultHome: Boolean = false,
    /** Can read photos, for the photos live tile (true with partial "selected photos" access too). */
    val photos: Boolean = false,
    val calendar: Boolean = false,
    val contacts: Boolean = false,
    val location: Boolean = false,
)

/** Where a fold or hinge sits, in dp from the top-left of the window. */
@Immutable
data class Hinge(
    val vertical: Boolean,
    val separating: Boolean,
    val startDp: Float,
    val endDp: Float,
)
