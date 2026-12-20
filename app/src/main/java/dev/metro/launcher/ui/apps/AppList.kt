package dev.metro.launcher.ui.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.ui.theme.LocalLook
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.AppGlyph
import dev.metro.launcher.ui.tiles.tileSquare
import dev.metro.launcher.ui.tiles.colorSquare

private const val JUMP_LETTERS = "#abcdefghijklmnopqrstuvwxyz"

fun groupLetter(label: String): Char {
    val c = label.trim().firstOrNull()?.lowercaseChar() ?: return '#'
    return if (c in 'a'..'z') c else '#'
}

data class AppListActions(
    val onLaunch: (AppEntry) -> Unit = {},
    val onPin: (AppEntry) -> Unit = {},
    val onPinTaskbar: (AppEntry) -> Unit = {},
    val onOpenSideBySide: (AppEntry) -> Unit = {},
    val onAppInfo: (AppEntry) -> Unit = {},
    val onUninstall: (AppEntry) -> Unit = {},
    val onHide: (AppEntry) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    /** Opens the widget picker, for one app or (null) all of them. */
    val onAddWidget: (String?) -> Unit = {},
    val onToggleGroup: (Char) -> Unit = {},
    val onSetAllCollapsed: (Set<Char>) -> Unit = {},
    /** Set on big screens: folds the whole app list away to give the tiles the full width. */
    val onCollapsePane: (() -> Unit)? = null,
    /** Set on the slide-in list: keeps the list docked beside the tiles again. */
    val onDockPane: (() -> Unit)? = null,
)

/**
 * The alphabetical app list: accent letter tiles head each group, and tapping one opens
 * the letter grid to jump straight to another group.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppList(
    apps: List<AppEntry>,
    listState: LazyListState,
    query: String,
    onQueryChange: (String) -> Unit,
    actions: AppListActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    initialJumpOpen: Boolean = false,
    collapsedGroups: Set<Char> = emptySet(),
    /** Apps per row; 2 when the slid-out list is widened. */
    columns: Int = 1,
) {
    val palette = LocalMetro.current
    val look = LocalLook.current
    val itemStyle = MetroType.item.copy(fontSize = MetroType.item.fontSize * look.appListTextScale)
    var jumpOpen by rememberSaveable { mutableStateOf(initialJumpOpen) }
    var searching by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val groups = remember(filtered) { filtered.groupBy { groupLetter(it.label) }.toSortedMap() }
    // While searching, every group is open so matches are never hidden.
    val collapsed = if (query.isBlank()) collapsedGroups else emptySet()
    // Index of each letter header in the lazy list (after the toolbar row).
    val headerIndex = remember(groups, collapsed, columns) {
        var i = 1
        buildMap {
            groups.forEach { (letter, list) ->
                put(letter, i)
                i += 1 + if (letter in collapsed) 0 else (list.size + columns - 1) / columns
            }
        }
    }
    var pendingJump by remember { mutableStateOf<Char?>(null) }
    LaunchedEffect(pendingJump, headerIndex) {
        val letter = pendingJump ?: return@LaunchedEffect
        headerIndex[letter]?.let { listState.scrollToItem(it) }
        pendingJump = null
    }

    BackHandler(enabled = jumpOpen) { jumpOpen = false }
    BackHandler(enabled = searching && !jumpOpen) {
        searching = false
        onQueryChange("")
    }

    val widgetApps by dev.metro.launcher.data.Widgets.providerPackages.collectAsState()
    val appRow: @Composable (AppEntry) -> Unit = { app ->
        Box(
            Modifier.onGloballyPositioned { c ->
                val r = c.boundsInWindow()
                dev.metro.launcher.data.AppLauncher.bounds[app.key] =
                    android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
            },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { actions.onLaunch(app) },
                        onLongClick = { menuFor = app.key },
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (look.appListIcons) {
                    Box(Modifier.size(48.dp).tileSquare(app), contentAlignment = Alignment.Center) {
                        AppGlyph(app, 30.dp)
                    }
                    Spacer(Modifier.size(12.dp))
                } else {
                    Spacer(Modifier.size(4.dp))
                }
                Text(app.label, style = itemStyle, color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = menuFor == app.key, onDismissRequest = { menuFor = null }) {
                listOf<Pair<String, (AppEntry) -> Unit>>(
                    "pin to start" to actions.onPin,
                    "pin to taskbar" to actions.onPinTaskbar,
                    *(if (app.packageName in widgetApps) arrayOf<Pair<String, (AppEntry) -> Unit>>("add widget" to { a: AppEntry -> actions.onAddWidget(a.packageName) }) else emptyArray()),
                    "open side by side" to actions.onOpenSideBySide,
                    "hide from list" to actions.onHide,
                    "app info" to actions.onAppInfo,
                    "uninstall" to actions.onUninstall,
                ).forEach { (label, action) ->
                    DropdownMenuItem(
                        text = { Text(label, style = MetroType.body.copy(fontSize = 17.sp)) },
                        onClick = {
                            menuFor = null
                            action(app)
                        },
                    )
                }
            }
        }
    }

    Box(modifier) {
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "toolbar") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (searching) {
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MetroType.item.copy(color = palette.foreground),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .background(palette.chrome)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) onQueryChange("")
                    }) { Icon(Icons.Filled.Search, "Search apps", tint = palette.foreground) }
                    if (query.isBlank() && groups.isNotEmpty()) {
                        val allCollapsed = groups.keys.all { it in collapsed }
                        IconButton(onClick = { actions.onSetAllCollapsed(if (allCollapsed) emptySet() else groups.keys.toSet()) }) {
                            Icon(
                                if (allCollapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                                if (allCollapsed) "Expand all groups" else "Collapse all groups",
                                tint = palette.foreground,
                            )
                        }
                    }
                    IconButton(onClick = actions.onOpenSettings) {
                        Icon(Icons.Filled.Settings, "Launcher settings", tint = palette.foreground)
                    }
                    actions.onCollapsePane?.let { collapse ->
                        IconButton(onClick = collapse) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Hide app list", tint = palette.foreground)
                        }
                    }
                    actions.onDockPane?.let { dock ->
                        IconButton(onClick = dock) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Keep app list beside tiles", tint = palette.foreground)
                        }
                    }
                }
            }
            groups.forEach { (letter, list) ->
                val isCollapsed = letter in collapsed
                item(key = "h_$letter") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = query.isBlank()) { actions.onToggleGroup(letter) }
                            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .colorSquare(palette.accent)
                                .clickable { jumpOpen = true },
                        ) {
                            Text(
                                letter.toString(),
                                style = MetroType.header.copy(fontSize = 28.sp * look.appListTextScale),
                                color = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 0.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (isCollapsed) {
                            Text("${list.size}", style = MetroType.body, color = palette.subtle)
                        }
                        if (query.isBlank()) {
                            Icon(
                                if (isCollapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                                if (isCollapsed) "Expand $letter" else "Collapse $letter",
                                tint = palette.subtle,
                            )
                        }
                    }
                }
                if (!isCollapsed) items(list.chunked(columns), key = { row -> row.first().key }) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app -> Box(Modifier.weight(1f)) { appRow(app) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(24.dp)) }
        }

        if (jumpOpen) {
            JumpGrid(
                available = groups.keys,
                onPick = { letter ->
                    jumpOpen = false
                    if (letter in collapsed) actions.onToggleGroup(letter)
                    pendingJump = letter
                },
                onDismiss = { jumpOpen = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun JumpGrid(
    available: Set<Char>,
    onPick: (Char) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMetro.current
    Box(
        modifier
            .background(palette.background.copy(alpha = 0.92f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            items(JUMP_LETTERS.toList()) { letter ->
                val enabled = letter in available
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .background(if (enabled) palette.accent else palette.chrome)
                        .then(if (enabled) Modifier.clickable { onPick(letter) } else Modifier),
                ) {
                    Text(
                        letter.toString(),
                        style = MetroType.header.copy(fontSize = 34.sp),
                        color = if (enabled) androidx.compose.ui.graphics.Color.White else palette.subtle,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 2.dp),
                    )
                }
            }
        }
    }
}
