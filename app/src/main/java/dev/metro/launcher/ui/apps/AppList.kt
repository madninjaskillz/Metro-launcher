package dev.metro.launcher.ui.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.AppGlyph
import kotlinx.coroutines.launch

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
    val onOpenSettings: () -> Unit = {},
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
) {
    val palette = LocalMetro.current
    val scope = rememberCoroutineScope()
    var jumpOpen by rememberSaveable { mutableStateOf(initialJumpOpen) }
    var searching by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val groups = remember(filtered) { filtered.groupBy { groupLetter(it.label) }.toSortedMap() }
    // Index of each letter header in the lazy list (after the toolbar row).
    val headerIndex = remember(groups) {
        var i = 1
        buildMap {
            groups.forEach { (letter, list) ->
                put(letter, i)
                i += 1 + list.size
            }
        }
    }

    BackHandler(enabled = jumpOpen) { jumpOpen = false }
    BackHandler(enabled = searching && !jumpOpen) {
        searching = false
        onQueryChange("")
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
                        Text("apps", style = MetroType.header, color = palette.foreground, modifier = Modifier.weight(1f))
                    }
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) onQueryChange("")
                    }) { Icon(Icons.Filled.Search, "Search apps", tint = palette.foreground) }
                    IconButton(onClick = actions.onOpenSettings) {
                        Icon(Icons.Filled.Settings, "Launcher settings", tint = palette.foreground)
                    }
                }
            }
            groups.forEach { (letter, list) ->
                item(key = "h_$letter") {
                    Box(
                        Modifier
                            .padding(start = 12.dp, top = 10.dp, bottom = 6.dp)
                            .size(48.dp)
                            .background(palette.accent)
                            .clickable { jumpOpen = true },
                    ) {
                        Text(
                            letter.toString(),
                            style = MetroType.header.copy(fontSize = 28.sp),
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 0.dp),
                        )
                    }
                }
                items(list, key = { it.key }) { app ->
                    Box {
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
                            Box(Modifier.size(48.dp).background(app.tileColor ?: palette.tile), contentAlignment = Alignment.Center) {
                                AppGlyph(app, 30.dp)
                            }
                            Spacer(Modifier.size(12.dp))
                            Text(app.label, style = MetroType.item, color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = menuFor == app.key, onDismissRequest = { menuFor = null }) {
                            listOf(
                                "pin to start" to actions.onPin,
                                "pin to taskbar" to actions.onPinTaskbar,
                                "open side by side" to actions.onOpenSideBySide,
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
            }
            item(key = "bottom") { Spacer(Modifier.height(24.dp)) }
        }

        if (jumpOpen) {
            JumpGrid(
                available = groups.keys,
                onPick = { letter ->
                    jumpOpen = false
                    headerIndex[letter]?.let { scope.launch { listState.scrollToItem(it) } }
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
