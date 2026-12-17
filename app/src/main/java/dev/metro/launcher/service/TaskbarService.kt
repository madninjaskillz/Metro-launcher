package dev.metro.launcher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ContextThemeWrapper
import androidx.activity.ComponentDialog
import dev.metro.launcher.R
import dev.metro.launcher.ui.system.TaskbarStyle
import kotlinx.coroutines.flow.MutableStateFlow
import android.view.Gravity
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
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import dev.metro.launcher.MainActivity
import dev.metro.launcher.RecentsActivity
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.AppLauncher
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.RecentApps
import dev.metro.launcher.ui.system.Taskbar
import dev.metro.launcher.ui.theme.MetroTheme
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
    private var dialog: ComponentDialog? = null
    private val blurAvailable = MutableStateFlow(false)
    private var blurListener: java.util.function.Consumer<Boolean>? = null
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
        val settings = LauncherStore.settings.value
        val show = settings.taskbarEnabled && (settings.taskbarOnPhone || isLargeScreen()) &&
            !homeInFront && !switcherInFront && !keyboardOpen
        val d = dialog ?: return
        applyBlur()
        if (show && !d.isShowing) d.show() else if (!show && d.isShowing) d.hide()
    }

    /** Real background blur behind the bar (Android 12+, when the phone has window blur on). */
    private fun applyBlur() {
        val window = dialog?.window ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val s = LauncherStore.settings.value
        val px = if (s.taskbarGlass && blurAvailable.value) (s.taskbarBlurDp * resources.displayMetrics.density).toInt() else 0
        window.setBackgroundBlurRadius(px)
    }

    private fun addBar() {
        if (dialog != null) return
        val themed = ContextThemeWrapper(this, R.style.Theme_Metro_Overlay)
        val view = ComposeView(themed).apply {
            setContent {
                val settings by LauncherStore.settings.collectAsStateWithLifecycle()
                val apps by AppCatalog.apps.collectAsStateWithLifecycle()
                val tiles by LauncherStore.tiles.collectAsStateWithLifecycle()
                val pins by LauncherStore.taskbar.collectAsStateWithLifecycle()
                val recent by RecentApps.packages.collectAsStateWithLifecycle()
                val foreground by RecentApps.foreground.collectAsStateWithLifecycle()
                val blurOn by blurAvailable.collectAsStateWithLifecycle()
                val pinnedApps = remember(apps, pins, tiles) {
                    val pkgs = pins ?: tiles.orEmpty().mapNotNull { t -> apps.firstOrNull { it.key == t.key }?.packageName }.distinct().take(5)
                    pkgs.mapNotNull { p -> apps.firstOrNull { it.packageName == p } }
                }
                val recentApps = remember(apps, recent) { recent.mapNotNull { p -> apps.firstOrNull { it.packageName == p } } }
                val glassBlurred = settings.taskbarGlass && blurOn && settings.taskbarBlurDp > 0
                MetroTheme(settings) {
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
                        style = TaskbarStyle(
                            glass = settings.taskbarGlass,
                            // Without real blur, a thicker tint keeps text behind the bar from showing through.
                            opacity = if (settings.taskbarGlass && !glassBlurred) maxOf(settings.taskbarOpacity, 0.75f) else settings.taskbarOpacity,
                            iconSize = settings.taskbarIconDp,
                            centered = settings.taskbarCentered,
                            showRecents = settings.taskbarShowRecents,
                            recentCount = settings.taskbarRecentCount,
                        ),
                    )
                }
            }
        }
        // A dialog window (typed as an accessibility overlay) is used rather than a bare view,
        // because only a Window can ask the system to blur what is behind it.
        val d = ComponentDialog(themed)
        d.setContentView(view)
        d.setCancelable(false)
        d.window?.apply {
            setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            setFormat(PixelFormat.TRANSLUCENT)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            decorView.setPadding(0, 0, 0, 0)
        }
        dialog = d
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val wm = getSystemService(WindowManager::class.java)
            blurAvailable.value = wm.isCrossWindowBlurEnabled
            val listener = java.util.function.Consumer<Boolean> { enabled ->
                blurAvailable.value = enabled
                applyBlur()
            }
            wm.addCrossWindowBlurEnabledListener(mainExecutor, listener)
            blurListener = listener
        }
        updateVisibility()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { getSystemService(WindowManager::class.java).removeCrossWindowBlurEnabledListener(it) }
        }
        runCatching { dialog?.dismiss() }
        dialog = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
