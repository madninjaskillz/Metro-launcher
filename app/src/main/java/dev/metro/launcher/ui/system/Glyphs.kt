package dev.metro.launcher.ui.system

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The launcher's own "start" mark: one wide tile over two small ones. */
@Composable
fun StartGlyph(color: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val g = this.size.width * 0.12f
        val half = (this.size.width - g) / 2
        drawRect(color, Offset.Zero, Size(this.size.width, half))
        drawRect(color, Offset(0f, half + g), Size(half, half))
        drawRect(color, Offset(half + g, half + g), Size(half, half))
    }
}

/** Two stacked cards: opens the task switcher. */
@Composable
fun TaskViewGlyph(color: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.width
        val stroke = Stroke(width = s * 0.09f)
        drawRect(color, Offset(s * 0.28f, s * 0.08f), Size(s * 0.64f, s * 0.6f), style = stroke)
        drawRect(color, Offset(s * 0.08f, s * 0.32f), Size(s * 0.64f, s * 0.6f))
    }
}

/** A right-pointing arrow in a circle, used to move between the tiles and the app list. */
@Composable
fun CircleArrow(color: Color, pointLeft: Boolean = false, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.width
        val w = s * 0.05f
        drawCircle(color, radius = s / 2 - w, style = Stroke(w))
        val dir = if (pointLeft) -1f else 1f
        val c = Offset(s / 2, s / 2)
        val tip = Offset(c.x + dir * s * 0.2f, c.y)
        drawLine(color, Offset(c.x - dir * s * 0.2f, c.y), tip, strokeWidth = w)
        drawLine(color, tip, Offset(tip.x - dir * s * 0.13f, c.y - s * 0.13f), strokeWidth = w)
        drawLine(color, tip, Offset(tip.x - dir * s * 0.13f, c.y + s * 0.13f), strokeWidth = w)
    }
}
