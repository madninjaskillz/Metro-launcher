package dev.metro.launcher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.metro.launcher.data.AppCatalog
import dev.metro.launcher.data.LauncherStore
import dev.metro.launcher.data.taskbarApps
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.AppGlyph
import dev.metro.launcher.ui.tiles.tileSquare

/** Settings → taskbar → pinned apps: reorder, unpin and add the taskbar's apps. */
@Composable
fun TaskbarPinsEditor(
    /** For screenshots: the apps to show instead of the phone's. */
    previewApps: List<AppEntry>? = null,
    previewPinned: List<String>? = null,
) {
    val palette = LocalMetro.current
    val liveApps by AppCatalog.apps.collectAsState()
    val pins by LauncherStore.taskbar.collectAsState()
    val tiles by LauncherStore.tiles.collectAsState()
    val apps = previewApps ?: liveApps
    val pinned = taskbarApps(previewPinned ?: pins, tiles, apps)
    val packages = pinned.map { it.packageName }
    var adding by remember { mutableStateOf(false) }

    fun save(list: List<String>) = LauncherStore.setTaskbar(list)

    Column {
        if (pinned.isEmpty()) {
            Text("Nothing pinned yet.", style = MetroType.body, color = palette.subtle, modifier = Modifier.padding(vertical = 6.dp))
        }
        pinned.forEachIndexed { i, app ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).tileSquare(app), contentAlignment = Alignment.Center) { AppGlyph(app, 22.dp) }
                Spacer(Modifier.width(12.dp))
                Text(app.label, style = MetroType.item.copy(fontSize = 17.sp), color = palette.foreground, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconText("\u2191", "Move ${app.label} left", enabled = i > 0) {
                    save(packages.toMutableList().apply { add(i - 1, removeAt(i)) })
                }
                IconText("\u2193", "Move ${app.label} right", enabled = i < pinned.size - 1) {
                    save(packages.toMutableList().apply { add(i + 1, removeAt(i)) })
                }
                IconText("\u2715", "Unpin ${app.label}") { save(packages - app.packageName) }
            }
        }
        Text(
            if (adding) "done adding" else "+ add an app",
            style = MetroType.body,
            color = palette.accent,
            modifier = Modifier.clickable { adding = !adding }.padding(vertical = 8.dp),
        )
        if (adding) {
            apps.filter { it.packageName !in packages }.distinctBy { it.packageName }.forEach { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { save(packages + app.packageName) }.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(32.dp).tileSquare(app), contentAlignment = Alignment.Center) { AppGlyph(app, 20.dp) }
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, style = MetroType.body.copy(fontSize = 16.sp), color = palette.foreground, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun IconText(glyph: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalMetro.current
    Box(
        Modifier
            .size(40.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, style = MetroType.item.copy(fontSize = 18.sp), color = if (enabled) palette.foreground else palette.subtle.copy(alpha = 0.4f))
    }
}
