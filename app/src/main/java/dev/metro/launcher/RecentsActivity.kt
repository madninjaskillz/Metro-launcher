package dev.metro.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.AppLauncher
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.RecentApps
import dev.metro.launcher.ui.system.TaskSwitcher
import dev.metro.launcher.ui.theme.MetroTheme
import android.os.Build
import android.view.WindowManager

/** The task switcher, opened from the taskbar or by the launcher. */
class RecentsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RecentApps.seedFromUsageStats(this)
        // Glass: blur whatever app is behind the switcher (Android 12+, when the phone allows it).
        val glass = LauncherStore.settings.value.taskbarGlass
        if (glass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager.isCrossWindowBlurEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = (40 * resources.displayMetrics.density).toInt() }
        }
        val blurred = glass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager.isCrossWindowBlurEnabled
        setContent {
            val settings by LauncherStore.settings.collectAsStateWithLifecycle()
            val apps by AppCatalog.apps.collectAsStateWithLifecycle()
            val recent by RecentApps.packages.collectAsStateWithLifecycle()
            val entries = remember(apps, recent) { recent.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } } }
            MetroTheme(settings) {
                TaskSwitcher(
                    backgroundAlpha = if (blurred) 0.55f else 0.94f,
                    recent = entries,
                    onOpen = {
                        finish()
                        AppLauncher.launchKey(this, it.key)
                    },
                    onOpenSideBySide = {
                        finish()
                        AppLauncher.launchKey(this, it.key, adjacent = true)
                    },
                    onClose = { AppLauncher.close(this, it.packageName) },
                    onCloseAll = {
                        entries.forEach { AppLauncher.close(this, it.packageName) }
                        RecentApps.clear()
                    },
                    onDismiss = { finish() },
                )
            }
        }
    }
}
