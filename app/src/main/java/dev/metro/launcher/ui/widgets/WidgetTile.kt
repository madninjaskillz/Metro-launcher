package dev.metro.launcher.ui.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.SparseIntArray
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.Widgets
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.tileColorFor
import dev.metro.launcher.ui.motion.LocalTilt
import dev.metro.launcher.ui.motion.drawTiltGlow
import dev.metro.launcher.ui.theme.LocalLook
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.glass

/**
 * A tile that hosts an Android widget, dressed like the other tiles: the tile colour (or glass)
 * behind it, the widget's own card background taken away, and on Android 12+ the widget's
 * "dynamic" colours fed from Metro's accent. While the start screen is in edit mode a see-through
 * cover sits over the widget, so holds and drags move the tile instead of working the widget.
 */
@Composable
fun WidgetTile(tile: TileModel, editing: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val look = LocalLook.current
    val palette = LocalMetro.current
    val id = tile.widgetId ?: return
    val shape = if (look.tileCorner > 0.dp) RoundedCornerShape(look.tileCorner) else RectangleShape
    val info = remember(id) { Widgets.info(context, id) }
    val providerApp = remember(info) { info?.provider?.packageName?.let { AppCatalog.byPackage(it) } }
    val base = tile.color ?: tileColorFor(providerApp, look.colorsFromIcons, palette.accent)
    val dark = palette.foreground == Color.White
    val tilt = LocalTilt.current
    Box(
        modifier
            .clip(shape)
            .then(if (look.glass) Modifier.glass(base, look.glassTint) else Modifier.background(palette.tileColor(base)))
            .drawWithContent {
                drawContent()
                if (look.tiltGlow) tilt?.let { drawTiltGlow(it.value) }
            },
    ) {
        if (info == null || LocalInspectionMode.current) {
            Text(
                if (info == null) "widget unavailable\npress and hold to remove" else "widget",
                style = MetroType.caption,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(8.dp),
            )
        } else {
            val keepOwn = look.widgetOwnBackground
            val accent = palette.accent.toArgb()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = maxWidth.value.toInt()
                val h = maxHeight.value.toInt()
                // Rebuilt when the background or light/dark choice changes, since both apply at creation.
                androidx.compose.runtime.key(keepOwn, dark) { AndroidView(
                    factory = { ctx ->
                        // Our tiles are dark or coloured, so widgets draw their dark-theme layouts
                        // (light text) unless Metro itself is in its light theme.
                        val themed = ctx.applicationContext.withNightMode(dark)
                        Widgets.host(ctx).createView(themed, id, info).apply {
                            setPadding(0, 0, 0, 0)
                            if (Build.VERSION.SDK_INT >= 31) runCatching { setColorResources(accentPalette(accent)) }
                            if (!keepOwn) stripBackgrounds(this)
                        }
                    },
                    update = { view ->
                        // Tell the widget how much room it has, so it can pick a layout that fits.
                        runCatching { view.updateAppWidgetSize(Bundle(), w, h, w, h) }
                        if (Build.VERSION.SDK_INT >= 31) runCatching { view.setColorResources(accentPalette(accent)) }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) }
            }
        }
        if (editing) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        }
    }
}

private fun Context.withNightMode(night: Boolean): Context {
    val config = Configuration(resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return createConfigurationContext(config)
}

/**
 * Takes away the widget's own card so the tile shows through: the outermost layout's background
 * and anything marked as the widget background (Android 12's convention). Widgets redraw their
 * views when they update, so this runs again after every layout.
 */
private fun stripBackgrounds(host: AppWidgetHostView) {
    fun strip() {
        val root = (host as ViewGroup).getChildAt(0) ?: return
        root.background = null
        root.findViewById<View>(android.R.id.background)?.background = null
        if (Build.VERSION.SDK_INT >= 31) root.clipToOutline = false
    }
    host.viewTreeObserver.addOnGlobalLayoutListener(ViewTreeObserver.OnGlobalLayoutListener { strip() })
    strip()
}

/** Android 12's widget colour palettes, rebuilt around Metro's accent. */
private fun accentPalette(accent: Int): SparseIntArray {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(accent, hsl)
    val shades = listOf(0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000)
    fun tone(shade: Int) = when (shade) {
        0 -> 1f
        10 -> 0.99f
        50 -> 0.95f
        else -> 1f - shade / 1000f
    }
    val sets = mapOf(
        "accent1" to Pair(hsl[0], hsl[1]),
        "accent2" to Pair(hsl[0], hsl[1] * 0.35f),
        "accent3" to Pair((hsl[0] + 60f) % 360f, hsl[1] * 0.6f),
        "neutral1" to Pair(hsl[0], 0.04f),
        "neutral2" to Pair(hsl[0], 0.08f),
    )
    val out = SparseIntArray()
    sets.forEach { (name, hs) ->
        shades.forEach { shade ->
            val resId = runCatching { android.R.color::class.java.getField("system_${name}_$shade").getInt(null) }.getOrNull()
                ?: return@forEach
            out.put(resId, ColorUtils.HSLToColor(floatArrayOf(hs.first, hs.second.coerceIn(0f, 1f), tone(shade))))
        }
    }
    return out
}
