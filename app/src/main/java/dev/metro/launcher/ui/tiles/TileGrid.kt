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
) {
    val palette = LocalMetro.current
    val haptics = dev.metro.launcher.ui.motion.rememberHaptics()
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
            innerUnit * rows + gap * (rows - 1) + drawerPad + drawerHeader + 6.dp
        } ?: 0.dp
        // The band unfolds, pushing the tiles below it down as it grows.
        val drawerHeight = fullDrawerHeight * reveal
        val notch = 9.dp
        val shiftPx = if (boundaryRow != null) with(density) { (drawerHeight + (gap + notch) * reveal).toPx() } else 0f
        val height = (if (packed.rows == 0) 0.dp else unit * packed.rows + gap * (packed.rows - 1)) +
            if (boundaryRow != null) drawerHeight + (gap + notch) * reveal else 0.dp
        val currentShift by rememberUpdatedState(shiftPx)
        val currentBoundary by rememberUpdatedState(boundaryRow)

        var pressedKey by remember { mutableStateOf<String?>(null) }
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragTopLeft by remember { mutableStateOf(Offset.Zero) }
        // The tile the dragged one will drop into on release, shown enlarged.
        var dropTargetKey by remember { mutableStateOf<String?>(null) }

        val currentTiles by rememberUpdatedState(tiles)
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
                                    editing == null && hit != null -> currentTiles.getOrNull(hit)?.let(onOpen)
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
                                dropTargetKey = null
                                while (true) {
                                    // Wake every 80ms even with the finger still, so a hover can turn into a drop.
                                    val event = withTimeoutOrNull(80) { awaitPointerEvent() }
                                    if (event != null) {
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        change.consume()
                                        position = change.position
                                        dragTopLeft = position - grab
                                    }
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
                                    if (canGroup && inMiddle) {
                                        val key = targetTile!!.key
                                        val now = System.currentTimeMillis()
                                        if (hoverKey != key) {
                                            hoverKey = key
                                            hoverSince = now
                                        }
                                        val ready = targetTile.isDrawer || now - hoverSince > 450
                                        if (ready && dropTargetKey != key) {
                                            dropTargetKey = key
                                            haptics.tick()
                                        }
                                        continue
                                    }
                                    hoverKey = null
                                    dropTargetKey = null
                                    if (event != null && from >= 0 && target != null && target != from) {
                                        onMove(from, target)
                                        haptics.tick()
                                    }
                                }
                                val drop = dropTargetKey
                                dropTargetKey = null
                                draggingKey = null
                                if (drop != null) {
                                    haptics.press()
                                    onGroup(hitKey, drop)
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
                    Column(Modifier.requiredHeight(fullDrawerHeight).fillMaxWidth().padding(horizontal = drawerPad), verticalArrangement = Arrangement.Top) {
                        Row(Modifier.fillMaxWidth().height(drawerHeader + 6.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                openDrawer.label.lowercase(),
                                style = MetroType.body.copy(fontSize = 16.sp),
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${openDrawer.children.orEmpty().size} apps",
                                style = MetroType.caption,
                                color = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            // An obvious way to fold it shut (tapping the folder or back works too).
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable { onOpen(openDrawer) }
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                                    .semantics { contentDescription = "Close folder" },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("\u02C4  close", style = MetroType.caption.copy(fontSize = 13.sp), color = Color.White)
                            }
                        }
                        TileGrid(
                            tiles = openDrawer.children.orEmpty(),
                            columns = columns,
                            editingKey = null,
                            onOpen = onOpenChild,
                            onStartEdit = {},
                            onExitEdit = {},
                            onMove = { _, _ -> },
                            onResize = {},
                            onUnpin = {},
                            gap = gap,
                        )
                    }
                }
            }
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
