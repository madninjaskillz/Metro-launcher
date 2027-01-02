package dev.metro.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.model.PermissionState
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroAccents
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.tiles.Chip
import kotlin.math.roundToInt

enum class PermissionTarget { Notifications, Accessibility, UsageAccess, DefaultHome, RestrictedSettings, Photos, Calendar, Contacts, Location }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPane(
    settings: LauncherSettings,
    permissions: PermissionState,
    onChange: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onOpenPermission: (PermissionTarget) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    hiddenApps: List<AppEntry> = emptyList(),
    onUnhide: (String) -> Unit = {},
    onImport: () -> Unit = {},
    onWallpaper: (WallpaperSource) -> Unit = {},
    initialTab: Int = 0,
    onBackup: () -> Unit = {},
    onAddWidget: () -> Unit = {},
    onRestore: () -> Unit = {},
) {
    val palette = LocalMetro.current
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val tabs = listOf("look", "start", "apps", "taskbar", "system")
    val homeBarPx by dev.metro.launcher.service.TaskbarService.homeBarPx.collectAsState()
    val homeBarDp = with(androidx.compose.ui.platform.LocalDensity.current) { homeBarPx.toDp() }
    Box(
        modifier.fillMaxSize().background(palette.background).systemBarsPadding()
            .padding(bottom = homeBarDp),
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("METRO SETTINGS", style = MetroType.body, color = palette.foreground, modifier = Modifier.weight(1f))
                Text(
                    "done", style = MetroType.body, color = palette.accent,
                    modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            // Pivot headers, as on the phone this is styled after: the current one bright, the rest dim.
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                tabs.forEachIndexed { i, name ->
                    Text(
                        name,
                        style = MetroType.pivot.copy(fontSize = 40.sp),
                        color = if (i == tab) palette.foreground else palette.subtle.copy(alpha = 0.6f),
                        modifier = Modifier.clickable { tab = i },
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(key(tab) { rememberScrollState() })
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            ) {
                when (tab) {
                    0 -> {
            Section("colours")
            Toggle("accent from wallpaper", settings.accentFromWallpaper) { v -> onChange { it.copy(accentFromWallpaper = v, customAccent = if (v) null else it.customAccent) } }
            Choice("theme", listOf("dark", "light"), if (settings.lightTheme) 1 else 0) { i -> onChange { it.copy(lightTheme = i == 1) } }
            Label("accent colour")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetroAccents.forEachIndexed { i, (_, color) ->
                    Box(
                        Modifier
                            .size(48.dp)
                            .background(color)
                            .then(if (settings.customAccent == null && i == settings.accentIndex) Modifier.border(3.dp, palette.foreground) else Modifier)
                            .clickable { onChange { it.copy(accentIndex = i, customAccent = null) } },
                    )
                }
            }
            Text(
                if (settings.customAccent != null) "custom" else MetroAccents[settings.accentIndex.coerceIn(0, MetroAccents.lastIndex)].first,
                style = MetroType.body, color = palette.accent,
            )
            Label("custom colour (hue)")
            val hue = settings.customAccent?.let { hueOf(Color(it.toInt())) } ?: 200f
            Slider(
                value = hue,
                onValueChange = { h -> onChange { it.copy(customAccent = Color.hsv(h, 0.85f, 0.88f).toArgb().toLong()) } },
                valueRange = 0f..359f,
                colors = sliderColors(),
            )

            Section("wallpaper")
            Text(
                "Pick a background for behind your tiles. Live wallpapers move behind the tiles and react to taps.",
                style = MetroType.body, color = palette.subtle,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("photo", selected = false, onClick = { onWallpaper(WallpaperSource.Photo) })
                Chip("live wallpaper", selected = false, onClick = { onWallpaper(WallpaperSource.Live) })
                Chip("other wallpapers", selected = false, onClick = { onWallpaper(WallpaperSource.System) })
            }
            Spacer(Modifier.height(8.dp))
            Toggle("show wallpaper behind tiles", settings.showWallpaper) { v -> onChange { it.copy(showWallpaper = v) } }
            if (settings.showWallpaper) {
                SliderRow("dim wallpaper", "${(settings.wallpaperDim * 100).roundToInt()}%", settings.wallpaperDim, 0f..0.8f) { v ->
                    onChange { it.copy(wallpaperDim = v) }
                }
            }

                    }
                    1 -> {
            Section("layout")
            Choice("columns on a phone", listOf("4", "6", "8"), listOf(4, 6, 8).indexOf(settings.phoneColumns).coerceAtLeast(0)) { i ->
                onChange { it.copy(phoneColumns = listOf(4, 6, 8)[i]) }
            }
            Toggle("cover screen keeps the unfolded layout, just smaller", settings.coverMirrorsInner) { v ->
                onChange { it.copy(coverMirrorsInner = v) }
            }
            Choice("tile size on big screens", listOf("small", "normal", "large"), settings.bigScreenTileScale) { i ->
                onChange { it.copy(bigScreenTileScale = i) }
            }
            SliderRow("space between tiles", "${settings.tileGapDp} dp", settings.tileGapDp.toFloat(), 0f..16f, steps = 15) { v ->
                onChange { it.copy(tileGapDp = v.roundToInt()) }
            }
            SliderRow("side margins", "${settings.startMarginDp} dp", settings.startMarginDp.toFloat(), 0f..32f, steps = 7) { v ->
                onChange { it.copy(startMarginDp = v.roundToInt()) }
            }
            Section("style")
            SliderRow("rounded corners", "${settings.tileCornerDp} dp", settings.tileCornerDp.toFloat(), 0f..24f, steps = 11) { v ->
                onChange { it.copy(tileCornerDp = v.roundToInt()) }
            }
            if (!settings.tileGlass) {
                SliderRow("tile opacity", "${(settings.tileOpacity * 100).roundToInt()}%", settings.tileOpacity, 0.2f..1f) { v ->
                    onChange { it.copy(tileOpacity = v) }
                }
            }
            Toggle("glass tiles", settings.tileGlass) { v -> onChange { it.copy(tileGlass = v) } }
            if (settings.tileGlass) {
                Choice("glass", listOf("frosted", "liquid"), settings.glassStyle.coerceIn(0, 1)) { i -> onChange { it.copy(glassStyle = i) } }
                SliderRow("glass tint", "${(settings.glassTint * 100).roundToInt()}%", settings.glassTint, 0.05f..0.9f) { v ->
                    onChange { it.copy(glassTint = v) }
                }
                SliderRow("frost", "${(settings.glassFrost * 100).roundToInt()}%", settings.glassFrost, 0f..1f) { v ->
                    onChange { it.copy(glassFrost = v) }
                }
                Caption(
                    "Frost needs a wallpaper photo picked under look → wallpaper, since Android doesn't let apps read the " +
                        "wallpaper. Live wallpapers show through glass tinted but not frosted.",
                )
            }
            Choice("tile colours", listOf("accent", "from app icons"), if (settings.tileColorsFromIcons) 1 else 0) { i ->
                onChange { it.copy(tileColorsFromIcons = i == 1) }
            }
            val packs by dev.metro.launcher.data.IconPacks.installed.collectAsState()
            Label("icon pack")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("apps' own", selected = settings.iconPack == null, onClick = { onChange { it.copy(iconPack = null) } })
                packs.forEach { pack ->
                    Chip(pack.label, selected = settings.iconPack == pack.packageName, onClick = { onChange { it.copy(iconPack = pack.packageName) } })
                }
            }
            Caption(
                if (packs.isEmpty()) "Install an icon pack from the Play Store (search for Metro or Windows Phone style packs) and it will show up here."
                else "Apps the pack doesn't cover keep their own icons.",
            )
            SliderRow("icon size on tiles", "${(settings.tileIconScale * 100).roundToInt()}%", settings.tileIconScale, 0.6f..1.5f) { v ->
                onChange { it.copy(tileIconScale = v) }
            }
            Toggle("glow that moves as you tilt the phone", settings.tiltGlow) { v -> onChange { it.copy(tiltGlow = v) } }
            Toggle("wallpaper parallax when you tilt", settings.parallax) { v -> onChange { it.copy(parallax = v) } }
            Toggle("show names on tiles", settings.showTileLabels) { v -> onChange { it.copy(showTileLabels = v) } }
            Toggle("Windows-style icons for everyday apps", settings.fluentIcons) { v -> onChange { it.copy(fluentIcons = v) } }
            Caption("Phone, messages, mail, camera, photos and other everyday apps get Fluent glyphs. Branded apps keep their own icons. An icon pack still wins.")
            Toggle("use apps' own colourful icons", settings.coloredIcons) { v -> onChange { it.copy(coloredIcons = v) } }
            Caption("To change one tile's colour, name or size, press and hold it, then tap the pencil.")

            Section("opening apps")
            Choice(
                "animation",
                listOf("turnstile", "grow from tile", "shrink to start", "system"),
                settings.launchAnimation,
            ) { i -> onChange { it.copy(launchAnimation = i) } }
            Caption("Turnstile: the tiles swing away, the one you tapped last, like the phone this is modelled on.")

            Section("live tiles")
            Toggle("flip live tiles", settings.liveTiles) { v -> onChange { it.copy(liveTiles = v) } }
            Toggle("photos tile shows the past week's photos", settings.photoTile) { v ->
                onChange { it.copy(photoTile = v) }
                if (v && !permissions.photos) onOpenPermission(PermissionTarget.Photos)
            }
            Toggle("music tiles show what's playing, with play/pause", settings.musicTile) { v -> onChange { it.copy(musicTile = v) } }
            if (settings.musicTile && !permissions.notificationAccess) Caption("Needs notification access (system tab).")
            Toggle("calendar tile shows your next event", settings.calendarTile) { v ->
                onChange { it.copy(calendarTile = v) }
                if (v && !permissions.calendar) onOpenPermission(PermissionTarget.Calendar)
            }
            if (settings.calendarTile && !permissions.calendar) AllowLink("allow calendar access") { onOpenPermission(PermissionTarget.Calendar) }
            Toggle("people tile shows contact photos", settings.peopleTile) { v ->
                onChange { it.copy(peopleTile = v) }
                if (v && !permissions.contacts) onOpenPermission(PermissionTarget.Contacts)
            }
            if (settings.peopleTile && !permissions.contacts) AllowLink("allow contacts access") { onOpenPermission(PermissionTarget.Contacts) }
            Toggle("weather tile shows local weather", settings.weatherTile) { v ->
                onChange { it.copy(weatherTile = v) }
                if (v && !permissions.location) onOpenPermission(PermissionTarget.Location)
            }
            if (settings.weatherTile) {
                if (!permissions.location) AllowLink("allow rough location") { onOpenPermission(PermissionTarget.Location) }
                Choice("temperature", listOf("by region", "°C", "°F"), settings.weatherUnits) { i -> onChange { it.copy(weatherUnits = i) } }
                val weatherStatus by dev.metro.launcher.data.Weather.status.collectAsState()
                Caption(
                    "Pin a weather app, or Metro's own Weather tile from the app list. Forecasts come from Open-Meteo using your rough location." +
                        if (weatherStatus.isNotEmpty()) " $weatherStatus" else "",
                )
            }
            Section("widgets")
            Caption("Put any app's Android widget on start as a tile. You can also press and hold an app in the list and pick \"add widget\".")
            Chip("add a widget", selected = true, onClick = onAddWidget)
            Toggle("keep widgets' own backgrounds", settings.widgetOwnBackground) { v -> onChange { it.copy(widgetOwnBackground = v) } }
            Caption("Off: widgets sit on the tile colour or glass, and on Android 12+ take their colours from your accent.")
            if (settings.liveTiles) {
                Choice("flip speed", listOf("slow", "normal", "fast"), settings.flipSpeed) { i -> onChange { it.copy(flipSpeed = i) } }
            }

                    }
                    2 -> {
            Section("app list")
            SliderRow("dim wallpaper behind the list", "${(settings.appListDim * 100).roundToInt()}%", settings.appListDim, 0f..0.95f) { v ->
                onChange { it.copy(appListDim = v) }
            }
            Toggle("show icons", settings.appListIcons) { v -> onChange { it.copy(appListIcons = v) } }
            SliderRow("text size", "${(settings.appListTextScale * 100).roundToInt()}%", settings.appListTextScale, 0.8f..1.4f) { v ->
                onChange { it.copy(appListTextScale = v) }
            }
            Caption("Tap a letter group to fold it. On a big screen, › hides the whole list; swipe left to slide it back in.")
            if (hiddenApps.isNotEmpty()) {
                Label("hidden apps (tap to show again)")
                hiddenApps.forEach { app ->
                    Text(
                        app.label, style = MetroType.item, color = palette.foreground,
                        modifier = Modifier.fillMaxWidth().clickable { onUnhide(app.key) }.padding(vertical = 6.dp),
                    )
                }
            }

                    }
                    3 -> {
            Section("task switcher")
            Choice(
                "open it by swiping",
                listOf("off", "up, above the bottom", "in from the left", "in from the right"),
                settings.switcherGesture.coerceIn(0, 3),
            ) { i -> onChange { it.copy(switcherGesture = i) } }
            Caption(
                "Android keeps the very bottom edge for home and its own recents, so Metro's switcher " +
                    "uses a slim handle on the side edge, a little below the middle. Swipe in from it. Elsewhere on that " +
                    "edge, back works as usual. Needs the taskbar's accessibility permission. " +
                    "With Shizuku running and allowed, cards show each app's last screen and closing an app really ends it.",
            )

            Section("taskbar")
            Toggle("show the taskbar", settings.taskbarEnabled) { v -> onChange { it.copy(taskbarEnabled = v) } }
            TaskbarServiceStatus()
            if (settings.taskbarEnabled) {
                Toggle("auto-hide", settings.taskbarAutoHide) { v -> onChange { it.copy(taskbarAutoHide = v) } }
                Caption(
                    "Metro's bar floats over apps, because only the system's own taskbar can make apps leave room. " +
                        "Auto-hide folds it into a small start button. Hold start to shrink the bar to just that button.",
                )
                Toggle("hide in full screen games and videos", settings.hideInFullScreen) { v -> onChange { it.copy(hideInFullScreen = v) } }
                Toggle("apps leave room for the bar (uses Shizuku)", settings.reserveTaskbarSpace) { v ->
                    onChange {
                        it.copy(
                            reserveTaskbarSpace = v,
                            taskbarAutoHide = if (v) false else it.taskbarAutoHide,
                        )
                    }
                }
                ShizukuStatus()
                Toggle("also on small screens", settings.taskbarOnPhone) { v -> onChange { it.copy(taskbarOnPhone = v) } }
                Toggle("glass effect", settings.taskbarGlass) { v -> onChange { it.copy(taskbarGlass = v) } }
                if (settings.taskbarGlass) {
                    SliderRow("blur", "${settings.taskbarBlurDp} dp", settings.taskbarBlurDp.toFloat(), 0f..60f, steps = 11) { v ->
                        onChange { it.copy(taskbarBlurDp = v.roundToInt()) }
                    }
                }
                SliderRow("opacity", "${(settings.taskbarOpacity * 100).roundToInt()}%", settings.taskbarOpacity, 0.1f..1f) { v ->
                    onChange { it.copy(taskbarOpacity = v) }
                }
                SliderRow("icon size", "${settings.taskbarIconDp} dp", settings.taskbarIconDp.toFloat(), 28f..48f, steps = 9) { v ->
                    onChange { it.copy(taskbarIconDp = v.roundToInt()) }
                }
                Choice("icons", listOf("centred", "left"), if (settings.taskbarCentered) 0 else 1) { i -> onChange { it.copy(taskbarCentered = i == 0) } }
                Toggle("home button first on the bar", settings.taskbarHomeButton) { v -> onChange { it.copy(taskbarHomeButton = v) } }
                Toggle("show recent apps", settings.taskbarShowRecents) { v -> onChange { it.copy(taskbarShowRecents = v) } }
                if (settings.taskbarShowRecents) {
                    SliderRow("recent apps shown", "${settings.taskbarRecentCount}", settings.taskbarRecentCount.toFloat(), 1f..8f, steps = 6) { v ->
                        onChange { it.copy(taskbarRecentCount = v.roundToInt()) }
                    }
                }
                Caption("Taskbar blur needs Android 12 or later, and battery saver turns it off.")

                Section("pinned apps")
                Caption("The order here is the order on the bar. You can also press and hold an icon on the bar.")
                TaskbarPinsEditor()
            }

                    }
                    else -> {
            Section("permissions")
            Text(
                "run the setup again",
                style = MetroType.body,
                color = palette.accent,
                modifier = Modifier.clickable { onChange { it.copy(onboarded = false) } }.padding(vertical = 6.dp),
            )
            PermissionRow("default home app", "Makes the home button open Metro.", permissions.isDefaultHome) {
                onOpenPermission(PermissionTarget.DefaultHome)
            }
            PermissionRow("live tiles", "Notification access, so tiles can show counts and messages.", permissions.notificationAccess) {
                onOpenPermission(PermissionTarget.Notifications)
            }
            PermissionRow(
                "taskbar and task switcher",
                "Accessibility access, so the taskbar can sit over other apps and see which app is open.",
                permissions.accessibility,
            ) { onOpenPermission(PermissionTarget.Accessibility) }
            if (!permissions.accessibility || !permissions.notificationAccess) {
                Text(
                    "If Android says a setting is restricted: try to turn it on once, then open app info, " +
                        "tap ⋮ at the top right and choose \"Allow restricted settings\". Then come back and try again.",
                    style = MetroType.caption,
                    color = palette.subtle,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    "open app info",
                    style = MetroType.body,
                    color = palette.accent,
                    modifier = Modifier.clickable { onOpenPermission(PermissionTarget.RestrictedSettings) }.padding(vertical = 6.dp),
                )
            }
            PermissionRow("photos tile", "Photo access, so your gallery's tile can show photos from the past week.", permissions.photos) {
                onOpenPermission(PermissionTarget.Photos)
            }
            val photoStatus by dev.metro.launcher.data.RecentPhotos.status.collectAsState()
            if (photoStatus.isNotEmpty()) Caption(photoStatus)
            PermissionRow("recent app history", "Usage access, so the task switcher knows what you used before it was turned on.", permissions.usageAccess) {
                onOpenPermission(PermissionTarget.UsageAccess)
            }

            Section("backup")
            Caption("Save your tiles, drawers, taskbar and settings to a file, to restore after a reinstall or on a new phone.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("save backup", selected = true, onClick = onBackup)
                Chip("restore backup", selected = false, onClick = onRestore)
            }

            Section("feel")
            Toggle("vibrate lightly on long-press, drags and snaps", settings.haptics) { v -> onChange { it.copy(haptics = v) } }

            Section("import")
            Text(
                "Bring your start screen over from Launcher 10. In Launcher 10, make a backup and save the file " +
                    "somewhere this phone can open it, then pick it here. You'll see what was found before anything changes.",
                style = MetroType.body, color = palette.subtle,
            )
            Spacer(Modifier.height(8.dp))
            Chip("pick a backup file", selected = true, onClick = onImport)

            Section("about")
            Text("Type is Open Sans, under the SIL Open Font License.", style = MetroType.body, color = palette.subtle)
                    }
                }
            }
        }
    }
}

private fun hueOf(c: Color): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    return hsv[0]
}

@Composable
private fun sliderColors() = LocalMetro.current.let {
    SliderDefaults.colors(thumbColor = it.accent, activeTrackColor = it.accent, inactiveTrackColor = it.chrome)
}

@Composable
private fun AllowLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MetroType.body,
        color = LocalMetro.current.accent,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 6.dp),
    )
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MetroType.caption, color = LocalMetro.current.subtle, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun Section(title: String) {
    val palette = LocalMetro.current
    Text(title, style = MetroType.header, color = palette.foreground, modifier = Modifier.padding(top = 24.dp, bottom = 6.dp))
}

@Composable
private fun Label(text: String) {
    Text(text, style = MetroType.body, color = LocalMetro.current.subtle, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) {
    val palette = LocalMetro.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = MetroType.item, color = palette.foreground, modifier = Modifier.weight(1f))
            Text(valueText, style = MetroType.body, color = palette.subtle)
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, steps = steps, colors = sliderColors())
    }
}

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val palette = LocalMetro.current
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MetroType.item, color = palette.foreground)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, o -> Chip(o, selected = i == selected) { onSelect(i) } }
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalMetro.current
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MetroType.item, color = palette.foreground)
            Text(if (value) "On" else "Off", style = MetroType.body, color = palette.subtle)
        }
        Switch(
            checked = value,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = palette.accent,
                checkedThumbColor = Color.White,
                uncheckedTrackColor = palette.background,
                uncheckedThumbColor = palette.foreground,
                uncheckedBorderColor = palette.foreground,
            ),
        )
    }
}

@Composable
private fun PermissionRow(title: String, detail: String, granted: Boolean, onClick: () -> Unit) {
    val palette = LocalMetro.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Text(title, style = MetroType.item, color = palette.foreground)
        Text(if (granted) "on" else "off, tap to turn on", style = MetroType.body, color = if (granted) palette.accent else palette.subtle)
        Text(detail, style = MetroType.caption, color = palette.subtle)
    }
}

/** Where a new background comes from. */
enum class WallpaperSource { Photo, Live, System }

/** Where the Shizuku helper stands, with the next step to take. */
@Composable
private fun ShizukuStatus() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val palette = LocalMetro.current
    val state by dev.metro.launcher.shizuku.ShizukuBridge.state.collectAsState()
    val error by dev.metro.launcher.shizuku.ShizukuBridge.error.collectAsState()
    val detail by dev.metro.launcher.shizuku.ShizukuBridge.detail.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { dev.metro.launcher.shizuku.ShizukuBridge.refresh(context) }
    // Coming back from Shizuku or the store: look again.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        dev.metro.launcher.shizuku.ShizukuBridge.refresh(context)
        Thread { dev.metro.launcher.shizuku.ShizukuBridge.report() }.start()
        onPauseOrDispose {}
    }
    val (text, action) = when (state) {
        ShizukuState.NotInstalled -> "Shizuku isn't installed. It's a free app that lets Metro use shell rights without root." to
            ("get Shizuku" to {
                val market = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${dev.metro.launcher.shizuku.ShizukuBridge.SHIZUKU_PACKAGE}"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(market) }.onFailure {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://shizuku.rikka.app/download/"))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            })
        ShizukuState.NotRunning -> "Shizuku isn't running. Open it and start it with wireless debugging (it needs starting again after each restart)." to
            ("open Shizuku" to {
                context.packageManager.getLaunchIntentForPackage(dev.metro.launcher.shizuku.ShizukuBridge.SHIZUKU_PACKAGE)
                    ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)?.let { context.startActivity(it) }
            })
        ShizukuState.NeedsPermission -> "Shizuku is running. Allow Metro to use it." to ("allow" to { dev.metro.launcher.shizuku.ShizukuBridge.requestPermission() })
        ShizukuState.Starting -> "Starting the helper…" to null
        ShizukuState.Ready -> "Helper running. With \"apps leave room\" on, apps stop above the bar while it shows. " +
            "\"test it\" reserves a big strip for 15 seconds: switch to another app to see it lift (Metro's own screens don't move)." to
            ("test it" to { dev.metro.launcher.shizuku.ShizukuBridge.test((context.resources.displayMetrics.density * 120).toInt()) })
        ShizukuState.Failed -> "Your phone refused: ${error ?: "unknown reason"}. Tell Claude this message." to ("try again" to { dev.metro.launcher.shizuku.ShizukuBridge.refresh(context) })
    }
    Text(text, style = MetroType.caption, color = if (state == ShizukuState.Ready) palette.accent else palette.subtle, modifier = Modifier.padding(top = 2.dp))
    action?.let { (label, run) ->
        Text(label, style = MetroType.body, color = palette.accent, modifier = Modifier.clickable { run() }.padding(vertical = 6.dp))
    }
    if (detail.isNotEmpty()) Text(detail, style = MetroType.caption, color = palette.subtle, modifier = Modifier.padding(top = 2.dp))
    // Switcher extras through the same helper: previews and closing apps properly.
    var switcher by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    fun refreshSwitcher() {
        val v = dev.metro.launcher.shizuku.ShizukuBridge.helperVersion()
        val ver = when (v) {
            -1 -> "helper not running"
            dev.metro.launcher.BuildConfig.VERSION_CODE -> "helper up to date"
            else -> "an older helper is running (build $v), restart Shizuku"
        }
        switcher = "switcher: $ver · ${dev.metro.launcher.shizuku.ShizukuBridge.switcherReport} · " +
            "Metro's own pictures: ${dev.metro.launcher.service.AppPreviews.shots.size} (${dev.metro.launcher.service.AppPreviews.lastReport})"
    }
    androidx.compose.runtime.LaunchedEffect(state) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { refreshSwitcher() } }
    if (state == ShizukuState.Ready) {
        Text(
            "test switcher preview",
            style = MetroType.body,
            color = palette.accent,
            modifier = Modifier.clickable {
                Thread {
                    val pkgs = dev.metro.launcher.data.RecentApps.packages.value.filter { it != context.packageName }.take(8)
                    if (pkgs.isEmpty()) dev.metro.launcher.shizuku.ShizukuBridge.switcherReport = "preview: no recent app to try"
                    else {
                        val errors = mutableListOf<String>()
                        val ok = pkgs.count { p ->
                            (dev.metro.launcher.shizuku.ShizukuBridge.preview(p) != null).also { got ->
                                if (!got) errors += dev.metro.launcher.shizuku.ShizukuBridge.switcherReport.removePrefix("preview: ")
                            }
                        }
                        dev.metro.launcher.shizuku.ShizukuBridge.switcherReport =
                            "Android snapshots: $ok of ${pkgs.size}" + (errors.distinct().takeIf { it.isNotEmpty() }?.let { " (${it.take(3).joinToString("; ")})" } ?: "")
                    }
                    refreshSwitcher()
                }.start()
            }.padding(vertical = 6.dp),
        )
    }
    if (switcher.isNotEmpty()) Text(switcher, style = MetroType.caption, color = palette.subtle, modifier = Modifier.padding(top = 2.dp))
}

private typealias ShizukuState = dev.metro.launcher.shizuku.ShizukuBridge.State

/** Says whether the taskbar service is running, and the last crash if there was one. */
@Composable
private fun TaskbarServiceStatus() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val running by dev.metro.launcher.service.TaskbarService.connected.collectAsState()
    var crash by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        crash = context.getSharedPreferences(dev.metro.launcher.MetroApp.CRASH_PREFS, android.content.Context.MODE_PRIVATE).getString("last", null)
        onPauseOrDispose {}
    }
    Caption(
        (if (running) "taskbar service: running" else "taskbar service: not running. Turn Metro on again under Settings → Accessibility.") +
            (crash?.let { "\nlast crash: $it" } ?: ""),
    )
}
