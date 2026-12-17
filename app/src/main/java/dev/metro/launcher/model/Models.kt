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
    val icon: ImageBitmap? = null,
    val vector: ImageVector? = null,
    /** True when [icon] is a white monochrome glyph (Android 13 themed icon), which suits flat tiles best. */
    val monochrome: Boolean = false,
    val tileColor: Color? = null,
)

data class PinnedTile(val key: String, val size: TileSize)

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
) {
    val label: String get() = app?.label ?: ""
}

data class LauncherSettings(
    val accentIndex: Int = 4,
    val lightTheme: Boolean = false,
    val showWallpaper: Boolean = false,
    val denseTiles: Boolean = true,
    val taskbarEnabled: Boolean = true,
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
