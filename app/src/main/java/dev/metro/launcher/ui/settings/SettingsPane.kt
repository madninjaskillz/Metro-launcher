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

enum class PermissionTarget { Notifications, Accessibility, UsageAccess, DefaultHome, RestrictedSettings }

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
) {
    val palette = LocalMetro.current
    Box(modifier.fillMaxSize().background(palette.background).systemBarsPadding()) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text("METRO", style = MetroType.body, color = palette.foreground)
            Text("settings", style = MetroType.pivot, color = palette.foreground)

            Section("accent colour")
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

            Section("background")
            Choice("theme", listOf("dark", "light"), if (settings.lightTheme) 1 else 0) { i -> onChange { it.copy(lightTheme = i == 1) } }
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

            Section("tiles")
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
            SliderRow("rounded corners", "${settings.tileCornerDp} dp", settings.tileCornerDp.toFloat(), 0f..24f, steps = 11) { v ->
                onChange { it.copy(tileCornerDp = v.roundToInt()) }
            }
            SliderRow("tile opacity", "${(settings.tileOpacity * 100).roundToInt()}%", settings.tileOpacity, 0.2f..1f) { v ->
                onChange { it.copy(tileOpacity = v) }
            }
            SliderRow("side margins", "${settings.startMarginDp} dp", settings.startMarginDp.toFloat(), 0f..32f, steps = 7) { v ->
                onChange { it.copy(startMarginDp = v.roundToInt()) }
            }
            Toggle("show names on tiles", settings.showTileLabels) { v -> onChange { it.copy(showTileLabels = v) } }
            Toggle("use apps' own colourful icons", settings.coloredIcons) { v -> onChange { it.copy(coloredIcons = v) } }
            Text(
                "To change one tile's colour, name or size, press and hold it, then tap the pencil.",
                style = MetroType.caption, color = palette.subtle,
            )

            Section("live tiles")
            Toggle("flip live tiles", settings.liveTiles) { v -> onChange { it.copy(liveTiles = v) } }
            if (settings.liveTiles) {
                Choice("flip speed", listOf("slow", "normal", "fast"), settings.flipSpeed) { i -> onChange { it.copy(flipSpeed = i) } }
            }

            Section("app list")
            Toggle("show icons", settings.appListIcons) { v -> onChange { it.copy(appListIcons = v) } }
            SliderRow("text size", "${(settings.appListTextScale * 100).roundToInt()}%", settings.appListTextScale, 0.8f..1.4f) { v ->
                onChange { it.copy(appListTextScale = v) }
            }
            Text(
                "Tap a letter group to fold it away, or use the arrow at the top to fold them all. " +
                    "On a big screen, the › arrow hides the whole list.",
                style = MetroType.caption, color = palette.subtle,
            )
            if (hiddenApps.isNotEmpty()) {
                Label("hidden apps (tap to show again)")
                hiddenApps.forEach { app ->
                    Text(
                        app.label, style = MetroType.item, color = palette.foreground,
                        modifier = Modifier.fillMaxWidth().clickable { onUnhide(app.key) }.padding(vertical = 6.dp),
                    )
                }
            }

            Section("taskbar")
            Toggle("show the taskbar", settings.taskbarEnabled) { v -> onChange { it.copy(taskbarEnabled = v) } }
            if (settings.taskbarEnabled) {
                Toggle("auto-hide", settings.taskbarAutoHide) { v -> onChange { it.copy(taskbarAutoHide = v) } }
                Text(
                    "Android only lets the system's own taskbar shrink apps to make room, so Metro's bar floats on top. " +
                        "With auto-hide it folds into a small start button in the bottom-left corner: tap it to bring the " +
                        "bar out, and it folds away again when you open an app, tap elsewhere or leave it for 5 seconds.",
                    style = MetroType.caption, color = palette.subtle,
                )
                Text(
                    "Hold the start button to shrink the bar to just the start button; hold it again to bring the bar back. " +
                        "The bar fades to 20% while you use the app underneath, and a tap brings it back without pressing anything.",
                    style = MetroType.caption, color = palette.subtle,
                )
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
                Toggle("show recent apps", settings.taskbarShowRecents) { v -> onChange { it.copy(taskbarShowRecents = v) } }
                if (settings.taskbarShowRecents) {
                    SliderRow("recent apps shown", "${settings.taskbarRecentCount}", settings.taskbarRecentCount.toFloat(), 1f..8f, steps = 6) { v ->
                        onChange { it.copy(taskbarRecentCount = v.roundToInt()) }
                    }
                }
                Text(
                    "Real blur needs Android 12 or later with window blur turned on; battery saver turns it off. " +
                        "Without it the taskbar is a frosted tint.",
                    style = MetroType.caption, color = palette.subtle,
                )
            }

            Section("import")
            Text(
                "Bring your start screen over from Launcher 10. In Launcher 10, make a backup and save the file " +
                    "somewhere this phone can open it, then pick it here. You'll see what was found before anything changes.",
                style = MetroType.body, color = palette.subtle,
            )
            Spacer(Modifier.height(8.dp))
            Chip("pick a backup file", selected = true, onClick = onImport)

            Section("permissions")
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
            PermissionRow("recent app history", "Usage access, so the task switcher knows what you used before it was turned on.", permissions.usageAccess) {
                onOpenPermission(PermissionTarget.UsageAccess)
            }

            Section("about")
            Text("Type is Open Sans, under the SIL Open Font License.", style = MetroType.body, color = palette.subtle)
            Spacer(Modifier.height(20.dp))
            Chip("done", selected = false, onClick = onClose)
            Spacer(Modifier.height(24.dp))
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
