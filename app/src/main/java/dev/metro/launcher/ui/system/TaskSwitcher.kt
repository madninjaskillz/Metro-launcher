package dev.metro.launcher.ui.system

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.AppGlyph
import kotlin.math.roundToInt

/**
 * The multitasking view: a row of cards for recent apps. Tap a card to switch to it, flick it
 * up (or tap the cross) to close it, and long-press to open it side by side.
 * Android doesn't let third-party launchers read window thumbnails, so cards show the app instead.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskSwitcher(
    recent: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onOpenSideBySide: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundAlpha: Float = 0.94f,
) {
    val palette = LocalMetro.current
    Box(
        modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = backgroundAlpha))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .systemBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text("recent", style = MetroType.pivot, color = palette.foreground, modifier = Modifier.padding(start = 20.dp, top = 12.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val cardWidth = (maxWidth * if (maxWidth > maxHeight) 0.28f else 0.6f).coerceAtMost(360.dp)
                val cardHeight = (maxHeight * 0.68f).coerceAtMost(cardWidth * 1.8f)
                if (recent.isEmpty()) {
                    Text("no recent apps", style = MetroType.item, color = palette.subtle)
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items(recent, key = { it.packageName }) { app ->
                            TaskCard(app, cardWidth, cardHeight, onOpen, onOpenSideBySide, onClose)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                if (recent.isNotEmpty()) {
                    Text(
                        "close all",
                        style = MetroType.item,
                        color = palette.foreground,
                        modifier = Modifier.clickable(onClick = onCloseAll).padding(12.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskCard(
    app: AppEntry,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    onOpen: (AppEntry) -> Unit,
    onOpenSideBySide: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
) {
    val palette = LocalMetro.current
    var dragY by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .width(width)
            .offset { IntOffset(0, dragY.roundToInt()) }
            .graphicsLayer { alpha = (1f + dragY / 600f).coerceIn(0.2f, 1f) }
            .pointerInput(app.packageName) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragY < -size.height * 0.25f) onClose(app)
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                ) { change, amount ->
                    change.consume()
                    dragY = (dragY + amount).coerceAtMost(0f)
                }
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                app.label.lowercase(),
                style = MetroType.body,
                color = palette.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.Close, "Close ${app.label}", tint = palette.foreground,
                modifier = Modifier.size(32.dp).clickable { onClose(app) }.padding(6.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .background(palette.tileColor(dev.metro.launcher.model.tileColorFor(app, dev.metro.launcher.ui.theme.LocalLook.current.colorsFromIcons, palette.accent)))
                .combinedClickable(onClick = { onOpen(app) }, onLongClick = { onOpenSideBySide(app) }),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(app, width * 0.3f)
            Text(
                app.label,
                style = MetroType.header,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            )
        }
    }
}
