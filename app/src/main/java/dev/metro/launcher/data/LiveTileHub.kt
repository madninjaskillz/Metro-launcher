package dev.metro.launcher.data

import dev.metro.launcher.model.LiveTileData
import kotlinx.coroutines.flow.MutableStateFlow

/** Live tile content per package, written by the notification listener and read by the start screen. */
object LiveTileHub {
    val data = MutableStateFlow<Map<String, LiveTileData>>(emptyMap())
    val connected = MutableStateFlow(false)
}
