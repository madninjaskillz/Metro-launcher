package dev.metro.launcher

import android.content.Intent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
                if (ui.settings.showWallpaper) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) vm.importFrom(uri)
            }
            val callbacks = remember { callbacks { picker.launch(arrayOf("*/*")) } }
            MetroTheme(ui.settings) {
                CompositionLocalProvider(LocalTileAnimations provides ui.settings.liveTiles) {
                    LauncherScreen(ui = ui, callbacks = callbacks, state = state, hinge = hinge)
                }
            }
        }
    }

    private fun callbacks(pickImportFile: () -> Unit) = LauncherCallbacks(
        onOpenTile = vm::openTile,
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
        onApplyImport = vm::applyImport,
        onDismissImport = vm::dismissImport,
        onOpenChild = vm::openChild,
        onAddToDrawer = vm::addToDrawer,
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
                PermissionTarget.DefaultHome -> Permissions.homeIntent()
                PermissionTarget.RestrictedSettings -> Permissions.appDetailsIntent(this)
            }
            AppLauncher.openSettings(this, intent)
        },
    )

    override fun onResume() {
        super.onResume()
        vm.refreshPermissions()
        lifecycleScope.launch { RecentApps.seedFromUsageStats(this@MainActivity) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while already home: return to the top of the start screen, like the original.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHome()
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_SETTINGS -> vm.openSettings()
            ACTION_IMPORT -> intent.data?.let { vm.importFrom(it) }
        }
    }

    companion object {
        const val ACTION_SETTINGS = "dev.metro.launcher.action.SETTINGS"
        const val ACTION_IMPORT = "dev.metro.launcher.action.IMPORT"
    }
}
