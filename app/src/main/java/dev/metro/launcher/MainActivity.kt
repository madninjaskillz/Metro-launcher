package dev.metro.launcher

import android.app.WallpaperManager
import kotlin.math.abs
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.snapshotFlow
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.GlassBackdrop
import dev.metro.launcher.data.RecentPhotos
import dev.metro.launcher.data.Agenda
import dev.metro.launcher.data.NowPlaying
import dev.metro.launcher.data.PeoplePhotos
import dev.metro.launcher.data.Weather
import dev.metro.launcher.data.Widgets
import dev.metro.launcher.data.IconPacks
import dev.metro.launcher.data.WallpaperAccent
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.ui.settings.WallpaperSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.lifecycleScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.metro.launcher.data.AppLauncher
import dev.metro.launcher.data.Permissions
import dev.metro.launcher.data.RecentApps
import dev.metro.launcher.model.Hinge
import dev.metro.launcher.ui.LauncherCallbacks
import dev.metro.launcher.ui.LauncherScreen
import dev.metro.launcher.ui.LauncherScrollState
import dev.metro.launcher.ui.apps.AppListActions
import dev.metro.launcher.ui.settings.PermissionTarget
import dev.metro.launcher.ui.theme.MetroTheme
import dev.metro.launcher.ui.tiles.LocalTileAnimations
import dev.metro.launcher.ui.tiles.LocalTileEntrance
import dev.metro.launcher.ui.motion.LocalTilt
import dev.metro.launcher.ui.motion.TiltSensor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The home screen. The manifest tells Android this activity handles rotation and fold changes
 * itself, so it is never torn down: the layout just recomposes for the new window size.
 */
class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Started as an ordinary app (not through home) while Metro is the home app: that makes a
        // second Metro beside the real home, and some phones then open every app in half the
        // screen. Hand the request to the real home instead and step aside.
        if (savedInstanceState == null && !intent.hasCategory(Intent.CATEGORY_HOME) && Permissions.isDefaultHome(this)) {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_FORWARDED, Intent(intent))
            intent.data?.let {
                home.clipData = android.content.ClipData.newRawUri("", it)
                home.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (runCatching { startActivity(home) }.isSuccess) {
                finish()
                return
            }
        }
        // Home has nowhere to go back to: swallow back here, below every screen's own handler,
        // so the system doesn't play a "leave the app" animation for the home screen.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        val hingeFlow = WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map { info ->
            val fold = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull() ?: return@map null
            val density = resources.displayMetrics.density
            val vertical = fold.orientation == FoldingFeature.Orientation.VERTICAL
            val b = fold.bounds
            Hinge(
                vertical = vertical,
                separating = fold.isSeparating,
                startDp = (if (vertical) b.left else b.top) / density,
                endDp = (if (vertical) b.right else b.bottom) / density,
            )
        }

        handleIntent(intent)
        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            val hinge by hingeFlow.collectAsStateWithLifecycle(initialValue = null)
            val state = LauncherScrollState(
                pager = rememberPagerState { 2 },
                tiles = rememberScrollState(),
                apps = rememberLazyListState(),
            )
            LaunchedEffect(Unit) {
                vm.homePressed.collect {
                    state.pager.animateScrollToPage(0)
                    state.tiles.animateScrollTo(0)
                }
            }
            LaunchedEffect(ui.settings.showWallpaper) {
                // The window is see-through from the start (Theme.Metro.Home); this only decides
                // whether the system draws the wallpaper under it. With it off, Compose paints black.
                window.setFormat(PixelFormat.TRANSLUCENT)
                if (ui.settings.showWallpaper) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            }
            LaunchedEffect(ui.settings.tileGlass, ui.settings.glassFrost) {
                if (ui.settings.tileGlass) withContext(Dispatchers.IO) { runCatching { GlassBackdrop.refresh(this@MainActivity, ui.settings.glassFrost) } }
            }
            // A new icon pack means reloading every app's icons.
            LaunchedEffect(ui.settings.iconPack) { AppCatalog.refresh(applicationContext) }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) vm.importFrom(uri)
            }
            val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri != null) lifecycleScope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching { contentResolver.openOutputStream(uri)?.use { it.write(LauncherStore.backup().toByteArray()) } != null }.getOrDefault(false)
                    }
                    Toast.makeText(this@MainActivity, if (ok) "Backup saved" else "Couldn't save the backup", Toast.LENGTH_SHORT).show()
                }
            }
            val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) lifecycleScope.launch {
                    val text = withContext(Dispatchers.IO) {
                        runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
                    }
                    val ok = text != null && LauncherStore.restore(text)
                    Toast.makeText(this@MainActivity, if (ok) "Backup restored" else "That isn't a Metro backup", Toast.LENGTH_SHORT).show()
                }
            }
            val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) setWallpaperFrom(uri)
            }
            val callbacks = remember {
                callbacks(
                    backup = { backupSaver.launch("metro-backup-${java.time.LocalDate.now()}.json") },
                    restore = { backupPicker.launch(arrayOf("application/json", "text/*", "*/*")) },
                    pickImportFile = { picker.launch(arrayOf("*/*")) },
                    pickPhoto = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
            }
            MetroTheme(ui.settings) {
                val entrance by vm.entrance.collectAsStateWithLifecycle()
                val wantsTilt = ui.settings.tiltGlow || ui.settings.parallax
                val lifecycleState by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                val homeVisible = lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                LaunchedEffect(wantsTilt) { if (wantsTilt) tiltSensor.start() else tiltSensor.stop() }
                // Parallax: nudge the wallpaper against the tilt. It only moves if the wallpaper is
                // wider or taller than the screen; the tiles' counter-drift gives depth either way.
                LaunchedEffect(ui.settings.parallax, ui.settings.showWallpaper) {
                    val wm = WallpaperManager.getInstance(this@MainActivity)
                    if (!ui.settings.parallax || !ui.settings.showWallpaper) {
                        window.decorView.windowToken?.let { runCatching { wm.setWallpaperOffsets(it, 0.5f, 0.5f) } }
                        return@LaunchedEffect
                    }
                    var last = Offset(Float.NaN, Float.NaN)
                    snapshotFlow { tiltSensor.tilt.value }.collect { t ->
                        if (abs(t.x - last.x) < 0.01f && abs(t.y - last.y) < 0.01f) return@collect
                        last = t
                        val token = window.decorView.windowToken ?: return@collect
                        runCatching { wm.setWallpaperOffsets(token, 0.5f - t.x * 0.1f, 0.5f - t.y * 0.1f) }
                    }
                }
                CompositionLocalProvider(
                    // Tiles only flip while home is on screen; behind an app, or with the screen off, they rest.
                    LocalTileAnimations provides (ui.settings.liveTiles && homeVisible),
                    LocalTileEntrance provides entrance,
                    LocalTilt provides if (wantsTilt) tiltSensor.tilt else null,
                ) {
                    androidx.compose.foundation.layout.Box {
                        LauncherScreen(ui = ui, callbacks = callbacks, state = state, hinge = hinge)
                        if (!ui.settings.onboarded) {
                            dev.metro.launcher.ui.setup.FirstRunSetup(
                                permissions = ui.permissions,
                                onOpen = callbacks.onOpenPermission,
                                onDone = { vm.changeSettings { it.copy(onboarded = true) } },
                                contentPadding = androidx.compose.foundation.layout.WindowInsets.systemBars.asPaddingValues(),
                            )
                        }
                        widgetPickerFor?.let { pkg ->
                            dev.metro.launcher.ui.widgets.WidgetPicker(
                                packageName = pkg.ifEmpty { null },
                                columns = ui.settings.phoneColumns,
                                onPick = ::addWidget,
                                onClose = { widgetPickerFor = null },
                                contentPadding = androidx.compose.foundation.layout.WindowInsets.systemBars.asPaddingValues(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun callbacks(backup: () -> Unit, restore: () -> Unit, pickImportFile: () -> Unit, pickPhoto: () -> Unit) = LauncherCallbacks(
        onBackup = backup,
        onAddWidget = {
            vm.closeSettings()
            widgetPickerFor = ""
        },
        onRestore = restore,
        onOpenTile = vm::openTile,
        onOpenTileApp = vm::openTileApp,
        onStartEdit = vm::startEdit,
        onExitEdit = vm::exitEdit,
        onMoveTile = vm::moveTile,
        onResizeTile = vm::resizeTile,
        onUnpinTile = vm::unpinTile,
        onQueryChange = vm::setQuery,
        apps = AppListActions(
            onLaunch = vm::launch,
            onPin = vm::pin,
            onPinTaskbar = vm::pinToTaskbar,
            onOpenSideBySide = vm::launchSideBySide,
            onAppInfo = { AppLauncher.appInfo(this, it.packageName) },
            onUninstall = { AppLauncher.uninstall(this, it.packageName) },
            onHide = vm::hide,
            onOpenSettings = vm::openSettings,
            onAddWidget = { widgetPickerFor = it ?: "" },
            onToggleGroup = vm::toggleGroup,
            onSetAllCollapsed = vm::setCollapsedGroups,
        ),
        onCustomiseTile = vm::customise,
        onTileColor = vm::setTileColor,
        onTileLabel = vm::setTileLabel,
        onTileSize = vm::setTileSize,
        onSetAppsPaneCollapsed = vm::setAppsPaneCollapsed,
        onUnhide = vm::unhide,
        onPickImportFile = pickImportFile,
        onWallpaper = { source ->
            when (source) {
                WallpaperSource.Photo -> pickPhoto()
                WallpaperSource.Live -> openWallpaperPicker(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                WallpaperSource.System -> openWallpaperPicker(
                    Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "choose a background"),
                )
            }
        },
        onApplyImport = vm::applyImport,
        onDismissImport = vm::dismissImport,
        onOpenChild = vm::openChild,
        onAddToDrawer = vm::addToDrawer,
        onGroupTiles = vm::groupTiles,
        onRemoveFromDrawer = vm::removeFromDrawer,
        onUngroup = vm::ungroup,
        onSlideApps = vm::slideApps,
        onCloseSettings = vm::closeSettings,
        onChangeSettings = vm::changeSettings,
        onOpenPermission = { target ->
            val intent = when (target) {
                PermissionTarget.Notifications -> Permissions.notificationAccessIntent()
                PermissionTarget.Accessibility -> Permissions.accessibilityIntent()
                PermissionTarget.UsageAccess -> Permissions.usageAccessIntent()
                PermissionTarget.DefaultHome -> {
                    // The system's own "set as home app" prompt where there is one; else the settings page.
                    val roles = getSystemService(android.app.role.RoleManager::class.java)
                    if (roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) &&
                        !roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
                    ) {
                        runCatching { homeRole.launch(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)) }
                            .fold(onSuccess = { null }, onFailure = { Permissions.homeIntent() })
                    } else {
                        Permissions.homeIntent()
                    }
                }
                PermissionTarget.RestrictedSettings -> Permissions.appDetailsIntent(this)
                PermissionTarget.Calendar -> runtime(android.Manifest.permission.READ_CALENDAR)
                PermissionTarget.Contacts -> runtime(android.Manifest.permission.READ_CONTACTS)
                PermissionTarget.Location -> runtime(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                PermissionTarget.Photos -> {
                    // A runtime permission: Android asks in a dialog; once denied twice, app info is the only way.
                    if (Permissions.hasPhotos(this)) Permissions.appDetailsIntent(this)
                    else { photoPermission.launch(Permissions.photoPermissions()); null }
                }
            } ?: return@LauncherCallbacks
            AppLauncher.openSettings(this, intent)
        },
    )

    /** Opens a wallpaper picker; the chosen wallpaper then shows through behind the tiles. */
    private fun openWallpaperPicker(intent: Intent) {
        vm.changeSettings { it.copy(showWallpaper = true) }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Some phones have no separate live wallpaper picker; fall back to the general one.
            try {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "choose a background"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "This phone has no wallpaper picker", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Sets a photo as the home screen wallpaper and shows it behind the tiles. */
    private fun setWallpaperFrom(uri: Uri) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val id = contentResolver.openInputStream(uri)?.use { input ->
                        WallpaperManager.getInstance(this@MainActivity)
                            .setStream(input, null, true, WallpaperManager.FLAG_SYSTEM)
                    } ?: return@runCatching false
                    // Keep a small copy for glass tiles, since apps can't read the wallpaper back.
                    runCatching { GlassBackdrop.save(this@MainActivity, uri, id) }
                    GlassBackdrop.refresh(this@MainActivity, LauncherStore.settings.value.glassFrost)
                    true
                }.getOrDefault(false)
            }
            if (ok) vm.changeSettings { it.copy(showWallpaper = true) }
            else Toast.makeText(this@MainActivity, "Couldn't set that photo as the background", Toast.LENGTH_SHORT).show()
        }
    }

    // Live wallpapers that react to touch expect the launcher to pass taps on, as stock launchers do.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP && LauncherStore.settings.value.showWallpaper) {
            val wm = WallpaperManager.getInstance(this)
            val token = window.decorView.windowToken
            if (wm.wallpaperInfo != null && token != null) {
                runCatching {
                    wm.sendWallpaperCommand(token, WallpaperManager.COMMAND_TAP, ev.rawX.toInt(), ev.rawY.toInt(), 0, null)
                }
            }
        }
        return handled
    }

    /** The widget picker, when open: "" lists every app's widgets, a package name just that app's. */
    private var widgetPickerFor by androidx.compose.runtime.mutableStateOf<String?>(null)
    private var pendingWidget: Pair<Int, android.appwidget.AppWidgetProviderInfo>? = null

    private val bindWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val (id, info) = pendingWidget ?: return@registerForActivityResult
        if (r.resultCode == RESULT_OK) configureOrPin(id, info) else dropPendingWidget()
    }

    /** Binds the chosen widget (asking Android's permission the first time), sets it up, then pins it. */
    private fun addWidget(info: android.appwidget.AppWidgetProviderInfo) {
        widgetPickerFor = null
        val id = runCatching { Widgets.host(this).allocateAppWidgetId() }.getOrNull() ?: return
        pendingWidget = id to info
        if (runCatching { Widgets.manager(this).bindAppWidgetIdIfAllowed(id, info.provider) }.getOrDefault(false)) {
            configureOrPin(id, info)
        } else {
            bindWidget.launch(
                Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider),
            )
        }
    }

    private fun configureOrPin(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        if (info.configure != null && !Widgets.configureOptional(info)) {
            pendingWidget = id to info
            val started = runCatching {
                Widgets.host(this).startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIGURE_WIDGET, null)
            }.isSuccess
            if (started) return
        }
        pinWidget(id, info)
    }

    private fun pinWidget(id: Int, info: android.appwidget.AppWidgetProviderInfo) {
        pendingWidget = null
        val (w, h) = Widgets.cells(info, resources.displayMetrics.density, LauncherStore.settings.value.phoneColumns.coerceAtLeast(4))
        vm.pinWidget(id, dev.metro.launcher.model.TileSize(w, h))
        Toast.makeText(this, "Widget added to the end of start", Toast.LENGTH_SHORT).show()
    }

    private fun dropPendingWidget() {
        pendingWidget?.let { Widgets.delete(this, it.first) }
        pendingWidget = null
    }

    @Deprecated("Widget setup screens still report back through onActivityResult.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_CONFIGURE_WIDGET) return
        val (id, info) = pendingWidget ?: return
        if (resultCode == RESULT_OK) pinWidget(id, info) else dropPendingWidget()
    }

    override fun onStart() {
        super.onStart()
        runCatching { Widgets.host(this).startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { Widgets.host(this).stopListening() }
    }

    /** Asks for a runtime permission, or opens app info once Android stops asking. Null when a dialog is showing. */
    private fun runtime(permission: String): Intent? =
        if (Permissions.has(this, permission)) Permissions.appDetailsIntent(this)
        else { livePermission.launch(permission); null }

    private val homeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshPermissions()
    }

    private val livePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshPermissions()
        refreshLiveSources(forceWeather = true)
    }

    /** Re-reads what the richer live tiles show: calendar, contact photos, weather, music. */
    private fun refreshLiveSources(forceWeather: Boolean = false) {
        runCatching { NowPlaying.start(this) }
        lifecycleScope.launch(Dispatchers.IO) { runCatching { Agenda.refresh(this@MainActivity) } }
        lifecycleScope.launch(Dispatchers.IO) { runCatching { PeoplePhotos.refresh(this@MainActivity) } }
        if (LauncherStore.settings.value.weatherTile) {
            lifecycleScope.launch(Dispatchers.IO) { runCatching { Weather.refresh(this@MainActivity, forceWeather) } }
        }
    }

    private val photoPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshPermissions()
        lifecycleScope.launch(Dispatchers.IO) { RecentPhotos.refresh(this@MainActivity) }
    }

    private val tiltSensor by lazy { TiltSensor(this) }

    override fun onPause() {
        super.onPause()
        tiltSensor.stop()
        AppLauncher.homeTransition = null
    }

    override fun onResume() {
        super.onResume()
        LauncherStore.settings.value.let { if (it.tiltGlow || it.parallax) tiltSensor.start() }
        vm.playEntrance()
        runCatching { WallpaperAccent.start(this) }
        // While home is in front, apps opened from it get the shrink-into-start animation: towards
        // the taskbar's start button at the bottom left when the bar is showing, else bottom centre.
        AppLauncher.homeTransition = transition@{
            val s = LauncherStore.settings.value
            val from = AppLauncher.launchingKey?.let { AppLauncher.bounds[it] }
            AppLauncher.launchingKey = null
            when (s.launchAnimation) {
                // Turnstile: the tiles have already swung away; the app fades in over home.
                0 -> ActivityOptions.makeCustomAnimation(this, R.anim.app_enter_fade, R.anim.home_hold)
                // Grow out of the tile (or list row) that was tapped.
                1 -> if (from != null) {
                    ActivityOptions.makeClipRevealAnimation(window.decorView, from.left, from.top, from.width(), from.height())
                } else {
                    val d = window.decorView
                    ActivityOptions.makeScaleUpAnimation(d, d.width / 2, d.height / 2, 0, 0)
                }
                2 -> {
                    val bigScreen = resources.configuration.screenWidthDp >= 600
                    val taskbar = s.taskbarEnabled && (bigScreen || s.taskbarOnPhone) && Permissions.hasAccessibility(this)
                    ActivityOptions.makeCustomAnimation(
                        this,
                        R.anim.app_enter_after_home,
                        if (taskbar) R.anim.home_exit_to_start_left else R.anim.home_exit_to_start_center,
                    )
                }
                else -> ActivityOptions.makeBasic()
            }
        }
        vm.refreshPermissions()
        // Coming home happens all the time, so the slower look-ups (photos, calendar, installed
        // widgets and icon packs, usage history) run at most every few minutes, off the main thread.
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastSlowRefresh > SLOW_REFRESH_MS || lastSlowRefresh == 0L) {
            lastSlowRefresh = now
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { RecentPhotos.refresh(this@MainActivity) }
                runCatching { Widgets.refresh(this@MainActivity) }
                runCatching { IconPacks.refreshInstalled(this@MainActivity) }
                runCatching { RecentApps.seedFromUsageStats(this@MainActivity) }
            }
            refreshLiveSources()
        } else {
            runCatching { NowPlaying.start(this) }
        }
        // The wallpaper may have been changed elsewhere; drop the glass copy if so.
        if (LauncherStore.settings.value.tileGlass) {
            lifecycleScope.launch(Dispatchers.IO) { runCatching { GlassBackdrop.refresh(this@MainActivity, LauncherStore.settings.value.glassFrost) } }
        }
    }

    private var lastSlowRefresh = 0L

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while already home: return to the top of the start screen, like the original.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHome()
        handleIntent(intent)
    }

    private fun handleIntent(received: Intent?) {
        @Suppress("DEPRECATION")
        val intent = received?.getParcelableExtra<Intent>(EXTRA_FORWARDED) ?: received
        when (intent?.action) {
            ACTION_SETTINGS -> vm.openSettings()
            ACTION_IMPORT -> intent.data?.let { vm.importFrom(it) }
        }
    }

    companion object {
        const val ACTION_SETTINGS = "dev.metro.launcher.action.SETTINGS"
        const val ACTION_IMPORT = "dev.metro.launcher.action.IMPORT"
        private const val EXTRA_FORWARDED = "dev.metro.launcher.extra.FORWARDED"
        private const val REQ_CONFIGURE_WIDGET = 4711
        private const val SLOW_REFRESH_MS = 3 * 60_000L
    }
}
