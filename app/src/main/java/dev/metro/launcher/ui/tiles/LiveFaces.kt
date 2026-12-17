package dev.metro.launcher.ui.tiles

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.data.Agenda
import dev.metro.launcher.data.NowPlaying
import dev.metro.launcher.data.Weather
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.ui.theme.LocalLook
import dev.metro.launcher.ui.theme.MetroType
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A plain sun, for the built-in weather tile's icon. */
val SunVector: ImageVector by lazy {
    ImageVector.Builder("sun", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            // Disc.
            moveTo(12f, 7f)
            arcTo(5f, 5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 17f)
            arcTo(5f, 5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 7f)
            close()
        }
        path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round) {
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                moveTo(12f + 7.2f * cos(a).toFloat(), 12f + 7.2f * sin(a).toFloat())
                lineTo(12f + 10f * cos(a).toFloat(), 12f + 10f * sin(a).toFloat())
            }
        }
    }.build()
}

@Composable
private fun TileName(tile: TileModel, modifier: Modifier) {
    if (!LocalLook.current.showTileLabels) return
    Text(
        tile.label, style = MetroType.tileLabel, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
    )
}

/** A dark wash at the bottom so white text stays readable over a picture. */
private val scrim = Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))

/** Music: the album art fills the tile, with the song, the artist and a play/pause button. */
@Composable
internal fun MusicFace(tile: TileModel, track: NowPlaying.Track) {
    Box(Modifier.fillMaxSize()) {
        track.art?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (tile.size.isSmall) {
            if (track.art == null) AppGlyph(tile.app, 30.dp, Modifier.align(Alignment.Center))
            return@Box
        }
        Box(Modifier.fillMaxSize().background(scrim))
        if (track.art == null) AppGlyph(tile.app, 44.dp, Modifier.align(Alignment.TopStart).padding(10.dp))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 10.dp, end = 52.dp, bottom = 8.dp)) {
            Text(track.title, style = MetroType.tileTitle, color = Color.White, maxLines = if (tile.size.h >= 3) 2 else 1, overflow = TextOverflow.Ellipsis)
            track.artist?.let { Text(it, style = MetroType.tileText, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .clickable { NowPlaying.toggle(track.packageName) }
                .semantics { contentDescription = if (track.playing) "Pause" else "Play" },
            contentAlignment = Alignment.Center,
        ) {
            if (track.playing) PauseGlyph(16.dp) else Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun PauseGlyph(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width * 0.3f
        drawRect(Color.White, Offset(this.size.width * 0.12f, 0f), Size(w, this.size.height))
        drawRect(Color.White, Offset(this.size.width * 0.58f, 0f), Size(w, this.size.height))
    }
}

/** Calendar: when and what your next event is, and where. */
@Composable
internal fun AgendaFace(tile: TileModel, event: Agenda.Event) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(event) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val time = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    val whenText = Agenda.whenText(event, now) { time.format(java.util.Date(it)) }
    Box(Modifier.fillMaxSize()) {
        if (tile.size.isSmall) {
            Text(
                java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH).toString(),
                style = MetroType.count, color = Color.White, modifier = Modifier.align(Alignment.Center),
            )
            return@Box
        }
        Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 26.dp)) {
            Text(whenText, style = MetroType.tileTitle.copy(fontSize = 17.sp), color = Color.White, maxLines = 1)
            Text(event.title, style = MetroType.tileText.copy(fontSize = 15.sp, lineHeight = 19.sp), color = Color.White, maxLines = if (tile.size.h >= 2) 3 else 1, overflow = TextOverflow.Ellipsis)
            event.location?.let { Text(it, style = MetroType.tileText, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            TileName(tile, Modifier.weight(1f))
            Text(
                java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH).toString(),
                style = MetroType.tileTitle, color = Color.White,
                modifier = Modifier.padding(end = 8.dp, bottom = 5.dp),
            )
        }
    }
}

/** People: a mosaic of contact photos, one square swapping for another every few seconds. */
@Composable
internal fun PeopleFace(tile: TileModel, photos: List<ImageBitmap>, animate: Boolean) {
    val cols = when {
        tile.size.isSmall -> 1
        else -> (tile.size.w * 3 / 2).coerceIn(2, 6)
    }
    val rows = if (tile.size.isSmall) 1 else (tile.size.h * 3 / 2).coerceIn(2, 6)
    val cells = cols * rows
    var picks by remember(tile.key, photos.size, cells) {
        val rnd = Random(tile.key.hashCode())
        mutableStateOf(List(cells) { i -> if (photos.size >= cells) (i * 7 + rnd.nextInt(photos.size)) % photos.size else i % photos.size })
    }
    LaunchedEffect(tile.key, photos.size, cells, animate) {
        if (!animate || photos.size < 2) return@LaunchedEffect
        val rnd = Random(tile.key.hashCode() + 1)
        while (true) {
            delay(2600L + rnd.nextLong(2200))
            val cell = rnd.nextInt(cells)
            val unused = photos.indices.filter { it !in picks }
            val next = if (unused.isNotEmpty()) unused[rnd.nextInt(unused.size)] else rnd.nextInt(photos.size)
            picks = picks.toMutableList().also { it[cell] = next }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            for (r in 0 until rows) Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0 until cols) {
                    val index = picks[r * cols + c]
                    Crossfade(index, animationSpec = tween(600), label = "person", modifier = Modifier.weight(1f).fillMaxSize()) { i ->
                        Image(photos[i % photos.size], null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        if (!tile.size.isSmall) {
            Box(Modifier.fillMaxSize().background(scrim))
            TileName(tile, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** Weather: the temperature large, what it's doing, and today's high and low. */
@Composable
internal fun WeatherFace(tile: TileModel, now: Weather.Now, fahrenheit: Boolean) {
    val kind = Weather.kind(now.code)
    Box(Modifier.fillMaxSize()) {
        if (tile.size.isSmall) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                WeatherGlyph(kind, now.isDay, 26.dp)
                Text(Weather.degrees(now.tempC, fahrenheit), style = MetroType.tileTitle, color = Color.White)
            }
            return@Box
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val glyph = (minOf(maxWidth, maxHeight) * 0.28f).coerceIn(24.dp, 72.dp)
            WeatherGlyph(kind, now.isDay, glyph, Modifier.align(Alignment.TopEnd).padding(10.dp))
            Column(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy((-6).dp)) {
                Text(Weather.degrees(now.tempC, fahrenheit), style = MetroType.count.copy(fontSize = 44.sp), color = Color.White)
                Text(Weather.describe(now.code), style = MetroType.tileText.copy(fontSize = 15.sp), color = Color.White)
                if (now.highC != null && now.lowC != null && tile.size.h >= 2) {
                    Text(
                        Weather.degrees(now.highC, fahrenheit) + " / " + Weather.degrees(now.lowC, fahrenheit),
                        style = MetroType.tileText, color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Text(
                now.place ?: tile.label,
                style = MetroType.tileLabel, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
            )
        }
    }
}

/** Simple flat weather pictures, drawn rather than taken from any icon set. */
@Composable
fun WeatherGlyph(kind: Weather.Kind, day: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.width
        val white = Color.White
        fun sun(cx: Float, cy: Float, r: Float) {
            if (day) {
                drawCircle(white, r, Offset(cx, cy))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    drawLine(
                        white, Offset(cx + r * 1.35f * cos(a).toFloat(), cy + r * 1.35f * sin(a).toFloat()),
                        Offset(cx + r * 1.8f * cos(a).toFloat(), cy + r * 1.8f * sin(a).toFloat()),
                        strokeWidth = s * 0.05f, cap = StrokeCap.Round,
                    )
                }
            } else {
                // A crescent moon.
                val moon = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(cx - r * 1.2f, cy - r * 1.2f, cx + r * 1.2f, cy + r * 1.2f))
                }
                val bite = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(cx - r * 0.5f, cy - r * 1.6f, cx + r * 1.9f, cy + r * 0.8f))
                }
                drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moon, bite), white)
            }
        }
        fun cloud(cx: Float, cy: Float, w: Float, color: Color = white) {
            drawCircle(color, w * 0.22f, Offset(cx - w * 0.22f, cy + w * 0.04f))
            drawCircle(color, w * 0.3f, Offset(cx + w * 0.05f, cy - w * 0.08f))
            drawCircle(color, w * 0.2f, Offset(cx + w * 0.3f, cy + w * 0.06f))
            drawRoundRect(
                color, Offset(cx - w * 0.44f, cy + w * 0.02f), Size(w * 0.94f, w * 0.24f),
                androidx.compose.ui.geometry.CornerRadius(w * 0.12f),
            )
        }
        fun drops(count: Int, length: Float) {
            for (i in 0 until count) {
                val x = s * (0.3f + i * 0.2f)
                drawLine(white, Offset(x, s * 0.72f), Offset(x - s * 0.05f, s * 0.72f + length), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
            }
        }
        when (kind) {
            Weather.Kind.Clear -> sun(s / 2, s / 2, s * 0.22f)
            Weather.Kind.PartCloud -> {
                sun(s * 0.36f, s * 0.36f, s * 0.15f)
                cloud(s * 0.56f, s * 0.6f, s * 0.6f)
            }
            Weather.Kind.Cloud -> cloud(s / 2, s * 0.48f, s * 0.8f)
            Weather.Kind.Fog -> for (i in 0 until 4) {
                val y = s * (0.3f + i * 0.14f)
                drawLine(white, Offset(s * (0.12f + (i % 2) * 0.08f), y), Offset(s * (0.88f - (i % 2) * 0.08f), y), strokeWidth = s * 0.06f, cap = StrokeCap.Round)
            }
            Weather.Kind.Drizzle -> {
                cloud(s / 2, s * 0.38f, s * 0.8f)
                drops(3, s * 0.1f)
            }
            Weather.Kind.Rain -> {
                cloud(s / 2, s * 0.38f, s * 0.8f)
                drops(3, s * 0.2f)
            }
            Weather.Kind.Snow -> {
                cloud(s / 2, s * 0.38f, s * 0.8f)
                for (i in 0 until 3) drawCircle(white, s * 0.04f, Offset(s * (0.3f + i * 0.2f), s * (0.78f + (i % 2) * 0.1f)))
            }
            Weather.Kind.Storm -> {
                cloud(s / 2, s * 0.36f, s * 0.8f)
                val bolt = Path().apply {
                    moveTo(s * 0.54f, s * 0.6f); lineTo(s * 0.4f, s * 0.8f); lineTo(s * 0.52f, s * 0.8f); lineTo(s * 0.44f, s * 0.98f)
                    lineTo(s * 0.64f, s * 0.74f); lineTo(s * 0.52f, s * 0.74f); lineTo(s * 0.6f, s * 0.6f); close()
                }
                drawPath(bolt, white)
            }
        }
    }
}
