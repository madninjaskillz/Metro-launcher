package dev.metro.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.metro.launcher.model.AppEntry
import dev.metro.launcher.model.Hinge
import dev.metro.launcher.model.LiveItem
import dev.metro.launcher.model.LiveTileData
import dev.metro.launcher.model.PermissionState
import dev.metro.launcher.model.TileModel
import dev.metro.launcher.model.TileSize
import dev.metro.launcher.ui.LauncherScreen
import dev.metro.launcher.ui.LauncherScrollState
import dev.metro.launcher.ui.LauncherUi
import dev.metro.launcher.ui.LauncherCallbacks
import dev.metro.launcher.ui.apps.AppList
import dev.metro.launcher.ui.apps.AppListActions
import dev.metro.launcher.ui.system.TaskSwitcher
import dev.metro.launcher.ui.system.Taskbar
import dev.metro.launcher.ui.system.TaskbarStyle
import dev.metro.launcher.ui.system.StartMenu
import androidx.compose.foundation.layout.size
import dev.metro.launcher.ui.ImportPreview
import dev.metro.launcher.model.PinnedTile
import androidx.compose.ui.graphics.Brush
import dev.metro.launcher.ui.theme.MetroTheme
import dev.metro.launcher.ui.theme.MetroType
import dev.metro.launcher.ui.theme.accentAt
import dev.metro.launcher.ui.tiles.LocalPreviewBackFaces
import dev.metro.launcher.ui.tiles.LocalTileAnimations
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.graphics.asImageBitmap
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun app(name: String, icon: ImageVector, color: Color? = null) =
    AppEntry(key = "demo.$name/.Main", packageName = "demo.$name", label = name, vector = icon, tileColor = color)

private val people = app("People", Icons.Filled.Person)
private val phone = app("Phone", Icons.Filled.Phone)
private val messaging = app("Messaging", Icons.Filled.Email)
private val mail = app("Outlook Mail", Icons.Filled.MailOutline, Color(0xFF0050EF))
private val calendar = app("Calendar", Icons.Filled.DateRange)
private val photos = app("Photos", Icons.Filled.Face)
private val music = app("Music", Icons.Filled.PlayArrow, Color(0xFFFA6800))
private val maps = app("Maps", Icons.Filled.LocationOn, Color(0xFF008A00))
private val store = app("Store", Icons.Filled.ShoppingCart)
private val weather = app("Weather", Icons.Filled.Star, Color(0xFF00ABA9))
private val settingsApp = app("Settings", Icons.Filled.Settings)
private val social = app("Social", Icons.Filled.ThumbUp, Color(0xFF6A00FF))
private val wallet = app("Wallet", Icons.Filled.Lock)
private val health = app("Health", Icons.Filled.Favorite, Color(0xFFD80073))
private val browser = app("Browser", Icons.Filled.Search)
private val news = app("News", Icons.Filled.Info, Color(0xFFA20025))
private val alarms = app("Alarms", Icons.Filled.Notifications)
private val home = app("Smart Home", Icons.Filled.Home)
private val tools = app("Tools", Icons.Filled.Build)
private val share = app("Files", Icons.Filled.Share)
private val accounts = app("Accounts", Icons.Filled.AccountCircle)
private val calls = app("Voicemail", Icons.Filled.Call)

private val allApps = listOf(
    accounts, alarms, browser, calendar, share, health, maps, messaging, music, news, mail, people, phone, photos,
    settingsApp, home, social, store, tools, calls, wallet, weather,
).sortedBy { it.label.lowercase() }

private val now = 1_700_000_000_000L
private val tiles = listOf(
    TileModel(people.key, people, TileSize.Wide, null),
    TileModel(phone.key, phone, TileSize.Medium, LiveTileData(2, listOf(LiveItem("Missed call", "Sam Rivera, 2 minutes ago", now)))),
    TileModel(messaging.key, messaging, TileSize.Medium, LiveTileData(3, listOf(LiveItem("Alex", "Are we still on for dinner at 7? I booked the table by the window.", now)))),
    TileModel(mail.key, mail, TileSize.Wide, LiveTileData(12, listOf(LiveItem("Flight confirmation", "Your booking LHR to SFO on 4 January is confirmed. Check in opens 24 hours before departure.", now)))),
    TileModel(calendar.key, calendar, TileSize.Wide, LiveTileData(0, listOf(LiveItem("Team stand-up", "10:00 to 10:15, Room 4", now)))),
    TileModel(music.key, music, TileSize.Small, null),
    TileModel(maps.key, maps, TileSize.Small, null),
    TileModel(store.key, store, TileSize.Small, LiveTileData(5, emptyList())),
    TileModel(settingsApp.key, settingsApp, TileSize.Small, null),
    TileModel(photos.key, photos, TileSize.Medium, null),
    TileModel(weather.key, weather, TileSize.Medium, LiveTileData(0, listOf(LiveItem("London 7°", "Light rain, high 9° low 4°", now)))),
    TileModel(social.key, social, TileSize.Small, LiveTileData(9, emptyList())),
    TileModel(wallet.key, wallet, TileSize.Small, null),
    TileModel(health.key, health, TileSize.Small, null),
    TileModel(news.key, news, TileSize.Small, null),
    TileModel(browser.key, browser, TileSize.Wide, null),
    TileModel(home.key, home, TileSize.Tall, null),
    TileModel(tools.key, tools, TileSize.of(2, 1), null),
    TileModel(share.key, share, TileSize.of(2, 1), null),
    TileModel(accounts.key, accounts, TileSize.Large, LiveTileData(1, listOf(LiveItem("Security check-up", "Two new sign-ins this week. Review your devices and turn on two-step verification for the accounts that don't have it yet.", now)))),
)

private val flipped = setOf(messaging.key, mail.key, calendar.key, weather.key, accounts.key)

private val baseUi = LauncherUi(
    tiles = tiles,
    apps = allApps,
    permissions = PermissionState(notificationAccess = true, accessibility = true, usageAccess = true, isDefaultHome = true),
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String) = compose.onRoot().captureRoboImage("../screenshots/$name.png")

    @Composable
    private fun Launcher(ui: LauncherUi = baseUi, page: Int = 0, hinge: Hinge? = null, accent: Int = 4) {
        CompositionLocalProvider(LocalTileAnimations provides false, LocalPreviewBackFaces provides flipped) {
            MetroTheme(ui.settings.copy(accentIndex = accent)) {
                LauncherScreen(
                    ui = ui,
                    callbacks = LauncherCallbacks(),
                    state = LauncherScrollState(rememberPagerState(initialPage = page) { 2 }, rememberScrollState(), rememberLazyListState()),
                    hinge = hinge,
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun phoneStart() {
        compose.setContent { Launcher() }
        shot("01_phone_start")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun phoneApps() {
        compose.setContent { Launcher(page = 1) }
        shot("02_phone_app_list")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun phoneJumpList() {
        compose.setContent {
            MetroTheme(accentAt(4)) {
                AppList(allApps, rememberLazyListState(), "", {}, AppListActions(), Modifier.fillMaxSize().background(Color.Black), initialJumpOpen = true)
            }
        }
        shot("03_phone_letter_jump")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun phoneEditMode() {
        compose.setContent { Launcher(ui = baseUi.copy(editingKey = messaging.key), accent = 9) }
        shot("04_phone_edit_mode")
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    fun phoneLandscape() {
        compose.setContent { Launcher() }
        shot("05_phone_landscape")
    }

    @Test
    @Config(qualifiers = "w851dp-h720dp-xhdpi")
    fun unfolded() {
        compose.setContent { Launcher(hinge = Hinge(vertical = true, separating = false, startDp = 425f, endDp = 425f)) }
        shot("06_unfolded_two_pane")
    }

    @Test
    @Config(qualifiers = "w720dp-h851dp-xhdpi")
    fun unfoldedPortrait() {
        compose.setContent { Launcher(accent = 0) }
        shot("07_unfolded_rotated")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun taskbarOverApp() {
        compose.setContent {
            MetroTheme(accentAt(4)) {
                Box(Modifier.fillMaxSize().background(Color(0xFFF2F2F2))) {
                    Column(Modifier.padding(32.dp)) {
                        Text("Some other app", style = MetroType.pivot, color = Color.Black)
                        Text("The Metro taskbar sits along the bottom while you use other apps on the big screen.", style = MetroType.body, color = Color.DarkGray)
                    }
                    Taskbar(
                        style = TaskbarStyle(glass = false, opacity = 0.96f),
                        pinned = listOf(phone, messaging, mail, browser, photos),
                        recent = listOf(maps, music, mail, settingsApp),
                        foregroundPackage = mail.packageName,
                        onStart = {}, onApp = {}, onAppSideBySide = {}, onTaskView = {}, onHome = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        shot("08_taskbar")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun glassTaskbar() {
        compose.setContent {
            MetroTheme(accentAt(4)) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Color(0xFF0050EF), Color(0xFFAA00FF), Color(0xFFFA6800))),
                    ),
                ) {
                    Text("Glass taskbar", style = MetroType.pivot, color = Color.White, modifier = Modifier.padding(32.dp))
                    // On a phone the window behind the bar is blurred too; the renderer here can't show that part.
                    Taskbar(
                        style = TaskbarStyle(glass = true, opacity = 0.45f, iconSize = 40, centered = false),
                        pinned = listOf(phone, messaging, mail, browser, photos),
                        recent = listOf(maps, music),
                        foregroundPackage = mail.packageName,
                        onStart = {}, onApp = {}, onAppSideBySide = {}, onTaskView = {}, onHome = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        shot("12_glass_taskbar")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun startMenuOverApp() {
        compose.setContent {
            CompositionLocalProvider(LocalTileAnimations provides false, LocalPreviewBackFaces provides flipped) {
                MetroTheme(baseUi.settings) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0B3D91), Color(0xFF00ABA9))))) {
                        Text("Some other app", style = MetroType.pivot, color = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(32.dp))
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 60.dp)
                                .size(width = 700.dp, height = 576.dp),
                        ) {
                            StartMenu(tiles, allApps, {}, {}, {}, {}, glass = true, opacity = 0.9f)
                        }
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(start = 720.dp, bottom = 60.dp)
                                .size(width = 540.dp, height = 576.dp),
                        ) {
                            StartMenu(tiles, allApps, {}, {}, {}, {}, glass = true, opacity = 0.9f, showList = true)
                        }
                        Taskbar(
                            style = TaskbarStyle(glass = true, opacity = 0.9f),
                            pinned = listOf(phone, messaging, mail, browser, photos),
                            recent = listOf(maps, music),
                            foregroundPackage = mail.packageName,
                            onStart = {}, onApp = {}, onAppSideBySide = {}, onTaskView = {}, onHome = {},
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        shot("18_start_menu_over_app")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun drawerOpen() {
        val drawer = TileModel(
            "drawer:games", null, TileSize.Medium, LiveTileData(4, emptyList()), Color(0xFF6A00FF), "Social",
            children = listOf(
                TileModel(social.key, social, TileSize.Medium, LiveTileData(4, emptyList())),
                TileModel(news.key, news, TileSize.Small, null),
                TileModel(health.key, health, TileSize.Small, null),
                TileModel(wallet.key, wallet, TileSize.Small, null),
                TileModel(alarms.key, alarms, TileSize.Small, null),
            ),
        )
        val withDrawer = listOf(tiles[0], tiles[1], drawer) + tiles.drop(3)
        compose.setContent { Launcher(ui = baseUi.copy(tiles = withDrawer, openDrawerKey = drawer.key)) }
        shot("19_drawer_open")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun collapsedGroups() {
        compose.setContent {
            Launcher(page = 1, ui = baseUi.copy(settings = baseUi.settings.copy(collapsedGroups = setOf('a', 'b', 'c', 'f', 'h', 'm', 'n'))))
        }
        shot("13_collapsed_groups")
    }

    @Test
    @Config(qualifiers = "w851dp-h720dp-xhdpi")
    fun collapsedAppPane() {
        compose.setContent { Launcher(ui = baseUi.copy(settings = baseUi.settings.copy(appsPaneCollapsed = true))) }
        shot("14_unfolded_list_hidden")
    }

    @Test
    @Config(qualifiers = "w851dp-h720dp-xhdpi")
    fun slideInAppList() {
        compose.setContent { Launcher(ui = baseUi.copy(appsSlideOpen = true, settings = baseUi.settings.copy(appsPaneCollapsed = true))) }
        // Let the acrylic snapshot be taken and blurred off the main thread.
        // Robolectric only draws when asked, so draw a frame each step to fill the tiles layer.
        repeat(10) {
            compose.onRoot().captureRoboImage("build/acrylic-warmup.png")
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(50)
            compose.waitForIdle()
        }
        shot("20_unfolded_list_slid_in")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun coverMirrorsInner() {
        // The unfolded screen's 10-column grid, drawn smaller on the cover screen.
        compose.setContent {
            Launcher(ui = baseUi.copy(settings = baseUi.settings.copy(innerGridColumns = 10, innerGridWidthDp = 803)))
        }
        shot("21_cover_keeps_unfolded_layout")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun customisedLook() {
        val custom = baseUi.copy(
            tiles = tiles.mapIndexed { i, t -> if (i == 1) t.copy(color = Color(0xFFE51400), customLabel = "Calls") else t },
            settings = baseUi.settings.copy(tileGapDp = 10, tileCornerDp = 12, phoneColumns = 4, showWallpaper = true, tileOpacity = 0.8f),
        )
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2B5876), Color(0xFF4E4376))))) {
                Launcher(ui = custom, accent = 3)
            }
        }
        shot("15_customised_rounded")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun customiseSheet() {
        compose.setContent { Launcher(ui = baseUi.copy(editingKey = phone.key, customisingKey = phone.key)) }
        shot("16_customise_tile")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun importPreview() {
        val found = tiles.take(7).map { PinnedTile(it.key, it.size) }
        compose.setContent { Launcher(ui = baseUi.copy(importPreview = ImportPreview(found, "zip, database", null))) }
        shot("17_import_preview")
    }

    @Test
    @Config(qualifiers = "w851dp-h720dp-xhdpi")
    fun taskSwitcher() {
        compose.setContent {
            MetroTheme(accentAt(4)) {
                TaskSwitcher(listOf(mail, maps, music, browser, settingsApp), {}, {}, {}, {}, {})
            }
        }
        shot("09_task_switcher")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun settingsStartTab() {
        compose.setContent {
            dev.metro.launcher.ui.theme.MetroTheme(baseUi.settings.copy(tileGlass = true)) {
                dev.metro.launcher.ui.settings.SettingsPane(
                    settings = baseUi.settings.copy(tileGlass = true),
                    permissions = PermissionState(),
                    onChange = {}, onOpenPermission = {}, onClose = {}, initialTab = 1,
                )
            }
        }
        shot("22_settings_start_tab")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun notificationPicture() {
        val bmp = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint()
        paint.shader = android.graphics.RadialGradient(150f, 120f, 200f, 0xFFFFC46B.toInt(), 0xFF7A2E8C.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 300f, 300f, paint)
        paint.shader = null
        paint.color = 0xFF2B1B3A.toInt(); c.drawCircle(150f, 130f, 60f, paint); c.drawOval(40f, 210f, 260f, 400f, paint)
        val picture = bmp.asImageBitmap()
        val tiles = baseUi.tiles.map { t ->
            if (t.live?.items?.isNotEmpty() == true) t.copy(live = t.live!!.copy(items = t.live!!.items.map { it.copy(backdrop = picture) })) else t
        }
        compose.setContent { Launcher(ui = baseUi.copy(tiles = tiles)) }
        shot("27_notification_pictures")
    }

    @Test
    @Config(qualifiers = "w851dp-h720dp-xhdpi")
    fun glassAppList() {
        compose.setContent {
            Launcher(ui = baseUi.copy(appsSlideOpen = true, settings = baseUi.settings.copy(appsPaneCollapsed = true, tileGlass = true, tileCornerDp = 10)))
        }
        repeat(6) {
            compose.onRoot().captureRoboImage("build/acrylic-warmup.png")
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(50)
            compose.waitForIdle()
        }
        shot("26_glass_app_list")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun wideSlideInAppList() {
        compose.setContent {
            Launcher(ui = baseUi.copy(appsSlideOpen = true, appsSlideWide = true, settings = baseUi.settings.copy(appsPaneCollapsed = true)))
        }
        repeat(6) {
            compose.onRoot().captureRoboImage("build/acrylic-warmup.png")
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(50)
            compose.waitForIdle()
        }
        shot("25_unfolded_list_two_columns")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun photosTile() {
        // A stand-in photo: sky over a hill, put straight into the thumbnail cache.
        val bmp = android.graphics.Bitmap.createBitmap(400, 400, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint()
        paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, 400f, 0xFF5AA9E6.toInt(), 0xFFFFD7A0.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 400f, 400f, paint)
        paint.shader = null
        paint.color = 0xFFFFF3B0.toInt(); c.drawCircle(300f, 110f, 45f, paint)
        paint.color = 0xFF3F7D3A.toInt(); c.drawOval(-120f, 260f, 520f, 620f, paint)
        val uri = android.net.Uri.parse("content://media/external/images/media/1")
        dev.metro.launcher.ui.tiles.thumbCache.put(uri, bmp.asImageBitmap())
        dev.metro.launcher.data.RecentPhotos.photos.value = listOf(uri)
        dev.metro.launcher.data.RecentPhotos.galleryPackages.value = setOf(photos.packageName)
        try {
            compose.setContent { Launcher() }
            shot("24_photos_tile")
        } finally {
            dev.metro.launcher.data.RecentPhotos.photos.value = emptyList()
            dev.metro.launcher.data.RecentPhotos.galleryPackages.value = emptySet()
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun glassTiles() {
        // A stand-in wallpaper photo: a diagonal sunset gradient with a few bright blobs.
        val w = 270
        val h = 540
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint()
        paint.shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFFFF7A3D.toInt(), 0xFF2B1B6B.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        paint.color = 0xFFFFE08A.toInt(); c.drawCircle(70f, 120f, 50f, paint)
        paint.color = 0xFF39C6D6.toInt(); c.drawCircle(210f, 330f, 70f, paint)
        paint.color = 0xFFEF4A8A.toInt(); c.drawCircle(90f, 450f, 40f, paint)
        dev.metro.launcher.data.GlassBackdrop.image.value = dev.metro.launcher.data.GlassBackdrop.frost(bmp, 0.6f)
        try {
            compose.setContent {
                Launcher(ui = baseUi.copy(settings = baseUi.settings.copy(tileGlass = true, showWallpaper = true, wallpaperDim = 0f, tileCornerDp = 8)))
            }
            shot("23_glass_tiles")
        } finally {
            dev.metro.launcher.data.GlassBackdrop.image.value = null
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun settings() {
        compose.setContent { Launcher(ui = baseUi.copy(showSettings = true, permissions = PermissionState(notificationAccess = true))) }
        shot("10_settings")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun lightTheme() {
        compose.setContent { Launcher(ui = baseUi.copy(settings = baseUi.settings.copy(lightTheme = true)), accent = 12) }
        shot("11_phone_light")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun universalSearch() {
        compose.setContent {
            dev.metro.launcher.ui.theme.MetroTheme(baseUi.settings) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(Color(0xFF1B3A5C))) {
                    dev.metro.launcher.ui.search.SearchScreen(
                        apps = baseUi.apps,
                        onLaunchApp = {}, onOpenMetroSettings = {}, onClose = {},
                        initialQuery = "ma",
                        previewContacts = listOf(
                            dev.metro.launcher.data.Search.Contact(1, "a", "Mary Alvarez", null),
                            dev.metro.launcher.data.Search.Contact(2, "b", "Marcus Hale", null),
                        ),
                        autoFocus = false,
                    )
                }
            }
        }
        shot("28_universal_search")
    }


    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun richLiveTiles() {
        fun picture(seed: Int, size: Int = 200): androidx.compose.ui.graphics.ImageBitmap {
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            val hues = floatArrayOf(20f, 200f, 320f, 140f, 45f, 260f, 0f, 180f, 90f)
            c.drawColor(android.graphics.Color.HSVToColor(floatArrayOf(hues[seed % hues.size], 0.45f, 0.75f)))
            val p = android.graphics.Paint().apply { color = android.graphics.Color.HSVToColor(floatArrayOf(hues[(seed + 3) % hues.size], 0.25f, 0.95f)) }
            c.drawCircle(size / 2f, size * 0.4f, size * 0.2f, p)
            c.drawOval(size * 0.15f, size * 0.68f, size * 0.85f, size * 1.2f, p)
            return bmp.asImageBitmap()
        }
        val art = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            val paint = android.graphics.Paint()
            paint.shader = android.graphics.LinearGradient(0f, 0f, 300f, 300f, 0xFF8E2DE2.toInt(), 0xFFF27121.toInt(), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 300f, 300f, paint)
        }.asImageBitmap()
        val clock = System.currentTimeMillis()
        dev.metro.launcher.data.NowPlaying.tracks.value = mapOf(
            music.packageName to dev.metro.launcher.data.NowPlaying.Track(music.packageName, "Northern Lights", "The Quiet Hours", art, true),
        )
        dev.metro.launcher.data.Agenda.calendarPackages.value = setOf(calendar.packageName)
        dev.metro.launcher.data.Agenda.next.value =
            dev.metro.launcher.data.Agenda.Event("Design review", clock + 40 * 60_000, clock + 100 * 60_000, false, "Room 4")
        dev.metro.launcher.data.PeoplePhotos.contactPackages.value = setOf(people.packageName)
        dev.metro.launcher.data.PeoplePhotos.photos.value = List(12) { picture(it) }
        dev.metro.launcher.data.Weather.now.value = dev.metro.launcher.data.Weather.Now(7.4, 2, 9.0, 3.6, true, "London", clock)
        val rich = listOf(
            TileModel(people.key, people, TileSize.Wide, null),
            TileModel(calendar.key, calendar, TileSize.Wide, null),
            TileModel(music.key, music, TileSize.Wide, null),
            TileModel(weather.key, weather, TileSize.Medium, null),
            TileModel(phone.key, phone, TileSize.Medium, null),
            TileModel(maps.key, maps, TileSize.Small, null),
            TileModel(store.key, store, TileSize.Small, null),
            TileModel(settingsApp.key, settingsApp, TileSize.Small, null),
            TileModel(wallet.key, wallet, TileSize.Small, null),
            TileModel(browser.key, browser, TileSize.Wide, null),
        )
        try {
            compose.setContent { Launcher(ui = baseUi.copy(tiles = rich)) }
            shot("29_rich_live_tiles")
        } finally {
            dev.metro.launcher.data.NowPlaying.tracks.value = emptyMap()
            dev.metro.launcher.data.Agenda.next.value = null
            dev.metro.launcher.data.PeoplePhotos.photos.value = emptyList()
            dev.metro.launcher.data.Weather.now.value = null
        }
    }


    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun widgetPicker() {
        fun preview(color: Int): androidx.compose.ui.graphics.ImageBitmap {
            val b = android.graphics.Bitmap.createBitmap(240, 160, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val p = android.graphics.Paint().apply { this.color = color }
            c.drawRoundRect(0f, 0f, 240f, 160f, 24f, 24f, p)
            p.color = 0x66FFFFFF
            c.drawRoundRect(20f, 30f, 180f, 50f, 10f, 10f, p)
            c.drawRoundRect(20f, 70f, 220f, 90f, 10f, 10f, p)
            c.drawRoundRect(20f, 110f, 140f, 130f, 10f, 10f, p)
            return b.asImageBitmap()
        }
        val choices = listOf(
            dev.metro.launcher.ui.widgets.WidgetChoice(null, "Calendar", "Schedule", preview(0xFF1BA1E2.toInt()), 4 to 3),
            dev.metro.launcher.ui.widgets.WidgetChoice(null, "Calendar", "Month", preview(0xFF0050EF.toInt()), 4 to 4),
            dev.metro.launcher.ui.widgets.WidgetChoice(null, "Clock", "Digital clock", preview(0xFF333333.toInt()), 4 to 2),
            dev.metro.launcher.ui.widgets.WidgetChoice(null, "Notes", "Note", preview(0xFFF0A30A.toInt()), 2 to 2),
        )
        compose.setContent {
            dev.metro.launcher.ui.theme.MetroTheme(baseUi.settings) {
                dev.metro.launcher.ui.widgets.WidgetPicker(null, 6, {}, {}, preview = choices)
            }
        }
        shot("30_widget_picker")
    }


    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun taskbarPins() {
        compose.setContent {
            MetroTheme(baseUi.settings) {
                Box(Modifier.fillMaxSize().background(Color.Black).padding(20.dp)) {
                    dev.metro.launcher.ui.settings.TaskbarPinsEditor(
                        previewApps = allApps,
                        previewPinned = listOf(phone, messaging, mail, browser, photos).map { it.packageName },
                    )
                }
            }
        }
        shot("31_taskbar_pins")
    }


    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun firstRunSetup() {
        compose.setContent {
            MetroTheme(baseUi.settings) {
                dev.metro.launcher.ui.setup.FirstRunSetup(
                    permissions = dev.metro.launcher.model.PermissionState(isDefaultHome = true),
                    onOpen = {},
                    onDone = {},
                )
            }
        }
        // Step to the accessibility page, the one with the most to explain.
        listOf("next", "next", "not now").forEach {
            compose.onNodeWithText(it).performClick()
            compose.mainClock.advanceTimeBy(400)
        }
        compose.waitForIdle()
        shot("32_first_run_setup")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun fluentIcons() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val glyphs = listOf(
            "Phone" to R.drawable.fluent_call, "Messages" to R.drawable.fluent_chat, "Mail" to R.drawable.fluent_mail,
            "Camera" to R.drawable.fluent_camera, "Photos" to R.drawable.fluent_image, "Calendar" to R.drawable.fluent_calendar_ltr,
            "Clock" to R.drawable.fluent_clock_alarm, "Settings" to R.drawable.fluent_settings, "Store" to R.drawable.fluent_shopping_bag,
            "Browser" to R.drawable.fluent_globe, "Music" to R.drawable.fluent_music_note_2, "Maps" to R.drawable.fluent_map,
            "Weather" to R.drawable.fluent_weather_partly_cloudy_day, "People" to R.drawable.fluent_people, "Calculator" to R.drawable.fluent_calculator,
            "Files" to R.drawable.fluent_folder, "Notes" to R.drawable.fluent_note, "Wallet" to R.drawable.fluent_wallet,
        )
        val px = 192
        val apps = glyphs.map { (label, res) ->
            dev.metro.launcher.model.AppEntry(
                key = label, packageName = label, label = label,
                fluent = dev.metro.launcher.data.FluentIcons.render(context, res, px)?.asImageBitmap(),
            )
        }
        compose.setContent {
            MetroTheme(baseUi.settings.copy(fluentIcons = true)) {
                Column(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
                    apps.chunked(3).forEach { row ->
                        androidx.compose.foundation.layout.Row(Modifier.padding(bottom = 8.dp)) {
                            row.forEach { app ->
                                Box(Modifier.padding(end = 8.dp).size(120.dp).background(Color(0xFF1BA1E2))) {
                                    dev.metro.launcher.ui.tiles.AppGlyph(app, 72.dp, Modifier.align(Alignment.Center))
                                    androidx.compose.material3.Text(app.label, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        shot("33_fluent_icons")
    }
}
