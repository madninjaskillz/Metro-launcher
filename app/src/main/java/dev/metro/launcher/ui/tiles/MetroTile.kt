package dev.metro.launcher.ui.tiles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.aspectRatio
import dev.metro.launcher.ui.motion.drawTiltGlow
import dev.metro.launcher.ui.motion.LocalTilt
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import dev.metro.launcher.data.RecentPhotos
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.Crossfade
import android.util.LruCache
import android.net.Uri
import kotlin.math.roundToInt
import kotlin.math.max
import dev.metro.launcher.data.GlassBackdrop
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import dev.metro.launcher.data.LiveTileHub
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.LiveItem
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.model.tileColorFor
import dev.metro.launcher.ui.theme.LocalLook
import dev.metro.launcher.ui.theme.liquidShaderFor
import dev.metro.launcher.ui.theme.drawLiquidRim
import dev.metro.launcher.ui.theme.drawLiquidGlass
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Turn off flipping (for screenshots and tests). */
val LocalTileAnimations = staticCompositionLocalOf { true }

/** Tiles listed here render their first live item instead of the front face (for screenshots). */
val LocalPreviewBackFaces = staticCompositionLocalOf { emptySet<String>() }

/**
 * A flat tile. With live notifications, medium and bigger tiles show the newest items in place of
 * the icon, flipping over on the horizontal axis every few seconds to the next one.
 */
@Composable
fun MetroTile(tile: TileModel, modifier: Modifier = Modifier) {
    val palette = LocalMetro.current
    val look = LocalLook.current
    val items = tile.live?.items.orEmpty()
    val animate = LocalTileAnimations.current
    val forcedBack = tile.key in LocalPreviewBackFaces.current
    // An app tile with notifications shows them instead of its icon, flipping between them when
    // there are several. A drawer still alternates its icons with its apps' notifications, and a
    // small tile has no room for text, so it keeps its icon and count.
    val showsItems = !tile.isDrawer && !tile.size.isSmall && items.isNotEmpty()
    // The gallery app's tile shows recent photos when it has no notifications to show.
    val galleries by RecentPhotos.galleryPackages.collectAsState()
    val photos by RecentPhotos.photos.collectAsState()
    val showsPhotos = look.photoTile && !tile.isDrawer && !showsItems && photos.isNotEmpty() &&
        RecentPhotos.isGallery(tile.app?.packageName, tile.app?.label, galleries)
    // Richer tiles: music playing in this app, the calendar's next event, contact photos, weather.
    val pkg = tile.app?.packageName
    val tracks by dev.metro.launcher.data.NowPlaying.tracks.collectAsState()
    val track = if (look.musicTile && !tile.isDrawer) pkg?.let { tracks[it] } else null
    val calendars by dev.metro.launcher.data.Agenda.calendarPackages.collectAsState()
    val nextEvent by dev.metro.launcher.data.Agenda.next.collectAsState()
    val event = nextEvent?.takeIf { look.calendarTile && !tile.isDrawer && dev.metro.launcher.data.Agenda.isCalendar(pkg, tile.app?.label, calendars) }
    val contactApps by dev.metro.launcher.data.PeoplePhotos.contactPackages.collectAsState()
    val people by dev.metro.launcher.data.PeoplePhotos.photos.collectAsState()
    val showsPeople = look.peopleTile && !tile.isDrawer && people.isNotEmpty() &&
        dev.metro.launcher.data.PeoplePhotos.isPeople(pkg, tile.app?.label, contactApps)
    val weatherNow by dev.metro.launcher.data.Weather.now.collectAsState()
    val weather = weatherNow?.takeIf { look.weatherTile && !tile.isDrawer && dev.metro.launcher.data.Weather.isWeather(tile.key, tile.app?.label) }
    val canFlip = animate && !tile.size.isSmall && track == null && if (tile.isDrawer) items.isNotEmpty() else items.size > 1

    var face by remember(tile.key) { mutableIntStateOf(0) }
    val rotation = remember(tile.key) { Animatable(0f) }

    LaunchedEffect(tile.key, canFlip, items.size, showsItems) {
        if (!canFlip) {
            face = 0
            rotation.snapTo(0f)
            return@LaunchedEffect
        }
        val rnd = Random(tile.key.hashCode())
        delay(1200L + rnd.nextLong(4000))
        var cursor = 0
        while (true) {
            rotation.animateTo(90f, tween(240, easing = FastOutLinearInEasing))
            face = when {
                // Item 1, item 2, item 3...
                showsItems -> face.coerceAtLeast(1) % items.size + 1
                // Front, item 1, front, item 2... like a tile alternating between its two faces.
                face == 0 -> {
                    cursor = cursor % items.size + 1
                    cursor
                }
                else -> 0
            }
            rotation.snapTo(-90f)
            rotation.animateTo(0f, tween(300, easing = LinearOutSlowInEasing))
            val wait = if (face == 0) 3500L + rnd.nextLong(3000) else 5000L + rnd.nextLong(2000)
            delay((wait * look.flipPace).toLong())
        }
    }

    val shown = when {
        forcedBack && items.isNotEmpty() -> 1
        showsItems -> face.coerceIn(1, items.size)
        else -> face.coerceIn(0, items.size)
    }
    val item = items.getOrNull(shown - 1)

    // Remember which notification is on the tile, so tapping it opens that one.
    val shownKey = if (showsItems) item?.notificationKey else null
    DisposableEffect(tile.key, shownKey) {
        if (shownKey != null) LiveTileHub.shown[tile.key] = shownKey else LiveTileHub.shown.remove(tile.key)
        onDispose { if (shownKey != null) LiveTileHub.shown.remove(tile.key, shownKey) }
    }

    val tilt = LocalTilt.current
    val tileBase = tile.color ?: tileColorFor(tile.app, look.colorsFromIcons, palette.accent)
    // A folder is a deeper shade, so the coloured mini tiles inside it stand out.
    val base = if (tile.isDrawer) androidx.compose.ui.graphics.lerp(tileBase, Color.Black, 0.55f) else tileBase
    val background = palette.tileColor(base)
    val shape = if (look.tileCorner > 0.dp) RoundedCornerShape(look.tileCorner) else RectangleShape
    Box(
        modifier
            .graphicsLayer {
                rotationX = rotation.value
                cameraDistance = 14f * density
            }
            .clip(shape)
            .then(if (look.glass) Modifier.glass(base, look.glassTint) else Modifier.background(background))
            .clipToBounds()
            .drawWithContent {
                drawContent()
                if (look.tiltGlow) tilt?.let { drawTiltGlow(it.value) }
            },
    ) {
        val front = shown == 0 || item == null
        if (track != null) {
            MusicFace(tile, track)
        } else if (front && event != null) {
            AgendaFace(tile, event)
        } else if (front && weather != null) {
            WeatherFace(tile, weather, look.fahrenheit)
        } else if (front && showsPeople) {
            PeopleFace(tile, people, animate)
        } else if (front && showsPhotos) {
            PhotoFace(tile, photos, animate)
        } else if (shown == 0 || item == null) {
            TileFront(tile)
        } else {
            TileBack(tile, item)
        }
    }
}

@Composable
fun AppGlyph(app: AppEntry?, size: Dp, modifier: Modifier = Modifier) {
    // An icon pack's icon wins; otherwise the white themed glyph, or the app's own colourful icon.
    val look = LocalLook.current
    val bitmap = app?.packIcon ?: (if (look.fluentIcons) app?.fluent else null)
        ?: if (look.coloredIcons) app?.icon ?: app?.mono else app?.mono ?: app?.icon
    when {
        bitmap != null -> Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit,
        )
        app?.vector != null -> Icon(app.vector, contentDescription = null, tint = Color.White, modifier = modifier.size(size))
        else -> Box(modifier.size(size))
    }
}

/** The folder that is open on start right now, so its tile can show it. */
val LocalOpenFolder = staticCompositionLocalOf<String?> { null }

/** A drawer's face: small icons of the tiles inside it, in a grid. */
@Composable
private fun DrawerFront(tile: TileModel) {
    val count = tile.live?.count ?: 0
    val children = tile.children.orEmpty()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Mini tiles in each app's own colour, like a phone's live folder: a 2x2 grid on a
        // medium folder, more on bigger ones.
        val look = LocalLook.current
        val palette = LocalMetro.current
        val cols = (tile.size.w * 3 / 2).coerceAtLeast(2)
        val rows = (tile.size.h * 3 / 2).coerceAtLeast(2) - if (tile.size.h >= 2) 1 else 0
        val labelSpace = if (tile.size.isSmall || !look.showTileLabels) 0.dp else 24.dp
        val pad = if (tile.size.isSmall) 4.dp else 8.dp
        val gap = 3.dp
        val cell = minOf((maxWidth - pad * 2 - gap * (cols - 1)) / cols, (maxHeight - labelSpace - pad * 2 - gap * (rows - 1)) / rows)
        val corner = minOf(look.tileCorner / 2, 6.dp)
        Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(gap)) {
            children.take(cols * rows).chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { child ->
                        val c = child.color ?: tileColorFor(child.app, look.colorsFromIcons, palette.accent)
                        Box(
                            Modifier
                                .size(cell)
                                .clip(if (corner > 0.dp) RoundedCornerShape(corner) else RectangleShape)
                                .background(if (look.glass) c.copy(alpha = 0.55f) else palette.tileColor(c)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppGlyph(child.app, cell * 0.58f)
                        }
                    }
                }
            }
        }
        if (!tile.size.isSmall && LocalLook.current.showTileLabels) {
            Text(
                text = tile.label,
                style = MetroType.tileLabel,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 36.dp, bottom = 6.dp),
            )
        }
        // A small chevron, as on the phone: pointing down while shut, turning up when open.
        val open = LocalOpenFolder.current == tile.key
        val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, label = "folderChevron")
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (count > 0) {
                Text(countText(count), style = MetroType.tileLabel, color = Color.White, modifier = Modifier.padding(end = 6.dp))
            }
            androidx.compose.foundation.Canvas(Modifier.size(12.dp, 8.dp).graphicsLayer { rotationZ = turn }) {
                val stroke = 1.6.dp.toPx()
                drawLine(Color.White, androidx.compose.ui.geometry.Offset(stroke, stroke), androidx.compose.ui.geometry.Offset(size.width / 2, size.height - stroke), stroke, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color.White, androidx.compose.ui.geometry.Offset(size.width / 2, size.height - stroke), androidx.compose.ui.geometry.Offset(size.width - stroke, stroke), stroke, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun TileFront(tile: TileModel) {
    if (tile.isDrawer) return DrawerFront(tile)
    val count = tile.live?.count ?: 0
    val look = LocalLook.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val shortSide = if (maxWidth < maxHeight) maxWidth else maxHeight
        // Use the room the tile has: the space left once the name along the bottom is allowed
        // for, so wide, tall and large tiles get bigger icons. Capped so huge tiles stay tidy.
        val labelRoom = if (look.showTileLabels) 28.dp else 8.dp
        val room = minOf(maxWidth - 16.dp, maxHeight - labelRoom)
        val big = (room * (if (count > 0) 0.55f else 0.7f) * look.tileIconScale).coerceIn(16.dp, 132.dp * look.tileIconScale)
        when {
            tile.size.isSmall -> {
                AppGlyph(tile.app, shortSide * 0.62f * look.tileIconScale.coerceAtMost(1.3f), Modifier.align(Alignment.Center))
                if (count > 0) {
                    Text(
                        text = countText(count),
                        style = MetroType.caption.copy(fontSize = 12.sp),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp),
                    )
                }
            }
            else -> {
                Row(
                    Modifier.align(Alignment.Center).padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppGlyph(tile.app, big)
                    if (count > 0) {
                        Spacer(Modifier.width(8.dp))
                        Text(countText(count), style = MetroType.count, color = Color.White)
                    }
                }
                if (LocalLook.current.showTileLabels) {
                    Text(
                        text = tile.label,
                        style = MetroType.tileLabel,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TileBack(tile: TileModel, item: LiveItem) {
    val count = tile.live?.count ?: 0
    Box(Modifier.fillMaxSize()) {
        // The notification's picture fills the tile faintly behind the text.
        item.backdrop?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.33f, modifier = Modifier.fillMaxSize())
        }
        if (tile.size.isWide) {
            Row(Modifier.fillMaxSize().padding(bottom = 24.dp)) {
                if (item.image != null) {
                    Image(
                        bitmap = item.image,
                        contentDescription = null,
                        // Whole picture, never cropped: avatars often carry a badge at the edge.
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.padding(8.dp).fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true),
                    )
                }
                Column(Modifier.padding(start = if (item.image != null) 2.dp else 10.dp, top = 8.dp, end = 10.dp)) {
                    Text(item.title, style = MetroType.tileTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.text, style = MetroType.tileText, color = Color.White.copy(alpha = 0.85f), maxLines = 3 * tile.size.h / 2, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.Top) {
                Text(item.title, style = MetroType.tileTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.text, style = MetroType.tileText, color = Color.White.copy(alpha = 0.85f), maxLines = 3 * tile.size.h / 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (LocalLook.current.showTileLabels) {
            Text(
                text = tile.label,
                style = MetroType.tileLabel,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 40.dp, bottom = 6.dp),
            )
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            AppGlyph(tile.app, 16.dp)
            if (count > 0) Text(" ${countText(count)}", style = MetroType.tileLabel, color = Color.White)
        }
    }
}

private fun countText(count: Int) = if (count > 99) "99+" else count.toString()

/**
 * A glass tile's background: the frosted wallpaper behind this spot (when Metro has a copy of
 * it), a tint of the tile's colour, and a faint sheen from the top.
 */
@Composable
internal fun Modifier.glass(color: Color, tint: Float): Modifier {
    val backdrop by GlassBackdrop.image.collectAsState()
    val look = LocalLook.current
    // One shader per tile, rebuilt only when the backdrop picture changes.
    val liquid = remember(backdrop, look.liquidGlass) { if (look.liquidGlass) liquidShaderFor(backdrop) else null }
    val root = LocalView.current.rootView
    val tiltState = LocalTilt.current
    // Read only while drawing, so scrolling redraws the tile without recomposing it.
    val origin = remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { origin.value = it.positionInWindow() }
        .drawBehind {
            val img = backdrop
            val ww = root.width.toFloat()
            val wh = root.height.toFloat()
            val corner = look.tileCorner.toPx()
            if (look.liquidGlass && img != null && ww > 0f && wh > 0f) {
                val scale = max(ww / img.width, wh / img.height)
                val at = Offset(
                    (img.width - ww / scale) / 2f + origin.value.x / scale,
                    (img.height - wh / scale) / 2f + origin.value.y / scale,
                )
                val drawn = drawLiquidGlass(liquid, at, 1f / scale, corner, color.copy(alpha = tint), 18.dp.toPx(), tiltState?.value ?: Offset.Zero)
                if (drawn) return@drawBehind
            }
            if (img != null && ww > 0f && wh > 0f) {
                // The system centres and crops the wallpaper to fill the screen; do the same.
                val scale = max(ww / img.width, wh / img.height)
                val left = (img.width - ww / scale) / 2f + origin.value.x / scale
                val top = (img.height - wh / scale) / 2f + origin.value.y / scale
                val w = (size.width / scale).roundToInt().coerceIn(1, img.width)
                val h = (size.height / scale).roundToInt().coerceIn(1, img.height)
                drawImage(
                    img,
                    srcOffset = IntOffset(left.roundToInt().coerceIn(0, img.width - w), top.roundToInt().coerceIn(0, img.height - h)),
                    srcSize = IntSize(w, h),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
            drawRect(color.copy(alpha = tint))
            if (look.liquidGlass) {
                drawLiquidRim(corner)
            } else {
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), endY = size.height * 0.6f))
            }
        }
        .then(
            if (look.liquidGlass) Modifier
            else Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), if (look.tileCorner > 0.dp) RoundedCornerShape(look.tileCorner) else RectangleShape),
        )
}

internal val thumbCache = LruCache<Uri, ImageBitmap>(24)

/**
 * A photos tile: a random photo from the past week, filling the tile, cross-fading to another
 * every few seconds. Tapping the tile opens the photo on show (see RecentPhotos.open).
 */
@Composable
private fun PhotoFace(tile: TileModel, photos: List<Uri>, animate: Boolean) {
    val context = LocalContext.current
    val look = LocalLook.current
    var index by remember(tile.key) { mutableIntStateOf(Random.nextInt(photos.size)) }
    LaunchedEffect(tile.key, photos, animate) {
        if (!animate || photos.size < 2) return@LaunchedEffect
        while (true) {
            delay((6000L * look.flipPace).toLong() + Random.nextLong(2000))
            index = (index + 1 + Random.nextInt(photos.size - 1)) % photos.size
        }
    }
    val uri = photos[index % photos.size]
    DisposableEffect(tile.key, uri) {
        RecentPhotos.shown[tile.key] = uri
        onDispose { RecentPhotos.shown.remove(tile.key, uri) }
    }
    // Keep the last photo up while the next one loads, then cross-fade.
    var picture by remember(tile.key) { mutableStateOf(thumbCache.get(uri)) }
    LaunchedEffect(uri) {
        val loaded = thumbCache.get(uri) ?: withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.loadThumbnail(uri, android.util.Size(512, 512), null).asImageBitmap()
            }.getOrNull()
        }?.also { thumbCache.put(uri, it) }
        if (loaded != null) picture = loaded
    }
    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = picture, animationSpec = tween(700), label = "photo") { bmp ->
            if (bmp != null) {
                Image(bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                TileFront(tile)
            }
        }
        if (picture != null && !tile.size.isSmall && look.showTileLabels) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))),
            )
            Text(
                text = tile.label,
                style = MetroType.tileLabel,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
            )
        }
    }
}

/** Colours of tiles given their own colour, by app key, so the app list can match them. */
val LocalTileColors = staticCompositionLocalOf<Map<String, Color>> { emptyMap() }

/**
 * A small square in the same style as the tiles (colour, corners, glass), for the app list and
 * other places that show an app's icon on its tile colour.
 */
@Composable
fun Modifier.tileSquare(app: AppEntry, maxCorner: Dp = 12.dp): Modifier {
    val palette = LocalMetro.current
    val look = LocalLook.current
    val base = LocalTileColors.current[app.key] ?: tileColorFor(app, look.colorsFromIcons, palette.accent)
    return colorSquare(base, maxCorner)
}

/**
 * A square of [base] in the tile style. With glass on it's a see-through tint with a glass rim,
 * showing whatever is behind it (the blurred tiles behind the slide-out list, or the wallpaper),
 * since these squares sit on many different backgrounds.
 */
@Composable
fun Modifier.colorSquare(base: Color, maxCorner: Dp = 12.dp): Modifier {
    val palette = LocalMetro.current
    val look = LocalLook.current
    val corner = minOf(look.tileCorner, maxCorner)
    val shape = if (corner > 0.dp) RoundedCornerShape(corner) else RectangleShape
    val tilt = LocalTilt.current
    val glow = Modifier.drawWithContent {
        drawContent()
        if (look.tiltGlow) tilt?.let { drawTiltGlow(it.value, 0.3f) }
    }
    if (!look.glass) return this.clip(shape).background(palette.tileColor(base)).then(glow)
    val tint = look.glassTint.coerceIn(0.25f, 0.85f)
    return this
        .clip(shape)
        .drawBehind {
            drawRect(base.copy(alpha = tint))
            if (look.liquidGlass) drawLiquidRim(corner.toPx())
            else drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), endY = size.height * 0.6f))
        }
        .then(if (look.liquidGlass) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), shape))
        .then(glow)
}
