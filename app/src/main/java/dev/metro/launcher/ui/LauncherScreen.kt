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
import dev.metro.launcher.model.PinnedTile
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.ui.tiles.Chip
import dev.metro.launcher.ui.tiles.TileCustomiseSheet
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
    val customisingKey: String? = null,
    val importPreview: ImportPreview? = null,
    val hiddenApps: List<AppEntry> = emptyList(),
    val openDrawerKey: String? = null,
)

/** What an import found, shown for confirmation before the start screen changes. */
data class ImportPreview(val tiles: List<PinnedTile>, val detail: String, val error: String?)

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
    val onCustomiseTile: (String?) -> Unit = {},
    val onTileColor: (String, Long?) -> Unit = { _, _ -> },
    val onTileLabel: (String, String?) -> Unit = { _, _ -> },
    val onTileSize: (String, TileSize) -> Unit = { _, _ -> },
    val onSetAppsPaneCollapsed: (Boolean) -> Unit = {},
    val onUnhide: (String) -> Unit = {},
    val onPickImportFile: () -> Unit = {},
    val onApplyImport: (replace: Boolean) -> Unit = {},
    val onDismissImport: () -> Unit = {},
    val onOpenChild: (TileModel) -> Unit = {},
    val onAddToDrawer: (tileKey: String, drawerKey: String?) -> Unit = { _, _ -> },
    val onRemoveFromDrawer: (drawerKey: String, childKey: String) -> Unit = { _, _ -> },
    val onUngroup: (String) -> Unit = {},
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
            .background(if (palette.showWallpaper) Color.Black.copy(alpha = ui.settings.wallpaperDim) else palette.background),
    ) {
        val mode = layoutModeFor(maxWidth, maxHeight)
        when (mode) {
            LayoutMode.Phone -> {
                BackHandler(enabled = state.pager.currentPage == 1 && ui.editingKey == null) {
                    scope.launch { state.pager.animateScrollToPage(0) }
                }
                val landscape = maxWidth > maxHeight
                val portraitUnit = 390f / ui.settings.phoneColumns
                val columns = if (landscape) evenColumns(maxWidth.value - 48, portraitUnit, min = 6, max = 16) else ui.settings.phoneColumns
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
                            padding = PaddingValues(
                                start = ui.settings.startMarginDp.dp,
                                end = ui.settings.startMarginDp.dp,
                                top = bars.calculateTopPadding() + 24.dp,
                                bottom = bars.calculateBottomPadding() + 12.dp,
                            ),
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
                            collapsedGroups = ui.settings.collapsedGroups,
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
                hiddenApps = ui.hiddenApps,
                onUnhide = callbacks.onUnhide,
                onImport = callbacks.onPickImportFile,
            )
        }

        val customising = ui.tiles.firstOrNull { it.key == ui.customisingKey }
        if (customising != null) {
            BackHandler { callbacks.onCustomiseTile(null) }
            TileCustomiseSheet(
                tile = customising,
                onColor = { callbacks.onTileColor(customising.key, it) },
                onLabel = { callbacks.onTileLabel(customising.key, it) },
                onSize = { callbacks.onTileSize(customising.key, it) },
                onDone = { callbacks.onCustomiseTile(null) },
                drawers = ui.tiles.filter { it.isDrawer },
                onAddToDrawer = { callbacks.onAddToDrawer(customising.key, it) },
                onRemoveFromDrawer = { callbacks.onRemoveFromDrawer(customising.key, it) },
                onUngroup = { callbacks.onUngroup(customising.key) },
            )
        }

        ui.importPreview?.let { preview ->
            BackHandler { callbacks.onDismissImport() }
            ImportDialog(preview, ui.apps + ui.hiddenApps, callbacks.onApplyImport, callbacks.onDismissImport)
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
                Modifier.fillMaxWidth().weight(1f), PaddingValues(bottom = bottom), collapsedGroups = ui.settings.collapsedGroups)
        }
        return
    }

    val collapsedPane = ui.settings.appsPaneCollapsed
    val tilesWidth: Dp
    val gapWidth: Dp
    if (collapsedPane) {
        tilesWidth = width - 40.dp
        gapWidth = 0.dp
    } else if (hinge != null && hinge.separating && hinge.vertical) {
        tilesWidth = hinge.startDp.dp
        gapWidth = (hinge.endDp - hinge.startDp).dp
    } else {
        tilesWidth = max(width * 0.62f, width - 420.dp)
        gapWidth = 0.dp
    }
    val unit = when (ui.settings.bigScreenTileScale) { 0 -> 56f; 2 -> 96f; else -> 72f }
    val columns = evenColumns(tilesWidth.value - 48, unit, max = 16)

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
        if (collapsedPane) {
            // The folded-away app list: a slim strip with an arrow to bring it back.
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { callbacks.onSetAppsPaneCollapsed(false) }
                    .padding(top = top + 24.dp),
                contentAlignment = Alignment.TopCenter,
            ) { CircleArrow(palette.foreground, pointLeft = true, size = 32.dp) }
        } else {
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
                    actions = callbacks.apps.copy(onCollapsePane = { callbacks.onSetAppsPaneCollapsed(true) }),
                    contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom, end = bars.calculateEndPadding(layoutDir)),
                    modifier = Modifier.fillMaxSize(),
                    collapsedGroups = ui.settings.collapsedGroups,
                )
            }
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
            onCustomise = { callbacks.onCustomiseTile(it) },
            openDrawerKey = ui.openDrawerKey,
            onOpenChild = callbacks.onOpenChild,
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

@Composable
private fun ImportDialog(
    preview: ImportPreview,
    apps: List<AppEntry>,
    onApply: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalMetro.current
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .background(palette.chrome)
                .clickable(enabled = false) {}
                .padding(20.dp),
        ) {
            Text("import", style = MetroType.header, color = palette.foreground)
            Spacer(Modifier.height(8.dp))
            when {
                preview.error != null -> Text("Couldn't read that file: ${preview.error}", style = MetroType.body, color = palette.foreground)
                preview.tiles.isEmpty() -> Text(
                    "I couldn't find any tiles for apps installed on this phone in that file. " +
                        "Send the backup file to the person who maintains Metro so support can be added.",
                    style = MetroType.body, color = palette.foreground,
                )
                else -> {
                    Text("Found ${preview.tiles.size} tiles (read as ${preview.detail}):", style = MetroType.body, color = palette.foreground)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        preview.tiles.take(12).joinToString("\n") { t ->
                            val name = t.label ?: apps.firstOrNull { it.key == t.key }?.label ?: t.key
                            "$name  ·  ${t.size.name.lowercase()}" + (t.children?.let { "  (drawer of ${it.size})" } ?: "")
                        } + if (preview.tiles.size > 12) "\n…and ${preview.tiles.size - 12} more" else "",
                        style = MetroType.caption, color = palette.subtle,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preview.tiles.isNotEmpty()) {
                    Chip("replace start", selected = true) { onApply(true) }
                    Chip("add to start", selected = false) { onApply(false) }
                }
                Chip(if (preview.tiles.isEmpty()) "ok" else "cancel", selected = false, onClick = onDismiss)
            }
        }
    }
}
