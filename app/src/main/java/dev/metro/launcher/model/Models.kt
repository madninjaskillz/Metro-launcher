package dev.metro.launcher.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

/** Tile footprint in grid units. One unit is a small tile. */
enum class TileSize(val w: Int, val h: Int) {
    Small(1, 1),
    Medium(2, 2),
    Wide(4, 2);

    fun next(): TileSize = when (this) {
        Medium -> Wide
        Wide -> Small
        Small -> Medium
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
)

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
    val startMarginDp: Int = 12,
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
)

/** Where a fold or hinge sits, in dp from the top-left of the window. */
@Immutable
data class Hinge(
    val vertical: Boolean,
    val separating: Boolean,
    val startDp: Float,
    val endDp: Float,
)
