package dev.metro.launcher.ui.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroAccents
import dev.metro.launcher.ui.theme.MetroType

/** Per-tile options: colour, name and size. Opened from the pencil on a tile in edit mode. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TileCustomiseSheet(
    tile: TileModel,
    onColor: (Long?) -> Unit,
    onLabel: (String?) -> Unit,
    onSize: (TileSize) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    drawers: List<TileModel> = emptyList(),
    onAddToDrawer: (drawerKey: String?) -> Unit = {},
    onRemoveFromDrawer: (childKey: String) -> Unit = {},
    onUngroup: () -> Unit = {},
) {
    val palette = LocalMetro.current
    var label by remember(tile.key) { mutableStateOf(tile.customLabel ?: if (tile.isDrawer) "" else tile.app?.label.orEmpty()) }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(remember { MutableInteractionSource() }, null) { onDone() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .background(palette.chrome)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Text(if (tile.isDrawer) "customise drawer" else "customise tile", style = MetroType.header, color = palette.foreground)
            Spacer(Modifier.height(12.dp))
            Text("name", style = MetroType.body, color = palette.subtle)
            BasicTextField(
                value = label,
                onValueChange = { label = it },
                singleLine = true,
                textStyle = MetroType.item.copy(color = palette.foreground),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth().border(2.dp, palette.subtle).padding(10.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text("size", style = MetroType.body, color = palette.subtle)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TileSize.presets.forEach { (name, size) ->
                    Chip("${name.lowercase()} ${size.w}×${size.h}", selected = tile.size == size) { onSize(size) }
                }
            }
            Spacer(Modifier.height(8.dp))
            // Any size: step the width and height one grid unit at a time.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("width", style = MetroType.body, color = palette.foreground)
                Chip("−", selected = false) { onSize(TileSize.of(tile.size.w - 1, tile.size.h)) }
                Text("${tile.size.w}", style = MetroType.item, color = palette.foreground)
                Chip("+", selected = false) { onSize(TileSize.of(tile.size.w + 1, tile.size.h)) }
                Spacer(Modifier.size(8.dp))
                Text("height", style = MetroType.body, color = palette.foreground)
                Chip("−", selected = false) { onSize(TileSize.of(tile.size.w, tile.size.h - 1)) }
                Text("${tile.size.h}", style = MetroType.item, color = palette.foreground)
                Chip("+", selected = false) { onSize(TileSize.of(tile.size.w, tile.size.h + 1)) }
            }
            Spacer(Modifier.height(14.dp))
            Text("colour", style = MetroType.body, color = palette.subtle)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(palette.accent)
                        .then(if (tile.color == null) Modifier.border(3.dp, palette.foreground) else Modifier)
                        .clickable { onColor(null) },
                    contentAlignment = Alignment.Center,
                ) { Text("auto", style = MetroType.caption, color = Color.White) }
                (MetroAccents.map { it.second } + listOf(Color(0xFF2B2B2B), Color.Transparent)).forEach { c ->
                    val argb = c.toArgb().toLong()
                    Box(
                        Modifier
                            .size(44.dp)
                            .background(c)
                            .border(if (tile.color?.toArgb()?.toLong() == argb) 3.dp else 1.dp, if (tile.color?.toArgb()?.toLong() == argb) palette.foreground else palette.subtle)
                            .clickable { onColor(argb) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (tile.isDrawer) {
                Text("in this drawer (tap to take out)", style = MetroType.body, color = palette.subtle)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tile.children.orEmpty().forEach { child -> Chip("${child.label}  ✕", selected = false) { onRemoveFromDrawer(child.key) } }
                }
                Spacer(Modifier.height(8.dp))
                Chip("empty the drawer", selected = false, onClick = onUngroup)
            } else {
                Text("drawer", style = MetroType.body, color = palette.subtle)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("new drawer", selected = false) { onAddToDrawer(null) }
                    drawers.forEach { d -> Chip("into ${d.label}", selected = false) { onAddToDrawer(d.key) } }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("done", selected = false) {
                    val trimmed = label.trim()
                    onLabel(if (trimmed.isEmpty() || (!tile.isDrawer && trimmed == tile.app?.label)) null else trimmed)
                    onDone()
                }
            }
        }
    }
}

@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalMetro.current
    Text(
        text,
        style = MetroType.body,
        color = if (selected) Color.White else palette.foreground,
        modifier = Modifier
            .background(if (selected) palette.accent else Color.Transparent)
            .border(2.dp, if (selected) palette.accent else palette.foreground)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
