package dev.metro.launcher.data

import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.PinnedTile

/** The apps pinned to the taskbar, in order. With nothing chosen yet, the first few tiles' apps. */
fun taskbarApps(pins: List<String>?, tiles: List<PinnedTile>?, apps: List<AppEntry>): List<AppEntry> {
    val packages = pins ?: tiles.orEmpty().mapNotNull { t -> apps.firstOrNull { it.key == t.key }?.packageName }.distinct().take(5)
    return packages.mapNotNull { p -> apps.firstOrNull { it.packageName == p } }
}
