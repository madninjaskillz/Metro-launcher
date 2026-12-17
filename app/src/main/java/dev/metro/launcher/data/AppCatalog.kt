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
        return launcherApps.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != context.packageName }
            .map { info ->
                val drawable = info.getIcon(metrics.densityDpi)
                AppEntry(
                    key = info.componentName.flattenToString(),
                    packageName = info.componentName.packageName,
                    label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName },
                    icon = drawable.toBitmap(iconPx, iconPx).asImageBitmap(),
                    mono = renderMonochrome(drawable, iconPx)?.asImageBitmap(),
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
}
