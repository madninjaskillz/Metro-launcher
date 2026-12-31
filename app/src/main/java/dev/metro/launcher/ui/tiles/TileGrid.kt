package dev.metro.launcher.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.Text
import dev.metro.launcher.ui.theme.MetroType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.ui.theme.LocalLook
import dev.metro.launcher.ui.theme.LocalMetro
import kotlin.math.roundToInt

private const val TAP = 1
private const val CANCEL = 2

private suspend fun AwaitPointerEventScope.awaitTapOrCancel(id: PointerId, start: Offset, slop: Float): Int {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id } ?: return CANCEL
        if (change.changedToUp()) return TAP
        if (change.isConsumed || (change.position - start).getDistance() > slop) return CANCEL
    }
}

/**
 * The start screen grid. Tap opens a tile; press and hold lifts it into edit mode, where it
 * can be dragged to a new spot, resized or unpinned, just like the phone this is modelled on.
 */
/**
 * Bumped by the home screen each time it comes to the front, which plays the tiles' turnstile
 * entrance. Null (screenshots, start menu) means no entrance.
 */
val LocalTileEntrance = staticCompositionLocalOf<Int?> { null }

/**
 * Lets a dragged tile scroll the start screen when it's held near the top or bottom edge.
 * [viewport] is the visible part of the scrolling list, in window coordinates.
 */
class TileAutoScroll(
    val viewport: () -> androidx.compose.ui.geometry.Rect?,
    /** Scrolls by [dy] px (positive moves further down the list) and returns how far it went. */
    val scrollBy: (Float) -> Float,
)

val LocalTileAutoScroll = staticCompositionLocalOf<TileAutoScroll?> { null }

@Composable
fun TileGrid(
    tiles: List<TileModel>,
    columns: Int,
    editingKey: String?,
    onOpen: (TileModel) -> Unit,
    onStartEdit: (String) -> Unit,
    onExitEdit: () -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onResize: (String) -> Unit,
    onUnpin: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCustomise: (String) -> Unit = {},
    gap: androidx.compose.ui.unit.Dp = LocalLook.current.tileGap,
    /** The drawer that is open, if any: its tiles show in a band just below the drawer's rows. */
    openDrawerKey: String? = null,
    onOpenChild: (TileModel) -> Unit = {},
    /** Set a tile to an exact size, from dragging its resize handle. */
    onSetSize: (String, TileSize) -> Unit = { _, _ -> },
    /** Drop a tile onto another: into it if it's a drawer, else both into a new drawer. */
    onGroup: (dragged: String, target: String) -> Unit = { _, _ -> },
    /** Press and hold a tile inside the open folder: takes it out onto start, after the folder. */
    onLiftOut: (drawerKey: String, childKey: String) -> Unit = { _, _ -> },
    /** A tap on the name along a tile's bottom edge: the app itself, not the notification it shows. */
    onOpenApp: ((TileModel) -> Unit)? = null,
) {
    val palette = LocalMetro.current
    val haptics = dev.metro.launcher.ui.motion.rememberHaptics()
    // While a tile is dragged the new order is only previewed here; it's saved once, on release,
    // so the grid doesn't fight the saved list (or write it to disk) on every step.
    val allTiles = tiles
    var previewOrder by remember { mutableStateOf<List<String>?>(null) }
    @Suppress("NAME_SHADOWING")
    val tiles = previewOrder?.let { order ->
        val byKey = allTiles.associateBy { it.key }
        val inOrder = order.mapNotNull { byKey[it] }
        // Anything added or removed meanwhile: fall back to the real list.
        if (inOrder.size == allTiles.size) inOrder else allTiles
    } ?: allTiles
    val savedOrder = allTiles.map { it.key }
    LaunchedEffect(savedOrder) { if (previewOrder == savedOrder) previewOrder = null }
    val packed = remember(tiles.map { it.size }, columns) { packTiles(tiles.map { it.size }, columns) }
    val entrance = LocalTileEntrance.current
    val exit by dev.metro.launcher.data.AppLauncher.exit.collectAsState()
    // The folder stays drawn while it folds shut, so it can animate closed.
    val wantOpen = if (editingKey == null) openDrawerKey else null
    var shownKey by remember { mutableStateOf(wantOpen) }
    if (wantOpen != null && shownKey != wantOpen) shownKey = wantOpen
    val reveal by animateFloatAsState(
        targetValue = if (wantOpen != null && wantOpen == shownKey) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        label = "folderReveal",
        finishedListener = { if (it == 0f) shownKey = null },
    )
    val openDrawerIndex = tiles.indexOfFirst { it.key == shownKey && it.isDrawer }
    val openDrawer = tiles.getOrNull(openDrawerIndex)
    val drawerPacked = remember(openDrawer?.children?.map { it.size }, columns) {
        openDrawer?.children?.let { kids -> packTiles(kids.map { it.size }, columns) }
    }
    // The band opens below the drawer's row group: the lowest edge of any tile sharing its rows.
    val boundaryRow = remember(packed, openDrawerIndex) {
        val p = packed.placements.getOrNull(openDrawerIndex) ?: return@remember null
        var top = p.y
        var bottom = p.y + p.h
        var changed = true
        while (changed) {
            changed = false
            packed.placements.forEach { q ->
                if (q.y < bottom && q.y + q.h > top && (q.y + q.h > bottom || q.y < top)) {
                    bottom = maxOf(bottom, q.y + q.h)
                    top = minOf(top, q.y)
                    changed = true
                }
            }
        }
        bottom
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val unit = (maxWidth - gap * (columns - 1)) / columns
        val unitPx = with(density) { unit.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val stepPx = unitPx + gapPx
        val drawerPad = 12.dp
        val drawerHeader = 30.dp
        val fullDrawerHeight = drawerPacked?.let { dp ->
            val rows = dp.rows.coerceAtLeast(1)
            val innerUnit = (maxWidth - drawerPad * 2 - gap * (columns - 1)) / columns
            innerUnit * rows + gap * (rows - 1) + drawerPad * 2
        } ?: 0.dp
        // The band unfolds, pushing the tiles below it down as it grows.
        val drawerHeight = fullDrawerHeight * reveal
        val notch = 9.dp
        val shiftPx = if (boundaryRow != null) with(density) { (drawerHeight + (gap + notch) * reveal).toPx() } else 0f
        val height = (if (packed.rows == 0) 0.dp else unit * packed.rows + gap * (packed.rows - 1)) +
            if (boundaryRow != null) drawerHeight + (gap + notch) * reveal else 0.dp
        val currentShift by rememberUpdatedState(shiftPx)
        val currentShownKey by rememberUpdatedState(if (wantOpen != null) shownKey else null)
        val currentBoundary by rememberUpdatedState(boundaryRow)

        var pressedKey by remember { mutableStateOf<String?>(null) }
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragTopLeft by remember { mutableStateOf(Offset.Zero) }
        // The tile the dragged one will drop into on release, shown enlarged.
        var dropTargetKey by remember { mutableStateOf<String?>(null) }

        val currentTiles by rememberUpdatedState(tiles)
        val currentAllTiles by rememberUpdatedState(allTiles)
        val currentShowLabels by rememberUpdatedState(LocalLook.current.showTileLabels)
        val nameBandPx = with(density) { 30.dp.toPx() }
        val autoScroll = LocalTileAutoScroll.current
        val currentAutoScroll by rememberUpdatedState(autoScroll)
        var gridTopInWindow by remember { mutableStateOf(0f) }
        val currentPacked by rememberUpdatedState(packed)
        val currentEditing by rememberUpdatedState(editingKey)
        val currentStep by rememberUpdatedState(stepPx)
        val currentUnit by rememberUpdatedState(unitPx)
        val currentGap by rememberUpdatedState(gapPx)

        fun rectOf(p: Placement, step: Float, gapPx: Float): Pair<Offset, Offset> {
            val b = currentBoundary
            val tl = Offset(p.x * step, p.y * step + if (b != null && p.y >= b) currentShift else 0f)
            return tl to Offset(tl.x + p.w * step - gapPx, tl.y + p.h * step - gapPx)
        }

        fun hitTest(pos: Offset): Int? {
            currentPacked.placements.forEachIndexed { i, p ->
                val (tl, br) = rectOf(p, currentStep, currentGap)
                if (pos.x in tl.x..br.x && pos.y in tl.y..br.y) return i
            }
            return null
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .onGloballyPositioned { gridTopInWindow = it.boundsInWindow().top }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val hit = hitTest(down.position)
                        val hitKey = hit?.let { currentTiles.getOrNull(it)?.key }
                        pressedKey = hitKey
                        val result = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            awaitTapOrCancel(down.id, down.position, viewConfiguration.touchSlop)
                        }
                        pressedKey = null
                        when (result) {
                            TAP -> {
                                val editing = currentEditing
                                when {
                                    editing == null && hit != null -> currentTiles.getOrNull(hit)?.let { t ->
                                        val (_, br) = rectOf(currentPacked.placements[hit], currentStep, currentGap)
                                        val onName = currentShowLabels && !t.size.isSmall && br.y - down.position.y < nameBandPx
                                        if (onName && onOpenApp != null) onOpenApp(t) else onOpen(t)
                                    }
                                    // A tap on empty space folds an open folder shut.
                                    editing == null && hit == null -> currentTiles.firstOrNull { it.key == currentShownKey && it.isDrawer }?.let(onOpen)
                                    editing != null && hitKey == null -> onExitEdit()
                                    editing != null && hitKey != editing -> onStartEdit(hitKey!!)
                                }
                            }
                            CANCEL -> Unit
                            else -> {
                                // Long press: lift the tile and follow the finger until it lets go.
                                if (hitKey == null || hit == null) return@awaitEachGesture
                                haptics.press()
                                onStartEdit(hitKey)
                                val (tl, _) = rectOf(currentPacked.placements[hit], currentStep, currentGap)
                                val grab = down.position - tl
                                draggingKey = hitKey
                                dragTopLeft = tl
                                val dragged = currentTiles.getOrNull(hit)
                                val canGroup = dragged != null && !dragged.isDrawer && dragged.widgetId == null
                                var position = down.position
                                var hoverKey: String? = null
                                var hoverSince = 0L
                                // Reordering waits for the finger to settle on a spot for a moment,
                                // so tiles don't shuffle about as it passes over them.
                                var moveTarget: Int? = null
                                var moveSince = 0L
                                var lastMovedOver: String? = null
                                dropTargetKey = null
                                previewOrder = currentTiles.map { it.key }
                                val edge = 72.dp.toPx()
                                val maxSpeed = 22.dp.toPx()
                                while (true) {
                                    // Wake every frame or so even with the finger still, so a hover can
                                    // turn into a move or a drop, and the edge can keep scrolling.
                                    val event = withTimeoutOrNull(16) { awaitPointerEvent() }
                                    if (event != null) {
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        change.consume()
                                        position = change.position
                                    }
                                    // Near the top or bottom of the screen: scroll, faster the closer it is.
                                    currentAutoScroll?.let { auto ->
                                        val view = auto.viewport() ?: return@let
                                        val y = gridTopInWindow + position.y
                                        val speed = when {
                                            y > view.bottom - edge -> ((y - (view.bottom - edge)) / edge).coerceIn(0f, 1f) * maxSpeed
                                            y < view.top + edge -> -((view.top + edge - y) / edge).coerceIn(0f, 1f) * maxSpeed
                                            else -> 0f
                                        }
                                        if (speed != 0f) {
                                            val moved = auto.scrollBy(speed)
                                            // The grid slid under the finger: the finger is now further along it.
                                            position += Offset(0f, moved)
                                        }
                                    }
                                    dragTopLeft = position - grab
                                    val from = currentTiles.indexOfFirst { it.key == hitKey }
                                    val target = hitTest(position)
                                    val targetTile = target?.let { currentTiles.getOrNull(it) }
                                    // Over the middle of another tile: hold there to drop into it
                                    // (at once for a drawer, after a short pause for an app tile).
                                    val inMiddle = target != null && target != from && targetTile != null && targetTile.widgetId == null &&
                                        currentPacked.placements.getOrNull(target)?.let { p ->
                                            val (a, b) = rectOf(p, currentStep, currentGap)
                                            val fx = (position.x - a.x) / (b.x - a.x)
                                            val fy = (position.y - a.y) / (b.y - a.y)
                                            fx in 0.22f..0.78f && fy in 0.22f..0.78f
                                        } == true
                                    val now = System.currentTimeMillis()
                                    if (canGroup && inMiddle) {
                                        val key = targetTile!!.key
                                        if (hoverKey != key) {
                                            hoverKey = key
                                            hoverSince = now
                                        }
                                        val ready = targetTile.isDrawer || now - hoverSince > 450
                                        if (ready && dropTargetKey != key) {
                                            dropTargetKey = key
                                            haptics.tick()
                                        }
                                        moveTarget = null
                                        continue
                                    }
                                    hoverKey = null
                                    dropTargetKey = null
                                    if (target == null || target == from) {
                                        moveTarget = null
                                        // Back over its own slot: the tile it last swapped with may be swapped again.
                                        if (target == from) lastMovedOver = null
                                        continue
                                    }
                                    if (moveTarget != target) {
                                        moveTarget = target
                                        moveSince = now
                                    }
                                    // A short settle, and never straight back over the tile just moved past,
                                    // which would make two tiles of different sizes swap back and forth.
                                    if (from >= 0 && now - moveSince > 110 && targetTile?.key != lastMovedOver) {
                                        val order = currentTiles.map { it.key }.toMutableList()
                                        order.add(target, order.removeAt(from))
                                        previewOrder = order
                                        lastMovedOver = targetTile?.key
                                        moveTarget = null
                                        haptics.tick()
                                    }
                                }
                                val drop = dropTargetKey
                                dropTargetKey = null
                                draggingKey = null
                                val finalOrder = previewOrder
                                if (drop != null) {
                                    previewOrder = null
                                    haptics.press()
                                    onGroup(hitKey, drop)
                                } else if (finalOrder != null) {
                                    // Every step moved only the dragged tile, so one move saves it all.
                                    val originalFrom = currentAllTiles.indexOfFirst { it.key == hitKey }
                                    val to = finalOrder.indexOf(hitKey)
                                    if (originalFrom >= 0 && to >= 0 && originalFrom != to) {
                                        // The preview stays up until the saved list catches up, so nothing jumps back.
                                        onMove(originalFrom, to)
                                    } else {
                                        previewOrder = null
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            if (openDrawer != null && boundaryRow != null) {
                // Like a phone's live folder: a band opens under the folder's row, with a notch
                // pointing back at the folder, its name, and its tiles at full size.
                val look = LocalLook.current
                // The band is made of the folder itself: the same deep shade (or glass) as the
                // folder tile, joined to it by a notch of that colour.
                val base = lerp(openDrawer.color ?: palette.accent, Color.Black, 0.55f)
                val bandColor = if (look.glass) base.copy(alpha = (0.45f + look.glassTint * 0.5f).coerceAtMost(0.95f)) else palette.tileColor(base)
                val folderPlace = packed.placements.getOrNull(openDrawerIndex)
                val bandTop = boundaryRow * stepPx - gapPx + with(density) { (gap + notch).toPx() } * reveal
                // A bridge the width of the folder fills the gap under it, so the folder and its
                // band read as one piece, like a tab.
                val folderLeft = folderPlace?.let { it.x * stepPx } ?: 0f
                val folderRight = folderPlace?.let { (it.x + it.w) * stepPx - gapPx } ?: 0f
                val folderBottom = boundaryRow * stepPx - gapPx
                Canvas(
                    Modifier
                        .offset { IntOffset(0, folderBottom.roundToInt()) }
                        .fillMaxWidth()
                        .height((gap + notch) * reveal + 1.dp),
                ) {
                    drawRect(bandColor, Offset(folderLeft, 0f), androidx.compose.ui.geometry.Size(folderRight - folderLeft, size.height))
                }
                Box(
                    Modifier
                        .offset { IntOffset(0, bandTop.roundToInt()) }
                        .fillMaxWidth()
                        .height(drawerHeight)
                        .clipToBounds()
                        .then(if (look.glass) Modifier.glass(base, look.glassTint) else Modifier.background(bandColor))
                        .graphicsLayer { alpha = reveal.coerceIn(0f, 1f) },
                ) {
                    Column(Modifier.requiredHeight(fullDrawerHeight).fillMaxWidth().padding(drawerPad), verticalArrangement = Arrangement.Top) {
                        TileGrid(
                            tiles = openDrawer.children.orEmpty(),
                            columns = columns,
                            editingKey = null,
                            onOpen = onOpenChild,
                            onStartEdit = { child -> onLiftOut(openDrawer.key, child) },
                            onExitEdit = {},
                            onMove = { _, _ -> },
                            onResize = {},
                            onUnpin = {},
                            gap = gap,
                        )
                    }
                }
            }
            // Where the dragged tile will land: a faint outline in its slot.
            draggingKey?.let { dk ->
                val i = tiles.indexOfFirst { it.key == dk }
                val p = packed.placements.getOrNull(i)
                if (p != null && dropTargetKey == null) {
                    val shifted = boundaryRow != null && p.y >= boundaryRow
                    val slot by animateIntOffsetAsState(
                        IntOffset((p.x * stepPx).roundToInt(), (p.y * stepPx + if (shifted) shiftPx else 0f).roundToInt()),
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "landingSlot",
                    )
                    Box(
                        Modifier
                            .offset { slot }
                            .size(unit * p.w + gap * (p.w - 1), unit * p.h + gap * (p.h - 1))
                            .background(palette.foreground.copy(alpha = 0.08f))
                            .border(2.dp, palette.foreground.copy(alpha = 0.45f)),
                    )
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalOpenFolder provides (if (wantOpen != null) shownKey else null)) {
            tiles.forEachIndexed { index, tile ->
                val p = packed.placements.getOrNull(index)
                if (p != null) key(tile.key) {
                    val isEditing = editingKey == tile.key
                    val sizeNow by rememberUpdatedState(tile.size)
                    val isDragging = draggingKey == tile.key
                    val shifted = boundaryRow != null && p.y >= boundaryRow
                    val base = IntOffset((p.x * stepPx).roundToInt(), (p.y * stepPx + if (shifted) shiftPx else 0f).roundToInt())
                    val animated by animateIntOffsetAsState(
                        base,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "tilePos",
                    )
                    val scale by animateFloatAsState(
                        targetValue = when {
                            isDragging -> if (dropTargetKey != null) 0.8f else 1.06f
                            dropTargetKey == tile.key -> 1.08f
                            editingKey != null && !isEditing -> 0.9f
                            pressedKey == tile.key -> 0.96f
                            else -> 1f
                        },
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                        label = "tileScale",
                    )
                    val alpha = if (editingKey != null && !isEditing) 0.65f else 1f
                    // Coming home: tiles swing in like a turnstile, column by column, row by row.
                    val enter = remember(tile.key) { Animatable(if (entrance != null) 0f else 1f) }
                    // Leaving: swing away column by column, the tapped tile last.
                    var left by remember(tile.key) { mutableStateOf(false) }
                    LaunchedEffect(exit) {
                        val e = exit
                        if (e == null) {
                            // Nothing opened after all (or we're back): swing the tiles home again.
                            if (left) {
                                left = false
                                enter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
                            }
                            return@LaunchedEffect
                        }
                        left = true
                        val tapped = e.first == tile.key
                        delay(if (tapped) 120L else (p.x * 18L + p.y * 10L).coerceAtMost(110L))
                        enter.animateTo(0f, tween(if (tapped) 140 else 120, easing = FastOutLinearInEasing))
                    }
                    LaunchedEffect(entrance) {
                        if (entrance == null) return@LaunchedEffect enter.snapTo(1f)
                        enter.snapTo(0f)
                        delay((p.x * 22L + p.y * 30L).coerceAtMost(420L))
                        enter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
                    }
                    val w = unit * p.w + gap * (p.w - 1)
                    val h = unit * p.h + gap * (p.h - 1)
                    Box(
                        Modifier
                            .offset { if (isDragging) IntOffset(dragTopLeft.x.roundToInt(), dragTopLeft.y.roundToInt()) else animated }
                            .size(w, h)
                            .zIndex(if (isEditing) 2f else 0f)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                val e = enter.value
                                this.alpha = alpha * e.coerceIn(0f, 1f)
                                if (e < 1f) {
                                    rotationY = -80f * (1f - e)
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    cameraDistance = 12f * this.density
                                }
                            }
                            .onGloballyPositioned { c ->
                                val r = c.boundsInWindow()
                                dev.metro.launcher.data.AppLauncher.bounds[tile.key] =
                                    android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                            }
                            .semantics { contentDescription = tile.label },
                    ) {
                        if (tile.widgetId != null) {
                            dev.metro.launcher.ui.widgets.WidgetTile(tile, editing = editingKey != null, modifier = Modifier.matchParentSize())
                        } else {
                            MetroTile(tile, Modifier.matchParentSize())
                        }
                        if (isEditing && !isDragging) {
                            EditButton(
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                                description = "Unpin",
                                onClick = { onUnpin(tile.key) },
                            ) { Icon(Icons.Filled.Close, null, tint = palette.background, modifier = Modifier.size(18.dp)) }
                            EditButton(
                                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                                description = "Customise",
                                onClick = { onCustomise(tile.key) },
                            ) { Icon(Icons.Filled.Edit, null, tint = palette.background, modifier = Modifier.size(16.dp)) }
                            EditButton(
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                    .resizeHandle(tile.key, { sizeNow }, columns, stepPx, haptics, onSetSize),
                                description = "Resize",
                                onClick = { onResize(tile.key) },
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward, null, tint = palette.background,
                                    modifier = Modifier.size(18.dp).rotate(if (tile.size.next().w * tile.size.next().h < tile.size.w * tile.size.h) 135f else -45f),
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * Dragging the resize handle grows or shrinks the tile one grid step at a time; a tap
 * still cycles through the preset sizes (the handle's own click).
 */
private fun Modifier.resizeHandle(
    key: String,
    sizeNow: () -> TileSize,
    columns: Int,
    stepPx: Float,
    haptics: dev.metro.launcher.ui.motion.Haptics,
    onSetSize: (String, TileSize) -> Unit,
): Modifier = this.pointerInput(key, columns, stepPx) {
    var start = sizeNow()
    var last = start
    var total = Offset.Zero
    detectDragGestures(
        onDragStart = {
            start = sizeNow()
            last = start
            total = Offset.Zero
            haptics.press()
        },
    ) { change, delta ->
        change.consume()
        total += delta
        val w = (start.w + (total.x / stepPx).roundToInt()).coerceIn(1, columns)
        val h = (start.h + (total.y / stepPx).roundToInt()).coerceIn(1, 8)
        val next = TileSize(w, h)
        if (next != last) {
            last = next
            onSetSize(key, next)
            haptics.tick()
        }
    }
}

@Composable
private fun EditButton(
    modifier: Modifier,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalMetro.current
    Box(
        modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(palette.foreground)
            .border(2.dp, palette.background, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}
