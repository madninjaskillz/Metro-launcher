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
import dev.metro.launcher.ui.tiles.tileSquare
import kotlin.math.roundToInt
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.data.LiveTileHub
import dev.metro.launcher.data.NowPlaying
import dev.metro.launcher.model.tileColorFor
import dev.metro.launcher.ui.theme.LocalLook
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The multitasking view, after the phone it's modelled on: a row of app cards that snap to the
 * middle, the one in focus full size and its neighbours smaller and dimmer. Tap a card to switch
 * to it, flick it up or down (or tap its cross) to close it, and long-press to open it side by
 * side. Android doesn't let other launchers read window thumbnails, so each card shows what it can
 * instead: the music playing, the app's latest notifications, or the app on its tile colour.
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
    BackHandler(onBack = onDismiss)
    // Open on the app before this one, so a quick tap switches back, like alt-tab.
    val list = rememberLazyListState(initialFirstVisibleItemIndex = if (recent.size > 1) 1 else 0)
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = backgroundAlpha))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .systemBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.Bottom) {
                Text("recent", style = MetroType.header, color = palette.foreground)
                Spacer(Modifier.width(10.dp))
                if (recent.isNotEmpty()) {
                    Text("${recent.size}", style = MetroType.body, color = palette.subtle, modifier = Modifier.padding(bottom = 5.dp))
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val wide = maxWidth > maxHeight
                val cardWidth = (maxWidth * if (wide) 0.3f else 0.62f).coerceAtMost(380.dp)
                val cardHeight = (maxHeight * 0.74f).coerceAtMost(cardWidth * 1.9f)
                val side = (maxWidth - cardWidth) / 2
                val density = LocalDensity.current
                val stepPx = with(density) { (cardWidth + 16.dp).toPx() }
                if (recent.isEmpty()) {
                    Text("no recent apps", style = MetroType.item, color = palette.subtle)
                } else {
                    LazyRow(
                        state = list,
                        flingBehavior = rememberSnapFlingBehavior(list),
                        contentPadding = PaddingValues(horizontal = side),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(recent, key = { it.packageName }) { app ->
                            val index = recent.indexOf(app)
                            // How far this card is from the middle, in cards: 0 in focus, 1 beside it.
                            val distance by remember(index) {
                                derivedStateOf {
                                    val first = list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset / stepPx
                                    abs(index - first).coerceAtMost(2f)
                                }
                            }
                            TaskCard(
                                app, cardWidth, cardHeight,
                                focus = 1f - (distance.coerceAtMost(1f)),
                                onOpen = {
                                    if (distance > 0.5f) scope.launch { list.animateScrollToItem(index) } else onOpen(app)
                                },
                                onOpenSideBySide = onOpenSideBySide,
                                onClose = onClose,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                if (recent.isNotEmpty()) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.foreground.copy(alpha = 0.12f))
                            .clickable(onClick = onCloseAll)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Close, null, tint = palette.foreground, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("close all", style = MetroType.body, color = palette.foreground)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskCard(
    app: AppEntry,
    width: Dp,
    height: Dp,
    focus: Float,
    onOpen: () -> Unit,
    onOpenSideBySide: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMetro.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    // Cards rise into place when the switcher opens.
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 320f)) }
    val corner = minOf(look.tileCorner, 16.dp)
    val shape = if (corner > 0.dp) RoundedCornerShape(corner) else RectangleShape
    Column(
        modifier
            .width(width)
            .graphicsLayer {
                val s = 0.84f + 0.16f * focus
                scaleX = s * (0.9f + 0.1f * rise.value)
                scaleY = s * (0.9f + 0.1f * rise.value)
                translationY = drag.value + (1f - rise.value) * 120f
                alpha = ((0.55f + 0.45f * focus) * (1f - abs(drag.value) / 900f)).coerceIn(0f, 1f) * rise.value
            }
            .pointerInput(app.packageName) {
                // Flick up or down to close, as on the phone.
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(drag.value) > size.height * 0.22f) {
                                drag.animateTo(if (drag.value < 0) -size.height * 1.4f else size.height * 1.4f, spring(stiffness = 600f))
                                onClose(app)
                            } else {
                                drag.animateTo(0f, spring(dampingRatio = 0.7f))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { drag.snapTo(drag.value + amount) }
                }
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Box(Modifier.size(28.dp).tileSquare(app), contentAlignment = Alignment.Center) { AppGlyph(app, 18.dp) }
            Spacer(Modifier.width(10.dp))
            Text(
                app.label,
                style = MetroType.body.copy(fontSize = 16.sp),
                color = palette.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.foreground.copy(alpha = 0.12f * focus))
                    .clickable { onClose(app) }
                    .semantics { contentDescription = "Close ${app.label}" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, null, tint = palette.foreground.copy(alpha = 0.4f + 0.6f * focus), modifier = Modifier.size(16.dp)) }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(shape)
                // Only a tap: a press and hold here used to open the app side by side, which a slow
                // flick-to-close set off by accident and left the app stuck in half the screen.
                .clickable(onClick = onOpen),
        ) {
            CardFace(app, width)
        }
    }
}

/** What a card shows in place of a screenshot: music, recent notifications, or the app itself. */
@Composable
private fun CardFace(app: AppEntry, width: Dp) {
    val palette = LocalMetro.current
    val look = LocalLook.current
    val base = tileColorFor(app, look.colorsFromIcons, palette.accent)
    val tracks by NowPlaying.tracks.collectAsState()
    val live by LiveTileHub.data.collectAsState()
    val track = tracks[app.packageName]
    val items = live[app.packageName]?.items.orEmpty()
    // Android's own snapshot of the app's last screen, when the Shizuku helper can fetch it.
    val shot by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, app.packageName) {
        // Metro's own picture from when the app was last in front, else Android's recents snapshot.
        dev.metro.launcher.service.AppPreviews.shots[app.packageName]?.let { value = it; return@produceState }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            dev.metro.launcher.shizuku.ShizukuBridge.preview(app.packageName)
        }?.asImageBitmap()
    }
    Box(Modifier.fillMaxSize().background(palette.tileColor(base))) {
        when {
            shot != null -> {
                Image(shot!!, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            }
            track != null -> {
                track.art?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text(if (track.playing) "now playing" else "paused", style = MetroType.caption, color = Color.White.copy(alpha = 0.8f))
                    Text(track.title, style = MetroType.item, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    track.artist?.let { Text(it, style = MetroType.body, color = Color.White.copy(alpha = 0.85f), maxLines = 1) }
                }
            }
            items.isNotEmpty() -> {
                AppGlyph(app, width * 0.22f, Modifier.align(Alignment.TopEnd).padding(14.dp).graphicsLayer { alpha = 0.35f })
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Spacer(Modifier.height(width * 0.12f))
                    items.take(4).forEach { item ->
                        Column {
                            Text(item.title, style = MetroType.tileTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.text, style = MetroType.tileText, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            else -> {
                AppGlyph(app, width * 0.32f, Modifier.align(Alignment.Center))
            }
        }
    }
}
