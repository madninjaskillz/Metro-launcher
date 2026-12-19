package dev.metro.launcher.ui.system

import androidx.compose.foundation.background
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
 * It shows either your tiles or the app list; the words at the top switch between them.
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
    /** True shows the app list, false the tiles. */
    showList: Boolean = false,
    onShowList: (Boolean) -> Unit = {},
) {
    val palette = LocalMetro.current
    var query by remember { mutableStateOf("") }
    var openDrawer by remember { mutableStateOf<String?>(null) }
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
            // Pivot-style switch between the tiles and the app list.
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, end = 16.dp), verticalAlignment = Alignment.Bottom) {
                listOf("tiles", "apps").forEachIndexed { i, name ->
                    Text(
                        name,
                        style = MetroType.header.copy(fontSize = 24.sp),
                        color = if (showList == (i == 1)) palette.foreground else palette.subtle,
                        modifier = Modifier.clickable { onShowList(i == 1) }.padding(end = 20.dp),
                    )
                }
            }
            if (showList) {
                // A smaller list than on the home screen, to fit more in the pop-up.
                val look = dev.metro.launcher.ui.theme.LocalLook.current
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
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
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
