package dev.metro.launcher.ui.setup

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.metro.launcher.model.PermissionState
import dev.metro.launcher.ui.settings.PermissionTarget
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroType

/**
 * The first-run walk-through: one page per thing Metro needs from Android, each saying what it's
 * for, with a button that opens the right screen and a tick once it's done. Every step can be
 * skipped, and the whole thing can be run again from settings.
 */
@Composable
fun FirstRunSetup(
    permissions: PermissionState,
    onOpen: (PermissionTarget) -> Unit,
    onDone: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val palette = LocalMetro.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pages = setupPages(permissions)
    val last = pages.lastIndex
    BackHandler(enabled = page > 0) { page-- }

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .clickable(enabled = false) {} // nothing behind the setup can be pressed
            .padding(contentPadding),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("METRO SETUP", style = MetroType.tileTitle, color = palette.foreground, modifier = Modifier.weight(1f))
                Text("${page + 1} of ${pages.size}", style = MetroType.caption, color = palette.subtle)
            }
            AnimatedContent(
                targetState = page.coerceIn(0, last),
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(260)) { w -> if (forward) w / 3 else -w / 3 } + fadeIn(tween(260)))
                        .togetherWith(slideOutHorizontally(tween(200)) { w -> if (forward) -w / 3 else w / 3 } + fadeOut(tween(160)))
                },
                label = "setupPage",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { i ->
                SetupPageView(pages[i], onOpen)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (page < last) {
                    Text(
                        "skip setup",
                        style = MetroType.body,
                        color = palette.subtle,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onDone).padding(vertical = 10.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (page > 0) SetupButton("back", filled = false) { page-- }
                SetupButton(
                    when {
                        page == last -> "done"
                        pages[page].done == false -> "not now"
                        else -> "next"
                    },
                    filled = true,
                ) { if (page == last) onDone() else page++ }
            }
        }
    }
}

/** One step. [done] is null for pages that aren't a permission (welcome, extras, finished). */
internal data class SetupPage(
    val title: String,
    val body: String,
    val done: Boolean? = null,
    val actions: List<Pair<String, PermissionTarget>> = emptyList(),
    val help: String? = null,
    val extras: List<Triple<String, Boolean, PermissionTarget>> = emptyList(),
)

internal fun setupPages(p: PermissionState): List<SetupPage> {
    // Android 13 and later hold back accessibility and notification access from apps installed
    // outside a store, until they're allowed from the app's info screen.
    val restricted = if (Build.VERSION.SDK_INT >= 33) {
        "If Android says \"restricted setting\": come back here, tap \"open app info\", then ⋮ at the top right " +
            "and \"Allow restricted settings\". Then try again. The option only shows up after Android has blocked it once."
    } else null
    return listOf(
        SetupPage(
            "welcome",
            "Metro needs a few things from Android before tiles can come alive and the taskbar can work. " +
                "Each step says what it's for. You can skip any of them and come back later from settings → permissions.",
        ),
        SetupPage(
            "home app",
            "Make Metro your home app, so the home button and the swipe home bring you back to your tiles.",
            done = p.isDefaultHome,
            actions = listOf("make Metro the home app" to PermissionTarget.DefaultHome),
        ),
        SetupPage(
            "live tiles",
            "Notification access lets tiles show counts, messages and what's playing. Metro only reads notifications to " +
                "show them on tiles, and nothing leaves your phone.",
            done = p.notificationAccess,
            actions = listOf("open notification access" to PermissionTarget.Notifications) +
                if (restricted != null) listOf("open app info" to PermissionTarget.RestrictedSettings) else emptyList(),
            help = restricted,
        ),
        SetupPage(
            "taskbar",
            "Android lost its taskbar and recents when Metro became home. Metro's accessibility service brings them back: " +
                "the taskbar on big screens, and swiping up from the bottom for the task switcher. It only watches which app " +
                "is in front, and doesn't read the screen.",
            done = p.accessibility,
            actions = listOf("open accessibility" to PermissionTarget.Accessibility) +
                if (restricted != null) listOf("open app info" to PermissionTarget.RestrictedSettings) else emptyList(),
            help = (if (restricted != null) "$restricted\n\n" else "") +
                "In accessibility, look under \"Downloaded apps\" or \"Installed apps\" for Metro.",
        ),
        SetupPage(
            "recent apps",
            "Usage access fills the task switcher with the apps you used before Metro was running, and keeps it right " +
                "after a restart.",
            done = p.usageAccess,
            actions = listOf("open usage access" to PermissionTarget.UsageAccess),
        ),
        SetupPage(
            "extras",
            "Optional, for the richer live tiles. Each one only matters if you pin that tile.",
            extras = listOf(
                Triple("calendar: your next event", p.calendar, PermissionTarget.Calendar),
                Triple("people: contact photos", p.contacts, PermissionTarget.Contacts),
                Triple("weather: rough location", p.location, PermissionTarget.Location),
                Triple("photos: your latest pictures", p.photos, PermissionTarget.Photos),
            ),
        ),
        SetupPage(
            "all set",
            "Press and hold a tile to move, resize or unpin it. Drop one tile on another to make a folder. " +
                "Swipe left for all your apps, and pull down for search.",
        ),
    )
}

@Composable
private fun SetupPageView(page: SetupPage, onOpen: (PermissionTarget) -> Unit) {
    val palette = LocalMetro.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp).widthIn(max = 640.dp),
    ) {
        Text(page.title, style = MetroType.pivot, color = palette.foreground, maxLines = 1)
        Spacer(Modifier.height(12.dp))
        Text(page.body, style = MetroType.item.copy(fontSize = MetroType.item.fontSize * 0.86f), color = palette.foreground)
        page.done?.let { done ->
            Spacer(Modifier.height(18.dp))
            Status(done)
        }
        if (page.actions.isNotEmpty() && page.done != true) {
            Spacer(Modifier.height(18.dp))
            page.actions.forEachIndexed { i, (label, target) ->
                SetupButton(label, filled = i == 0, modifier = Modifier.padding(bottom = 10.dp)) { onOpen(target) }
            }
        }
        page.help?.takeIf { page.done != true }?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MetroType.body, color = palette.subtle)
        }
        page.extras.forEach { (label, granted, target) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .clickable(enabled = !granted, role = Role.Button) { onOpen(target) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MetroType.item, color = palette.foreground, modifier = Modifier.weight(1f))
                if (granted) Tick() else Text("allow", style = MetroType.body, color = palette.accent)
            }
        }
    }
}

@Composable
private fun Status(done: Boolean) {
    val palette = LocalMetro.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (done) Tick()
        Text(
            if (done) "  done" else "not set up yet",
            style = MetroType.body,
            color = if (done) palette.accent else palette.subtle,
        )
    }
}

@Composable
private fun Tick() {
    val palette = LocalMetro.current
    Box(Modifier.size(26.dp).background(palette.accent), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Check, contentDescription = "done", tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/** Metro's square-cornered button: filled in the accent, or a white outline. */
@Composable
private fun SetupButton(label: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalMetro.current
    Box(
        modifier
            .then(if (filled) Modifier.background(palette.accent) else Modifier.border(2.dp, palette.foreground))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(label, style = MetroType.body, color = if (filled) Color.White else palette.foreground)
    }
}
