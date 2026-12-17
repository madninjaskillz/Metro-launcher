package dev.metro.launcher.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.metro.launcher.ui.theme.boxBlur
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The frosted picture behind glass tiles. Android doesn't let apps read the wallpaper, so Metro
 * keeps its own small copy of a photo you set as the wallpaper from inside Metro, and forgets it
 * when the wallpaper changes elsewhere or is a live one. Without a copy, glass tiles are just
 * tinted and the wallpaper shows through them unblurred.
 */
object GlassBackdrop {
    /** Blurred copy of the wallpaper photo, in the photo's own proportions; null when there is none. */
    val image = MutableStateFlow<ImageBitmap?>(null)

    private const val FILE = "glass_backdrop.png"
    private const val LONG_SIDE = 540
    private var source: Bitmap? = null
    private var blurredAt = -1f

    private fun file(context: Context) = File(context.filesDir, FILE)
    private fun prefs(context: Context) = context.getSharedPreferences("metro", Context.MODE_PRIVATE)

    /** Keeps a small copy of a photo that was just set as wallpaper [wallpaperId]. Call off the main thread. */
    fun save(context: Context, uri: Uri, wallpaperId: Int) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= LONG_SIDE) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return
        val scale = LONG_SIDE.toFloat() / max(decoded.width, decoded.height)
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).roundToInt(), (decoded.height * scale).roundToInt(), true)
        } else decoded
        file(context).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs(context).edit().putInt("glassWallpaperId", wallpaperId).apply()
        source = small
        blurredAt = -1f
    }

    /** Brings [image] up to date with the current wallpaper and frost amount. Call off the main thread. */
    fun refresh(context: Context, frost: Float) {
        val wm = WallpaperManager.getInstance(context)
        val live = runCatching { wm.wallpaperInfo != null }.getOrDefault(false)
        val id = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)
        val savedId = prefs(context).getInt("glassWallpaperId", Int.MIN_VALUE)
        val f = file(context)
        if (live || !f.exists() || (id >= 0 && id != savedId)) {
            source = null
            blurredAt = -1f
            image.value = null
            return
        }
        val src = source ?: BitmapFactory.decodeFile(f.path)?.also { source = it } ?: return
        if (frost == blurredAt && image.value != null) return
        image.value = frost(src, frost)
        blurredAt = frost
    }

    /** Blurs [src] by [amount] (0..1) on the CPU. */
    fun frost(src: Bitmap, amount: Float): ImageBitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.copy(Bitmap.Config.ARGB_8888, false).getPixels(px, 0, w, 0, 0, w, h)
        val r = (amount * 14).roundToInt()
        repeat(3) { boxBlur(px, w, h, r) }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
