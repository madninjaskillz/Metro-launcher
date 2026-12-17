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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.metro.launcher.model.LauncherSettings
import dev.metro.launcher.model.PermissionState
import dev.metro.launcher.ui.theme.LocalMetro
import dev.metro.launcher.ui.theme.MetroAccents
import dev.metro.launcher.ui.theme.MetroType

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
            Spacer(Modifier.height(12.dp))

            Section("accent colour")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetroAccents.forEachIndexed { i, (_, color) ->
                    Box(
                        Modifier
                            .size(52.dp)
                            .background(color)
                            .then(if (i == settings.accentIndex) Modifier.border(3.dp, palette.foreground) else Modifier)
                            .clickable { onChange { it.copy(accentIndex = i) } },
                    )
                }
            }
            Text(MetroAccents[settings.accentIndex.coerceIn(0, MetroAccents.lastIndex)].first, style = MetroType.body, color = palette.accent)

            Section("start screen")
            Toggle("light background", settings.lightTheme) { v -> onChange { it.copy(lightTheme = v) } }
            Toggle("show wallpaper behind tiles", settings.showWallpaper) { v -> onChange { it.copy(showWallpaper = v) } }
            Toggle("show more tiles", settings.denseTiles) { v -> onChange { it.copy(denseTiles = v) } }
            Toggle("taskbar on large screens", settings.taskbarEnabled) { v -> onChange { it.copy(taskbarEnabled = v) } }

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
            Text(
                "done",
                style = MetroType.item,
                color = palette.foreground,
                modifier = Modifier.border(2.dp, palette.foreground).clickable(onClick = onClose).padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    val palette = LocalMetro.current
    Text(title, style = MetroType.header, color = palette.foreground, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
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
