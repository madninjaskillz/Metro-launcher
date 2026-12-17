package dev.metro.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.graphics.Color
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.Hinge
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.model.PermissionState
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.ui.apps.AppList
import dev.metro.launcher.ui.apps.AppListActions
import dev.metro.launcher.ui.settings.PermissionTarget
import dev.metro.launcher.ui.settings.SettingsPane
import dev.metro.launcher.ui.system.CircleArrow
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.TileGrid
import dev.metro.launcher.ui.tiles.evenColumns
import kotlinx.coroutines.launch

/** Everything the launcher shows, as plain data. */
data class LauncherUi(
    val tiles: List<TileModel> = emptyList(),
    val apps: List<AppEntry> = emptyList(),
    val editingKey: String? = null,
    val query: String = "",
    val showSettings: Boolean = false,
    val settings: LauncherSettings = LauncherSettings(),
    val permissions: PermissionState = PermissionState(),
)

data class LauncherCallbacks(
    val onOpenTile: (TileModel) -> Unit = {},
    val onStartEdit: (String) -> Unit = {},
    val onExitEdit: () -> Unit = {},
    val onMoveTile: (Int, Int) -> Unit = { _, _ -> },
    val onResizeTile: (String) -> Unit = {},
    val onUnpinTile: (String) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val apps: AppListActions = AppListActions(),
    val onCloseSettings: () -> Unit = {},
    val onChangeSettings: ((LauncherSettings) -> LauncherSettings) -> Unit = {},
    val onOpenPermission: (PermissionTarget) -> Unit = {},
)

/** UI state that has to survive rotation and folding, hoisted above the layout switch. */
data class LauncherScrollState(
    val pager: PagerState,
    val tiles: ScrollState,
    val apps: LazyListState,
)

enum class LayoutMode { Phone, TwoPane }

/**
 * Which layout a window gets. Phones (and a folded phone's cover screen) page between tiles
 * and apps, in either orientation; big windows such as an unfolded inner screen show both.
 */
fun layoutModeFor(widthDp: Dp, heightDp: Dp): LayoutMode =
    if (widthDp >= 600.dp && heightDp >= 480.dp) LayoutMode.TwoPane else LayoutMode.Phone

@Composable
fun LauncherScreen(
    ui: LauncherUi,
    callbacks: LauncherCallbacks,
    state: LauncherScrollState,
    hinge: Hinge?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMetro.current
    val scope = rememberCoroutineScope()
    val bars = WindowInsets.systemBars.asPaddingValues()

    BackHandler(enabled = ui.editingKey != null) { callbacks.onExitEdit() }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(if (palette.showWallpaper) Color.Transparent else palette.background),
    ) {
        val mode = layoutModeFor(maxWidth, maxHeight)
        when (mode) {
            LayoutMode.Phone -> {
                BackHandler(enabled = state.pager.currentPage == 1 && ui.editingKey == null) {
                    scope.launch { state.pager.animateScrollToPage(0) }
                }
                val landscape = maxWidth > maxHeight
                val columns = when {
                    landscape -> evenColumns(maxWidth.value - 48, if (ui.settings.denseTiles) 64f else 84f, min = 6)
                    ui.settings.denseTiles -> 6
                    else -> 4
                }
                HorizontalPager(
                    state = state.pager,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = ui.editingKey == null,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        StartScreen(
                            ui = ui,
                            callbacks = callbacks,
                            columns = columns,
                            scroll = state.tiles,
                            padding = PaddingValues(start = 12.dp, end = 12.dp, top = bars.calculateTopPadding() + 24.dp, bottom = bars.calculateBottomPadding() + 12.dp),
                            onShowApps = { scope.launch { state.pager.animateScrollToPage(1) } },
                        )
                    } else {
                        AppList(
                            apps = ui.apps,
                            listState = state.apps,
                            query = ui.query,
                            onQueryChange = callbacks.onQueryChange,
                            actions = callbacks.apps,
                            contentPadding = PaddingValues(top = bars.calculateTopPadding() + 8.dp, bottom = bars.calculateBottomPadding()),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            LayoutMode.TwoPane -> TwoPane(ui, callbacks, state, hinge, bars, maxWidth)
        }

        if (ui.showSettings) {
            BackHandler { callbacks.onCloseSettings() }
            SettingsPane(
                settings = ui.settings,
                permissions = ui.permissions,
                onChange = callbacks.onChangeSettings,
                onOpenPermission = callbacks.onOpenPermission,
                onClose = callbacks.onCloseSettings,
            )
        }
    }
}

@Composable
private fun TwoPane(
    ui: LauncherUi,
    callbacks: LauncherCallbacks,
    state: LauncherScrollState,
    hinge: Hinge?,
    bars: PaddingValues,
    width: Dp,
) {
    val palette = LocalMetro.current
    val layoutDir = LocalLayoutDirection.current
    val top = bars.calculateTopPadding()
    val bottom = bars.calculateBottomPadding()

    // Book-style fold: put the tiles on one side of the hinge and the apps on the other.
    if (hinge != null && hinge.separating && !hinge.vertical) {
        // Tabletop posture: tiles above the fold, app list below it.
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(hinge.startDp.dp)) {
                StartScreen(ui, callbacks, evenColumns(width.value - 48, 96f), state.tiles,
                    PaddingValues(start = 24.dp, end = 24.dp, top = top + 16.dp, bottom = 12.dp), onShowApps = null)
            }
            Spacer(Modifier.height((hinge.endDp - hinge.startDp).dp))
            AppList(ui.apps, state.apps, ui.query, callbacks.onQueryChange, callbacks.apps,
                Modifier.fillMaxWidth().weight(1f), PaddingValues(bottom = bottom))
        }
        return
    }

    val tilesWidth: Dp
    val gapWidth: Dp
    if (hinge != null && hinge.separating && hinge.vertical) {
        tilesWidth = hinge.startDp.dp
        gapWidth = (hinge.endDp - hinge.startDp).dp
    } else {
        tilesWidth = max(width * 0.62f, width - 420.dp)
        gapWidth = 0.dp
    }
    val dense = if (ui.settings.denseTiles) 60f else 76f
    val columns = evenColumns(tilesWidth.value - 48, dense)

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(tilesWidth).fillMaxHeight()) {
            StartScreen(
                ui = ui,
                callbacks = callbacks,
                columns = columns,
                scroll = state.tiles,
                padding = PaddingValues(
                    start = 24.dp + bars.calculateStartPadding(layoutDir),
                    end = 24.dp,
                    top = top + 24.dp,
                    bottom = bottom + 12.dp,
                ),
                onShowApps = null,
            )
        }
        Spacer(Modifier.width(gapWidth))
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(if (palette.showWallpaper) palette.background.copy(alpha = 0.55f) else palette.background),
        ) {
            AppList(
                apps = ui.apps,
                listState = state.apps,
                query = ui.query,
                onQueryChange = callbacks.onQueryChange,
                actions = callbacks.apps,
                contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom, end = bars.calculateEndPadding(layoutDir)),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun StartScreen(
    ui: LauncherUi,
    callbacks: LauncherCallbacks,
    columns: Int,
    scroll: ScrollState,
    padding: PaddingValues,
    onShowApps: (() -> Unit)?,
) {
    val palette = LocalMetro.current
    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(ui.editingKey) {
                if (ui.editingKey != null) detectTapGestures { callbacks.onExitEdit() }
            }
            .verticalScroll(scroll)
            .padding(padding),
    ) {
        if (!ui.permissions.notificationAccess) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .background(palette.chrome)
                    .clickable { callbacks.onOpenPermission(PermissionTarget.Notifications) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Tap to give Metro notification access so your tiles come alive.",
                    style = MetroType.body,
                    color = palette.foreground,
                )
            }
        }
        if (ui.tiles.isEmpty()) {
            Text(
                "Your start screen is empty. Press and hold an app in the list to pin it here.",
                style = MetroType.body,
                color = palette.subtle,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        }
        TileGrid(
            tiles = ui.tiles,
            columns = columns,
            editingKey = ui.editingKey,
            onOpen = callbacks.onOpenTile,
            onStartEdit = callbacks.onStartEdit,
            onExitEdit = callbacks.onExitEdit,
            onMove = callbacks.onMoveTile,
            onResize = callbacks.onResizeTile,
            onUnpin = callbacks.onUnpinTile,
        )
        if (onShowApps != null) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                CircleArrow(
                    palette.foreground,
                    modifier = Modifier.clickable(onClick = onShowApps),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
