package dev.metro.launcher.ui.widgets

import android.os.Bundle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.metro.launcher.data.Widgets
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.ui.theme.LocalLook
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType

/**
 * A tile that hosts an Android widget. While the start screen is in edit mode a see-through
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
    Box(modifier.clip(shape).background(Color.Black.copy(alpha = 0.18f))) {
        if (info == null || LocalInspectionMode.current) {
            Text(
                if (info == null) "widget unavailable\npress and hold to remove" else "widget",
                style = MetroType.caption,
                color = palette.foreground,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(8.dp),
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = maxWidth.value.toInt()
                val h = maxHeight.value.toInt()
                AndroidView(
                    factory = { ctx ->
                        Widgets.host(ctx).createView(ctx.applicationContext, id, info).apply { setPadding(0, 0, 0, 0) }
                    },
                    update = { view ->
                        // Tell the widget how much room it has, so it can pick a layout that fits.
                        runCatching { view.updateAppWidgetSize(Bundle(), w, h, w, h) }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (editing) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        }
    }
}
