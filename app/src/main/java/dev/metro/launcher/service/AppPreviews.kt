package dev.metro.launcher.service

import androidx.compose.ui.graphics.ImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * The last screen of each app, captured by the taskbar service while the app was in front, for
 * the task switcher's cards. Kept in memory only: nothing is written to storage, and it's gone
 * when Metro stops. Apps that block screenshots (banking, private tabs) are never captured.
 */
object AppPreviews {
    val shots = ConcurrentHashMap<String, ImageBitmap>()
    @Volatile var lastReport: String = "nothing captured yet"
}
