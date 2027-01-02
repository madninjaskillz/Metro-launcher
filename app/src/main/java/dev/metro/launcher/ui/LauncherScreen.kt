package dev.metro.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import dev.metro.launcher.ui.tiles.LocalTileColors
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.layout.layout
import dev.metro.launcher.ui.theme.boxBlur
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import android.graphics.Bitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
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

/** Pulling down on the start screen calls this (opens search). Null turns the gesture off. */
val LocalPullDown = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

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
    /** Big screen, app list put away: whether it is slid in over the tiles right now. */
    val appsSlideOpen: Boolean = false,
    /** Start the slid-out list widened to two columns (screenshots). */
    val appsSlideWide: Boolean = false,
)

/** What an import found, shown for confirmation before the start screen changes. */
data class ImportPreview(val tiles: List<PinnedTile>, val detail: String, val error: String?)

data class LauncherCallbacks(
    val onOpenTile: (TileModel) -> Unit = {},
    val onStartEdit: (String) -> Unit = {},
    val onExitEdit: () -> Unit = {},
    val onMoveTile: (Int, Int) -> Unit = { _, _ -> },
    /** A tap on a tile's name: opens the app rather than what the tile is showing. */
    val onOpenTileApp: (TileModel) -> Unit = {},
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
    val onBackup: () -> Unit = {},
    val onAddWidget: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onWallpaper: (dev.metro.launcher.ui.settings.WallpaperSource) -> Unit = {},
    val onApplyImport: (replace: Boolean) -> Unit = {},
    val onDismissImport: () -> Unit = {},
    val onOpenChild: (TileModel) -> Unit = {},
    val onAddToDrawer: (tileKey: String, drawerKey: String?) -> Unit = { _, _ -> },
    val onGroupTiles: (dragged: String, target: String) -> Unit = { _, _ -> },
    val onRemoveFromDrawer: (drawerKey: String, childKey: String) -> Unit = { _, _ -> },
    val onUngroup: (String) -> Unit = {},
    val onSlideApps: (Boolean) -> Unit = {},
)

/** UI state that has to survive rotation and folding, hoisted above the layout switch. */
data class LauncherScrollState(
    val pager: PagerState,
    val tiles: ScrollState,
    val apps: LazyListState,
)

enum class LayoutMode { Phone, TwoPane }

/** The big screen's tile grid: its column count and width in dp. */
data class InnerGrid(val columns: Int, val widthDp: Int)

/** Remembers the big screen's grid so the cover screen can show the same layout, smaller. */
private fun innerGridRecorder(ui: LauncherUi, callbacks: LauncherCallbacks): (Int, Int) -> Unit = { c, w ->
    if (ui.settings.innerGridColumns != c || ui.settings.innerGridWidthDp != w) {
        callbacks.onChangeSettings { it.copy(innerGridColumns = c, innerGridWidthDp = w) }
    }
}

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
    // Metro's own taskbar also shows on the home screen; tiles and the app list stop above it.
    val homeBarPx by dev.metro.launcher.service.TaskbarService.homeBarPx.collectAsState()
    val systemBars = WindowInsets.systemBars.asPaddingValues()
    val homeBarDp = with(androidx.compose.ui.platform.LocalDensity.current) { homeBarPx.toDp() }
    val layoutDir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val bars = androidx.compose.foundation.layout.PaddingValues(
        start = systemBars.calculateStartPadding(layoutDir),
        top = systemBars.calculateTopPadding(),
        end = systemBars.calculateEndPadding(layoutDir),
        bottom = systemBars.calculateBottomPadding() + homeBarDp,
    )

    BackHandler(enabled = ui.editingKey != null) { callbacks.onExitEdit() }
    // Back folds an open folder shut.
    val openFolder = ui.tiles.firstOrNull { it.key == ui.openDrawerKey && it.isDrawer }
    BackHandler(enabled = ui.editingKey == null && openFolder != null) { openFolder?.let(callbacks.onOpenTile) }
    val tileColors = remember(ui.tiles) {
        ui.tiles.flatMap { listOf(it) + it.children.orEmpty() }.mapNotNull { t -> t.color?.let { t.key to it } }.toMap()
    }
    var searchOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val openSearch: (() -> Unit)? = if (ui.editingKey == null && !ui.showSettings) ({ searchOpen = true }) else null
    CompositionLocalProvider(LocalTileColors provides tileColors, LocalPullDown provides openSearch) {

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
                // Swiping over to the app list darkens the wallpaper behind it, so the list reads clearly.
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val toList = (state.pager.currentPage + state.pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                            alpha = toList
                        }
                        .background(Color.Black.copy(alpha = ui.settings.appListDim)),
                )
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
                            mirror = ui.settings.takeIf { it.coverMirrorsInner && it.innerGridColumns > 0 }
                                ?.let { InnerGrid(it.innerGridColumns, it.innerGridWidthDp) },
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

        // Search drops down from the top, over everything but settings.
        AnimatedVisibility(
            visible = searchOpen,
            enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { -it / 8 } + fadeIn(spring(stiffness = 600f)),
            exit = slideOutVertically(spring(stiffness = 700f)) { -it / 10 } + fadeOut(spring(stiffness = 700f)),
        ) {
            BackHandler { searchOpen = false }
            dev.metro.launcher.ui.search.SearchScreen(
                apps = ui.apps,
                onLaunchApp = callbacks.apps.onLaunch,
                onOpenMetroSettings = callbacks.apps.onOpenSettings,
                onClose = { searchOpen = false },
                contentPadding = PaddingValues(top = bars.calculateTopPadding(), bottom = bars.calculateBottomPadding()),
            )
        }

        // Settings springs up from below, and a back swipe shrinks it away as you drag (predictive back).
        var settingsBack by remember { mutableFloatStateOf(0f) }
        AnimatedVisibility(
            visible = ui.showSettings,
            enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { it / 6 } + fadeIn(spring(stiffness = 500f)),
            exit = scaleOut(spring(stiffness = 600f), targetScale = 0.92f) + fadeOut(spring(stiffness = 600f)),
        ) {
            PredictiveBackHandler { events ->
                try {
                    events.collect { settingsBack = it.progress }
                    callbacks.onCloseSettings()
                } catch (_: kotlin.coroutines.cancellation.CancellationException) {
                    settingsBack = 0f
                }
            }
            LaunchedEffect(Unit) { settingsBack = 0f }
            SettingsPane(
                modifier = Modifier.graphicsLayer {
                    val p = settingsBack
                    scaleX = 1f - 0.1f * p
                    scaleY = 1f - 0.1f * p
                    translationX = 32.dp.toPx() * p
                    clip = p > 0f
                    shape = RoundedCornerShape(28.dp * p)
                },
                settings = ui.settings,
                permissions = ui.permissions,
                onChange = callbacks.onChangeSettings,
                onOpenPermission = callbacks.onOpenPermission,
                onClose = callbacks.onCloseSettings,
                hiddenApps = ui.hiddenApps,
                onUnhide = callbacks.onUnhide,
                onImport = callbacks.onPickImportFile,
                onWallpaper = callbacks.onWallpaper,
                onBackup = callbacks.onBackup,
                onAddWidget = callbacks.onAddWidget,
                onRestore = callbacks.onRestore,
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

    val unit = when (ui.settings.bigScreenTileScale) { 0 -> 56f; 2 -> 96f; else -> 72f }
    if (ui.settings.appsPaneCollapsed) {
        SlideOverAppList(ui, callbacks, state, bars, width, unit)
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
                onGridMeasured = innerGridRecorder(ui, callbacks),
            )
        }
        Spacer(Modifier.width(gapWidth))
        run {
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

/**
 * Big screen with the app list put away: the tiles get the whole width, and a swipe left
 * anywhere on them slides the list in from the right edge. Swipe right, tap the tiles or
 * press back to slide it away again.
 */
@Composable
private fun SlideOverAppList(
    ui: LauncherUi,
    callbacks: LauncherCallbacks,
    state: LauncherScrollState,
    bars: PaddingValues,
    width: Dp,
    unit: Float,
) {
    val palette = LocalMetro.current
    val layoutDir = LocalLayoutDirection.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = dev.metro.launcher.ui.motion.rememberHaptics()
    val panelWidth = minOf(420.dp, width * 0.5f)
    val panelPx = with(density) { panelWidth.toPx() }
    // A second swipe widens the list to two columns, when the screen has room for it.
    val widePx = with(density) { minOf(840.dp, width - 72.dp).toPx() }
    val maxStage = if (widePx > panelPx * 1.3f) 2f else 1f
    // 0 = hidden, 1 = in, 2 = in and wide.
    val progress = remember { Animatable(if (ui.appsSlideOpen) (if (ui.appsSlideWide) maxStage else 1f) else 0f) }
    fun currentWidthPx(p: Float) = panelPx + (widePx - panelPx) * (p - 1f).coerceIn(0f, 1f)
    fun settleTo(stage: Float) {
        haptics.settle()
        scope.launch { progress.animateTo(stage, spring(dampingRatio = 0.82f, stiffness = 420f)) }
        callbacks.onSlideApps(stage > 0f)
    }
    fun settle(open: Boolean) = settleTo(if (open) 1f else 0f)
    val twoColumns by remember { derivedStateOf { progress.value > 1.5f } }
    LaunchedEffect(ui.appsSlideOpen) {
        if ((progress.value > 0.5f) != ui.appsSlideOpen) progress.animateTo(if (ui.appsSlideOpen) 1f else 0f, spring(dampingRatio = 0.82f, stiffness = 420f))
    }
    // Predictive back: the list follows a back swipe out, and springs back if it's cancelled.
    PredictiveBackHandler(enabled = ui.appsSlideOpen) { events ->
        val start = progress.value
        try {
            events.collect { e -> progress.snapTo(start * (1f - 0.7f * e.progress)) }
            settle(false)
        } catch (_: kotlin.coroutines.cancellation.CancellationException) {
            settleTo(start)
        }
    }
    // Acrylic: the panel shows a blurred, tinted copy of the tiles behind it. The copy is a
    // snapshot taken as the panel opens and blurred on the CPU. A live GPU blur smeared the
    // wallpaper on some phones, because the window is see-through when the wallpaper shows.
    val tilesLayer = rememberGraphicsLayer()
    var acrylic by remember { mutableStateOf<ImageBitmap?>(null) }
    val showing by remember { derivedStateOf { progress.value > 0f } }
    // Ask the tiles for a fresh snapshot each time the panel starts to show; the next draw of
    // the tiles takes it.
    var wantShot by remember { mutableStateOf(false) }
    LaunchedEffect(showing) {
        wantShot = showing
        if (!showing) acrylic = null
    }
    val tint = palette.background.copy(alpha = 0.6f)

    Box(
        Modifier
            .fillMaxSize()
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = ui.editingKey == null,
                state = rememberDraggableState { delta ->
                    scope.launch { progress.snapTo((progress.value - delta / panelPx).coerceIn(0f, maxStage)) }
                },
                onDragStopped = { velocity ->
                    val p = progress.value
                    settleTo(
                        when {
                            velocity < -600f -> kotlin.math.ceil(p).coerceAtMost(maxStage)
                            velocity > 600f -> kotlin.math.floor(p)
                            else -> kotlin.math.round(p)
                        },
                    )
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    tilesLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(tilesLayer)
                    if (wantShot && size.width > 0f && size.height > 0f) {
                        scope.launch {
                            wantShot = false
                            val shot = runCatching { tilesLayer.toImageBitmap() }.getOrNull() ?: return@launch
                            acrylic = withContext(Dispatchers.Default) { runCatching { blurForAcrylic(shot) }.getOrNull() }
                        }
                    }
                },
        ) {
        StartScreen(
            ui = ui,
            callbacks = callbacks,
            columns = evenColumns(width.value - 48, unit, max = 16),
            scroll = state.tiles,
            padding = PaddingValues(
                start = 24.dp + bars.calculateStartPadding(layoutDir),
                end = 24.dp + bars.calculateEndPadding(layoutDir),
                top = bars.calculateTopPadding() + 24.dp,
                bottom = bars.calculateBottomPadding() + 12.dp,
            ),
            onShowApps = null,
            onGridMeasured = innerGridRecorder(ui, callbacks),
        )
        }
        if (progress.value > 0f) {
            // Dim the tiles a little; tapping them puts the list away.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f * progress.value.coerceAtMost(1f)))
                    .pointerInput(Unit) { detectTapGestures { settle(false) } },
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .layout { measurable, constraints ->
                        val w = currentWidthPx(progress.value).roundToInt()
                        val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                        layout(w, placeable.height) { placeable.place(0, 0) }
                    }
                    .offset { IntOffset((panelPx * (1f - progress.value.coerceAtMost(1f))).roundToInt(), 0) }
                    .drawBehind {
                        // Hide the sharp tiles underneath, then lay the blurred copy and a tint on top.
                        drawRect(palette.background)
                        val full = tilesLayer.size
                        val image = acrylic
                        if (image != null && full.width > 0 && full.height > 0) {
                            // Where this panel sits over the tiles, in their coordinates.
                            val left = full.width - currentWidthPx(progress.value) + panelPx * (1f - progress.value.coerceAtMost(1f))
                            clipRect {
                                drawImage(
                                    image,
                                    dstOffset = IntOffset(-left.roundToInt(), 0),
                                    dstSize = full,
                                    filterQuality = FilterQuality.Low,
                                )
                            }
                        }
                        drawRect(tint)
                    },
            ) {
                AppList(
                    apps = ui.apps,
                    listState = state.apps,
                    query = ui.query,
                    onQueryChange = callbacks.onQueryChange,
                    actions = callbacks.apps.copy(
                        onLaunch = { app ->
                            settle(false)
                            callbacks.apps.onLaunch(app)
                        },
                        onCollapsePane = null,
                        onDockPane = {
                            callbacks.onSlideApps(false)
                            callbacks.onSetAppsPaneCollapsed(false)
                        },
                    ),
                    contentPadding = PaddingValues(
                        top = bars.calculateTopPadding() + 16.dp,
                        bottom = bars.calculateBottomPadding(),
                        end = bars.calculateEndPadding(layoutDir),
                    ),
                    modifier = Modifier.fillMaxSize(),
                    collapsedGroups = ui.settings.collapsedGroups,
                    columns = if (twoColumns) 2 else 1,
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
    mirror: InnerGrid? = null,
    onGridMeasured: ((Int, Int) -> Unit)? = null,
) {
    val palette = LocalMetro.current
    val tilt = dev.metro.launcher.ui.motion.LocalTilt.current
    val parallax = dev.metro.launcher.ui.theme.LocalLook.current.parallax
    // A tile dragged near the top or bottom edge scrolls the list.
    var viewport by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val autoScroll = remember(scroll) {
        dev.metro.launcher.ui.tiles.TileAutoScroll(viewport = { viewport }, scrollBy = { scroll.dispatchRawDelta(it) })
    }
    CompositionLocalProvider(dev.metro.launcher.ui.tiles.LocalTileAutoScroll provides autoScroll) {
    Column(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { viewport = it.boundsInWindow() }
            // Parallax: the tiles drift a few dp with the tilt while the wallpaper drifts the other way.
            .graphicsLayer {
                if (parallax && tilt != null) {
                    translationX = tilt.value.x * 8.dp.toPx()
                    translationY = tilt.value.y * 8.dp.toPx()
                }
            }
            .pointerInput(ui.editingKey) {
                if (ui.editingKey != null) detectTapGestures { callbacks.onExitEdit() }
            }
            .nestedScroll(pullDownToSearch())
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
        // On a cover screen we can draw the big screen's grid at a smaller scale, so the tiles keep
        // the arrangement they had unfolded instead of reflowing into fewer columns.
        val grid: @Composable (Int) -> Unit = { cols -> TileGrid(
            tiles = ui.tiles,
            columns = cols,
            editingKey = ui.editingKey,
            onOpen = callbacks.onOpenTile,
            onOpenApp = callbacks.onOpenTileApp,
            onStartEdit = callbacks.onStartEdit,
            onExitEdit = callbacks.onExitEdit,
            onMove = callbacks.onMoveTile,
            onResize = callbacks.onResizeTile,
            onUnpin = callbacks.onUnpinTile,
            onCustomise = { callbacks.onCustomiseTile(it) },
            openDrawerKey = ui.openDrawerKey,
            onOpenChild = callbacks.onOpenChild,
            onSetSize = callbacks.onTileSize,
            onGroup = callbacks.onGroupTiles,
            onLiftOut = { drawer, child ->
                callbacks.onRemoveFromDrawer(drawer, child)
                callbacks.onStartEdit(child)
            },
        ) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val available = maxWidth.value
            if (onGridMeasured != null) {
                val w = available.roundToInt()
                LaunchedEffect(columns, w) { onGridMeasured(columns, w) }
            }
            if (mirror != null && mirror.widthDp > 0 && mirror.columns > 0) {
                val d = LocalDensity.current
                val f = available / mirror.widthDp
                CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale)) {
                    grid(mirror.columns)
                }
            } else {
                grid(columns)
            }
        }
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
}

/**
 * Watches for a downward drag that the tiles can't scroll (they are already at the top) and,
 * past a short distance, calls [LocalPullDown] once per drag.
 */
@Composable
private fun pullDownToSearch(): androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    val pullDown by rememberUpdatedState(LocalPullDown.current)
    val haptics = dev.metro.launcher.ui.motion.rememberHaptics()
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    return remember(threshold, haptics) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var pulled = 0f
            var fired = false
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): Offset {
                val open = pullDown
                if (open == null || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f && consumed.y == 0f) {
                    pulled += available.y
                    if (!fired && pulled > threshold) {
                        fired = true
                        haptics.tick()
                        open()
                    }
                } else if (available.y < 0f || consumed.y != 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                pulled = 0f
                fired = false
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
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

/**
 * Shrinks a snapshot to a sliver of its size and box-blurs it; drawn back at full size with
 * smoothing, that gives the soft, frosted look of acrylic without a GPU blur.
 */
private fun blurForAcrylic(shot: ImageBitmap): ImageBitmap {
    val src = shot.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
    val w = (src.width / 16).coerceAtLeast(1)
    val h = (src.height / 16).coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    repeat(3) { boxBlur(px, w, h, 2) }
    small.setPixels(px, 0, w, 0, 0, w, h)
    return small.asImageBitmap()
}
