package dev.metro.launcher.data

import androidx.compose.ui.graphics.Color
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.LiveTileData
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileModel

/** Joins pinned tiles with their apps and live data. Shared by the home screen and the start menu. */
fun buildTileModels(
    pins: List<PinnedTile>,
    apps: List<AppEntry>,
    loaded: Boolean,
    live: Map<String, LiveTileData>,
): List<TileModel> {
    val byKey = apps.associateBy { it.key }
    return pins.mapNotNull { pin ->
        val entry = byKey[pin.key] ?: return@mapNotNull if (loaded) null else TileModel(pin.key, null, pin.size, null)
        TileModel(pin.key, entry, pin.size, live[entry.packageName], pin.color?.let { Color(it.toInt()) }, pin.label)
    }
}
