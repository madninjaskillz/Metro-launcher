package dev.metro.launcher.ui.system

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.metro.launcher.model.tileColorFor
import dev.metro.launcher.ui.tiles.AppGlyph
import dev.metro.launcher.ui.tiles.colorSquare
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import dev.metro.launcher.ui.theme.MetroType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.ui.apps.AppList
import dev.metro.launcher.ui.apps.AppListActions
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.tiles.TileGrid
import dev.metro.launcher.ui.tiles.evenColumns

/**
 * The start menu that opens over whatever app is in front when you tap start on the taskbar.
 * "tiles" shows your start screen; "apps" shows it as a list (folders included) under an
 * "all apps" entry that opens the full alphabetical list. A button beside the switch makes the
 * menu fill the screen.
 */
@Composable
fun StartMenu(
    tiles: List<TileModel>,
    apps: List<AppEntry>,
    onOpenTile: (TileModel) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onOpenSideBySide: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = true,
    opacity: Float = 0.6f,
    collapsedGroups: Set<Char> = emptySet(),
    onToggleGroup: (Char) -> Unit = {},
    onSetAllCollapsed: (Set<Char>) -> Unit = {},
    /** True shows the list, false the tiles. */
    showList: Boolean = false,
    onShowList: (Boolean) -> Unit = {},
    fullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    /** Start on the full alphabetical list (screenshots). */
    initialAllApps: Boolean = false,
) {
    val palette = LocalMetro.current
    var query by remember { mutableStateOf("") }
    var openDrawer by remember { mutableStateOf<String?>(null) }
    var allApps by remember { mutableStateOf(initialAllApps) }
    val base = palette.chrome
    val background = if (glass) {
        Brush.verticalGradient(
            listOf(lerp(base, Color.White, 0.12f).copy(alpha = opacity), base.copy(alpha = opacity)),
        )
    } else {
        Brush.verticalGradient(listOf(base.copy(alpha = 0.97f), base.copy(alpha = 0.97f)))
    }
    BoxWithConstraints(modifier.fillMaxSize().background(background)) {
        val gridWidth = maxWidth - 32.dp
        Column(Modifier.fillMaxSize()) {
            if (glass) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.2f)))
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A small two-way switch between the tiles and the list.
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.1f)).padding(2.dp)) {
                    listOf("tiles", "apps").forEachIndexed { i, name ->
                        val on = showList == (i == 1)
                        Text(
                            name,
                            style = MetroType.body.copy(fontSize = 13.sp),
                            color = if (on) Color.White else palette.subtle,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (on) palette.accent else Color.Transparent)
                                .clickable {
                                    onShowList(i == 1)
                                    if (i == 0) allApps = false
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleFullScreen)
                        .semantics { contentDescription = if (fullScreen) "Smaller start menu" else "Full screen start menu" },
                    contentAlignment = Alignment.Center,
                ) { FullScreenGlyph(palette.foreground, shrink = fullScreen) }
            }
            if (showList && allApps) {
                // A smaller list than on the home screen, to fit more in the pop-up.
                val look = dev.metro.launcher.ui.theme.LocalLook.current
                Text(
                    "\u2039 start",
                    style = MetroType.body,
                    color = palette.accent,
                    modifier = Modifier.clickable { allApps = false }.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                androidx.compose.runtime.CompositionLocalProvider(
                    dev.metro.launcher.ui.theme.LocalLook provides look.copy(appListTextScale = look.appListTextScale * 0.8f),
                ) {
                    AppList(
                        apps = apps,
                        listState = rememberLazyListState(),
                        query = query,
                        onQueryChange = { query = it },
                        actions = AppListActions(
                            onLaunch = onOpenApp,
                            onOpenSideBySide = onOpenSideBySide,
                            onOpenSettings = onOpenSettings,
                            onToggleGroup = onToggleGroup,
                            onSetAllCollapsed = onSetAllCollapsed,
                        ),
                        collapsedGroups = collapsedGroups,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (showList) {
                StartList(tiles, onAllApps = { allApps = true }, onOpenTile = onOpenTile)
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
                ) {
                    TileGrid(
                        tiles = tiles,
                        columns = evenColumns(gridWidth.value, 56f, min = 4, max = 12),
                        editingKey = null,
                        onOpen = { t -> if (t.isDrawer) openDrawer = if (openDrawer == t.key) null else t.key else onOpenTile(t) },
                        openDrawerKey = openDrawer,
                        onOpenChild = onOpenTile,
                        onStartEdit = {},
                        onExitEdit = {},
                        onMove = { _, _ -> },
                        onResize = {},
                        onUnpin = {},
                    )
                }
            }
        }
    }
}

/** Your start screen as a list: "all apps" first, then each tile in order, folders opening in place. */
@Composable
private fun StartList(tiles: List<TileModel>, onAllApps: () -> Unit, onOpenTile: (TileModel) -> Unit) {
    val palette = LocalMetro.current
    var open by remember { mutableStateOf(setOf<String>()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
        item(key = "all") {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onAllApps).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).colorSquare(palette.accent), contentAlignment = Alignment.Center) {
                    AllAppsGlyph(Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Text("all apps", style = MetroType.item.copy(fontSize = 17.sp), color = palette.foreground, modifier = Modifier.weight(1f))
                Text("\u203A", style = MetroType.item, color = palette.subtle)
            }
        }
        item(key = "rule") {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
        }
        tiles.forEach { tile ->
            val expanded = tile.key in open
            item(key = tile.key) {
                StartListRow(
                    tile,
                    indent = false,
                    trailing = if (tile.isDrawer) (if (expanded) "\u02C4" else "\u02C5") else null,
                    onClick = {
                        if (tile.isDrawer) open = if (expanded) open - tile.key else open + tile.key else onOpenTile(tile)
                    },
                )
            }
            if (tile.isDrawer && expanded) {
                tile.children.orEmpty().forEach { child ->
                    item(key = tile.key + "/" + child.key) { StartListRow(child, indent = true, trailing = null) { onOpenTile(child) } }
                }
            }
        }
    }
}

@Composable
private fun StartListRow(tile: TileModel, indent: Boolean, trailing: String?, onClick: () -> Unit) {
    val palette = LocalMetro.current
    val look = dev.metro.launcher.ui.theme.LocalLook.current
    val count = tile.live?.count ?: 0
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = if (indent) 40.dp else 16.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val base = tile.color ?: tileColorFor(tile.app, look.colorsFromIcons, palette.accent)
        Box(Modifier.size(36.dp).colorSquare(base), contentAlignment = Alignment.Center) {
            if (tile.isDrawer) {
                // A 2x2 of the folder's first icons.
                Column {
                    tile.children.orEmpty().take(4).chunked(2).forEach { row ->
                        Row { row.forEach { c -> Box(Modifier.size(15.dp), contentAlignment = Alignment.Center) { AppGlyph(c.app, 11.dp) } } }
                    }
                }
            } else if (tile.widgetId != null) {
                Text("w", style = MetroType.body, color = Color.White)
            } else {
                AppGlyph(tile.app, 22.dp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            tile.label.ifBlank { if (tile.widgetId != null) "widget" else "" },
            style = MetroType.item.copy(fontSize = 17.sp),
            color = palette.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count > 0) Text(if (count > 99) "99+" else count.toString(), style = MetroType.body, color = palette.accent, modifier = Modifier.padding(start = 8.dp))
        if (trailing != null) Text(trailing, style = MetroType.item.copy(fontSize = 17.sp), color = palette.subtle, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Four corner brackets: pointing out to go full screen, in to shrink back. */
@Composable
private fun FullScreenGlyph(color: Color, shrink: Boolean) {
    Canvas(Modifier.size(18.dp)) {
        val s = size.width
        val l = s * 0.34f
        val w = s * 0.11f
        listOf(Offset(0f, 0f) to Offset(1f, 1f), Offset(s, 0f) to Offset(-1f, 1f), Offset(0f, s) to Offset(1f, -1f), Offset(s, s) to Offset(-1f, -1f))
            .forEach { (corner, dir) ->
                // Expand: brackets sit in the corners. Shrink: they sit inward, opening outwards.
                val c = if (shrink) Offset(corner.x + dir.x * l, corner.y + dir.y * l) else corner
                val sign = if (shrink) -1f else 1f
                drawLine(color, c, Offset(c.x + dir.x * l * sign, c.y), strokeWidth = w)
                drawLine(color, c, Offset(c.x, c.y + dir.y * l * sign), strokeWidth = w)
            }
    }
}

/** Three short lines, for "all apps". */
@Composable
private fun AllAppsGlyph(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val s = size.width
        for (i in 0 until 3) {
            val y = s * (0.2f + i * 0.3f)
            drawCircle(color, s * 0.07f, Offset(s * 0.12f, y))
            drawLine(color, Offset(s * 0.3f, y), Offset(s * 0.95f, y), strokeWidth = s * 0.1f)
        }
    }
}
