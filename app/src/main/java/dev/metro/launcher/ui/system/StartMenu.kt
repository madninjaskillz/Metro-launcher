package dev.metro.launcher.ui.system

import androidx.compose.foundation.background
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
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.ui.apps.AppList
import dev.metro.launcher.ui.apps.AppListActions
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.tiles.TileGrid
import dev.metro.launcher.ui.tiles.evenColumns

/**
 * The start menu that opens over whatever app is in front when you tap start on the taskbar:
 * the app list on the left and your tiles on the right, like a desktop start menu.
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
) {
    val palette = LocalMetro.current
    var query by remember { mutableStateOf("") }
    val base = palette.chrome
    val background = if (glass) {
        Brush.verticalGradient(
            listOf(lerp(base, Color.White, 0.12f).copy(alpha = opacity), base.copy(alpha = opacity)),
        )
    } else {
        Brush.verticalGradient(listOf(base.copy(alpha = 0.97f), base.copy(alpha = 0.97f)))
    }
    BoxWithConstraints(modifier.fillMaxSize().background(background)) {
        val listWidth = if (maxWidth > 560.dp) 280.dp else maxWidth * 0.45f
        val gridWidth = maxWidth - listWidth - 32.dp
        Column(Modifier.fillMaxSize()) {
            if (glass) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.2f)))
            Row(Modifier.fillMaxSize()) {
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
                    modifier = Modifier.width(listWidth).fillMaxHeight(),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 8.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                ) {
                    TileGrid(
                        tiles = tiles,
                        columns = evenColumns(gridWidth.value, 64f, min = 4, max = 8),
                        editingKey = null,
                        onOpen = onOpenTile,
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
