package dev.metro.launcher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.metro.launcher.MainActivity
import dev.metro.launcher.RecentsActivity
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.AppLauncher
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.RecentApps
import dev.metro.launcher.ui.system.Taskbar
import dev.metro.launcher.ui.theme.MetroTheme
import dev.metro.launcher.ui.theme.accentAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Replaces the system taskbar that disappears when another launcher is the default.
 *
 * It is an accessibility service because that is the only way a regular app can keep a bar
 * above every other app and know which app is in front. It never reads window content: it
 * only listens for "a new window came to the front" and checks whether the keyboard is open.
 */
class TaskbarService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var bar: ComposeView? = null
    private var homeInFront = true
    private var switcherInFront = false
    private var keyboardOpen = false

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        LauncherStore.init(this)
        RecentApps.init(this)
        AppCatalog.start(this)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        addBar()
        scope.launch {
            combine(LauncherStore.settings, AppCatalog.apps) { s, _ -> s }.collect { updateVisibility() }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowInFront(event)
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                keyboardOpen = try {
                    windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                } catch (e: RuntimeException) {
                    false
                }
                updateVisibility()
            }
        }
    }

    private fun onWindowInFront(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        if (pkg == packageName) {
            homeInFront = cls == MainActivity::class.java.name
            switcherInFront = cls == RecentsActivity::class.java.name
            RecentApps.foreground.value = null
        } else {
            // Only full activities count; dialogs, toasts and the system UI shade don't change the front app.
            val isActivity = try {
                packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
                true
            } catch (e: Exception) {
                false
            }
            if (!isActivity) return
            homeInFront = isLauncher(pkg)
            switcherInFront = false
            if (!homeInFront && AppCatalog.byPackage(pkg) != null) RecentApps.noteForeground(pkg)
        }
        updateVisibility()
    }

    private fun isLauncher(pkg: String): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.queryIntentActivities(home, 0).any { it.activityInfo.packageName == pkg }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Folding or unfolding: the cover screen is a phone and gets no taskbar.
        updateVisibility()
    }

    private fun isLargeScreen(): Boolean {
        val wm = getSystemService(WindowManager::class.java)
        val bounds = wm.currentWindowMetrics.bounds
        val density = resources.displayMetrics.density
        return minOf(bounds.width(), bounds.height()) / density >= 600f
    }

    private fun updateVisibility() {
        val show = LauncherStore.settings.value.taskbarEnabled && isLargeScreen() &&
            !homeInFront && !switcherInFront && !keyboardOpen
        bar?.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun addBar() {
        if (bar != null) return
        val wm = getSystemService(WindowManager::class.java)
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@TaskbarService)
            setViewTreeSavedStateRegistryOwner(this@TaskbarService)
            visibility = View.GONE
            setContent {
                val settings by LauncherStore.settings.collectAsStateWithLifecycle()
                val apps by AppCatalog.apps.collectAsStateWithLifecycle()
                val tiles by LauncherStore.tiles.collectAsStateWithLifecycle()
                val pins by LauncherStore.taskbar.collectAsStateWithLifecycle()
                val recent by RecentApps.packages.collectAsStateWithLifecycle()
                val foreground by RecentApps.foreground.collectAsStateWithLifecycle()
                val pinnedApps = remember(apps, pins, tiles) {
                    val pkgs = pins ?: tiles.orEmpty().mapNotNull { t -> apps.firstOrNull { it.key == t.key }?.packageName }.distinct().take(5)
                    pkgs.mapNotNull { p -> apps.firstOrNull { it.packageName == p } }
                }
                val recentApps = remember(apps, recent) { recent.mapNotNull { p -> apps.firstOrNull { it.packageName == p } } }
                MetroTheme(accentAt(settings.accentIndex), settings.lightTheme) {
                    Taskbar(
                        pinned = pinnedApps,
                        recent = recentApps,
                        foregroundPackage = foreground,
                        onStart = { performGlobalAction(GLOBAL_ACTION_HOME) },
                        onApp = { AppLauncher.launchKey(this@TaskbarService, it.key) },
                        onAppSideBySide = { AppLauncher.launchKey(this@TaskbarService, it.key, adjacent = true) },
                        onTaskView = {
                            startActivity(
                                Intent(this@TaskbarService, RecentsActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                            )
                        },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM }
        wm.addView(view, params)
        bar = view
        updateVisibility()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        bar?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        bar = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
