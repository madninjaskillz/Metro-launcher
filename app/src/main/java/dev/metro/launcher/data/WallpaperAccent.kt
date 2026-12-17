package dev.metro.launcher.data

import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow

/** The wallpaper's main colour, tuned to work as an accent; null if Android can't tell. */
object WallpaperAccent {
    val color = MutableStateFlow<Int?>(null)
    private var listening = false

    fun start(context: Context) {
        val wm = WallpaperManager.getInstance(context.applicationContext)
        refresh(wm)
        if (listening) return
        listening = true
        // Fires when the wallpaper changes, live wallpapers included.
        wm.addOnColorsChangedListener({ _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) refresh(wm)
        }, Handler(Looper.getMainLooper()))
    }

    private fun refresh(wm: WallpaperManager) {
        val colors = runCatching { wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull() ?: return
        // Prefer the most colourful of the wallpaper's main colours, then make it strong enough
        // to carry white text, like the built-in accents.
        val candidates = listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor).map { it.toArgb() }
        val hsv = FloatArray(3)
        val best = candidates.maxByOrNull { c -> android.graphics.Color.colorToHSV(c, hsv); hsv[1] * (0.4f + hsv[2]) } ?: return
        android.graphics.Color.colorToHSV(best, hsv)
        hsv[1] = hsv[1].coerceIn(0.5f, 0.9f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.8f)
        color.value = android.graphics.Color.HSVToColor(hsv)
    }
}
