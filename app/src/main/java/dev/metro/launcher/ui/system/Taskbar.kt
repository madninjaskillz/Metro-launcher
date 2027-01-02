package dev.metro.launcher.ui.system

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.clickable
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
import kotlin.math.roundToInt
import kotlin.math.abs
import dev.metro.launcher.ui.theme.MetroType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
 * the task switcher button. Press and hold an app for its menu (unpin, pin, side by side, app
 * info, close); hold a pinned app and drag it sideways to move it along the bar.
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
    actions: TaskbarAppActions = TaskbarAppActions(),
    /** Shows Metro's full home screen; null hides the home button. */
    onHome: (() -> Unit)? = null,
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
                if (onHome != null) {
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size((style.iconSize + 10).dp)
                            .clickable(onClick = onHome)
                            .semantics { contentDescription = "Home" },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.Home, null, tint = palette.foreground,
                            modifier = Modifier.size((style.iconSize * 0.8f).dp),
                        )
                    }
                }
                pinned.forEachIndexed { i, app ->
                    TaskbarApp(app, app.packageName == foregroundPackage, style.iconSize, onApp, onAppSideBySide, actions, pinnedIndex = i, pinnedCount = pinned.size, running = recent.any { it.packageName == app.packageName })
                }
                val extra = if (style.showRecents) {
                    recent.filter { r -> pinned.none { it.packageName == r.packageName } }.take(style.recentCount)
                } else emptyList()
                if (pinned.isNotEmpty() && extra.isNotEmpty()) {
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height((style.iconSize * 0.7f).dp).background(palette.subtle))
                }
                extra.forEach { app -> TaskbarApp(app, app.packageName == foregroundPackage, style.iconSize, onApp, onAppSideBySide, actions, running = true) }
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

/** What a taskbar icon's long-press menu and drag can do. */
data class TaskbarAppActions(
    val onPin: (AppEntry) -> Unit = {},
    val onUnpin: (AppEntry) -> Unit = {},
    /** Moves the pinned app at one index to another. */
    val onMove: (Int, Int) -> Unit = { _, _ -> },
    val onAppInfo: (AppEntry) -> Unit = {},
    val onClose: (AppEntry) -> Unit = {},
    /**
     * Shows an icon's menu outside the bar's own window, which is too short to hold one. Gets the
     * menu's entries and the icon's centre, in px from the bar's left edge. Null uses an in-place menu.
     */
    val onShowMenu: ((List<Pair<String, () -> Unit>>, Float) -> Unit)? = null,
)

/**
 * One app on the bar. Tap opens it. Press and hold, then let go, for its menu; press and hold
 * a pinned app, then drag, to move it along the bar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskbarApp(
    app: AppEntry,
    active: Boolean,
    iconSize: Int,
    onApp: (AppEntry) -> Unit,
    onAppSideBySide: (AppEntry) -> Unit,
    actions: TaskbarAppActions,
    pinnedIndex: Int = -1,
    pinnedCount: Int = 0,
    /** Open in the background (among recent apps), so it can be closed from the menu. */
    running: Boolean = false,
) {
    val palette = LocalMetro.current
    val density = LocalDensity.current
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = dev.metro.launcher.ui.motion.rememberHaptics()
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val slotPx = with(density) { (iconSize + 16).dp.toPx() }
    val pinned = pinnedIndex >= 0
    var centreX by remember { mutableFloatStateOf(0f) }
    fun menuEntries(): List<Pair<String, () -> Unit>> = buildList {
        if (pinned) add("unpin from taskbar" to { actions.onUnpin(app) })
        else add("pin to taskbar" to { actions.onPin(app) })
        if (pinned && pinnedIndex > 0) add("move left" to { actions.onMove(pinnedIndex, pinnedIndex - 1) })
        if (pinned && pinnedIndex < pinnedCount - 1) add("move right" to { actions.onMove(pinnedIndex, pinnedIndex + 1) })
        add("open side by side" to { onAppSideBySide(app) })
        add("app info" to { actions.onAppInfo(app) })
        if (active || running) add("close app" to { actions.onClose(app) })
    }
    Box(
        Modifier
            .padding(horizontal = 3.dp)
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                translationX = dragX
                if (dragging) {
                    scaleX = 1.12f
                    scaleY = 1.12f
                }
            }
            .size((iconSize + 10).dp)
            .onGloballyPositioned { centreX = it.positionInWindow().x + it.size.width / 2f }
            .pointerInput(app.key, pinnedIndex, pinnedCount) {
                // One gesture for all three: tap opens, hold then let go opens the menu, hold then
                // drag moves a pinned app along the bar.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    val upBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                            if (!c.pressed) return@withTimeoutOrNull true
                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                moved = true
                                return@withTimeoutOrNull false
                            }
                        }
                        @Suppress("UNREACHABLE_CODE") false
                    }
                    when {
                        upBeforeHold == true -> onApp(app)
                        moved -> Unit
                        else -> {
                            // Held: lift the icon.
                            dragging = true
                            haptics.press()
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                if (pinned) {
                                    val min = -pinnedIndex * slotPx
                                    val max = (pinnedCount - 1 - pinnedIndex) * slotPx
                                    val before = (dragX / slotPx).roundToInt()
                                    // The icon itself moves with dragX, so add it back to get the finger's real travel.
                                    dragX = (c.position.x + dragX - down.position.x).coerceIn(min, max)
                                    if ((dragX / slotPx).roundToInt() != before) haptics.tick()
                                }
                            }
                            val steps = (dragX / slotPx).roundToInt()
                            when {
                                pinned && steps != 0 -> actions.onMove(pinnedIndex, pinnedIndex + steps)
                                // Held and let go without moving: show the menu.
                                abs(dragX) < slotPx / 4 -> {
                                    val entries = menuEntries()
                                    val show = actions.onShowMenu
                                    if (show != null) show(entries, centreX) else menuOpen = true
                                }
                            }
                            dragX = 0f
                            dragging = false
                        }
                    }
                }
            }
            .semantics { contentDescription = app.label },
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(app, (iconSize * 0.8f).dp)
        // Unread count from the app's notifications, in the corner like Windows' taskbar badges.
        val unread = dev.metro.launcher.data.LiveTileHub.data.collectAsState().value[app.packageName]?.count ?: 0
        if (unread > 0) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .background(palette.accent)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (unread > 99) "99+" else unread.toString(),
                    color = Color.White,
                    style = MetroType.body.copy(fontSize = 10.sp, lineHeight = 12.sp),
                )
            }
        }
        if (active) {
            Box(
                Modifier.align(Alignment.BottomCenter).width(18.dp).height(3.dp)
                    .background(if (palette.foreground == Color.White) Color.White else palette.accent),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            menuEntries().forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label, style = MetroType.body.copy(fontSize = 17.sp)) },
                    onClick = {
                        menuOpen = false
                        action()
                    },
                )
            }
        }
    }
}
