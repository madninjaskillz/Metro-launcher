package dev.metro.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.metro.launcher.model.AppEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Every launchable app, kept fresh as packages are installed, updated or removed. */
object AppCatalog {
    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val launcherApps = app.getSystemService(LauncherApps::class.java)
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) = refresh(app)
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = refresh(app)
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = refresh(app)
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = refresh(app)
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = refresh(app)
        }, Handler(Looper.getMainLooper()))
        refresh(app)
    }

    fun refresh(context: Context) {
        scope.launch {
            _apps.value = load(context)
            _loaded.value = true
        }
    }

    fun byKey(key: String): AppEntry? = _apps.value.firstOrNull { it.key == key }
    fun byPackage(pkg: String): AppEntry? = _apps.value.firstOrNull { it.packageName == pkg }

    private fun load(context: Context): List<AppEntry> {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val metrics = context.resources.displayMetrics
        val iconPx = (64 * metrics.density).toInt()
        val pack = LauncherStore.settings.value.iconPack?.let { IconPacks.load(context, it) }
        val fluent = runCatching { FluentIcons.byPackage(context) }.getOrDefault(emptyMap())
        val fluentCache = HashMap<Int, androidx.compose.ui.graphics.ImageBitmap?>()
        return launcherApps.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != context.packageName }
            .map { info ->
                val drawable = info.getIcon(metrics.densityDpi)
                val full = drawable.toBitmap(iconPx, iconPx)
                val label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName }
                val glyph = FluentIcons.forApp(fluent, info.componentName.packageName, label)?.let { res ->
                    fluentCache.getOrPut(res) { FluentIcons.render(context, res, iconPx)?.asImageBitmap() }
                }
                AppEntry(
                    key = info.componentName.flattenToString(),
                    packageName = info.componentName.packageName,
                    label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName },
                    icon = full.asImageBitmap(),
                    mono = renderMonochrome(drawable, iconPx)?.asImageBitmap(),
                    iconColor = mainColor(full)?.let { androidx.compose.ui.graphics.Color(it) },
                    packIcon = pack?.icon(info.componentName, iconPx)?.asImageBitmap(),
                    fluent = glyph,
                )
            }
            .let { apps ->
                // No weather app on the phone: offer Metro's own weather tile in the list.
                if (apps.any { Regex("weather", RegexOption.IGNORE_CASE).containsMatchIn(it.label) }) apps
                else apps + AppEntry(
                    key = android.content.ComponentName(context, dev.metro.launcher.WeatherOpener::class.java).flattenToString(),
                    packageName = context.packageName,
                    label = "Weather",
                    vector = dev.metro.launcher.ui.tiles.SunVector,
                    tileColor = androidx.compose.ui.graphics.Color(0xFF1BA1E2),
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** The app's themed (Android 13+) icon layer drawn white, or null if it has none. */
    fun renderMonochrome(drawable: Drawable, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < 33 || drawable !is AdaptiveIconDrawable) return null
        val mono = drawable.monochrome ?: return null
        val bmp = createBitmap(size, size)
        val canvas = Canvas(bmp)
        // The adaptive canvas is 108 units with the glyph inside the middle ~66; crop to it.
        val inset = (size * 0.32f).toInt()
        mono.mutate().apply {
            setBounds(-inset, -inset, size + inset, size + inset)
            setTint(android.graphics.Color.WHITE)
            draw(canvas)
        }
        return bmp
    }

    /**
     * The icon's main colour: the most common strongly coloured hue, weighted by how vivid each
     * pixel is, then kept dark enough that white text stays readable on it. Null for grey icons.
     */
    fun mainColor(bmp: Bitmap): Int? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.copy(Bitmap.Config.ARGB_8888, false).getPixels(px, 0, w, 0, 0, w, h)
        val buckets = 24
        val weight = FloatArray(buckets)
        val sumR = FloatArray(buckets)
        val sumG = FloatArray(buckets)
        val sumB = FloatArray(buckets)
        val hsv = FloatArray(3)
        for (c in px) {
            if ((c ushr 24) < 200) continue
            android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[1] < 0.3f || hsv[2] < 0.25f) continue
            val b = ((hsv[0] / 360f) * buckets).toInt().coerceIn(0, buckets - 1)
            val wt = hsv[1] * hsv[2]
            weight[b] += wt
            sumR[b] += ((c shr 16) and 0xFF) * wt
            sumG[b] += ((c shr 8) and 0xFF) * wt
            sumB[b] += (c and 0xFF) * wt
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: return null
        // Ignore a few stray coloured pixels in an otherwise grey icon.
        if (weight[best] < px.size * 0.03f) return null
        val avg = android.graphics.Color.rgb(
            (sumR[best] / weight[best]).toInt(), (sumG[best] / weight[best]).toInt(), (sumB[best] / weight[best]).toInt(),
        )
        android.graphics.Color.colorToHSV(avg, hsv)
        hsv[1] = hsv[1].coerceAtLeast(0.55f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.78f)
        return android.graphics.Color.HSVToColor(hsv)
    }
}
