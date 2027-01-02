package dev.metro.launcher.service

import androidx.compose.ui.graphics.asImageBitmap
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ContextThemeWrapper
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.systemBarsPadding
import dev.metro.launcher.ui.system.TaskSwitcher
import dev.metro.launcher.R
import dev.metro.launcher.ui.system.TaskbarStyle
import dev.metro.launcher.ui.system.TaskbarAppActions
import dev.metro.launcher.ui.system.TaskbarHandle
import dev.metro.launcher.ui.system.StartMenu
import dev.metro.launcher.data.LiveTileHub
import dev.metro.launcher.data.buildTileModels
import kotlinx.coroutines.flow.MutableStateFlow
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
    companion object {
        /** Whether Android has the taskbar service running, for the status line in settings. */
        val connected = kotlinx.coroutines.flow.MutableStateFlow(false)

        /** How tall the bar is while it shows over Metro's home screen (px), so the home screen keeps clear of it. */
        val homeBarPx = kotlinx.coroutines.flow.MutableStateFlow(0)

        private val CAPTURE_TOKEN = Any()
    }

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
    /** The app in front has hidden the status bar: a game or video playing full screen. */
    private var fullScreenInFront = false
    private var fullScreenProbe: android.view.View? = null
    /** Whether the probe has shown it can tell: it has seen the status bar showing, and never "hidden" over Metro's home. */
    private var fullScreenTrusted = false
    private var fullScreenDistrusted = false
    private var strip: SwipeStrip? = null

    private var switcher: ComponentDialog? = null

    /**
     * The task switcher, drawn in an overlay window over whatever is on screen. It used to be an
     * activity of its own, but starting a new task over an app let some phones (an Honor
     * foldable) pair the two in split screen, leaving every app stuck in half the screen.
     * An overlay is invisible to the system's window layout, so nothing can be split.
     */
    private fun openSwitcher() {
        // The app in front is still showing: take its picture first, so its card is current.
        RecentApps.foreground.value?.let { captureNow(it) }
        collapseBar()
        closeStartMenu()
        if (switcher != null) return
        RecentApps.seedFromUsageStats(this)
        val themed = ContextThemeWrapper(this, R.style.Theme_Metro_Overlay)
        val density = resources.displayMetrics.density
        val blurOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LauncherStore.settings.value.taskbarGlass && blurAvailable.value
        fun close() { switcher?.dismiss() }
        val view = ComposeView(themed).apply {
            setContent {
                val s by LauncherStore.settings.collectAsStateWithLifecycle()
                val apps by AppCatalog.apps.collectAsStateWithLifecycle()
                val recent by RecentApps.packages.collectAsStateWithLifecycle()
                val entries = remember(apps, recent) { recent.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } } }
                MetroTheme(s) {
                    TaskSwitcher(
                        backgroundAlpha = if (blurOn) 0.55f else 0.94f,
                        recent = entries,
                        onOpen = {
                            close()
                            AppLauncher.launchKey(this@TaskbarService, it.key)
                        },
                        onOpenSideBySide = {
                            close()
                            AppLauncher.launchKey(this@TaskbarService, it.key, adjacent = true)
                        },
                        onClose = { AppLauncher.close(this@TaskbarService, it.packageName) },
                        onCloseAll = {
                            entries.forEach { AppLauncher.close(this@TaskbarService, it.packageName) }
                            RecentApps.clear()
                        },
                        onDismiss = { close() },
                        modifier = Modifier.systemBarsPadding(),
                    )
                }
            }
        }
        val d = ComponentDialog(themed)
        d.setContentView(view)
        d.setCancelable(true)
        d.setOnDismissListener {
            switcher = null
            switcherInFront = false
            updateVisibility()
        }
        d.window?.apply {
            setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            setFormat(PixelFormat.TRANSLUCENT)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            decorView.setPadding(0, 0, 0, 0)
            if (blurOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setBackgroundBlurRadius((40 * density).toInt())
            }
        }
        switcher = d
        switcherInFront = true
        updateVisibility()
        d.show()
    }

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected.value = true
        // The Shizuku helper also closes apps properly and gives the switcher real previews.
        runCatching { dev.metro.launcher.shizuku.ShizukuBridge.refresh(this) }
        LauncherStore.init(this)
        RecentApps.init(this)
        AppCatalog.start(this)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        strip = SwipeStrip(this) { openSwitcher() }
        addFullScreenProbe()
        addBar()
        scope.launch {
            combine(LauncherStore.settings, AppCatalog.apps) { s, _ -> s }.collect {
                if (!it.taskbarAutoHide) expanded.value = true
                applyWindowShape()
                updateVisibility()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowInFront(event)
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                val open = try {
                    windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                } catch (e: RuntimeException) {
                    false
                }
                // Most window changes don't touch the keyboard; only act when it opens or closes.
                if (open != keyboardOpen) {
                    keyboardOpen = open
                    updateVisibility()
                }
            }
        }
    }

    private fun onWindowInFront(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        if (pkg == packageName) {
            homeInFront = cls == MainActivity::class.java.name
            switcherInFront = switcher != null || cls == RecentsActivity::class.java.name
            // The switcher's own overlay doesn't hide the app under it.
            if (switcher == null) RecentApps.foreground.value = null
        } else {
            // Only full activities count; dialogs, toasts and the system UI shade don't change the front app.
            // Window changes come thick and fast, so each answer from the package manager is kept.
            val isActivity = activityCache.getOrPut("$pkg/$cls") {
                try {
                    packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
                    true
                } catch (e: Exception) {
                    false
                }
            }
            if (!isActivity) return
            homeInFront = isLauncher(pkg)
            // Another app came up (from the switcher, or by itself): the switcher has done its job.
            if (pkg != RecentApps.foreground.value) switcher?.dismiss()
            if (switcher == null) switcherInFront = false
            // A newly opened app is a new task, which needs the reserved space added to it too.
            if (!homeInFront && reservedPx > 0) dev.metro.launcher.shizuku.ShizukuBridge.touch()
            if (!homeInFront && AppCatalog.byPackage(pkg) != null) {
                if (RecentApps.foreground.value != pkg) collapseBar()
                RecentApps.noteForeground(pkg)
                scheduleCapture(pkg)
            }
        }
        updateVisibility()
    }

    private val activityCache = HashMap<String, Boolean>()
    private var homePackages: Set<String>? = null
    private var homePackagesAt = 0L

    private fun isLauncher(pkg: String): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        val known = homePackages?.takeIf { now - homePackagesAt < 60_000 } ?: run {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet().also {
                homePackages = it
                homePackagesAt = now
                // Apps may have been installed or removed: forget old activity answers too.
                activityCache.clear()
            }
        }
        return pkg in known
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Folding or unfolding: the cover screen is a phone and gets no taskbar.
        updateVisibility()
    }

    // ---- Switcher previews: a picture of each app as it was last seen ----

    private val captureHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var lastCaptureAt = 0L

    /** Once an app has settled in front, take its picture. Taken again each time it returns. */
    private fun scheduleCapture(pkg: String) {
        captureHandler.removeCallbacksAndMessages(CAPTURE_TOKEN)
        captureHandler.postAtTime({ if (RecentApps.foreground.value == pkg && !homeInFront) captureNow(pkg) }, CAPTURE_TOKEN, android.os.SystemClock.uptimeMillis() + 1500)
    }

    private fun captureNow(pkg: String) {
        if (Build.VERSION.SDK_INT < 34) return
        // Android allows about one screenshot a second.
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastCaptureAt < 1100) return
        val window = runCatching {
            windows.firstOrNull { w ->
                w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
                    (w.isFocused || w.isActive) && w.root?.packageName?.toString() == pkg
            }
        }.getOrNull() ?: run {
            AppPreviews.lastReport = "no window found for $pkg"
            return
        }
        lastCaptureAt = now
        val widthPx = (resources.displayMetrics.widthPixels / 2).coerceIn(360, 720)
        runCatching {
            takeScreenshotOfWindow(
                window.id,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        val hw = android.graphics.Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        result.hardwareBuffer.close()
                        if (hw == null) return
                        val h = hw.height * widthPx / hw.width
                        val small = android.graphics.Bitmap.createScaledBitmap(hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false), widthPx, h, true)
                        hw.recycle()
                        AppPreviews.shots[pkg] = small.asImageBitmap()
                        AppPreviews.lastReport = "captured $pkg (${small.width}×${small.height})"
                    }

                    override fun onFailure(errorCode: Int) {
                        // A window that blocks screenshots stays without a picture, and any old one goes.
                        if (errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) AppPreviews.shots.remove(pkg)
                        AppPreviews.lastReport = "capture of $pkg refused (code $errorCode)"
                    }
                },
            )
        }.onFailure { AppPreviews.lastReport = "capture failed: ${it.javaClass.simpleName}: ${it.message}" }
    }

    private fun isLargeScreen(): Boolean {
        val wm = getSystemService(WindowManager::class.java)
        val bounds = wm.currentWindowMetrics.bounds
        val density = resources.displayMetrics.density
        return minOf(bounds.width(), bounds.height()) / density >= 600f
    }

    /**
     * A tiny invisible window that only listens: Android tells every window whether the status
     * bar is showing, and an app hides it when it goes full screen. The bar then steps aside and
     * gives its space back, and returns when the status bar does.
     */
    private fun addFullScreenProbe() {
        runCatching {
            val v = android.view.View(this)
            v.setOnApplyWindowInsetsListener { _, insets ->
                val type = android.view.WindowInsets.Type.statusBars()
                // Only a status bar that exists and is hidden counts; with no answer, the bar stays.
                val exists = insets.getInsetsIgnoringVisibility(type).top > 0
                val visible = insets.isVisible(type)
                if (exists && visible && !fullScreenDistrusted) fullScreenTrusted = true
                val full = exists && !visible
                // Metro's home always shows the status bar; a "hidden" there means this phone's answer can't be trusted.
                if (full && homeInFront) {
                    fullScreenDistrusted = true
                    fullScreenTrusted = false
                }
                if (full != fullScreenInFront) {
                    fullScreenInFront = full
                    updateVisibility()
                } else if (fullScreenDistrusted) {
                    updateVisibility()
                }
                insets
            }
            val lp = WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSPARENT,
            ).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                fitInsetsTypes = 0
            }
            getSystemService(WindowManager::class.java).addView(v, lp)
            fullScreenProbe = v
        }.onFailure { android.util.Log.w("Metro", "full screen probe failed", it) }
    }

    private fun updateVisibility() {
        val settings = LauncherStore.settings.value
        val show = settings.taskbarEnabled && (settings.taskbarOnPhone || isLargeScreen()) &&
            !switcherInFront && !keyboardOpen && !(settings.hideInFullScreen && fullScreenTrusted && fullScreenInFront && !homeInFront)
        homeBarPx.value = if (show && homeInFront) barHeightPx else 0
        val gesture = settings.switcherGesture
        val edge = when (gesture) {
            1 -> SwipeStrip.Edge.Bottom
            2 -> SwipeStrip.Edge.Left
            else -> SwipeStrip.Edge.Right
        }
        // The bottom strip sits where the bar would, so it steps aside while the bar is up.
        strip?.update(gesture != 0 && !switcherInFront && !keyboardOpen && (edge != SwipeStrip.Edge.Bottom || !show), edge)
        val d = dialog ?: return
        applyBlur()
        if (show && !d.isShowing) {
            setFaded(false)
            d.show()
        } else if (!show && d.isShowing) {
            d.hide()
            closeStartMenu()
        }
        updateReservation(show)
    }

    // ---- "Apps leave room for the taskbar", through the Shizuku helper ----

    /** The real navigation bar's height, measured while Metro isn't reserving anything. */
    private var realNavPx = 0
    private var reservedPx = 0
    private var barHeightPx = 0
    private var barShown = false

    private fun reserving(): Boolean {
        val s = LauncherStore.settings.value
        // Only for a bar that stays out: an auto-hiding or folded bar would make apps jump about.
        return s.reserveTaskbarSpace && !s.taskbarAutoHide && !s.taskbarCollapsed
    }

    private fun updateReservation(show: Boolean = barShown) {
        // Reserving space is an extra: if it goes wrong it must never take the taskbar down with it.
        try {
            reserveNow(show)
        } catch (t: Throwable) {
            android.util.Log.w("Metro", "reserving taskbar space failed", t)
            dev.metro.launcher.shizuku.ShizukuBridge.why = "Metro hit an error: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun reserveNow(show: Boolean) {
        barShown = show
        if (reservedPx == 0) {
            realNavPx = getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
                .getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
        }
        val on = reserving()
        if (on) dev.metro.launcher.shizuku.ShizukuBridge.refresh(this)
        val want = if (on && show && barHeightPx > 0) barHeightPx + realNavPx else 0
        val st = LauncherStore.settings.value
        dev.metro.launcher.shizuku.ShizukuBridge.why = when {
            !st.reserveTaskbarSpace -> "setting off"
            st.taskbarCollapsed -> "bar is folded to the start button (hold start to unfold it)"
            st.taskbarAutoHide -> "auto-hide is on"
            !show -> "bar hidden here (keyboard, switcher or a full screen app)"
            barHeightPx <= 0 -> "bar not measured yet"
            else -> "bar ${barHeightPx}px + nav ${realNavPx}px"
        }
        if (want != reservedPx) {
            reservedPx = want
            val b = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
            dev.metro.launcher.shizuku.ShizukuBridge.reserve(
                if (want > 0) android.graphics.Rect(b.left, b.bottom - want, b.right, b.bottom) else android.graphics.Rect(),
                // A service isn't tied to a screen, so asking it for one throws; the bar lives on the main screen.
                android.view.Display.DEFAULT_DISPLAY,
            )
        }
    }

    /** Real background blur behind the bar (Android 12+, when the phone has window blur on). */
    private var appliedBlur = -1

    private fun applyBlur() {
        val window = dialog?.window ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val s = LauncherStore.settings.value
        // No blur while faded, or the blurred patch would still hide what's underneath.
        val px = if (s.taskbarGlass && blurAvailable.value && !faded.value) (s.taskbarBlurDp * resources.displayMetrics.density).toInt() else 0
        // Setting it re-lays out the window, so only when it actually changes.
        if (px == appliedBlur) return
        appliedBlur = px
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
                val pinnedApps = remember(apps, pins, tiles) { dev.metro.launcher.data.taskbarApps(pins, tiles, apps) }
                val recentApps = remember(apps, recent) { recent.mapNotNull { p -> apps.firstOrNull { it.packageName == p } } }
                val glassBlurred = settings.taskbarGlass && blurOn && settings.taskbarBlurDp > 0
                val isExpanded by expanded.collectAsStateWithLifecycle()
                val isFaded by faded.collectAsStateWithLifecycle()
                val alpha by animateFloatAsState(if (isFaded) 0.2f else 1f, tween(250), label = "taskbarFade")
                MetroTheme(settings) {
                  Box(Modifier.graphicsLayer { this.alpha = alpha }) {
                    if (settings.taskbarCollapsed || (settings.taskbarAutoHide && !isExpanded)) {
                        TaskbarHandle(
                            glass = settings.taskbarGlass,
                            opacity = if (glassBlurred) settings.taskbarOpacity else maxOf(settings.taskbarOpacity, 0.75f),
                            // Folded by hand: tap is the start button. Auto-hidden: tap brings the bar out.
                            onClick = { if (settings.taskbarCollapsed) toggleStartMenu() else expandBar() },
                            onLongClick = {
                                if (settings.taskbarCollapsed) {
                                    LauncherStore.updateSettings { it.copy(taskbarCollapsed = false) }
                                    expandBar()
                                } else {
                                    toggleStartMenu()
                                }
                            },
                        )
                    } else Taskbar(
                        pinned = pinnedApps,
                        recent = recentApps,
                        foregroundPackage = foreground,
                        onStart = {
                            scheduleCollapse()
                            toggleStartMenu()
                        },
                        // Hold start to fold the bar down to just the start button; hold it again to undo.
                        // Holding start always folds the bar away; that simply gives apps their room back.
                        onStartLongPress = { LauncherStore.updateSettings { it.copy(taskbarCollapsed = true) } },
                        onApp = {
                            collapseBar()
                            AppLauncher.launchKey(this@TaskbarService, it.key)
                        },
                        onAppSideBySide = {
                            collapseBar()
                            AppLauncher.launchKey(this@TaskbarService, it.key, adjacent = true)
                        },
                        onHome = if (settings.taskbarHomeButton) ({
                            closeStartMenu()
                            collapseBar()
                            runCatching {
                                startActivity(
                                    Intent(this@TaskbarService, MainActivity::class.java)
                                        .setAction(Intent.ACTION_MAIN)
                                        .addCategory(Intent.CATEGORY_HOME)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
                                    AppLauncher.homeOptions()?.toBundle(),
                                )
                            }
                        }) else null,
                        actions = TaskbarAppActions(
                            onPin = { app ->
                                val now = pinnedApps.map { it.packageName }
                                if (app.packageName !in now) LauncherStore.setTaskbar(now + app.packageName)
                            },
                            onUnpin = { app -> LauncherStore.setTaskbar(pinnedApps.map { it.packageName } - app.packageName) },
                            onMove = { from, to ->
                                val list = pinnedApps.map { it.packageName }.toMutableList()
                                if (from in list.indices && to in list.indices) {
                                    list.add(to, list.removeAt(from))
                                    LauncherStore.setTaskbar(list)
                                }
                            },
                            onShowMenu = { entries, x -> showAppMenu(entries, x) },
                            onAppInfo = { app ->
                                collapseBar()
                                AppLauncher.appInfo(this@TaskbarService, app.packageName)
                            },
                            // Leave the app for home, then ask Android to stop it once it's in the background.
                            // In front: leave it for home first, since Android only stops apps in the
                            // background. Already in the background: stop it straight away.
                            onClose = { app ->
                                if (RecentApps.foreground.value == app.packageName) {
                                    performGlobalAction(GLOBAL_ACTION_HOME)
                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                                        { AppLauncher.close(this@TaskbarService, app.packageName) }, 800,
                                    )
                                } else {
                                    AppLauncher.close(this@TaskbarService, app.packageName)
                                }
                            },
                        ),
                        onTaskView = { openSwitcher() },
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
        }
        // A dialog window (typed as an accessibility overlay) is used rather than a bare view,
        // because only a Window can ask the system to blur what is behind it.
        val d = OutsideTouchDialog(
            themed,
            // A tap on the faded bar only wakes it up; it doesn't press whatever is under the finger.
            onInside = {
                val wasFaded = faded.value
                setFaded(false)
                wasFaded
            },
            onOutside = {
                // Using the app underneath: fade the bar right down so it barely covers anything.
                setFaded(true)
                collapseBar()
            },
            // Swiping up off the bar opens the task switcher, like the swipe from the bottom edge.
            onSwipeUp = { if (LauncherStore.settings.value.switcherGesture != 0) openSwitcher() },
        )
        d.setContentView(view)
        view.addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) {
                barHeightPx = v.height
                updateReservation()
                if (homeBarPx.value > 0) homeBarPx.value = barHeightPx
            }
        }
        d.setCancelable(false)
        d.window?.apply {
            setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            setFormat(PixelFormat.TRANSLUCENT)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            )
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            decorView.setPadding(0, 0, 0, 0)
        }
        dialog = d
        applyWindowShape()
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

    /** Auto-hide: whether the full bar is out, or just the small start button in the corner. */
    private val expanded = MutableStateFlow(false)
    private var collapseJob: Job? = null

    private fun autoHide() = LauncherStore.settings.value.taskbarAutoHide

    private val faded = MutableStateFlow(false)

    private fun setFaded(value: Boolean) {
        // With the space reserved, apps aren't under the bar, so it never needs to fade away.
        if (value && reservedPx > 0 && dev.metro.launcher.shizuku.ShizukuBridge.working()) return
        if (faded.value == value) return
        faded.value = value
        applyBlur()
    }

    private fun expandBar() {
        expanded.value = true
        applyWindowShape()
        scheduleCollapse()
    }

    private fun collapseBar() {
        if (!autoHide() || menu != null || appMenu != null) return
        collapseJob?.cancel()
        expanded.value = false
        applyWindowShape()
    }

    private fun scheduleCollapse() {
        collapseJob?.cancel()
        if (!autoHide()) return
        collapseJob = scope.launch {
            delay(5000)
            collapseBar()
        }
    }

    /**
     * Folded away, the window shrinks to the corner button so the rest of the bottom edge
     * reaches the app underneath; touches there are never intercepted.
     */
    private fun applyWindowShape() {
        val window = dialog?.window ?: return
        val folded = LauncherStore.settings.value.taskbarCollapsed || (autoHide() && !expanded.value)
        window.setLayout(
            if (folded) WindowManager.LayoutParams.WRAP_CONTENT else WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
        )
        window.setGravity(if (folded) Gravity.BOTTOM or Gravity.START else Gravity.BOTTOM)
        applyBlur()
    }

    private var appMenu: ComponentDialog? = null

    /**
     * A taskbar icon's menu, in its own overlay window just above the icon: the bar's window is
     * only as tall as the bar, so a menu drawn inside it would be cut off (or not show at all).
     */
    private fun showAppMenu(entries: List<Pair<String, () -> Unit>>, centreX: Float) {
        appMenu?.let { runCatching { it.dismiss() } }
        collapseJob?.cancel()
        val themed = ContextThemeWrapper(this, R.style.Theme_Metro_Overlay)
        val density = resources.displayMetrics.density
        val settings = LauncherStore.settings.value
        val barPx = ((settings.taskbarIconDp + 16) * density).toInt()
        val widthPx = (230 * density).toInt()
        val screenW = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.width()
        val d = ComponentDialog(themed)
        val view = ComposeView(themed).apply {
            setContent {
                val s by LauncherStore.settings.collectAsStateWithLifecycle()
                MetroTheme(s) {
                    val palette = dev.metro.launcher.ui.theme.LocalMetro.current
                    Column(Modifier.clip(RoundedCornerShape(8.dp)).background(palette.chrome).padding(vertical = 6.dp)) {
                        entries.forEach { (label, action) ->
                            Text(
                                label,
                                style = dev.metro.launcher.ui.theme.MetroType.body.copy(fontSize = 17.sp),
                                color = palette.foreground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        runCatching { d.dismiss() }
                                        action()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
        d.setContentView(view)
        d.setCancelable(true)
        d.setCanceledOnTouchOutside(true)
        d.setOnDismissListener {
            if (appMenu === d) appMenu = null
            scheduleCollapse()
        }
        d.window?.apply {
            setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            setLayout(widthPx, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM or Gravity.START)
            attributes = attributes.apply {
                x = (centreX - widthPx / 2f).toInt().coerceIn(0, (screenW - widthPx).coerceAtLeast(0))
                y = barPx + (6 * density).toInt()
            }
            addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            decorView.setPadding(0, 0, 0, 0)
        }
        appMenu = d
        d.show()
    }

    private var menu: ComponentDialog? = null
    private var menuClosedAt = 0L

    private fun closeStartMenu() {
        menu?.let { runCatching { it.dismiss() } }
    }

    /** Opens the start menu above the taskbar, over whatever app is open. Tapping start again closes it. */
    private fun toggleStartMenu() {
        if (menu != null) return closeStartMenu()
        // A tap on start while the menu is open first lands "outside" the menu and closes it; don't reopen.
        if (System.currentTimeMillis() - menuClosedAt < 400) return
        val themed = ContextThemeWrapper(this, R.style.Theme_Metro_Overlay)
        val metrics = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val density = resources.displayMetrics.density
        val settings = LauncherStore.settings.value
        val barPx = ((settings.taskbarIconDp + 16) * density).toInt()
        val width = minOf((metrics.width() * 0.8f).toInt(), (760 * density).toInt())
        val height = minOf((metrics.height() * 0.72f).toInt(), (640 * density).toInt())
        // Full screen: everything above the taskbar and below the status bar, edge to edge.
        val statusPx = if (Build.VERSION.SDK_INT >= 30) {
            getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
                .getInsets(android.view.WindowInsets.Type.statusBars()).top
        } else (24 * density).toInt()
        fun sizeMenu(full: Boolean) {
            val win = menu?.window ?: return
            if (full) {
                win.setLayout(metrics.width(), metrics.height() - barPx - statusPx)
                win.attributes = win.attributes.apply { x = 0; y = barPx }
            } else {
                win.setLayout(width, height)
                win.attributes = win.attributes.apply { x = 0; y = barPx }
            }
        }
        val blurOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.taskbarGlass && blurAvailable.value

        val view = ComposeView(themed).apply {
            setContent {
                val s by LauncherStore.settings.collectAsStateWithLifecycle()
                val apps by AppCatalog.apps.collectAsStateWithLifecycle()
                val pins by LauncherStore.tiles.collectAsStateWithLifecycle()
                val loaded by AppCatalog.loaded.collectAsStateWithLifecycle()
                val live by LiveTileHub.data.collectAsStateWithLifecycle()
                val tiles = remember(pins, apps, loaded, live) { buildTileModels(pins.orEmpty(), apps, loaded, live) }
                val visibleApps = remember(apps, s.hiddenApps) { apps.filter { it.key !in s.hiddenApps } }
                androidx.compose.runtime.LaunchedEffect(s.startMenuFullScreen) { sizeMenu(s.startMenuFullScreen) }
                MetroTheme(s) {
                    StartMenu(
                        tiles = tiles,
                        apps = visibleApps,
                        glass = s.taskbarGlass,
                        opacity = if (blurOn) maxOf(s.taskbarOpacity, 0.5f) else 0.95f,
                        collapsedGroups = s.collapsedGroups,
                        showList = s.startMenuShowsList,
                        onShowList = { v -> LauncherStore.updateSettings { it.copy(startMenuShowsList = v) } },
                        fullScreen = s.startMenuFullScreen,
                        onToggleFullScreen = { LauncherStore.updateSettings { it.copy(startMenuFullScreen = !it.startMenuFullScreen) } },
                        onToggleGroup = { l ->
                            LauncherStore.updateSettings {
                                it.copy(collapsedGroups = if (l in it.collapsedGroups) it.collapsedGroups - l else it.collapsedGroups + l)
                            }
                        },
                        onSetAllCollapsed = { g -> LauncherStore.updateSettings { it.copy(collapsedGroups = g) } },
                        onOpenTile = {
                            closeStartMenu()
                            AppLauncher.launchKey(this@TaskbarService, it.key)
                        },
                        onOpenApp = {
                            closeStartMenu()
                            AppLauncher.launchKey(this@TaskbarService, it.key)
                        },
                        onOpenSideBySide = {
                            closeStartMenu()
                            AppLauncher.launchKey(this@TaskbarService, it.key, adjacent = true)
                        },
                        onOpenSettings = {
                            closeStartMenu()
                            startActivity(
                                Intent(this@TaskbarService, MainActivity::class.java)
                                    .setAction(MainActivity.ACTION_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                    )
                }
            }
        }
        val d = ComponentDialog(themed)
        d.setContentView(view)
        d.setCancelable(true)
        d.setCanceledOnTouchOutside(true)
        d.setOnDismissListener {
            menu = null
            menuClosedAt = System.currentTimeMillis()
            scheduleCollapse()
        }
        d.window?.apply {
            setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            setFormat(PixelFormat.TRANSLUCENT)
            setLayout(width, height)
            setGravity(Gravity.BOTTOM or Gravity.START)
            attributes = attributes.apply {
                x = 0
                y = barPx
            }
            addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            decorView.setPadding(0, 0, 0, 0)
            if (blurOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setBackgroundBlurRadius((settings.taskbarBlurDp.coerceAtLeast(20) * density).toInt())
            }
        }
        menu = d
        d.show()
        sizeMenu(settings.startMenuFullScreen)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        connected.value = false
        homeBarPx.value = 0
        scope.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { getSystemService(WindowManager::class.java).removeCrossWindowBlurEnabledListener(it) }
        }
        closeStartMenu()
        runCatching { switcher?.dismiss() }
        dev.metro.launcher.shizuku.ShizukuBridge.reserve(android.graphics.Rect(), 0)
        strip?.detach()
        strip = null
        fullScreenProbe?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) } }
        fullScreenProbe = null
        runCatching { dialog?.dismiss() }
        dialog = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}

/** A dialog that reports taps outside its window, so the expanded taskbar can fold away. */
private class OutsideTouchDialog(
    context: android.content.Context,
    /** Called on each touch-down inside; returning true swallows that whole gesture. */
    private val onInside: () -> Boolean,
    private val onOutside: () -> Unit,
    private val onSwipeUp: () -> Unit = {},
) : ComponentDialog(context) {
    private var swallowing = false
    private var downX = 0f
    private var downY = 0f
    private var swiped = false

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        val density = context.resources.displayMetrics.density
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                swiped = false
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dy = downY - ev.rawY
                if (!swiped && dy > 40 * density && dy > kotlin.math.abs(ev.rawX - downX) * 1.5f) {
                    swiped = true
                    onSwipeUp()
                }
            }
        }
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) swallowing = onInside()
        if (swallowing) {
            if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                swallowing = false
            }
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_OUTSIDE) {
            onOutside()
            return true
        }
        return super.onTouchEvent(event)
    }
}

