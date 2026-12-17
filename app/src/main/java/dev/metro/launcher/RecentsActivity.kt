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
import dev.metro.launcher.ui.theme.accentAt

/** The task switcher, opened from the taskbar or by the launcher. */
class RecentsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RecentApps.seedFromUsageStats(this)
        setContent {
            val settings by LauncherStore.settings.collectAsStateWithLifecycle()
            val apps by AppCatalog.apps.collectAsStateWithLifecycle()
            val recent by RecentApps.packages.collectAsStateWithLifecycle()
            val entries = remember(apps, recent) { recent.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } } }
            MetroTheme(accentAt(settings.accentIndex), settings.lightTheme) {
                TaskSwitcher(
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
