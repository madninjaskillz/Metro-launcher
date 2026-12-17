package dev.metro.launcher.ui.system

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.tiles.AppGlyph

/**
 * The large-screen taskbar: start, pinned apps, then recent apps not already pinned, and
 * the task switcher button. Long-press an app to open it side by side with the current one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Taskbar(
    pinned: List<AppEntry>,
    recent: List<AppEntry>,
    foregroundPackage: String?,
    onStart: () -> Unit,
    onApp: (AppEntry) -> Unit,
    onAppSideBySide: (AppEntry) -> Unit,
    onTaskView: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMetro.current
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(palette.chrome.copy(alpha = 0.96f))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(onClick = onStart, description = "Start") { StartGlyph(palette.foreground) }
        Spacer(Modifier.width(6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            pinned.forEach { app -> TaskbarApp(app, app.packageName == foregroundPackage, onApp, onAppSideBySide) }
            val extra = recent.filter { r -> pinned.none { it.packageName == r.packageName } }.take(4)
            if (pinned.isNotEmpty() && extra.isNotEmpty()) {
                Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(26.dp).background(palette.subtle))
            }
            extra.forEach { app -> TaskbarApp(app, app.packageName == foregroundPackage, onApp, onAppSideBySide) }
        }
        Spacer(Modifier.width(6.dp))
        BarButton(onClick = onTaskView, description = "Task switcher") { TaskViewGlyph(palette.foreground) }
    }
}

@Composable
private fun BarButton(onClick: () -> Unit, description: String, content: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).clickable(onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskbarApp(
    app: AppEntry,
    active: Boolean,
    onApp: (AppEntry) -> Unit,
    onAppSideBySide: (AppEntry) -> Unit,
) {
    val palette = LocalMetro.current
    Box(
        Modifier
            .padding(horizontal = 3.dp)
            .size(46.dp)
            .combinedClickable(onClick = { onApp(app) }, onLongClick = { onAppSideBySide(app) })
            .semantics { contentDescription = app.label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).background(app.tileColor ?: palette.accent), contentAlignment = Alignment.Center) {
            AppGlyph(app, 24.dp)
        }
        if (active) {
            Box(
                Modifier.align(Alignment.BottomCenter).width(18.dp).height(3.dp)
                    .background(if (palette.foreground == Color.White) Color.White else palette.accent),
            )
        }
    }
}
