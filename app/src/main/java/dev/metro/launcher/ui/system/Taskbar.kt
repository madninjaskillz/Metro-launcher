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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
    style: TaskbarStyle = TaskbarStyle(),
    onStartLongPress: () -> Unit = {},
) {
    val palette = LocalMetro.current
    val base = palette.chrome
    // Glass: a see-through tint with a lighter sheen at the top edge and a hairline highlight.
    // Behind it the window itself is blurred where the phone supports it.
    val background = if (style.glass) {
        Modifier.background(
            Brush.verticalGradient(
                listOf(
                    lerp(base, Color.White, 0.18f).copy(alpha = style.opacity * 0.9f),
                    base.copy(alpha = style.opacity),
                ),
            ),
        )
    } else {
        Modifier.background(base.copy(alpha = maxOf(style.opacity, 0.85f)))
    }
    val barHeight = (style.iconSize + 16).dp
    Box(modifier.fillMaxWidth().height(barHeight).then(background)) {
        if (style.glass) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.22f)))
        }
        Row(
            Modifier.fillMaxWidth().height(barHeight).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(onClick = onStart, onLongClick = onStartLongPress, description = "Start") { StartGlyph(palette.foreground) }
            Spacer(Modifier.width(6.dp))
            // Icons drag-scroll sideways when there are more than fit.
            Box(Modifier.weight(1f), contentAlignment = if (style.centered) Alignment.Center else Alignment.CenterStart) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pinned.forEach { app -> TaskbarApp(app, app.packageName == foregroundPackage, style.iconSize, onApp, onAppSideBySide) }
                val extra = if (style.showRecents) {
                    recent.filter { r -> pinned.none { it.packageName == r.packageName } }.take(style.recentCount)
                } else emptyList()
                if (pinned.isNotEmpty() && extra.isNotEmpty()) {
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height((style.iconSize * 0.7f).dp).background(palette.subtle))
                }
                extra.forEach { app -> TaskbarApp(app, app.packageName == foregroundPackage, style.iconSize, onApp, onAppSideBySide) }
            }
            }
            Spacer(Modifier.width(6.dp))
            BarButton(onClick = onTaskView, description = "Task switcher") { TaskViewGlyph(palette.foreground) }
        }
    }
}

/** The folded taskbar: just a small start button in the bottom corner. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskbarHandle(glass: Boolean, opacity: Float, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalMetro.current
    Box(
        modifier
            .padding(start = 6.dp, bottom = 6.dp)
            .size(40.dp)
            .background(palette.chrome.copy(alpha = if (glass) opacity else 0.9f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = "Start" },
        contentAlignment = Alignment.Center,
    ) { StartGlyph(palette.foreground, size = 18.dp) }
}

data class TaskbarStyle(
    val glass: Boolean = true,
    val opacity: Float = 0.45f,
    val iconSize: Int = 36,
    val centered: Boolean = true,
    val showRecents: Boolean = true,
    val recentCount: Int = 4,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BarButton(onClick: () -> Unit, description: String, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskbarApp(
    app: AppEntry,
    active: Boolean,
    iconSize: Int,
    onApp: (AppEntry) -> Unit,
    onAppSideBySide: (AppEntry) -> Unit,
) {
    val palette = LocalMetro.current
    Box(
        Modifier
            .padding(horizontal = 3.dp)
            .size((iconSize + 10).dp)
            .combinedClickable(onClick = { onApp(app) }, onLongClick = { onAppSideBySide(app) })
            .semantics { contentDescription = app.label },
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(app, (iconSize * 0.8f).dp)
        if (active) {
            Box(
                Modifier.align(Alignment.BottomCenter).width(18.dp).height(3.dp)
                    .background(if (palette.foreground == Color.White) Color.White else palette.accent),
            )
        }
    }
}
