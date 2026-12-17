package dev.metro.launcher.ui.tiles

import androidx.compose.animation.core.animateFloatAsState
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
) {
    val palette = LocalMetro.current
    val packed = remember(tiles.map { it.size }, columns) { packTiles(tiles.map { it.size }, columns) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val unit = (maxWidth - gap * (columns - 1)) / columns
        val unitPx = with(density) { unit.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val stepPx = unitPx + gapPx
        val height = if (packed.rows == 0) 0.dp else unit * packed.rows + gap * (packed.rows - 1)

        var pressedKey by remember { mutableStateOf<String?>(null) }
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragTopLeft by remember { mutableStateOf(Offset.Zero) }

        val currentTiles by rememberUpdatedState(tiles)
        val currentPacked by rememberUpdatedState(packed)
        val currentEditing by rememberUpdatedState(editingKey)
        val currentStep by rememberUpdatedState(stepPx)
        val currentUnit by rememberUpdatedState(unitPx)
        val currentGap by rememberUpdatedState(gapPx)

        fun rectOf(p: Placement, step: Float, gapPx: Float): Pair<Offset, Offset> {
            val tl = Offset(p.x * step, p.y * step)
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
                                onStartEdit(hitKey)
                                val (tl, _) = rectOf(currentPacked.placements[hit], currentStep, currentGap)
                                val grab = down.position - tl
                                draggingKey = hitKey
                                dragTopLeft = tl
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    dragTopLeft = change.position - grab
                                    val from = currentTiles.indexOfFirst { it.key == hitKey }
                                    val target = hitTest(change.position)
                                    if (from >= 0 && target != null && target != from) onMove(from, target)
                                }
                                draggingKey = null
                            }
                        }
                    }
                },
        ) {
            tiles.forEachIndexed { index, tile ->
                val p = packed.placements.getOrNull(index)
                if (p != null) key(tile.key) {
                    val isEditing = editingKey == tile.key
                    val isDragging = draggingKey == tile.key
                    val base = IntOffset((p.x * stepPx).roundToInt(), (p.y * stepPx).roundToInt())
                    val animated by animateIntOffsetAsState(
                        base,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "tilePos",
                    )
                    val scale by animateFloatAsState(
                        targetValue = when {
                            isDragging -> 1.06f
                            editingKey != null && !isEditing -> 0.9f
                            pressedKey == tile.key -> 0.96f
                            else -> 1f
                        },
                        label = "tileScale",
                    )
                    val alpha = if (editingKey != null && !isEditing) 0.65f else 1f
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
                                this.alpha = alpha
                            }
                            .semantics { contentDescription = tile.label },
                    ) {
                        MetroTile(tile, Modifier.matchParentSize())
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
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                description = "Resize",
                                onClick = { onResize(tile.key) },
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward, null, tint = palette.background,
                                    modifier = Modifier.size(18.dp).rotate(if (tile.size == TileSize.Wide) 135f else -45f),
                                )
                            }
                        }
                    }
                }
            }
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
